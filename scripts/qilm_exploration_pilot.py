#!/usr/bin/env python3
"""Owner-approved (2026-11-29) post-engine learned exploration prototype.

Could Scala do this? Scala owns fixture events, accumulations and exact controls.
This consumer only encodes bounded summaries, fits models and scores choices.
It never reads original events or performs posting/accounting.
"""
import argparse
import csv
import hashlib
import importlib.metadata
import json
import os
from pathlib import Path
import random
import time

os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
os.environ["HF_HUB_DISABLE_IMPLICIT_TOKEN"] = "1"
os.environ["TOKENIZERS_PARALLELISM"] = "false"

MODEL = "prajjwal1/bert-tiny"
MODEL_REVISION = "6f75de8b60a9f8a2fdf7b69cbd86d9e64bcb3837"
SEEDS = (17, 29, 43)
VARIANTS = ("prose", "text_tuple", "typed_tuple", "shuffled_training")
BRANCHES = {"period", "vendor", "agency", "none"}


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def write_json(path, value):
    Path(path).write_text(json.dumps(value, indent=2, sort_keys=True) + "\n",
                          encoding="utf-8")


def load_fixture(fixture):
    if not (fixture / "FIXTURE_COMPLETE").is_file():
        raise ValueError("Missing Scala fixture completion marker")
    with (fixture / "references.csv").open(newline="", encoding="utf-8") as handle:
        references = list(csv.DictReader(handle))
    refs = {r["example_id"]: r for r in references}
    if len(refs) != len(references):
        raise ValueError("Duplicate reference examples")
    grouped = {}
    with (fixture / "summaries.csv").open(newline="", encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            ref = refs.get(row["example_id"])
            if ref is None or any(row[k] != ref[k] for k in ("population_id", "split", "measure")):
                raise ValueError("Summary/reference identity mismatch")
            if row["population_id"] in row["typed_tuple"] or "answer=" in row["typed_tuple"]:
                raise ValueError("Supervision/identity leaked into rendering")
            grouped.setdefault(row["example_id"], []).append(row)
    if set(grouped) != set(refs):
        raise ValueError("Missing summary candidates")
    splits = {s: [] for s in ("train", "validation", "test")}
    populations = {s: set() for s in splits}
    for example_id, rows in grouped.items():
        ref = refs[example_id]
        if len(rows) != 4 or {r["candidate"] for r in rows} != BRANCHES:
            raise ValueError("Expected four unique candidates")
        if ref["answer"] not in BRANCHES or ref["measure"] not in ("amount", "rows"):
            raise ValueError("Invalid reference answer/measure")
        for row in rows:
            expected = 4 if row["candidate"] == "none" else 20
            payload = row["numeric_payload"].split("|")
            if len(payload) != expected or row["typed_tuple"].count("<NUM>") != expected:
                raise ValueError("Typed marker/payload mismatch")
            # Integer cents/counts are provided by Scala, not calculated here.
            row["quantities"] = [int(v) for v in payload]
        splits[ref["split"]].append(dict(reference=ref, candidates=rows,
            target=next(i for i, r in enumerate(rows) if r["candidate"] == ref["answer"])))
        populations[ref["split"]].add(ref["population_id"])
    for a, b in (("train", "validation"), ("train", "test"), ("validation", "test")):
        if populations[a] & populations[b]:
            raise ValueError("Population split leakage")
    for split, examples in splits.items():
        if not examples:
            raise ValueError(f"Empty split {split}")
        pairs = {}
        for example in examples:
            pairs.setdefault(example["reference"]["population_id"], {})[
                example["reference"]["measure"]] = {
                    r["candidate"]: r["numeric_payload"] for r in example["candidates"]}
        if any(set(p) != {"amount", "rows"} or p["amount"] != p["rows"] for p in pairs.values()):
            raise ValueError("Paired questions do not share identical evidence")
    return splits


def numeric_input(rows):
    """ML scale normalization using supplied roots, with explicit availability."""
    import numpy as np
    values, masks = [], []
    for row in rows:
        raw = row["quantities"]
        denominators = (max(abs(raw[0]), 1), max(raw[1], 1))
        scaled = [v / denominators[i % 2] for i, v in enumerate(raw)]
        values.append(scaled + [0.0] * (20 - len(raw)))
        masks.append([1.0] * len(raw) + [0.0] * (20 - len(raw)))
    return np.asarray([v + m for v, m in zip(values, masks)], dtype=np.float32)


def shuffled_payload(values, seed):
    """Break candidate/quantity alignment without changing any quantity."""
    import torch
    rng = random.Random(seed)
    return torch.stack([row.roll(rng.randrange(1, 4), dims=0) for row in values])


def metrics(examples, logits):
    order = logits.argsort(dim=-1, descending=True).tolist()
    correct = [r[0] == e["target"] for e, r in zip(examples, order)]
    expansions, found = [], []
    for example, ranking in zip(examples, order):
        count, success = 0, False
        for candidate in ranking:
            branch = example["candidates"][candidate]["candidate"]
            count += int(branch != "none")
            if candidate == example["target"]:
                success = True
                break
            if branch == "none":
                break
        expansions.append(count)
        found.append(success)
    by_measure = {}
    for measure in ("amount", "rows"):
        selected = [i for i, e in enumerate(examples) if e["reference"]["measure"] == measure]
        by_measure[measure] = sum(correct[i] for i in selected) / len(selected)
    none = [i for i, e in enumerate(examples) if e["reference"]["answer"] == "none"]
    return dict(first_choice_accuracy=sum(correct) / len(correct), by_measure=by_measure,
        no_difference_accuracy=sum(correct[i] for i in none) / len(none) if none else None,
        simulated_supported_completion=sum(found) / len(found),
        simulated_mean_expansions=sum(expansions) / len(expansions), questions=len(examples))


def run(fixture, out, cache):
    import torch
    from huggingface_hub import snapshot_download
    from transformers import AutoModel, AutoTokenizer

    splits = load_fixture(fixture)
    if out.exists():
        raise ValueError(f"Use a new result path, not {out}")
    out.mkdir(parents=True)
    torch.set_num_threads(4)
    torch.use_deterministic_algorithms(True)
    manifest = dict(model=MODEL, seeds=SEEDS, variants=VARIANTS,
        protocol="frozen-language-encoder/learned-linked-quantity-branch-scorer-v1",
        fixture={p.name: digest(p) for p in fixture.iterdir() if p.is_file()},
        script_sha256=digest(__file__), device="cpu", threads=4,
        versions={p: importlib.metadata.version(p) for p in
                  ("torch", "numpy", "transformers", "huggingface-hub")},
        populations={s: len({e["reference"]["population_id"] for e in es}) for s, es in splits.items()},
        questions={s: len(es) for s, es in splits.items()},
        limitation="Small frozen language encoder and trained selectors, not a conversational QILM or full LLM fine-tuning.",
        maximum_epochs=150, validation_patience=25, batch_size=32, learning_rate=0.005)
    write_json(out / "manifest.json", manifest)
    revision = MODEL_REVISION
    local = snapshot_download(MODEL, revision=revision, cache_dir=cache, token=False,
        allow_patterns=["*.json", "*.safetensors", "pytorch_model.bin", "vocab.txt"])
    manifest["model_revision"] = revision
    manifest["model_files"] = {p.name: digest(p) for p in Path(local).iterdir() if p.is_file()}
    tokenizer = AutoTokenizer.from_pretrained(local, local_files_only=True, trust_remote_code=False)
    encoder = AutoModel.from_pretrained(local, local_files_only=True, trust_remote_code=False)
    encoder.eval()
    manifest["encoder_parameters"] = sum(p.numel() for p in encoder.parameters())
    hidden = encoder.config.hidden_size
    texts = {variant: {} for variant in VARIANTS[:3]}
    token_counts = {}
    start = time.monotonic()
    for variant in texts:
        token_counts[variant] = {}
        for split, examples in splits.items():
            prompts = [r[variant] for e in examples for r in e["candidates"]]
            encoded = tokenizer(prompts, truncation=False, add_special_tokens=True)
            lengths = [len(ids) for ids in encoded["input_ids"]]
            if max(lengths) > encoder.config.max_position_embeddings:
                raise ValueError(f"No silent truncation: {variant}/{split} has {max(lengths)} tokens")
            batches = []
            with torch.no_grad():
                for i in range(0, len(prompts), 32):
                    inputs = tokenizer(prompts[i:i + 32], padding=True, truncation=False,
                                       return_tensors="pt")
                    output = encoder(**inputs).last_hidden_state
                    mask = inputs["attention_mask"].unsqueeze(-1)
                    batches.append((output * mask).sum(1) / mask.sum(1))
            texts[variant][split] = torch.cat(batches).reshape(len(examples), 4, hidden)
            token_counts[variant][split] = dict(total=sum(lengths), maximum=max(lengths))
            print(f"encoded {variant}/{split}: {len(prompts)} candidates", flush=True)
        train = texts[variant]["train"].reshape(-1, hidden)
        mean, scale = train.mean(0), train.std(0).clamp_min(1e-5)
        for split in splits:
            texts[variant][split] = (texts[variant][split] - mean) / scale
        torch.save(dict(mean=mean, scale=scale), out / f"{variant}-text-normalization.pt")
    manifest["token_counts"] = token_counts
    manifest["encoding_seconds"] = time.monotonic() - start
    del encoder
    numbers = {s: torch.from_numpy(numeric_input([r for e in es for r in e["candidates"]])).reshape(len(es), 4, 40)
               for s, es in splits.items()}
    targets = {s: torch.tensor([e["target"] for e in es]) for s, es in splits.items()}
    torch.save(dict(text=texts, quantities=numbers, targets=targets), out / "encoded-evidence.pt")

    class Scorer(torch.nn.Module):
        def __init__(self):
            super().__init__()
            self.language = torch.nn.Sequential(torch.nn.Linear(hidden, 32), torch.nn.ReLU())
            self.child = torch.nn.Sequential(torch.nn.Linear(8, 16), torch.nn.ReLU())
            self.root = torch.nn.Sequential(torch.nn.Linear(8, 16), torch.nn.ReLU())
            self.joint = torch.nn.Sequential(torch.nn.Linear(64, 32), torch.nn.ReLU(),
                                             torch.nn.Linear(32, 1))

        def forward(self, text, quantity):
            values, available = quantity[..., :20], quantity[..., 20:]
            root = self.root(torch.cat((values[..., :4], available[..., :4]), -1))
            cells = values[..., 4:].reshape(*values.shape[:-1], 4, 4)
            cell_masks = available[..., 4:].reshape(*values.shape[:-1], 4, 4)
            child = self.child(torch.cat((cells, cell_masks), -1))
            child = (child * cell_masks[..., :1]).sum(-2)
            return self.joint(torch.cat((self.language(text), root, child), -1)).squeeze(-1)

    results, predictions = [], []
    train_start = time.monotonic()
    for variant in VARIANTS:
        source = "typed_tuple" if variant == "shuffled_training" else variant
        for seed in SEEDS:
            torch.manual_seed(seed)
            model = Scorer()
            optimizer = torch.optim.AdamW(model.parameters(), lr=0.005, weight_decay=0.001)
            q = {s: shuffled_payload(n, seed + i * 1000) if variant == "shuffled_training"
                 else n if variant == "typed_tuple" else torch.cat((torch.zeros_like(n[..., :20]), n[..., 20:]), -1)
                 for i, (s, n) in enumerate(numbers.items())}
            best_loss, best_epoch, best, stale = float("inf"), 0, None, 0
            losses = []
            for epoch in range(150):
                model.train()
                order = torch.randperm(len(targets["train"]))
                epoch_loss = 0.0
                for indices in order.split(32):
                    optimizer.zero_grad()
                    logits = model(texts[source]["train"][indices], q["train"][indices])
                    loss = torch.nn.functional.cross_entropy(logits, targets["train"][indices])
                    loss.backward()
                    torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
                    optimizer.step()
                    epoch_loss += loss.item() * len(indices)
                model.eval()
                with torch.no_grad():
                    val_loss = torch.nn.functional.cross_entropy(
                        model(texts[source]["validation"], q["validation"]), targets["validation"]).item()
                losses.append(dict(epoch=epoch + 1, train=epoch_loss / len(order), validation=val_loss))
                if val_loss < best_loss - 1e-6:
                    best_loss, best_epoch, stale = val_loss, epoch + 1, 0
                    best = {k: v.detach().clone() for k, v in model.state_dict().items()}
                else:
                    stale += 1
                if stale >= 25:
                    break
            model.load_state_dict(best)
            model.eval()
            torch.save(best, out / f"{variant}-{seed}.pt")
            with torch.no_grad():
                logits = model(texts[source]["test"], q["test"])
                scores_by_evaluation = {"test": logits}
                evaluations = {"test": metrics(splits["test"], logits)}
                if variant == "typed_tuple":
                    disabled = torch.cat((torch.zeros_like(numbers["test"][..., :20]), numbers["test"][..., 20:]), -1)
                    scores_by_evaluation["quantity_disabled"] = model(texts[source]["test"], disabled)
                    scores_by_evaluation["quantity_shuffled"] = model(texts[source]["test"],
                        shuffled_payload(numbers["test"], seed + 9000))
                    evaluations.update({name: metrics(splits["test"], scores)
                        for name, scores in scores_by_evaluation.items() if name != "test"})
            result = dict(variant=variant, seed=seed, best_epoch=best_epoch,
                validation_loss=best_loss, evaluations=evaluations, losses=losses,
                trainable_parameters=sum(p.numel() for p in model.parameters()))
            results.append(result)
            for evaluation, evaluated_scores in scores_by_evaluation.items():
                for example, scores in zip(splits["test"], evaluated_scores.tolist()):
                    predictions.append(dict(example_id=example["reference"]["example_id"], variant=variant,
                        seed=seed, evaluation=evaluation, answer=example["reference"]["answer"],
                        candidates=[r["candidate"] for r in example["candidates"]], scores=scores))
            write_json(out / "results.json", results)
            write_json(out / "predictions.json", predictions)
            print(f"{variant} seed={seed} epoch={best_epoch} test={evaluations['test']['first_choice_accuracy']:.3f}", flush=True)
    def mean(variant, evaluation="test"):
        values = [r["evaluations"][evaluation]["first_choice_accuracy"] for r in results if r["variant"] == variant]
        return sum(values) / len(values)
    native = mean("typed_tuple")
    best_text = max(mean("prose"), mean("text_tuple"))
    checks = dict(native_at_least_75_percent=native >= 0.75,
        advantage_at_least_10_points=native - best_text >= 0.10,
        disabled_drop_at_least_10_points=native - mean("typed_tuple", "quantity_disabled") >= 0.10,
        shuffled_drop_at_least_10_points=native - mean("typed_tuple", "quantity_shuffled") >= 0.10)
    summary = dict(mean_accuracy={v: mean(v) for v in VARIANTS},
        native_disabled_accuracy=mean("typed_tuple", "quantity_disabled"),
        native_shuffled_accuracy=mean("typed_tuple", "quantity_shuffled"),
        native_advantage_over_best_text=native - best_text, checks=checks,
        mechanism_thresholds_passed=all(checks.values()),
        interpretation="Exploratory frozen-encoder synthetic selector result only; no statistical, conversational, event-scan, scale or novelty claim.")
    training_answers = [e["reference"]["answer"] for e in splits["train"]]
    majority = max(sorted(BRANCHES), key=training_answers.count)
    summary["training_majority_baseline"] = dict(branch=majority,
        test_accuracy=sum(e["reference"]["answer"] == majority for e in splits["test"]) / len(splits["test"]))
    manifest["training_seconds"] = time.monotonic() - train_start
    write_json(out / "manifest.json", manifest)
    write_json(out / "summary.json", summary)
    write_json(out / "output_hashes.json", {p.name: digest(p) for p in out.iterdir() if p.is_file()})
    (out / "RUN_COMPLETE").write_text("Pilot completed; threshold outcome is in summary.json.\n", encoding="utf-8")
    print(json.dumps(summary, indent=2), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fixture", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    parser.add_argument("--cache", required=True, type=Path)
    args = parser.parse_args()
    run(args.fixture, args.out, args.cache)
