"""Tests for analyze.py on synthetic predictions with known answers. Correctness only.

Run: python3 -m unittest discover -s tracks/D-experiment/encoding -p "test_*.py"
"""
import csv
import json
import os
import random
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import analyze as an  # noqa: E402


def write_run(root, name, model, q, arm, seed, rows, ps, qps=None, val=None, first=0.7, last=0.5):
    d = os.path.join(root, name)
    os.makedirs(d)
    res = {"arm": arm, "q": q, "seed": seed, "model": model, "args": {"maxSteps": 300},
           "loss_first20_mean": first, "loss_last20_mean": last, "step_seconds_median": 1.0,
           "train_seconds": 300.0, "peak_gpu_gib": 10.0}
    if val:
        res["val"], res["val_q_shuffle"] = val
    json.dump(res, open(os.path.join(d, "result.json"), "w"))
    for fn, pp in (("predictions.csv", ps), ("predictions_q.csv", qps)):
        if pp is None:
            continue
        with open(os.path.join(d, fn), "w", newline="") as f:
            w = csv.writer(f)
            w.writerow(["row_id", "cluster", "label", "p"])
            for (rid, cl, y), p in zip(rows, pp):
                w.writerow([rid, cl, y, "%.6f" % p])


def make_rows(n_clusters=40, per=5, seed=1):
    rng = random.Random(seed)
    return [("r%04d" % (c * per + k), "c%02d" % c, rng.randint(0, 1))
            for c in range(n_clusters) for k in range(per)]


class Metrics(unittest.TestCase):
    def test_auc_known(self):
        self.assertEqual(an.auc([0.1, 0.2, 0.8, 0.9], [0, 0, 1, 1]), 1.0)
        self.assertEqual(an.auc([0.9, 0.8, 0.2, 0.1], [0, 0, 1, 1]), 0.0)
        self.assertEqual(an.auc([0.5, 0.5, 0.5, 0.5], [0, 1, 0, 1]), 0.5)
        self.assertIsNone(an.auc([0.1, 0.2], [1, 1]))

    def test_logloss_known(self):
        self.assertAlmostEqual(an.stat([0.5, 0.5], [0, 1], "logloss"), 0.693147, places=5)

    def test_must_fail_wrong_metric_name(self):
        with self.assertRaises(ValueError):
            an.stat([0.5], [1], "nope")


class Bootstrap(unittest.TestCase):
    def test_interval_brackets_point_and_resamples_clusters(self):
        rows = make_rows()
        ys = [r[2] for r in rows]
        rng = random.Random(3)
        good = [0.8 if y else 0.2 for y in ys]
        noisy = [min(max(p + rng.uniform(-0.3, 0.3), 0.01), 0.99) for p in good]
        out = an.paired_contrast(good, noisy, ys, [r[1] for r in rows], "logloss", 300, 5)
        self.assertLess(out["point"], 0)  # good has lower log-loss than noisy
        self.assertLessEqual(out["lo"], out["point"])
        self.assertGreaterEqual(out["hi"], out["point"])

    def test_identical_arms_give_zero_contrast(self):
        rows = make_rows()
        ys = [r[2] for r in rows]
        p = [0.6] * len(rows)
        out = an.paired_contrast(p, p, ys, [r[1] for r in rows], "logloss", 200, 5)
        self.assertEqual(out["point"], 0.0)
        self.assertEqual(out["lo"], 0.0)
        self.assertEqual(out["hi"], 0.0)

    def test_deterministic_for_seed(self):
        rows = make_rows()
        ys = [r[2] for r in rows]
        a = [0.3 + 0.4 * y for y in ys]
        b = [0.5] * len(rows)
        cl = [r[1] for r in rows]
        self.assertEqual(an.paired_contrast(a, b, ys, cl, "auc", 200, 9),
                         an.paired_contrast(a, b, ys, cl, "auc", 200, 9))


class Contrasts(unittest.TestCase):
    def test_end_to_end_q_drop_and_arm_contrast(self):
        rows = make_rows()
        ys = [r[2] for r in rows]
        rng = random.Random(1)
        informative = [0.85 if y else 0.15 for y in ys]
        weak = [rng.uniform(0.4, 0.6) for _ in ys]   # carries no signal
        shuffled = [rng.choice([0.2, 0.8]) for _ in ys]
        with tempfile.TemporaryDirectory() as d:
            for seed in (1, 2):
                write_run(d, "T_%d" % seed, "m", "q1", "T", seed, rows, informative, shuffled)
                write_run(d, "P_%d" % seed, "m", "q1", "P", seed, rows, weak, weak)
            out = os.path.join(d, "out")
            self.assertEqual(an.main(["contrast", "--runs", d, "--out", out, "--boot", "100",
                                      "--metrics", "auc", "--pairs", "T-P"]), 0)
            got = list(csv.DictReader(open(os.path.join(out, "contrasts.csv"))))
            by = {(r["kind"], r.get("arm") or r.get("contrast")): r for r in got}
            self.assertEqual(by[("level", "T")]["seeds"], "2")
            self.assertGreater(float(by[("q_drop", "T")]["point"]), 0.3)   # numbers matter for T
            self.assertAlmostEqual(float(by[("q_drop", "P")]["point"]), 0.0, places=6)
            self.assertGreater(float(by[("contrast", "T-P")]["point"]), 0.3)

    def test_must_fail_arms_scored_on_different_rows(self):
        rows = make_rows()
        other = [("x" + r[0], r[1], r[2]) for r in rows]
        p = [0.6] * len(rows)
        with tempfile.TemporaryDirectory() as d:
            write_run(d, "T", "m", "q1", "T", 1, rows, p)
            write_run(d, "P", "m", "q1", "P", 1, other, p)
            with self.assertRaises(ValueError):
                an.contrasts(an.find_runs(d), ["auc"], 20, 1, [("T", "P")])

    def test_must_fail_seeds_scored_on_different_rows(self):
        rows = make_rows()
        other = [("x" + r[0], r[1], r[2]) for r in rows]
        p = [0.6] * len(rows)
        with tempfile.TemporaryDirectory() as d:
            write_run(d, "a", "m", "q1", "T", 1, rows, p)
            write_run(d, "b", "m", "q1", "T", 2, other, p)
            with self.assertRaises(ValueError):
                an.contrasts(an.find_runs(d), ["auc"], 20, 1, [])


class Gate(unittest.TestCase):
    def _val(self, ll, base, auc, qauc):
        return ({"logloss": ll, "train_rate_logloss": base, "auc": auc},
                {"auc": qauc})

    def test_learns_and_not_learns(self):
        rows = make_rows(5, 2)
        p = [0.5] * len(rows)
        with tempfile.TemporaryDirectory() as d:
            write_run(d, "learns", "m", "q1", "T", 1, rows, p, val=self._val(0.55, 0.69, 0.80, 0.52))
            write_run(d, "flat", "m", "q1", "P", 1, rows, p, val=self._val(0.70, 0.69, 0.50, 0.50),
                      first=0.70, last=0.69)
            g = {r["run"]: r for r in an.gate(an.find_runs(d), 0.05, 0.01)}
        self.assertTrue(g["learns"]["loss_falls"] and g["learns"]["beats_base"] and g["learns"]["numbers_matter"])
        self.assertFalse(g["flat"]["loss_falls"])
        self.assertFalse(g["flat"]["beats_base"])
        self.assertFalse(g["flat"]["numbers_matter"])

    def test_run_without_val_is_skipped(self):
        rows = make_rows(5, 2)
        with tempfile.TemporaryDirectory() as d:
            write_run(d, "noval", "m", "q1", "T", 1, rows, [0.5] * len(rows))
            self.assertEqual(an.gate(an.find_runs(d), 0.05, 0.01), [])

    def test_empty_dir_returns_2(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(an.main(["gate", "--runs", d, "--out", os.path.join(d, "o")]), 2)


if __name__ == "__main__":
    unittest.main()
