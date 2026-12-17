#!/usr/bin/env python3
"""Analyse finished Encoding runs: learnability gate, arm contrasts, Q-shuffle drop.

Post-engine analysis of prediction files (owner-approved Python scope, 2026-12-17). It reads
only result.json and predictions*.csv written by train.py. It does not read views or ledgers.

Run directory layout (any depth; matched by the result.json inside):
  <runs>/<name>/result.json  predictions.csv  predictions_q.csv

Two commands:
  gate     Stage 1 learnability check, from val metrics in result.json (needs no test split).
  contrast Stage 2 analysis, from test predictions. Reports every number with a cluster
           bootstrap interval. It makes NO accept/reject call: thresholds belong to the frozen
           protocol, which does not exist yet.

Statistics:
  * Rows within one agency or vendor are not independent, so the bootstrap resamples whole
    clusters (not rows), the same clusters for both arms in a paired contrast.
  * Contrasts are paired: both arms are scored on the same test rows (train.py fixes --evalSeed).
  * Within a (model, question, arm) cell, the mean predicted probability over seeds is scored.
"""
import argparse
import csv
import glob
import json
import math
import os
import random
import sys
from collections import defaultdict


# ---------- metrics (no numpy) ----------
def logloss_row(p, y):
    p = min(max(p, 1e-7), 1 - 1e-7)
    return -math.log(p if y else 1 - p)


def auc(ps, ys):
    pos = sum(ys)
    neg = len(ys) - pos
    if pos == 0 or neg == 0:
        return None
    order = sorted(range(len(ps)), key=lambda i: ps[i])
    rank_sum, i = 0.0, 0
    while i < len(order):
        j = i
        while j + 1 < len(order) and ps[order[j + 1]] == ps[order[i]]:
            j += 1
        avg = (i + j) / 2 + 1
        rank_sum += avg * sum(1 for k in range(i, j + 1) if ys[order[k]])
        i = j + 1
    return (rank_sum - pos * (pos + 1) / 2) / (pos * neg)


def stat(ps, ys, name):
    if name == "logloss":
        return sum(logloss_row(p, y) for p, y in zip(ps, ys)) / len(ys)
    if name == "accuracy":
        return sum((p >= 0.5) == bool(y) for p, y in zip(ps, ys)) / len(ys)
    if name == "auc":
        return auc(ps, ys)
    raise ValueError(name)


# ---------- cluster bootstrap ----------
def cluster_index(clusters):
    idx = defaultdict(list)
    for i, c in enumerate(clusters):
        idx[c].append(i)
    return list(idx.values())


def pct(sorted_vals, q):
    k = (len(sorted_vals) - 1) * q
    lo, hi = int(math.floor(k)), int(math.ceil(k))
    return sorted_vals[lo] + (sorted_vals[hi] - sorted_vals[lo]) * (k - lo)


def boot(fn, groups, n_boot, seed):
    """fn(row_indices) -> statistic or None. Resamples whole clusters with replacement."""
    rng = random.Random(seed)
    point = fn([i for g in groups for i in g])
    vals = []
    for _ in range(n_boot):
        idx = []
        for _g in range(len(groups)):
            idx.extend(groups[rng.randrange(len(groups))])
        v = fn(idx)
        if v is not None:
            vals.append(v)
    vals.sort()
    if len(vals) < max(20, n_boot // 2):
        return {"point": point, "lo": None, "hi": None, "n_boot_valid": len(vals)}
    return {"point": point, "lo": pct(vals, 0.025), "hi": pct(vals, 0.975), "n_boot_valid": len(vals)}


def paired_contrast(ps_a, ps_b, ys, clusters, metric, n_boot, seed):
    groups = cluster_index(clusters)

    def fn(idx):
        a = stat([ps_a[i] for i in idx], [ys[i] for i in idx], metric)
        b = stat([ps_b[i] for i in idx], [ys[i] for i in idx], metric)
        return None if a is None or b is None else a - b
    return boot(fn, groups, n_boot, seed)


def single(ps, ys, clusters, metric, n_boot, seed):
    groups = cluster_index(clusters)
    return boot(lambda idx: stat([ps[i] for i in idx], [ys[i] for i in idx], metric), groups, n_boot, seed)


# ---------- loading ----------
def read_preds(path):
    rows = list(csv.DictReader(open(path, newline="")))
    rows.sort(key=lambda r: r["row_id"])
    return ([r["row_id"] for r in rows], [r["cluster"] for r in rows],
            [int(r["label"]) for r in rows], [float(r["p"]) for r in rows])


def find_runs(root):
    runs = []
    for res in sorted(glob.glob(os.path.join(root, "**", "result.json"), recursive=True)):
        r = json.load(open(res))
        r["_dir"] = os.path.dirname(res)
        runs.append(r)
    return runs


# ---------- gate ----------
def gate(runs, min_drop, min_gain):
    """Stage 1 learnability, per run, on the validation split only (never the test split):
       loss_falls:   mean loss of the last 20 steps below the first 20 by at least min_drop (relative)
       beats_base:   validation log-loss below the train-rate log-loss by at least min_gain (relative)
       numbers_matter: validation AUC with numbers shuffled is below the unshuffled AUC
    The thresholds are arguments, not decisions. They are placeholders until a frozen protocol."""
    out = []
    for r in runs:
        v = r.get("val")
        if not v:
            continue
        first, last = r["loss_first20_mean"], r["loss_last20_mean"]
        base = v["train_rate_logloss"]
        vq = r.get("val_q_shuffle") or {}
        out.append({
            "run": os.path.basename(r["_dir"]), "model": r["model"], "arm": r["arm"], "q": r["q"],
            "seed": r["seed"], "steps": r["args"]["maxSteps"],
            "loss_first20": first, "loss_last20": last,
            "loss_falls": bool(first) and (first - last) / first >= min_drop,
            "val_logloss": v["logloss"], "val_baseline_logloss": base,
            "beats_base": bool(base) and (base - v["logloss"]) / base >= min_gain,
            "val_auc": v["auc"], "val_auc_q_shuffle": vq.get("auc"),
            "numbers_matter": (v["auc"] is not None and vq.get("auc") is not None and vq["auc"] < v["auc"]),
            "step_seconds_median": r["step_seconds_median"], "train_seconds": r["train_seconds"],
            "peak_gpu_gib": r["peak_gpu_gib"],
        })
    return out


# ---------- contrast ----------
def mean_over_seeds(runs):
    """cell (model, q, arm, kind) -> (row_ids, clusters, labels, mean p, seed list)"""
    cells = defaultdict(list)
    for r in runs:
        for kind, fn in (("plain", "predictions.csv"), ("shuffle", "predictions_q.csv")):
            path = os.path.join(r["_dir"], fn)
            if os.path.exists(path):
                cells[(r["model"], r["q"], r["arm"], kind)].append((r["seed"], read_preds(path)))
    out = {}
    for k, lst in cells.items():
        ids0, cl0, y0, _ = lst[0][1]
        for _s, (ids, _cl, y, _p) in lst:
            if ids != ids0 or y != y0:
                raise ValueError("runs in cell %s scored different rows or labels" % (k,))
        ps = [sum(item[1][3][i] for item in lst) / len(lst) for i in range(len(ids0))]
        out[k] = (ids0, cl0, y0, ps, [s for s, _ in lst])
    return out


def contrasts(runs, metrics, n_boot, seed, pairs):
    cells = mean_over_seeds(runs)
    res = []
    for m in sorted({k[0] for k in cells}):
        for q in sorted({k[1] for k in cells}):
            for metric in metrics:
                for arm in ("P", "T", "N"):
                    c = cells.get((m, q, arm, "plain"))
                    if not c:
                        continue
                    base = {"model": m, "q": q, "metric": metric, "arm": arm, "seeds": len(c[4]),
                            "n": len(c[2]), "n_clusters": len(set(c[1]))}
                    res.append({"kind": "level", **base, **single(c[3], c[2], c[1], metric, n_boot, seed)})
                    s = cells.get((m, q, arm, "shuffle"))
                    if s:
                        if s[0] != c[0]:
                            raise ValueError("shuffle and plain predictions cover different rows")
                        res.append({"kind": "q_drop", **base,
                                    **paired_contrast(c[3], s[3], c[2], c[1], metric, n_boot, seed)})
                for a, b in pairs:
                    ca, cb = cells.get((m, q, a, "plain")), cells.get((m, q, b, "plain"))
                    if ca and cb:
                        if ca[0] != cb[0]:
                            raise ValueError("arms %s and %s scored different rows" % (a, b))
                        res.append({"kind": "contrast", "model": m, "q": q, "metric": metric,
                                    "contrast": "%s-%s" % (a, b), "n": len(ca[2]),
                                    "n_clusters": len(set(ca[1])),
                                    **paired_contrast(ca[3], cb[3], ca[2], ca[1], metric, n_boot, seed)})
    return res


def write_csv(rows, path):
    if not rows:
        return
    keys = []
    for r in rows:
        for k in r:
            if k not in keys:
                keys.append(k)
    with open(path, "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=keys)
        w.writeheader()
        w.writerows(rows)


def main(argv=None):
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    g = sub.add_parser("gate")
    g.add_argument("--runs", required=True)
    g.add_argument("--out", required=True)
    g.add_argument("--minLossDrop", type=float, default=0.05)
    g.add_argument("--minGain", type=float, default=0.01)
    c = sub.add_parser("contrast")
    c.add_argument("--runs", required=True)
    c.add_argument("--out", required=True)
    c.add_argument("--boot", type=int, default=2000)
    c.add_argument("--seed", type=int, default=20261217)
    c.add_argument("--metrics", default="logloss,auc,accuracy")
    c.add_argument("--pairs", default="N-T,T-P,N-P", help="arm contrasts A-B, comma separated")
    a = ap.parse_args(argv)
    runs = find_runs(a.runs)
    if not runs:
        print("no result.json under %s" % a.runs, file=sys.stderr)
        return 2
    os.makedirs(a.out, exist_ok=True)
    if a.cmd == "gate":
        rows = gate(runs, a.minLossDrop, a.minGain)
        write_csv(rows, os.path.join(a.out, "gate.csv"))
        for r in rows:
            gpu = "n/a" if r["peak_gpu_gib"] is None else "%.1f" % r["peak_gpu_gib"]
            print("%-24s loss_falls=%s beats_base=%s numbers_matter=%s step_s=%.2f gpu_gib=%s" % (
                r["run"], r["loss_falls"], r["beats_base"], r["numbers_matter"],
                r["step_seconds_median"], gpu))
        return 0
    pairs = [tuple(p.split("-")) for p in a.pairs.split(",") if p]
    rows = contrasts(runs, a.metrics.split(","), a.boot, a.seed, pairs)
    write_csv(rows, os.path.join(a.out, "contrasts.csv"))
    print("wrote %d rows to %s (no accept/reject call: thresholds are not frozen)" % (
        len(rows), os.path.join(a.out, "contrasts.csv")))
    return 0


if __name__ == "__main__":
    sys.exit(main())
