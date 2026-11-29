import copy
import csv
from pathlib import Path
import tempfile
import unittest

import torch

from qilm_exploration_pilot import load_fixture, metrics, numeric_input, shuffled_payload


class QilmPilotTests(unittest.TestCase):
    def test_availability_distinguishes_missing_children_from_observed_zero(self):
        observed = numeric_input([dict(quantities=[0, 128, 0, 128] + [0, 32, 0, 32] * 4)])
        missing = numeric_input([dict(quantities=[0, 128, 0, 128])])
        self.assertTrue(torch.isfinite(torch.from_numpy(observed)).all())
        self.assertEqual(observed[0, 24:].sum(), 16)
        self.assertEqual(missing[0, 24:].sum(), 0)
        self.assertEqual(observed[0, 5], 0.25)

    def test_shuffling_breaks_all_candidate_links_and_preserves_payloads(self):
        values = torch.arange(2 * 4 * 40).reshape(2, 4, 40)
        shuffled = shuffled_payload(values, 42)
        for before, after in zip(values, shuffled):
            self.assertFalse((before[:, 0] == after[:, 0]).any())
            self.assertEqual(sorted(before[:, 0].tolist()), sorted(after[:, 0].tolist()))

    def test_simulated_inquiry_stops_on_unsupported_abstention(self):
        examples = [dict(target=1, candidates=[dict(candidate=b) for b in ("agency", "vendor", "none", "period")],
                         reference=dict(measure=m, answer="vendor")) for m in ("amount", "rows")]
        scores = torch.tensor([[1.0, 0.0, 2.0, -1.0], [2.0, 1.0, 0.0, -1.0]])
        result = metrics(examples, scores)
        self.assertEqual(result["first_choice_accuracy"], 0)
        self.assertEqual(result["simulated_supported_completion"], 0.5)
        self.assertEqual(result["simulated_mean_expansions"], 1)

    def test_contract_rejects_unpaired_evidence_and_duplicate_candidates(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "FIXTURE_COMPLETE").touch()
            refs, rows = [], []
            for split in ("train", "validation", "test"):
                for measure in ("amount", "rows"):
                    ref = dict(example_id=f"{split}-{measure}", population_id=split,
                               split=split, measure=measure, answer="none")
                    refs.append(ref)
                    for branch in ("period", "vendor", "agency", "none"):
                        length = 4 if branch == "none" else 20
                        rows.append(dict(**{k: ref[k] for k in ("example_id", "population_id", "split", "measure")},
                            candidate=branch, prose="context", text_tuple="context",
                            typed_tuple=" ".join(["<NUM>"] * length), numeric_payload="|".join(["1"] * length)))

            def write(name, records):
                with (root / name).open("w", newline="", encoding="utf-8") as handle:
                    writer = csv.DictWriter(handle, fieldnames=list(records[0]))
                    writer.writeheader()
                    writer.writerows(records)

            write("references.csv", refs)
            write("summaries.csv", rows)
            self.assertEqual(len(load_fixture(root)["test"]), 2)
            bad = copy.deepcopy(rows)
            bad[0]["candidate"] = "vendor"
            write("summaries.csv", bad)
            with self.assertRaisesRegex(ValueError, "unique candidates"):
                load_fixture(root)
            bad = copy.deepcopy(rows)
            bad[0]["numeric_payload"] = "2|" + "|".join(["1"] * 19)
            write("summaries.csv", bad)
            with self.assertRaisesRegex(ValueError, "identical evidence"):
                load_fixture(root)


if __name__ == "__main__":
    unittest.main()
