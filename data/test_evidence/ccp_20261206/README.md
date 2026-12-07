# Bounded CCP evidence and MILM fixture

The timing CSVs record the December CCP comparison. The MILM fixture is a
curated set of text outputs from the same 2,000-component FY2036–FY2037
synthetic snapshot. It covers one retained cutoff, July 2037, and all eight
IPID partitions. The archive is 8.2 MB compressed.

From the repository root, verify and extract to a local working directory.

```bash
(cd data/test_evidence/ccp_20261206 && shasum -a 256 -c milm-fixture.tar.gz.sha256)
mkdir -p session-run.tmp/milm
tar -xzf data/test_evidence/ccp_20261206/milm-fixture.tar.gz -C session-run.tmp/milm
(cd session-run.tmp/milm/milm-fixture && shasum -a 256 -c SHA256SUMS)
```

Point the platform at `session-run.tmp/milm/milm-fixture`. Use
`reporting_partitions.tsv` for relative paths to the eight extracts.
The archive contains AIM tuples and summaries, relationship and financial
detail, dimension references, and reconciliation controls. The original
input manifests retain the producing machine's paths as provenance.
The fixture includes no raw source files, engine binaries, or held-back
request files. A financial-engine run is unnecessary to use these outputs.

The bounded text fixture belongs in Git beside its evidence. Store future
full-corpus Gold output payloads in OneDrive `LedgerLabOutputs-Gold`, with
the provenance and checksums recorded in the repository.
