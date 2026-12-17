"""Correctness tests for the Encoding renderers and dataset builder.

These check the conversions only. They are not an experiment result.
Run: python3 -m unittest discover -s tracks/D-experiment/encoding -p "test_*.py"
"""
import csv
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import build_dataset as bd  # noqa: E402
import encodings_lab as enc  # noqa: E402

Q1 = {"agency": "Department of Corrections", "fy": 2012, "total": 1234567.89, "events": 40,
      "active_vendors": 12, "prior_total": 1000000.5, "prior_events": 33}
Q2 = {"fy": 2011, "total": 5012.5, "po_count": 3, "active_months": 2, "first_month": 4,
      "last_month": 9, "max_agency_count": 1, "max_classes": 2, "prior_total": "", "prior_po_count": ""}


class RoundTrip(unittest.TestCase):
    def test_all_arms_keep_every_field(self):
        for q, row in (("q1", Q1), ("q2", Q2)):
            for arm in ("P", "T"):
                self.assertTrue(enc.roundtrip_ok(row, q, arm), (q, arm))

    def test_absent_prior_is_none_not_zero(self):
        text, _ = enc.render(Q2, "q2", "T")
        self.assertIn("prior_year_total=none", text)
        self.assertIsNone(enc.parse_numbers(text, "q2", "T")[8])

    def test_n_arm_has_no_digits_in_text_and_carries_values(self):
        text, nums = enc.render(Q1, "q1", "N")
        self.assertEqual(text.count(enc.NUM_TOKEN), 6)
        self.assertNotIn("1234567", text)
        self.assertEqual(nums, [2012.0, 1234567.89, 40.0, 12.0, 1000000.5, 33.0])

    def test_must_fail_corrupted_conversion(self):
        text, _ = enc.render(Q1, "q1", "T")
        bad = text.replace("total_committed=1234567.89", "total_committed=1234567.88")
        got = enc.parse_numbers(bad, "q1", "T")
        self.assertNotEqual(round(got[1], 2), round(Q1["total"], 2))

    def test_must_fail_dropped_field(self):
        text, _ = enc.render(Q1, "q1", "T")
        with self.assertRaises(ValueError):
            enc.parse_numbers(text.replace("events=40; ", ""), "q1", "T")


class Shuffle(unittest.TestCase):
    def test_permutes_columns_and_keeps_multiset(self):
        rows = [dict(Q1, total=float(i), prior_total=float(100 - i)) for i in range(1, 30)]
        sh = enc.shuffle_numbers(rows, "q1", seed=7)
        self.assertEqual(sorted(r["total"] for r in rows), sorted(r["total"] for r in sh))
        self.assertNotEqual([r["total"] for r in rows], [r["total"] for r in sh])
        self.assertEqual([r["agency"] for r in rows], [r["agency"] for r in sh])

    def test_deterministic_for_seed(self):
        rows = [dict(Q1, total=float(i)) for i in range(20)]
        a = enc.shuffle_numbers(rows, "q1", 3)
        b = enc.shuffle_numbers(rows, "q1", 3)
        self.assertEqual(a, b)


class Builder(unittest.TestCase):
    def _write(self, d, name, header, rows):
        with open(os.path.join(d, name), "w", newline="") as f:
            w = csv.writer(f)
            w.writerow(header)
            w.writerows(rows)

    def test_fiscal_year(self):
        self.assertEqual(bd.fiscal_year("2012/06"), (2012, 12))
        self.assertEqual(bd.fiscal_year("2012/07"), (2013, 1))

    def test_builder_labels_and_drops(self):
        with tempfile.TemporaryDirectory() as d:
            h1 = ["agency", "fiscal_year", "event_count", "total_amount", "mean_line_amount",
                  "stddev_line_amount", "active_vendor_count", "first_time_vendor_count",
                  "largest_vendor_share", "active_month_count", "prior_year_event_count",
                  "prior_year_total"]
            rows1 = []
            for fy in (2006, 2007, 2008):
                rows1.append(["A", fy, 5, {2006: 100, 2007: 90, 2008: 200}[fy], 1, 0, 2, 0, 1, 3,
                              5 if fy > 2006 else "", 100 if fy > 2006 else ""])
            rows1.append(["$ junk; x", 2008, 1, 5, 1, 0, 1, 0, 1, 1, 1, 4])
            self._write(d, "view_agency_year_events.csv", h1, rows1)
            h2 = ["vendor_id", "vendor_surrogate_key", "fiscal_year", "first_order_year",
                  "present_next_year", "total_amount", "po_count", "nigp_class_modal",
                  "agency_count", "distinct_nigp_classes"]
            rows2 = [["v1", "k1", "2006/08", "2006/08", 1, 10, 1, 900, 1, 1],
                     ["v1", "k1", "2007/09", "2006/08", 0, 20, 2, 900, 1, 1],
                     ["v2", "k2", "2006/10", "2006/10", 0, 5, 1, 900, 1, 1],
                     ["v2", "k2", "2008/01", "2006/10", 0, 7, 1, 900, 1, 1]]
            self._write(d, "view_vendor_year_survival.csv", h2, rows2)
            out = os.path.join(d, "out")
            bd.main(["--viewDir", d, "--out", out])
            q1 = list(csv.DictReader(open(os.path.join(out, "q1.csv"))))
            self.assertEqual([r["fy"] for r in q1], ["2007", "2008"])
            self.assertEqual([r["label"] for r in q1], ["0", "1"])
            q2 = {(r["cluster"], r["fy"]): r for r in csv.DictReader(open(os.path.join(out, "q2.csv")))}
            self.assertEqual(q2[("k1", "2007")]["label"], "1")   # k1 has rows in FY2007 and FY2008
            m = json.load(open(os.path.join(out, "manifest.json")))
            self.assertEqual(m["counts"]["q1_drop_junk_agency"], 1)


if __name__ == "__main__":
    unittest.main()
