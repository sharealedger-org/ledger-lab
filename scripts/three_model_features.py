#!/usr/bin/env python3
"""
Three-model experiment -- bounded feature tables from the committed Gold GL and LDGR files.

Scope (AGENTS.md): Python for post-engine bounded summary work.  Owner approval: AIM Python
approved by the owner on 2026-12-09 (this session) and for the three-model experiment on
2026-11-11.  Not timed; not part of any cost curve.  "Could Scala do this?" -- yes, the
aggregation could be a Scala step; it follows the precedent of fit_vendor_survival_balance.py,
which reads LDGR directly, and writes only bounded tables (one row per agency-year or
vendor-year).  It reads committed output files only; it posts and sorts nothing.

Information boundary (enforced by code path, not by convention):
  gl   path reads GL<yyyy>.csv only.  Columns: agency, nominal_account_id, fund, object_id,
       fiscal_year, dir_flag, total_amount.  No vendor, no instrument id, no event order.
  ldgr path reads LDGR<yyyy>.csv only.  Adds vendor/instrument id, commitment id, per-event
       amounts and ledger periods.

Both paths use the same fiscal-year rule (three_model_core.fiscal_year_of) and the same
agency name -> code map (AIM5 reconciliation table, RESOLVED rows only), so any difference
between the two feature sets is information, not bookkeeping.

Outputs (under --out):
  gl_agency_year.csv     one row per (agency_code, fy): features from GL only
  ldgr_agency_year.csv   one row per (agency_code, fy): the same features from LDGR, plus
                         vendor composition features
  ldgr_vendor_year.csv   one row per (vendor_id, fy): balance-type totals and event-sequence
                         features
  coverage.json          mapped / unmapped commitment amount, row counts, per-file counts
"""

import argparse
import csv
import json
import math
import os
import sys
from collections import defaultdict
from decimal import Decimal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from three_model_core import fiscal_year_of  # noqa: E402
from three_model_verbalize import GL_HEADER, LDGR_HEADER  # noqa: E402

GOLD = os.path.expanduser("~/Library/CloudStorage/OneDrive-Personal/LedgerLabOutputs-Gold")
RECON = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "data", "corpus_profile",
                     "agency_reconciliation_table.csv")
YEARS = list(range(3, 17))
NO_VENDOR = "0000000000"


def load_name_map(path):
    """observed agency name -> numeric agency code, RESOLVED rows only."""
    mapping = {}
    with open(path, newline="", encoding="utf-8-sig") as handle:
        for row in csv.DictReader(handle):
            if row["disposition"] == "RESOLVED" and row["matched_ref_code"].strip():
                mapping[row["observed_name"].strip()] = row["matched_ref_code"].strip()
    return mapping


def fiscal_month(period):
    """Fiscal month 1..12 (July = 1) from either period shape."""
    month = int(period.split("/")[1])
    return month - 6 if month >= 7 else month + 6


def read_rows(path, header, trailing_ok):
    """Yield dict rows, refusing a header that differs from the expected schema."""
    with open(path, newline="", encoding="utf-8-sig") as handle:
        reader = csv.reader(handle)
        got = next(reader)
        while got and got[-1] == "":
            got.pop()
        if got != header:
            raise ValueError(f"{path}: header does not match the expected schema")
        n = len(header)
        for row in reader:
            if len(row) < n:
                raise ValueError(f"{path}: line {reader.line_num} has {len(row)} fields, need {n}")
            yield row[:n]


# ----------------------------------------------------------------------------- GL path


def gl_features(gold, name_map, cover):
    acc = defaultdict(lambda: defaultdict(float))
    objs = defaultdict(set)
    funds = defaultdict(set)
    for yy in YEARS:
        path = os.path.join(gold, f"FY{yy:02d}", f"GL20{yy:02d}.csv")
        idx = {c: i for i, c in enumerate(GL_HEADER)}
        for row in read_rows(path, GL_HEADER, False):
            if row[idx["dir_flag"]].strip() != "D":
                continue
            account = row[idx["nominal_account_id"]].strip()
            fy = fiscal_year_of(row[idx["fiscal_year"]])
            amount = float(row[idx["total_amount"]])
            agency = row[idx["agency"]].strip()
            if account.startswith("EXP"):
                key = (agency, fy)
                a = acc[key]
                a["exp_debit"] += amount
                a["exp_rows"] += 1
                obj = row[idx["object_id"]].strip()
                a["obj_class_" + (obj[:1] if obj else "x")] += amount
                objs[key].add(obj)
                funds[key].add(row[idx["fund"]].strip())
            elif account == "COMMIT":
                code = name_map.get(agency)
                cover["gl_commit_amount"] += amount
                if code is None:
                    cover["gl_commit_unmapped"] += amount
                    continue
                key = (code, fy)
                a = acc[key]
                a["commit_debit"] += amount
                a["commit_rows"] += 1
    return acc, objs, funds


# ---------------------------------------------------------------------------- LDGR path


def ldgr_features(gold, name_map, cover):
    ix = {c: i for i, c in enumerate(LDGR_HEADER)}
    # vendor-year accumulators
    vy = defaultdict(lambda: {
        "debit": 0.0, "credit": 0.0, "rows": 0, "accts": set(), "periods": set(),
        "exp_debit": 0.0, "exp_rows": 0, "commit_debit": 0.0, "commit_rows": 0,
        "commitments": set(), "agencies": set(), "months": set(), "max_commit": 0.0,
        "q4_commit": 0.0, "first_month": 13, "last_month": 0, "qty": 0.0,
    })
    # agency-year accumulators (vendor composition)
    ay = defaultdict(lambda: {
        "exp_debit": 0.0, "exp_rows": 0, "commit_debit": 0.0, "commit_rows": 0,
        "commit_by_vendor": defaultdict(float), "exp_vendors": set(), "exp_vendor_amt": 0.0,
        "objs": set(), "funds": set(), "commitments": set(), "q4_commit": 0.0,
        "obj_class": defaultdict(float),
    })
    for yy in YEARS:
        path = os.path.join(gold, f"FY{yy:02d}", f"LDGR20{yy:02d}.csv")
        for row in read_rows(path, LDGR_HEADER, True):
            if row[ix["ldgrDirVsOffsetFlg"]].strip() not in ("D", "O"):
                continue
            period = row[ix["ldgrLedgerPeriod"]].strip()
            fy = fiscal_year_of(period)
            account = row[ix["ldgrNominalAccountID"]].strip()
            flag = row[ix["ldgrDirVsOffsetFlg"]].strip()
            amount = float(row[ix["ldgrTransAmount"]])
            vendor = row[ix["ldgrIPID"]].strip()
            entity = row[ix["ldgrLegalEntityID"]].strip()
            fm = fiscal_month(period)
            is_exp = account.startswith("EXP")
            is_commit = account == "COMMIT"

            if vendor != NO_VENDOR:
                v = vy[(vendor, fy)]
                if flag == "D":
                    v["debit"] += amount
                else:
                    v["credit"] += amount
                v["rows"] += 1
                v["accts"].add(account)
                v["periods"].add(period)
                v["months"].add(fm)
                v["first_month"] = min(v["first_month"], fm)
                v["last_month"] = max(v["last_month"], fm)
                v["agencies"].add(entity)
                if flag == "D" and is_exp:
                    v["exp_debit"] += amount
                    v["exp_rows"] += 1
                if flag == "D" and is_commit:
                    v["commit_debit"] += amount
                    v["commit_rows"] += 1
                    v["commitments"].add(row[ix["ldgrCommitmentID"]].strip())
                    v["max_commit"] = max(v["max_commit"], amount)
                    if fm >= 10:
                        v["q4_commit"] += amount

            if flag != "D":
                continue
            if is_exp:
                key = (entity, fy)
                a = ay[key]
                a["exp_debit"] += amount
                a["exp_rows"] += 1
                obj = row[ix["ldgrProjectID"]].strip()      # object id sits in ProjectID for payments
                a["objs"].add(obj)
                a["funds"].add(row[ix["ldgrCenterID"]].strip())
                a["obj_class"][obj[:1] if obj else "x"] += amount
                if vendor != NO_VENDOR:
                    a["exp_vendors"].add(vendor)
                    a["exp_vendor_amt"] += amount
            elif is_commit:
                cover["ldgr_commit_amount"] += amount
                code = name_map.get(entity)
                if code is None:
                    cover["ldgr_commit_unmapped"] += amount
                    continue
                key = (code, fy)
                a = ay[key]
                a["commit_debit"] += amount
                a["commit_rows"] += 1
                a["commit_by_vendor"][vendor] += amount
                a["commitments"].add(row[ix["ldgrCommitmentID"]].strip())
                if fm >= 10:
                    a["q4_commit"] += amount
        print(f"ldgr FY{yy:02d} done", file=sys.stderr, flush=True)
    return vy, ay


def write_gl(out, acc, objs, funds):
    classes = sorted({k for v in acc.values() for k in v if k.startswith("obj_class_")})
    cols = ["agency_code", "fy", "exp_debit", "exp_rows", "commit_debit", "commit_rows",
            "n_objects", "n_funds"] + classes
    with open(os.path.join(out, "gl_agency_year.csv"), "w", newline="") as handle:
        w = csv.writer(handle)
        w.writerow(cols)
        for (agency, fy), a in sorted(acc.items()):
            w.writerow([agency, fy, f"{a['exp_debit']:.2f}", int(a["exp_rows"]),
                        f"{a['commit_debit']:.2f}", int(a["commit_rows"]),
                        len(objs.get((agency, fy), ())), len(funds.get((agency, fy), ()))]
                       + [f"{a.get(c, 0.0):.2f}" for c in classes])
    return classes


def write_ldgr(out, vy, ay, classes):
    cols = ["agency_code", "fy", "exp_debit", "exp_rows", "commit_debit", "commit_rows",
            "n_objects", "n_funds"] + classes + [
        "n_commit_vendors", "top_vendor_share", "hhi", "n_commitments", "q4_commit_share",
        "n_exp_vendors", "exp_vendor_share", "commit_vendors"]
    with open(os.path.join(out, "ldgr_agency_year.csv"), "w", newline="") as handle:
        w = csv.writer(handle)
        w.writerow(cols)
        for (agency, fy), a in sorted(ay.items()):
            by_v = a["commit_by_vendor"]
            total = sum(by_v.values())
            top = max(by_v.values()) / total if total > 0 and by_v else 0.0
            hhi = sum((x / total) ** 2 for x in by_v.values()) if total > 0 else 0.0
            q4 = a["q4_commit"] / total if total > 0 else 0.0
            expv = a["exp_vendor_amt"] / a["exp_debit"] if a["exp_debit"] else 0.0
            w.writerow([agency, fy, f"{a['exp_debit']:.2f}", int(a["exp_rows"]),
                        f"{a['commit_debit']:.2f}", int(a["commit_rows"]),
                        len(a["objs"]), len(a["funds"])]
                       + [f"{a['obj_class'].get(c.replace('obj_class_', ''), 0.0):.2f}" for c in classes]
                       + [len(by_v), f"{top:.6f}", f"{hhi:.6f}", len(a["commitments"]),
                          f"{q4:.6f}", len(a["exp_vendors"]), f"{expv:.6f}",
                          " ".join(sorted(v for v in by_v if v != NO_VENDOR))])
    vcols = ["vendor_id", "fy", "debit", "credit", "rows", "n_accts", "n_periods", "exp_debit",
             "exp_rows", "commit_debit", "commit_rows", "n_commitments", "n_agencies", "n_months",
             "first_month", "last_month", "max_commit", "q4_commit_share"]
    with open(os.path.join(out, "ldgr_vendor_year.csv"), "w", newline="") as handle:
        w = csv.writer(handle)
        w.writerow(vcols)
        for (vendor, fy), v in sorted(vy.items()):
            q4 = v["q4_commit"] / v["commit_debit"] if v["commit_debit"] > 0 else 0.0
            w.writerow([vendor, fy, f"{v['debit']:.2f}", f"{v['credit']:.2f}", v["rows"],
                        len(v["accts"]), len(v["periods"]), f"{v['exp_debit']:.2f}", v["exp_rows"],
                        f"{v['commit_debit']:.2f}", v["commit_rows"], len(v["commitments"]),
                        len(v["agencies"]), len(v["months"]),
                        v["first_month"] if v["months"] else 0, v["last_month"],
                        f"{v['max_commit']:.2f}", f"{q4:.6f}"])


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--gold", default=GOLD)
    p.add_argument("--recon", default=RECON)
    p.add_argument("--out", required=True)
    args = p.parse_args(argv)
    os.makedirs(args.out, exist_ok=True)
    name_map = load_name_map(args.recon)
    cover = defaultdict(float)
    cover["name_map_size"] = len(name_map)

    acc, objs, funds = gl_features(args.gold, name_map, cover)
    classes = write_gl(args.out, acc, objs, funds)
    print("gl done", file=sys.stderr, flush=True)
    vy, ay = ldgr_features(args.gold, name_map, cover)
    write_ldgr(args.out, vy, ay, classes)
    with open(os.path.join(args.out, "coverage.json"), "w") as handle:
        json.dump(cover, handle, indent=2)
    print(json.dumps(cover, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
