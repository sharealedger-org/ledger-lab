#!/usr/bin/env python3
"""
Three-model experiment -- structured-learner stage (no language model).

Scope (AGENTS.md): Python for post-engine model fitting and evaluation only.  Owner approval:
AIM Python approved 2026-12-09 (this session); three-model scripts approved 2026-11-11.  Not
timed.  Reads only the bounded tables written by three_model_features.py (which reads the
committed Gold GL and LDGR files) and the committed survival view.  Posts, sorts and
aggregates nothing from source.

Question: holding the learner, split, seed and rows fixed, how much does the substrate
(posted GL versus instrument ledger) change what a structured model can predict?

Arms, each fit with sklearn HistGradientBoosting (same hyperparameters, seed 42):

  Task FORECAST -- next fiscal year's agency expenditure (EXP debit total), plan decision D3.
    posted_gl        features from GL only (agency-year totals, object-class mix, counts).
    il_same_features the SAME features recomputed from LDGR.  Control: must match posted_gl
                     to rounding, otherwise the difference is bookkeeping and not information.
    il_full          LDGR features plus vendor-composition features (commitment vendor count,
                     top-vendor share, concentration, distinct commitments, Q4 share, expenditure
                     vendor count and vendor-attributed share).
  Task SURVIVE -- vendor present next fiscal year (plan D3 / AIM3 rule and censoring).
    posted_gl        not_answerable (GL has no vendor identity).  Reported, not scored.
    il_balance       the five AIM3 balance features from LDGR (debit, credit, rows, accounts,
                     periods).
    il_full          il_balance plus event-sequence features (commitments, agencies, active
                     months, first/last month, largest commitment, Q4 share) plus the four
                     AIM3 view features.
    time_trend       fiscal year only (control; should be near 0.5).

Split (plan D4): train fiscal years 2010-2013, test 2014-2015 (outcome years 2015-2016).
Uncertainty: paired cluster bootstrap (agencies for FORECAST, vendors for SURVIVE).
The fiscal-year rule is three_model_core.fiscal_year_of for every file, including payment
periods ('00YY/MM' = fiscal year 2000+YY, no July shift).  The older AIM3 scripts apply a July
shift to payment periods; results here are not directly comparable with AIM3_balance_baseline.csv.
"""

import argparse
import csv
import json
import math
import os
import sys
from collections import defaultdict

import numpy as np
from sklearn.ensemble import HistGradientBoostingClassifier, HistGradientBoostingRegressor

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from three_model_core import (  # noqa: E402
    c_statistic, fiscal_year_of, observable, parse_fy_spec, permutation_p, rmse, smape,
)

SEED = 42
TRAIN_T = [2010, 2011, 2012, 2013]
TEST_T = [2014, 2015]
ELIGIBLE = parse_fy_spec("2006-2008,2010-2017")
LAST_COMPLETE = 2016
N_BOOT = 500
VIEW_REL = os.path.join("VIEWS", "view_vendor_year_survival.csv")


def hgb_reg():
    return HistGradientBoostingRegressor(max_iter=300, learning_rate=0.05, max_leaf_nodes=15,
                                         min_samples_leaf=10, l2_regularization=1.0, random_state=SEED)


def hgb_clf():
    return HistGradientBoostingClassifier(max_iter=300, learning_rate=0.05, max_leaf_nodes=31,
                                          min_samples_leaf=40, l2_regularization=1.0, random_state=SEED)


def read_table(path):
    with open(path, newline="") as handle:
        return list(csv.DictReader(handle))


def f(row, col):
    try:
        return float(row[col])
    except (KeyError, ValueError):
        return 0.0


def signed_log(x):
    return math.copysign(math.log1p(abs(x)), x)


# --------------------------------------------------------------------------- FORECAST


def build_forecast(feat_dir):
    gl = {(r["agency_code"], int(r["fy"])): r for r in read_table(os.path.join(feat_dir, "gl_agency_year.csv"))}
    il = {(r["agency_code"], int(r["fy"])): r for r in read_table(os.path.join(feat_dir, "ldgr_agency_year.csv"))}

    # control: GL and LDGR expenditure totals must agree on the common basis
    diffs = [abs(f(gl[k], "exp_debit") - f(il[k], "exp_debit")) for k in gl.keys() & il.keys()]
    control = {"n_keys_gl": len(gl), "n_keys_ldgr": len(il), "n_common": len(diffs),
               "max_abs_diff_exp_debit": max(diffs) if diffs else None}

    base_cols = ["exp_debit", "exp_rows", "commit_debit", "commit_rows", "n_objects", "n_funds"]
    cls_cols = [c for c in next(iter(gl.values())).keys() if c.startswith("obj_class_")]
    vend_cols = ["n_commit_vendors", "top_vendor_share", "hhi", "n_commitments", "q4_commit_share",
                 "n_exp_vendors", "exp_vendor_share"]
    money = {"exp_debit", "commit_debit"} | set(cls_cols)

    def vec(row, cols):
        return [signed_log(f(row, c)) if c in money else f(row, c) for c in cols]

    samples = []
    for (agency, fy), row in gl.items():
        nxt = gl.get((agency, fy + 1))
        if fy + 1 > LAST_COMPLETE or nxt is None or f(row, "exp_debit") <= 0 or f(nxt, "exp_debit") <= 0:
            continue
        irow = il.get((agency, fy))
        if irow is None:
            continue
        samples.append({
            "agency": agency, "fy": fy, "last": f(row, "exp_debit"), "next": f(nxt, "exp_debit"),
            "x_gl": vec(row, base_cols + cls_cols),
            "x_il_same": vec(irow, base_cols + cls_cols),
            "x_il_full": vec(irow, base_cols + cls_cols) + vec(irow, vend_cols),
        })
    return samples, control


def fit_predict_forecast(samples, key):
    train = [s for s in samples if s["fy"] in TRAIN_T]
    test = [s for s in samples if s["fy"] in TEST_T]
    Xtr = np.array([s[key] for s in train])
    ytr = np.array([math.log1p(s["next"]) - math.log1p(s["last"]) for s in train])  # growth in log space
    model = hgb_reg().fit(Xtr, ytr)
    Xte = np.array([s[key] for s in test])
    pred_growth = model.predict(Xte)
    forecast = [math.expm1(math.log1p(s["last"]) + g) for s, g in zip(test, pred_growth)]
    return test, forecast


def cluster_bootstrap(clusters, a_vals, b_vals, metric, n_boot=N_BOOT):
    """Paired cluster bootstrap of metric(b) - metric(a); returns (lo, hi)."""
    rng = np.random.default_rng(SEED)
    by_cluster = defaultdict(list)
    for i, c in enumerate(clusters):
        by_cluster[c].append(i)
    keys = list(by_cluster)
    diffs = []
    for _ in range(n_boot):
        pick = rng.choice(len(keys), size=len(keys), replace=True)
        idx = np.array([i for k in pick for i in by_cluster[keys[k]]])
        diffs.append(metric(idx, b_vals) - metric(idx, a_vals))
    return float(np.percentile(diffs, 2.5)), float(np.percentile(diffs, 97.5))


def run_forecast(feat_dir, writer, summary):
    samples, control = build_forecast(feat_dir)
    summary["forecast_control"] = control
    summary["forecast_samples"] = len(samples)
    arms = {"posted_gl": "x_gl", "il_same_features": "x_il_same", "il_full": "x_il_full"}
    out = {}
    for arm, key in arms.items():
        test, forecast = fit_predict_forecast(samples, key)
        actual = [s["next"] for s in test]
        out[arm] = (test, forecast)
        writer("forecast", arm, "smape", smape(actual, forecast), len(test), "")
        writer("forecast", arm, "rmse", rmse(actual, forecast), len(test), "")
    test = out["posted_gl"][0]
    actual = [s["next"] for s in test]
    naive = [s["last"] for s in test]
    writer("forecast", "naive_last_year", "smape", smape(actual, naive), len(test), "")
    writer("forecast", "naive_last_year", "rmse", rmse(actual, naive), len(test), "")

    clusters = [s["agency"] for s in test]
    act = np.array(actual)

    def sm(idx, pred):
        p = np.asarray(pred)
        return smape(list(act[idx]), list(p[idx]))

    def rm(idx, pred):
        p = np.asarray(pred)
        return rmse(list(act[idx]), list(p[idx]))

    allidx = np.arange(len(act))
    for metric_name, fn in (("smape", sm), ("rmse", rm)):
        a, b = out["posted_gl"][1], out["il_full"][1]
        lo, hi = cluster_bootstrap(clusters, a, b, fn)
        writer("forecast", "il_full_minus_posted_gl", metric_name, fn(allidx, b) - fn(allidx, a), len(test),
               f"ci95=[{lo:.6g},{hi:.6g}] cluster=agency boot={N_BOOT}")
        a, b = out["posted_gl"][1], out["il_same_features"][1]
        writer("forecast", "il_same_features_minus_posted_gl", metric_name, fn(allidx, b) - fn(allidx, a),
               len(test), "control: expected ~0")


# --------------------------------------------------------------------------- SURVIVE


def build_survival(gold, feat_dir):
    present = set()
    view_rows = {}
    with open(os.path.join(gold, VIEW_REL), newline="", encoding="utf-8-sig") as handle:
        for r in csv.DictReader(handle):
            fy = fiscal_year_of(r["fiscal_year"])
            key = (r["vendor_id"], fy)
            present.add(key)
            v = view_rows.setdefault(key, {"po_count": 0.0, "agency_count": 0.0, "distinct": 0.0, "total": 0.0})
            v["po_count"] += f(r, "po_count")
            v["agency_count"] = max(v["agency_count"], f(r, "agency_count"))
            v["distinct"] = max(v["distinct"], f(r, "distinct_nigp_classes"))
            v["total"] += f(r, "total_amount")
    vy = {(r["vendor_id"], int(r["fy"])): r for r in read_table(os.path.join(feat_dir, "ldgr_vendor_year.csv"))}
    panel, skipped = [], 0
    for vendor, fy in sorted(present):
        if not observable(fy, ELIGIBLE, LAST_COMPLETE):
            continue
        row = vy.get((vendor, fy))
        if row is None:
            skipped += 1
            continue
        v = view_rows[(vendor, fy)]
        bal = [signed_log(f(row, "debit")), signed_log(f(row, "credit")), f(row, "rows"),
               f(row, "n_accts"), f(row, "n_periods")]
        seq = [f(row, "n_commitments"), f(row, "n_agencies"), f(row, "n_months"), f(row, "first_month"),
               f(row, "last_month"), signed_log(f(row, "max_commit")), f(row, "q4_commit_share"),
               signed_log(f(row, "exp_debit")), signed_log(f(row, "commit_debit"))]
        views = [v["po_count"], v["agency_count"], v["distinct"], signed_log(v["total"])]
        panel.append({"vendor": vendor, "fy": fy, "y": 1 if (vendor, fy + 1) in present else 0,
                      "x_balance": bal, "x_full": bal + seq + views, "x_trend": [float(fy)]})
    return panel, skipped


def run_survival(gold, feat_dir, writer, summary):
    panel, skipped = build_survival(gold, feat_dir)
    summary["survival_panel"] = len(panel)
    summary["survival_skipped_no_ldgr"] = skipped
    train = [p for p in panel if p["fy"] in TRAIN_T]
    test = [p for p in panel if p["fy"] in TEST_T]
    summary["survival_n_train"], summary["survival_n_test"] = len(train), len(test)
    summary["survival_test_survival_rate"] = float(np.mean([p["y"] for p in test]))
    ytr = np.array([p["y"] for p in train])
    yte = [p["y"] for p in test]
    writer("survival", "posted_gl", "c_statistic", None, len(test), "not_answerable: GL carries no vendor identity")
    scores = {}
    for arm, key in (("il_balance", "x_balance"), ("il_full", "x_full"), ("time_trend", "x_trend")):
        model = hgb_clf().fit(np.array([p[key] for p in train]), ytr)
        scores[arm] = model.predict_proba(np.array([p[key] for p in test]))[:, 1]
        c = c_statistic(yte, scores[arm])
        pp = permutation_p(yte, scores[arm], 199) if arm != "time_trend" else None
        writer("survival", arm, "c_statistic", c, len(test), "" if pp is None else f"permutation_p={pp:.4f} n_perm=199")
    ya = np.array(yte)
    clusters = [p["vendor"] for p in test]

    def cs(idx, s):
        return c_statistic(list(ya[idx]), list(np.asarray(s)[idx]))

    a, b = scores["il_balance"], scores["il_full"]
    lo, hi = cluster_bootstrap(clusters, a, b, cs, n_boot=200)
    allidx = np.arange(len(ya))
    writer("survival", "il_full_minus_il_balance", "c_statistic", cs(allidx, b) - cs(allidx, a), len(test),
           f"ci95=[{lo:.6g},{hi:.6g}] cluster=vendor boot=200")


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--features", required=True)
    ap.add_argument("--gold", default=os.path.expanduser("~/Library/CloudStorage/OneDrive-Personal/LedgerLabOutputs-Gold"))
    ap.add_argument("--out", required=True)
    args = ap.parse_args(argv)
    os.makedirs(args.out, exist_ok=True)
    rows, summary = [], {}

    def writer(task, arm, metric, value, n, note):
        rows.append({"task": task, "arm": arm, "metric": metric, "value": "" if value is None else repr(float(value)),
                     "status": "not_answerable" if value is None else "scored", "n_test": n, "note": note,
                     "split": "train FY2010-2013 / test FY2014-2015", "seed": SEED})

    run_forecast(args.features, writer, summary)
    run_survival(args.gold, args.features, writer, summary)
    with open(os.path.join(args.out, "structured_results.csv"), "w", newline="") as handle:
        w = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    with open(os.path.join(args.out, "structured_summary.json"), "w") as handle:
        json.dump(summary, handle, indent=2, default=str)
    for r in rows:
        print(f"{r['task']:9s} {r['arm']:34s} {r['metric']:12s} {r['value'][:10]:>10s} {r['note']}")
    print(json.dumps(summary, indent=2, default=str))
    return 0


if __name__ == "__main__":
    sys.exit(main())
