#!/usr/bin/env python3
"""Build the two Encoding-test datasets from committed reporting views.

Post-engine preparation (owner-approved Python scope, 2026-12-17). It reads only
bounded view files; it never reads ledger or SJE detail and does no accounting.

Q1 (reading check):  did the agency's total rise against the prior fiscal year?
    Source: view_agency_year_events.csv (total_amount, prior_year_total).
Q2 (survival check): does the vendor have rows in the next fiscal year?
    Source: view_vendor_year_survival.csv. The label is derived from the view's own
    rows (vendor present in fiscal year + 1). The view's `present_next_year` column
    is NOT used as the label; agreement with it is counted in the manifest only.

Inclusion rules (all counted in manifest.json):
  * A fiscal year is eligible for Q1 only if the corpus has rows in fy-1, and for Q2
    only if the corpus has rows in fy+1. This drops FY2010 (no FY2009 rows) for Q1
    and FY2008 and FY2016 for Q2 without hard-coding them.
  * fy >= MIN_FY (earlier years are partial).
  * Agency names containing '$' or ';' are dropped (one known junk string).
  * Amounts are rounded to cents before labelling, so label and rendered text agree.
  * Q1 ties and prior_total <= 0 are dropped.

Split years are PROPOSED defaults, not a frozen protocol.
"""
import argparse
import csv
import hashlib
import json
import os
import sys
from collections import defaultdict

MIN_FY = 2006
SPLITS = {  # fiscal-year -> split; proposed, to be frozen in the written protocol
    "train_max": 2012,
    "val": (2013,),
    "test_min": 2014,
}


def fiscal_year(period):
    """'YYYY/MM' -> (Virginia fiscal year, fiscal month 1..12 with July = 1)."""
    y, m = period.split("/")
    y, m = int(y), int(m)
    return (y + 1 if m >= 7 else y), ((m - 7) % 12) + 1


def split_of(fy):
    if fy <= SPLITS["train_max"]:
        return "train"
    if fy in SPLITS["val"]:
        return "val"
    if fy >= SPLITS["test_min"]:
        return "test"
    return "unused"


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def cents(x):
    return round(float(x) + 0.0, 2)


def junk_agency(name):
    return ("$" in name) or (";" in name)


def build_q1(path, counts):
    rows = list(csv.DictReader(open(path, newline="", encoding="utf-8")))
    fys_with_rows = {int(r["fiscal_year"]) for r in rows}
    out = []
    for r in rows:
        fy = int(r["fiscal_year"])
        counts["q1_input"] += 1
        if fy < MIN_FY:
            counts["q1_drop_before_min_fy"] += 1
            continue
        if (fy - 1) not in fys_with_rows:
            counts["q1_drop_no_prior_year_in_corpus"] += 1
            continue
        if junk_agency(r["agency"]):
            counts["q1_drop_junk_agency"] += 1
            continue
        if r["prior_year_total"] == "":
            counts["q1_drop_prior_empty"] += 1
            continue
        total, prior = cents(r["total_amount"]), cents(r["prior_year_total"])
        if prior <= 0:
            counts["q1_drop_prior_nonpositive"] += 1
            continue
        if total == prior:
            counts["q1_drop_tie"] += 1
            continue
        out.append({
            "row_id": "q1-%s-%d" % (hashlib.sha1(r["agency"].encode()).hexdigest()[:10], fy),
            "cluster": r["agency"],
            "split": split_of(fy),
            "fy": fy,
            "agency": r["agency"],
            "total": total,
            "events": int(r["event_count"]),
            "active_vendors": int(r["active_vendor_count"]),
            "prior_total": prior,
            "prior_events": int(r["prior_year_event_count"] or 0),
            "label": 1 if total > prior else 0,
        })
    return out


def build_q2(path, counts):
    agg = {}
    view_flag = {}
    with open(path, newline="", encoding="utf-8") as f:
        for r in csv.DictReader(f):
            counts["q2_input_rows"] += 1
            fy, fm = fiscal_year(r["fiscal_year"])
            k = (r["vendor_surrogate_key"], fy)
            a = agg.get(k)
            if a is None:
                a = agg[k] = {"total": 0.0, "po": 0, "months": set(), "agencies": 0, "classes": 0}
                view_flag[k] = r["present_next_year"]
            a["total"] += float(r["total_amount"])
            a["po"] += int(r["po_count"])
            a["months"].add(fm)
            a["agencies"] = max(a["agencies"], int(r["agency_count"]))
            a["classes"] = max(a["classes"], int(r["distinct_nigp_classes"]))
    fys = {fy for (_, fy) in agg}
    counts["q2_vendor_fy_keys"] = len(agg)
    out = []
    for (v, fy), a in agg.items():
        if fy < MIN_FY:
            counts["q2_drop_before_min_fy"] += 1
            continue
        if (fy + 1) not in fys:
            counts["q2_drop_no_next_year_in_corpus"] += 1
            continue
        label = 1 if (v, fy + 1) in agg else 0
        counts["q2_label_agrees_with_view_column"] += int(str(label) == view_flag[(v, fy)])
        counts["q2_label_disagrees_with_view_column"] += int(str(label) != view_flag[(v, fy)])
        prev = agg.get((v, fy - 1))
        out.append({
            "row_id": "q2-%s-%d" % (v, fy),
            "cluster": v,
            "split": split_of(fy),
            "fy": fy,
            "total": cents(a["total"]),
            "po_count": a["po"],
            "active_months": len(a["months"]),
            "first_month": min(a["months"]),
            "last_month": max(a["months"]),
            "max_agency_count": a["agencies"],
            "max_classes": a["classes"],
            "prior_total": "" if prev is None else cents(prev["total"]),
            "prior_po_count": "" if prev is None else prev["po"],
            "label": label,
        })
    return out


def build_q3(path, counts):
    agg = {}
    with open(path, newline="", encoding="utf-8") as f:
        for r in csv.DictReader(f):
            counts["q3_input_rows"] += 1
            agency = r["agency"]
            if junk_agency(agency):
                counts["q3_drop_junk_agency"] += 1
                continue
            cls = r["nigp_class_3digit"]
            if not cls.isdigit():
                counts["q3_drop_bad_class"] += 1
                continue
            fy = int(r["fiscal_year"])
            k = (agency, cls, fy)
            a = agg.get(k)
            if a is None:
                a = agg[k] = {"total": 0.0, "events": 0, "vendors": 0}
            a["total"] += float(r["total_amount"])
            a["events"] += int(r["event_count"])
            a["vendors"] = max(a["vendors"], int(r["active_vendor_count"]))
    fys = {fy for (_, _, fy) in agg}
    counts["q3_keys"] = len(agg)
    out = []
    for (agency, cls, fy), a in agg.items():
        if fy < MIN_FY:
            counts["q3_drop_before_min_fy"] += 1
            continue
        if (fy + 1) not in fys:
            counts["q3_drop_no_next_year_in_corpus"] += 1
            continue
        prev = agg.get((agency, cls, fy - 1))
        out.append({
            "row_id": "q3-%s-%s-%d" % (hashlib.sha1(agency.encode()).hexdigest()[:8], cls, fy),
            "cluster": agency,
            "split": split_of(fy),
            "fy": fy,
            "agency": agency,
            "nigp_class": int(cls),
            "total": cents(a["total"]),
            "events": a["events"],
            "active_vendors": a["vendors"],
            "prior_total": "" if prev is None else cents(prev["total"]),
            "prior_events": "" if prev is None else prev["events"],
            "prior_active_vendors": "" if prev is None else prev["vendors"],
            "label": 1 if (agency, cls, fy + 1) in agg else 0,
        })
    return out


def write_csv(path, rows):
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)


def summarize(rows):
    s = defaultdict(lambda: [0, 0])
    for r in rows:
        s[r["split"]][0] += 1
        s[r["split"]][1] += r["label"]
    return {k: {"rows": v[0], "positive": v[1]} for k, v in sorted(s.items())}


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--viewDir", required=True, help="directory holding the committed view CSVs")
    ap.add_argument("--out", required=True)
    ap.add_argument("--run", default="", help="run identity recorded in the manifest")
    a = ap.parse_args(argv)
    os.makedirs(a.out, exist_ok=True)
    f1 = os.path.join(a.viewDir, "view_agency_year_events.csv")
    f2 = os.path.join(a.viewDir, "view_vendor_year_survival.csv")
    f3 = os.path.join(a.viewDir, "view_agency_class_year_mix.csv")
    counts = defaultdict(int)
    q1, q2 = build_q1(f1, counts), build_q2(f2, counts)
    write_csv(os.path.join(a.out, "q1.csv"), q1)
    write_csv(os.path.join(a.out, "q2.csv"), q2)
    inputs = {os.path.basename(f1): sha256(f1), os.path.basename(f2): sha256(f2)}
    manifest = {
        "run_identity": a.run,
        "inputs": inputs,
        "min_fy": MIN_FY, "splits": SPLITS, "splits_status": "proposed, not frozen",
        "counts": dict(counts),
        "q1": summarize(q1), "q2": summarize(q2),
    }
    if os.path.exists(f3):
        q3 = build_q3(f3, counts)
        write_csv(os.path.join(a.out, "q3.csv"), q3)
        inputs[os.path.basename(f3)] = sha256(f3)
        manifest["counts"] = dict(counts)
        manifest["q3"] = summarize(q3)
    json.dump(manifest, open(os.path.join(a.out, "manifest.json"), "w"), indent=2)
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    sys.exit(main())
