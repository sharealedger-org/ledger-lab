#!/usr/bin/env python3
"""
Three-model experiment -- LoRA fine-tuning stage (Posted-FineTune and IL-FineTune).

Scope (AGENTS.md): Python for post-engine model training and evaluation only.  Owner approval:
AIM Python approved 2026-12-09 (this session); three-model scripts approved 2026-11-11.  Not
timed as an engine; wall time is recorded only so the run can be repeated.

Both models use the same base model, the same LoRA configuration, the same hyperparameters,
the same seed and the same record count.  They differ only in the verbalized substrate
(three_model_verbalize.py: GL columns only versus LDGR columns).

Task (plan D3, forecast): given one verbalized record from fiscal year t, predict the entity's
next-year outcome as a short text answer.  Both models are scored on the same held-out
fiscal years with the same metric (sMAPE of the parsed number against the truth, naive
last-year baseline reported).  A model whose answer cannot be parsed is scored as failed,
never as zero.

Subcommands:
  probe   time N optimizer steps on real verbalized rows (sizes the run; no model is kept)
  train   fit one substrate, write the adapter and its held-out predictions
"""

import argparse
import csv
import json
import math
import os
import random
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from three_model_core import fiscal_year_of, keep_entity  # noqa: E402
from three_model_verbalize import GL_HEADER, LDGR_HEADER, verbalize  # noqa: E402

BASE = "Qwen/Qwen3-0.6B-Base"
SEED = 42
GOLD = os.path.expanduser("~/Library/CloudStorage/OneDrive-Personal/LedgerLabOutputs-Gold")


def make_examples(substrate, features_dir, years, fraction, max_n):
    """Examples are (prompt, answer, meta).  Prompt = the verbalized record for fiscal year t;
    answer = next-year expenditure (EXP debit) for the same agency, from the committed GL/LDGR
    aggregate table.  The prompt carries only the substrate's own columns."""
    table = os.path.join(features_dir, "gl_agency_year.csv")      # targets are identical across substrates
    amounts = {}
    with open(table, newline="") as handle:
        for r in csv.DictReader(handle):
            amounts[(r["agency_code"], int(r["fy"]))] = float(r["exp_debit"])
    header = GL_HEADER if substrate == "gl" else LDGR_HEADER
    examples = []
    for yy in sorted({y - 2000 for y in years}):
        path = os.path.join(GOLD, f"FY{yy:02d}", f"{'GL' if substrate == 'gl' else 'LDGR'}20{yy:02d}.csv")
        with open(path, newline="", encoding="utf-8-sig") as handle:
            reader = csv.reader(handle)
            got = next(reader)
            while got and got[-1] == "":
                got.pop()
            if got != header:
                raise ValueError(f"{path}: header mismatch")
            for row in reader:
                if len(row) < len(header):
                    continue
                values = row[: len(header)]
                if substrate == "gl":
                    agency, account, direction, period = values[0], values[1], values[5], values[4]
                else:
                    agency, account, direction, period = values[8], values[12], values[22], values[18]
                if direction.strip() != "D" or not account.strip().startswith("EXP"):
                    continue
                # Same entity rule for both substrates: the agency.  Both models are therefore
                # trained and tested on the same agencies; only the record text differs.
                if not keep_entity(f"agency|{agency.strip()}", SEED, fraction):
                    continue
                fy = fiscal_year_of(period)
                target = amounts.get((agency.strip(), fy + 1))
                last = amounts.get((agency.strip(), fy))
                if target is None or last is None or target <= 0 or last <= 0:
                    continue
                prompt = verbalize(substrate, values) + f" Next fiscal year expenditure for this agency in USD:"
                examples.append((prompt, f" {target:.0f}", {"agency": agency.strip(), "fy": fy, "last": last, "target": target}))
    random.Random(SEED).shuffle(examples)
    return examples[:max_n]


def load_model(lora_r=8):
    import torch
    from peft import LoraConfig, get_peft_model
    from transformers import AutoModelForCausalLM, AutoTokenizer
    torch.manual_seed(SEED)
    torch.set_num_threads(os.cpu_count() or 2)
    tok = AutoTokenizer.from_pretrained(BASE)
    model = AutoModelForCausalLM.from_pretrained(BASE, torch_dtype=torch.float32)
    cfg = LoraConfig(r=lora_r, lora_alpha=16, lora_dropout=0.0, target_modules=["q_proj", "v_proj"],
                     task_type="CAUSAL_LM")
    return tok, get_peft_model(model, cfg)


def encode(tok, prompt, answer, max_len):
    import torch
    p = tok(prompt, add_special_tokens=False)["input_ids"]
    a = tok(answer + tok.eos_token, add_special_tokens=False)["input_ids"]
    p = p[-(max_len - len(a)):]            # keep the end of the prompt, which holds the question
    ids = p + a
    labels = [-100] * len(p) + a
    return torch.tensor(ids), torch.tensor(labels)


def batchify(tok, items, max_len):
    import torch
    enc = [encode(tok, p, a, max_len) for p, a, _ in items]
    n = max(len(i) for i, _ in enc)
    pad = tok.pad_token_id if tok.pad_token_id is not None else 0
    ids = torch.full((len(enc), n), pad)
    lab = torch.full((len(enc), n), -100)
    att = torch.zeros((len(enc), n), dtype=torch.long)
    for k, (i, l) in enumerate(enc):
        ids[k, : len(i)] = i
        lab[k, : len(l)] = l
        att[k, : len(i)] = 1
    return ids, lab, att


def cmd_probe(args):
    import torch
    for substrate in ("gl", "ldgr"):
        ex = make_examples(substrate, args.features, [2010], args.fraction, args.n)
        tok, model = load_model()
        lens = [len(tok(p + a)["input_ids"]) for p, a, _ in ex[:50]]
        print(f"{substrate}: examples={len(ex)} tokens mean={sum(lens)/len(lens):.0f} max={max(lens)}", flush=True)
        opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=2e-4)
        model.train()
        t0 = time.time()
        steps = 0
        for b in range(0, min(len(ex), args.steps * args.batch), args.batch):
            ids, lab, att = batchify(tok, ex[b: b + args.batch], args.max_len)
            loss = model(input_ids=ids, attention_mask=att, labels=lab).loss
            loss.backward()
            opt.step()
            opt.zero_grad()
            steps += 1
            print(f"  step {steps} loss={loss.item():.3f} elapsed={time.time()-t0:.1f}s", flush=True)
        dt = (time.time() - t0) / max(steps, 1)
        print(f"{substrate}: {dt:.1f}s/step at batch={args.batch} max_len={args.max_len}", flush=True)
        del model


def parse_number(text):
    import re
    m = re.search(r"-?\d[\d,]*\.?\d*", text)
    if not m:
        return None
    try:
        return float(m.group(0).replace(",", ""))
    except ValueError:
        return None


def cmd_train(args):
    import torch
    from three_model_core import smape
    train_years = [2010, 2011, 2012, 2013]
    test_years = [2014, 2015]
    train = make_examples(args.substrate, args.features, train_years, args.fraction, args.n_train)
    test = make_examples(args.substrate, args.features, test_years, args.fraction, args.n_test)
    print(f"{args.substrate}: train={len(train)} test={len(test)}", flush=True)
    tok, model = load_model()
    opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=args.lr)
    model.train()
    out_dir = os.path.join(args.out, args.substrate)
    os.makedirs(out_dir, exist_ok=True)
    t0 = time.time()
    log = []
    step = 0
    for epoch in range(args.epochs):
        for b in range(0, len(train) - args.batch + 1, args.batch):
            ids, lab, att = batchify(tok, train[b: b + args.batch], args.max_len)
            loss = model(input_ids=ids, attention_mask=att, labels=lab).loss
            loss.backward()
            opt.step()
            opt.zero_grad()
            step += 1
            log.append((step, float(loss.item()), time.time() - t0))
            if step % 10 == 0:
                print(f"step {step} loss={loss.item():.3f} elapsed={time.time()-t0:.0f}s", flush=True)
            if step % 100 == 0:
                model.save_pretrained(out_dir)
    model.save_pretrained(out_dir)
    train_seconds = time.time() - t0

    model.eval()
    preds, actual, naive, failed = [], [], [], 0
    rows = []
    with torch.no_grad():
        for p, a, meta in test:
            ids = tok(p, add_special_tokens=False, return_tensors="pt")["input_ids"][:, -(args.max_len - 12):]
            gen = model.generate(input_ids=ids, max_new_tokens=12, do_sample=False,
                                 pad_token_id=tok.pad_token_id or tok.eos_token_id)
            text = tok.decode(gen[0, ids.shape[1]:], skip_special_tokens=True)
            value = parse_number(text)
            rows.append({"agency": meta["agency"], "fy": meta["fy"], "target": meta["target"],
                         "last": meta["last"], "answer_text": text, "parsed": "" if value is None else value})
            if value is None or value <= 0:
                failed += 1
                continue
            preds.append(value)
            actual.append(meta["target"])
            naive.append(meta["last"])
    with open(os.path.join(out_dir, "predictions.csv"), "w", newline="") as handle:
        w = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    # Reference both models can in principle match: the training-year median of each agency's
    # next-year amount.  The naive last-year baseline is NOT available to either model (a single
    # verbalized row does not carry the agency's annual total), so it is reported for context only.
    by_agency = {}
    for _, a, meta in train:
        by_agency.setdefault(meta["agency"], []).append(meta["target"])
    med = {k: sorted(v)[len(v) // 2] for k, v in by_agency.items()}
    ref_a, ref_p = [], []
    for _, a, meta in test:
        if meta["agency"] in med:
            ref_a.append(meta["target"])
            ref_p.append(med[meta["agency"]])
    result = {
        "smape_agency_train_median": smape(ref_a, ref_p) if ref_a else None,
        "n_agency_median_rows": len(ref_a),
        "substrate": args.substrate, "base_model": BASE, "n_train": len(train), "n_test": len(test),
        "n_parsed": len(preds), "n_failed_parse": failed, "epochs": args.epochs, "batch": args.batch,
        "lr": args.lr, "max_len": args.max_len, "seed": SEED, "train_seconds": train_seconds,
        "final_loss": log[-1][1] if log else None,
        "smape_model": smape(actual, preds) if preds else None,
        "smape_naive_same_rows": smape(actual, naive) if preds else None,
    }
    with open(os.path.join(out_dir, "result.json"), "w") as handle:
        json.dump(result, handle, indent=2)
    print(json.dumps(result, indent=2))


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    pr = sub.add_parser("probe")
    pr.add_argument("--features", required=True)
    pr.add_argument("--fraction", type=float, default=0.2)
    pr.add_argument("--n", type=int, default=64)
    pr.add_argument("--steps", type=int, default=4)
    pr.add_argument("--batch", type=int, default=4)
    pr.add_argument("--max-len", type=int, default=384)
    tr = sub.add_parser("train")
    tr.add_argument("--substrate", choices=("gl", "ldgr"), required=True)
    tr.add_argument("--features", required=True)
    tr.add_argument("--out", required=True)
    tr.add_argument("--fraction", type=float, default=0.2)
    tr.add_argument("--n-train", type=int, default=4000)
    tr.add_argument("--n-test", type=int, default=500)
    tr.add_argument("--epochs", type=int, default=1)
    tr.add_argument("--batch", type=int, default=4)
    tr.add_argument("--lr", type=float, default=2e-4)
    tr.add_argument("--max-len", type=int, default=384)
    args = ap.parse_args(argv)
    return cmd_probe(args) if args.cmd == "probe" else cmd_train(args)


if __name__ == "__main__":
    sys.exit(main())
