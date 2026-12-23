#!/usr/bin/env python3
"""Train and score one Encoding-test run: one arm x one question x one seed x one model.

Post-engine model work (owner-approved Python scope, 2026-12-17). Nothing financial.

All arms use the SAME learner path: the text is embedded by the model's own embedding
layer and the sequence classifier is run from `inputs_embeds`. The only difference in arm N
is that each `<num>` position is replaced by a small trained number-encoder output.
That keeps a gap between arms an encoding gap, not a learner gap.

  --arm P|T|N     encoding arm          --q q1|q2   question
  --model ID      exact HF model id     --seed S    training seed
  --maxSteps K    optimizer steps       --trainRows/--evalRows cap rows (Stage 1 only)
  --load4bit      QLoRA (bitsandbytes)  --dryRun    render and count only; no torch needed

Outputs in --out: result.json (versions, model id, timing, peak memory, metrics),
predictions.csv, predictions_q.csv (Q number shuffle at test time).
"""
import argparse
import csv
import hashlib
import json
import math
import os
import random
import sys
import time

sys.path.insert(0, os.path.dirname(__file__))
import encodings_lab as enc  # noqa: E402

NUMERIC = {"q1": ["fy", "total", "events", "active_vendors", "prior_total", "prior_events"],
           "q2": ["fy", "total", "po_count", "active_months", "first_month", "last_month",
                  "max_agency_count", "max_classes", "prior_total", "prior_po_count"]}


def load(data, q, split, cap, seed):
    rows = [r for r in csv.DictReader(open(os.path.join(data, q + ".csv"), newline="", encoding="utf-8"))
            if r["split"] == split]
    rows.sort(key=lambda r: r["row_id"])
    if cap and len(rows) > cap:
        random.Random(seed).shuffle(rows)
        rows = sorted(rows[:cap], key=lambda r: r["row_id"])
    return rows


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def logloss(ps, ys):
    e = 1e-7
    return -sum(math.log(min(max(p if y else 1 - p, e), 1)) for p, y in zip(ps, ys)) / max(len(ys), 1)


def metrics(ps, ys, base_p):
    acc = sum((p >= 0.5) == bool(y) for p, y in zip(ps, ys)) / max(len(ys), 1)
    pos = [p for p, y in zip(ps, ys) if y]
    neg = [p for p, y in zip(ps, ys) if not y]
    auc = None
    if pos and neg:  # rank AUC via sorting
        order = sorted(range(len(ps)), key=lambda i: ps[i])
        rank_sum, i = 0.0, 0
        while i < len(order):
            j = i
            while j + 1 < len(order) and ps[order[j + 1]] == ps[order[i]]:
                j += 1
            avg = (i + j) / 2 + 1
            rank_sum += avg * sum(1 for k in range(i, j + 1) if ys[order[k]])
            i = j + 1
        auc = (rank_sum - len(pos) * (len(pos) + 1) / 2) / (len(pos) * len(neg))
    base_ll = logloss([base_p] * len(ys), ys)
    maj = max(sum(ys), len(ys) - sum(ys)) / max(len(ys), 1)
    return {"n": len(ys), "positive_rate": sum(ys) / max(len(ys), 1), "accuracy": acc,
            "majority_accuracy": maj, "auc": auc, "logloss": logloss(ps, ys),
            "train_rate_logloss": base_ll}


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--q", required=True, choices=["q1", "q2", "q3"])
    ap.add_argument("--arm", required=True, choices=["P", "T", "N"])
    ap.add_argument("--model", default="Qwen/Qwen3-0.6B-Base")
    ap.add_argument("--noPretrain", action="store_true",
                    help="initialize Qwen architecture from random weights (zero language prior)")
    ap.add_argument("--scratchLayers", type=int, default=0,
                    help="override num_hidden_layers when --noPretrain is set (0 = keep config)")
    ap.add_argument("--scratchHidden", type=int, default=0,
                    help="override hidden_size when --noPretrain is set (0 = keep config)")
    ap.add_argument("--seed", type=int, default=1)
    ap.add_argument("--maxSteps", type=int, default=200)
    ap.add_argument("--batch", type=int, default=16)
    ap.add_argument("--lr", type=float, default=2e-4)
    ap.add_argument("--maxLen", type=int, default=384)
    ap.add_argument("--loraR", type=int, default=16)
    ap.add_argument("--trainRows", type=int, default=0)
    ap.add_argument("--evalRows", type=int, default=0)
    ap.add_argument("--evalBatch", type=int, default=32)
    ap.add_argument("--load4bit", action="store_true")
    ap.add_argument("--gradCheckpoint", action="store_true")
    ap.add_argument("--shuffleSeed", type=int, default=1234)
    ap.add_argument("--evalSeed", type=int, default=0,
                    help="row-cap sampling seed for val/test; fixed so every run scores the same rows")
    ap.add_argument("--skipTest", action="store_true",
                    help="Stage 1: do not score or write the test split (protocol not yet frozen)")
    ap.add_argument("--dryRun", action="store_true")
    a = ap.parse_args(argv)
    os.makedirs(a.out, exist_ok=True)

    train = load(a.data, a.q, "train", a.trainRows, a.seed)
    val = load(a.data, a.q, "val", a.evalRows, a.evalSeed)
    test = [] if a.skipTest else load(a.data, a.q, "test", a.evalRows, a.evalSeed)
    base_p = sum(int(r["label"]) for r in train) / max(len(train), 1)
    if a.dryRun:
        for r in train[:2]:
            print(enc.render(r, a.q, a.arm))
        print(json.dumps({"train": len(train), "val": len(val), "test": len(test), "train_rate": base_p}))
        return 0

    import torch
    import torch.nn as nn
    import transformers
    import peft
    from transformers import AutoConfig, AutoModelForSequenceClassification, AutoTokenizer

    random.seed(a.seed)
    torch.manual_seed(a.seed)
    dev = "cuda" if torch.cuda.is_available() else "cpu"
    tok = AutoTokenizer.from_pretrained(a.model)
    tok.padding_side = "left"
    if tok.pad_token is None:
        tok.pad_token = tok.eos_token
    tok.add_special_tokens({"additional_special_tokens": [enc.NUM_TOKEN]})
    num_id = tok.convert_tokens_to_ids(enc.NUM_TOKEN)

    # bf16 on GPU; float32 on CPU (this CPU has no native bf16, so bf16 would be emulated and slow)
    dtype = torch.bfloat16 if dev == "cuda" else torch.float32
    if a.noPretrain:
        mcfg = AutoConfig.from_pretrained(a.model)
        mcfg.num_labels = 2
        if a.scratchLayers > 0:
            mcfg.num_hidden_layers = a.scratchLayers
        if a.scratchHidden > 0:
            ratio = mcfg.intermediate_size / mcfg.hidden_size
            head_dim = mcfg.hidden_size // mcfg.num_attention_heads
            kv_ratio = mcfg.num_attention_heads // mcfg.num_key_value_heads
            mcfg.hidden_size = a.scratchHidden
            mcfg.intermediate_size = int(round(a.scratchHidden * ratio))
            mcfg.num_attention_heads = max(1, a.scratchHidden // head_dim)
            mcfg.num_key_value_heads = max(1, mcfg.num_attention_heads // kv_ratio)
        model = AutoModelForSequenceClassification.from_config(mcfg).to(dtype)
    else:
        kw = {"num_labels": 2, "torch_dtype": dtype}
        if a.load4bit:
            from transformers import BitsAndBytesConfig
            kw["quantization_config"] = BitsAndBytesConfig(
                load_in_4bit=True, bnb_4bit_quant_type="nf4", bnb_4bit_compute_dtype=torch.bfloat16)
            kw["device_map"] = {"": 0}
        model = AutoModelForSequenceClassification.from_pretrained(a.model, **kw)
    model.config.pad_token_id = tok.pad_token_id
    if len(tok) > model.get_input_embeddings().weight.shape[0]:
        model.resize_token_embeddings(len(tok))
    if not a.noPretrain:
        if a.load4bit:
            model = peft.prepare_model_for_kbit_training(model, use_gradient_checkpointing=a.gradCheckpoint)
        elif a.gradCheckpoint:
            model.gradient_checkpointing_enable()
            model.enable_input_require_grads()
        cfg = peft.LoraConfig(task_type="SEQ_CLS", r=a.loraR, lora_alpha=2 * a.loraR, lora_dropout=0.05,
                              target_modules=["q_proj", "k_proj", "v_proj", "o_proj",
                                              "gate_proj", "up_proj", "down_proj"])
        model = peft.get_peft_model(model, cfg)
    if not a.load4bit:
        model.to(dev)
    hidden = model.get_input_embeddings().weight.shape[1]

    class NumEnc(nn.Module):  # arm N only: value -> embedding
        def __init__(s):
            super().__init__()
            s.net = nn.Sequential(nn.Linear(3, 256), nn.GELU(), nn.Linear(256, hidden))

        def forward(s, v):
            v = v.float()
            f = torch.stack([torch.sign(v) * torch.log1p(v.abs()) / 10.0, torch.tanh(v / 100.0),
                             (v == 0).float()], -1)
            return s.net(f)
    numenc = NumEnc().to(dev) if a.arm == "N" else None

    def batch_of(rows_):
        texts, vals = [], []
        for r in rows_:
            t, nums = enc.render(r, a.q, a.arm)
            texts.append(t)
            vals.append([x for x in nums if x is not None] if a.arm == "N" else [])
        b = tok(texts, return_tensors="pt", padding=True, truncation=True, max_length=a.maxLen)
        return b, vals

    def forward(rows_):
        b, vals = batch_of(rows_)
        ids = b["input_ids"].to(dev)
        mask = b["attention_mask"].to(dev)
        emb = model.get_input_embeddings()(ids)
        if a.arm == "N":
            flat = [v for vs in vals for v in vs]
            pos = (ids == num_id).nonzero(as_tuple=False)
            if len(flat) != len(pos):
                raise RuntimeError("number count %d != placeholder count %d (truncation?)" % (len(flat), len(pos)))
            emb = emb.clone()
            emb[pos[:, 0], pos[:, 1]] = numenc(torch.tensor(flat, device=dev)).to(emb.dtype)
        pid = (mask.cumsum(-1) - 1).clamp(min=0)
        return model(inputs_embeds=emb, attention_mask=mask, position_ids=pid).logits.float()

    params = [p for p in model.parameters() if p.requires_grad] + (list(numenc.parameters()) if numenc else [])
    opt = torch.optim.AdamW(params, lr=a.lr, weight_decay=0.0)
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda s: min(1.0, (s + 1) / 10) * max(0.0, 1 - s / max(a.maxSteps, 1)))
    model.train()
    rng = random.Random(a.seed)
    step_s, losses = [], []
    if dev == "cuda":
        torch.cuda.reset_peak_memory_stats()
    t_run = time.time()
    order = []
    for s in range(a.maxSteps):
        if len(order) < a.batch:
            order = list(range(len(train)))
            rng.shuffle(order)
        idx, order = order[:a.batch], order[a.batch:]
        rows_ = [train[i] for i in idx]
        y = torch.tensor([int(r["label"]) for r in rows_], device=dev)
        t0 = time.time()
        loss = torch.nn.functional.cross_entropy(forward(rows_), y)
        loss.backward()
        torch.nn.utils.clip_grad_norm_(params, 1.0)
        opt.step()
        sched.step()
        opt.zero_grad(set_to_none=True)
        if dev == "cuda":
            torch.cuda.synchronize()
        step_s.append(time.time() - t0)
        losses.append(loss.item())
        if s % 20 == 0:
            print("step %d loss %.4f %.2fs" % (s, losses[-1], step_s[-1]), flush=True)
    train_s = time.time() - t_run
    peak = torch.cuda.max_memory_allocated() / 2**30 if dev == "cuda" else None

    model.eval()

    @torch.no_grad()
    def score(rows_):
        out = []
        for i in range(0, len(rows_), a.evalBatch):
            out += torch.softmax(forward(rows_[i:i + a.evalBatch]), -1)[:, 1].tolist()
        return out

    res = {"arm": a.arm, "q": a.q, "seed": a.seed, "model": a.model, "args": vars(a),
           "versions": {"python": sys.version.split()[0], "torch": torch.__version__,
                        "transformers": transformers.__version__, "peft": peft.__version__,
                        "cuda": torch.version.cuda,
                        "gpu": torch.cuda.get_device_name(0) if dev == "cuda" else None},
           "data_sha256": {q: sha256(os.path.join(a.data, q + ".csv"))
                           for q in ("q1", "q2", "q3") if os.path.exists(os.path.join(a.data, q + ".csv"))},
           "rows": {"train": len(train), "val": len(val), "test": len(test)},
           "train_rate": base_p, "train_seconds": train_s,
           "step_seconds_median": sorted(step_s)[len(step_s) // 2] if step_s else None,
           "step_seconds_mean": sum(step_s) / max(len(step_s), 1),
           "loss_first20_mean": sum(losses[:20]) / max(len(losses[:20]), 1),
           "loss_last20_mean": sum(losses[-20:]) / max(len(losses[-20:]), 1),
           "peak_gpu_gib": peak}
    t1 = time.time()
    for name, rs in (("val", val), ("test", test)):
        if not rs:
            continue
        ps = score(rs)
        ys = [int(r["label"]) for r in rs]
        res[name] = metrics(ps, ys, base_p)
        psq = score(enc.shuffle_numbers(rs, a.q, a.shuffleSeed))
        res[name + "_q_shuffle"] = metrics(psq, ys, base_p)
        pst = None
        if "agency" in rs[0]:
            pst = score(enc.shuffle_text(rs, a.shuffleSeed))
            res[name + "_text_shuffle"] = metrics(pst, ys, base_p)
        if name == "test":
            items = [("predictions.csv", ps), ("predictions_q.csv", psq)]
            if pst is not None:
                items.append(("predictions_text_q.csv", pst))
            for fn, pp in items:
                with open(os.path.join(a.out, fn), "w", newline="") as f:
                    w = csv.writer(f)
                    w.writerow(["row_id", "cluster", "label", "p"])
                    for r, p in zip(rs, pp):
                        w.writerow([r["row_id"], r["cluster"], r["label"], "%.6f" % p])
    res["eval_seconds"] = time.time() - t1
    res["beats_train_rate_logloss_on_val"] = res["val"]["logloss"] < res["val"]["train_rate_logloss"]
    json.dump(res, open(os.path.join(a.out, "result.json"), "w"), indent=2)
    print(json.dumps({k: res[k] for k in ("train_seconds", "step_seconds_median", "peak_gpu_gib",
                                          "beats_train_rate_logloss_on_val")}, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
