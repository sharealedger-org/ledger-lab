"""
upload_eva_reference_zenodo.py — Upload eVA 2016-2027 procurement data and VA reference
tables to a new Zenodo draft record. Resumes from progress file on retry.

Usage (from ledger-lab/):
    python3 scripts/upload_eva_reference_zenodo.py [--data-root DIR] [--dry-run]

    --data-root DIR   external data root containing VAPOData/eVA_opendata/ and aRef*.txt
                      (default: UL_DATA_ROOT env var, then ~/workspace/va_fresh_root,
                       then ~/OneDrive/vaData, then ~/Library/CloudStorage/OneDrive-Personal/vaData)

Requires:
    ZENODO_TOKEN environment variable set to a valid Zenodo personal access token.
    <data-root>/VAPOData/eVA_opendata/eva_procurement_{2016..2027}.csv
    <data-root>/VAPOData/eVA_opendata/eva_data_dictionary.csv
    <data-root>/aRef{Agency,Fund,Object,Program,Source}CSV.txt

Progress is written to zenodo_eva_ref_progress.json so an interrupted run resumes.
Records remain in draft (unpublished) until the owner explicitly publishes.
"""

import argparse
import hashlib
import json
import os
import pathlib
import sys
import time
import urllib.request
import urllib.error

ZENODO_BASE = "https://zenodo.org"
PARENT_RECORD_ID = "23846362"   # published eVA/PO record — referenced as isPartOf
PROGRESS_FILE = pathlib.Path("zenodo_eva_ref_progress.json")

RECORD_TITLE = (
    "Virginia eVA Procurement Data FY2016\u2013FY2027 and VA Reference Tables "
    "(Ledger Lab Research Archive)"
)

RECORD_DESCRIPTION = """\
<p>This record contains two sets of Virginia open-government data used as dimensional
scaffolding for the AI-substrate corpus generation in the Ledger Lab research project
(<em>The Architecture of Economic State</em>, Twitchell).</p>

<h3>1. Virginia eVA Procurement Data FY2016\u2013FY2027</h3>
<p>Source: Virginia Department of General Services, eVA electronic procurement system,
<a href="https://data.virginia.gov">data.virginia.gov</a>. Downloaded 2026-12-01.</p>
<p>12 annual CSV files, one per calendar year (2016\u20132027), covering all eVA purchase
order lines. Each file contains approximately 1.5\u20132.0 million rows and 44 columns
including: Entity Code, Entity Description, NIGP #, NIGP Description, Item Description,
Order #, Ordered Date, Most Recent Receiving Date, Line Total, Line Total Change,
Order Type, Contract Number, Contract Type, eVA ID, Vendor Name, Vendor Address,
SWAM flags (Minority, Woman, Small, Micro Business), and Vendor Address Geolocation.</p>
<p>Total: approximately 20.1 million PO line rows, 11.4 GB.</p>
<p>Note: FY2027 file is a partial year. The 2024 file uses the pre-2023 quoted-column
header style (&ldquo;Entity Code&rdquo; with surrounding quotes) rather than the
underscore style (Entity_Code) used in 2023 and 2025+.</p>
<p>Also included: eva_data_dictionary.csv (42-row schema documentation file).</p>

<h3>2. Virginia APA Reference Tables</h3>
<p>Source: Universal Ledger project repository,
<a href="https://github.com/KipTwitchell/universal_ledger">github.com/KipTwitchell/universal_ledger</a>,
data directory. Downloaded 2026-12-01.</p>
<p>Five dimensional reference tables used to decode agency, fund, object, program, and
source codes in the APA expenditure/revenue data:</p>
<ul>
<li>aRefAgencyCSV.txt \u2014 326 agency records</li>
<li>aRefFundCSV.txt \u2014 10,645 fund records</li>
<li>aRefObjectCSV.txt \u2014 472 object records</li>
<li>aRefProgramCSV.txt \u2014 2,486 program records</li>
<li>aRefSourceCSV.txt \u2014 2,275 source records</li>
</ul>

<p>These files complement the APA expenditure and revenue records in the companion
Zenodo deposit (10.5281/zenodo.{parent_doi}).</p>

<p>Released government data, public domain. No license was provided by the original
sources. The repo asserts public domain status; this is not a legal finding.</p>"""

KEYWORDS = [
    "Virginia", "eVA", "procurement", "purchase orders", "government accounting",
    "reference tables", "APA", "fiscal data", "public domain",
    "ledger", "financial systems research"
]

# File manifest: (path relative to data-root, zenodo filename)
EVA_FILES = [
    ("VAPOData/eVA_opendata/eva_procurement_2016.csv", "eva_procurement_2016.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2017.csv", "eva_procurement_2017.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2018.csv", "eva_procurement_2018.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2019.csv", "eva_procurement_2019.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2020.csv", "eva_procurement_2020.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2021.csv", "eva_procurement_2021.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2022.csv", "eva_procurement_2022.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2023.csv", "eva_procurement_2023.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2024.csv", "eva_procurement_2024.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2025.csv", "eva_procurement_2025.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2026.csv", "eva_procurement_2026.csv"),
    ("VAPOData/eVA_opendata/eva_procurement_2027.csv", "eva_procurement_2027.csv"),
    ("VAPOData/eVA_opendata/eva_data_dictionary.csv",  "eva_data_dictionary.csv"),
    ("aRefAgencyCSV.txt",  "aRefAgencyCSV.txt"),
    ("aRefFundCSV.txt",    "aRefFundCSV.txt"),
    ("aRefObjectCSV.txt",  "aRefObjectCSV.txt"),
    ("aRefProgramCSV.txt", "aRefProgramCSV.txt"),
    ("aRefSourceCSV.txt",  "aRefSourceCSV.txt"),
]


def default_data_root():
    env = os.environ.get("UL_DATA_ROOT", "").strip()
    if env:
        return pathlib.Path(env).expanduser().resolve()
    for candidate in [
        pathlib.Path.home() / "workspace" / "va_fresh_root",
        pathlib.Path.home() / "OneDrive" / "vaData",
        pathlib.Path.home() / "Library" / "CloudStorage" / "OneDrive-Personal" / "vaData",
    ]:
        if candidate.exists():
            return candidate.resolve()
    return None


def get_token():
    token = os.environ.get("ZENODO_TOKEN", "").strip()
    if not token:
        print("ERROR: ZENODO_TOKEN not set.", file=sys.stderr); sys.exit(1)
    return token


def load_progress():
    return json.loads(PROGRESS_FILE.read_text()) if PROGRESS_FILE.exists() else {}


def save_progress(prog):
    PROGRESS_FILE.write_text(json.dumps(prog, indent=2))


def api_json(method, path, token, data=None):
    headers = {"Authorization": f"Bearer {token}"}
    url = ZENODO_BASE + path
    body = json.dumps(data).encode() if data is not None else b""
    if body:
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=body or None, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            rbody = resp.read()
            return resp.status, (json.loads(rbody) if rbody else None)
    except urllib.error.HTTPError as e:
        rbody = e.read()
        try:    err = json.loads(rbody)
        except Exception: err = rbody.decode(errors="replace")
        return e.code, err


def upload_file_rdm(rec_id, token, local_path, zenodo_name):
    """Upload a file to an InvenioRDM draft record via the files API.

    Flow:
      1. POST /api/records/{id}/draft/files  to register the filename
      2. PUT  the content link
      3. POST the commit link
    """
    try:
        import requests
        from requests.adapters import HTTPAdapter
        from urllib3.util.retry import Retry
    except ImportError:
        print("ERROR: 'requests' package required. Install with: pip install requests", file=sys.stderr)
        sys.exit(1)
    session = requests.Session()
    retries = Retry(total=5, backoff_factor=2, status_forcelist=[500, 502, 503, 504],
                    allowed_methods=["PUT"])
    session.mount("https://", HTTPAdapter(max_retries=retries))

    headers_json = {"Authorization": f"Bearer {token}", "Content-Type": "application/json"}
    headers_bin  = {"Authorization": f"Bearer {token}", "Content-Type": "application/octet-stream"}

    # Step 1: delete any stale pending entry (content registered but never uploaded)
    # then register fresh — this handles interrupted prior runs cleanly.
    del_r = session.delete(f"{ZENODO_BASE}/api/records/{rec_id}/draft/files/{zenodo_name}",
                           headers={"Authorization": f"Bearer {token}"}, timeout=30)
    # 404 = never registered; 204 = deleted; both are fine
    if del_r.status_code not in (204, 404):
        raise RuntimeError(f"Pre-delete failed {del_r.status_code}: {del_r.text[:200]}")

    # Step 2: register
    r = session.post(f"{ZENODO_BASE}/api/records/{rec_id}/draft/files",
                     headers=headers_json,
                     json=[{"key": zenodo_name}], timeout=30)
    if r.status_code not in (200, 201):
        raise RuntimeError(f"Register failed {r.status_code}: {r.text[:200]}")

    # Step 3: construct canonical content/commit URLs directly (don't rely on links object
    # which can lag behind registration in Zenodo's CDN layer).
    content_url = f"{ZENODO_BASE}/api/records/{rec_id}/draft/files/{zenodo_name}/content"
    commit_url  = f"{ZENODO_BASE}/api/records/{rec_id}/draft/files/{zenodo_name}/commit"

    # Step 4: upload content — retry on 404 (CDN propagation lag after register)
    r3 = None
    for attempt in range(6):
        if attempt > 0:
            time.sleep(2 ** attempt)  # 2s, 4s, 8s, 16s, 32s
        with open(local_path, "rb") as fh:
            r3 = session.put(content_url, data=fh, headers=headers_bin, timeout=3600)
        if r3.status_code in (200, 201):
            break
        if r3.status_code == 404 and attempt < 5:
            print(f"\n    [retry {attempt+1}/5 after 404]", end="", flush=True)
            continue
        raise RuntimeError(f"Upload failed {r3.status_code}: {r3.text[:200]}")

    # Step 5: commit
    r4 = session.post(commit_url, headers={"Authorization": f"Bearer {token}"}, timeout=60)
    if r4.status_code not in (200, 201):
        raise RuntimeError(f"Commit failed {r4.status_code}: {r4.text[:200]}")
    return r4.json()


def md5_file(path):
    h = hashlib.md5()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser(description=__doc__,
                                 formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--data-root", type=pathlib.Path, default=None,
                    help="External data root (default: auto-detected)")
    args = ap.parse_args()

    data_root = args.data_root or default_data_root()
    if data_root is None:
        print("ERROR: cannot find data root; set UL_DATA_ROOT or use --data-root", file=sys.stderr)
        sys.exit(1)
    data_root = pathlib.Path(data_root).expanduser().resolve()
    print(f"Data root: {data_root}")

    token = get_token()
    prog = load_progress()

    # ── preflight: verify all local files exist ──────────────────────────────
    files = [(data_root / rel, zname) for rel, zname in EVA_FILES]
    missing = [str(lp) for lp, _ in files if not lp.exists()]
    if missing:
        print("ERROR: missing local files:")
        for m in missing: print(f"  {m}")
        sys.exit(1)
    print(f"Preflight OK: all {len(files)} local files present.")

    # ── step 1: create draft record (or reuse existing) ───────────────────────
    if prog.get("record_id"):
        rec_id = prog["record_id"]
        print(f"Resuming draft record {rec_id}.")
    else:
        status, parent = api_json("GET", f"/api/records/{PARENT_RECORD_ID}", token)
        parent_doi = (parent or {}).get("doi", f"10.5281/zenodo.{PARENT_RECORD_ID}")
        description = RECORD_DESCRIPTION.format(parent_doi=parent_doi)
        metadata = {
            "title": RECORD_TITLE,
            "description": description,
            "keywords": KEYWORDS,
            "creators": [{"name": "Commonwealth of Virginia"}],
            "license": {"id": "other-pd"},
            "access_right": "open",
            "resource_type": {"id": "dataset"},
            "publication_date": time.strftime("%Y-%m-%d"),
            "related_identifiers": [
                {"identifier": f"https://zenodo.org/doi/{parent_doi}",
                 "relation": "isPartOf"},
            ],
        }
        if args.dry_run:
            print("[dry-run] Would POST /api/records to create draft.")
            rec_id = "DRY_RUN"
        else:
            status, resp = api_json("POST", "/api/records", token, data={"metadata": metadata})
            if status not in (200, 201):
                print(f"ERROR creating record: {status} {resp}", file=sys.stderr); sys.exit(1)
            rec_id = resp["id"]
            print(f"Created draft record {rec_id}.")
        prog["record_id"] = rec_id
        save_progress(prog)

    # ── step 2: upload each file via InvenioRDM files API ────────────────────
    uploaded = set(prog.get("uploaded", []))
    for local_path, zenodo_name in files:
        if zenodo_name in uploaded:
            print(f"  SKIP (already uploaded): {zenodo_name}")
            continue
        size_mb = local_path.stat().st_size / 1e6
        print(f"  Uploading {zenodo_name}  ({size_mb:.1f} MB) ...", end="", flush=True)
        if args.dry_run:
            print(" [dry-run]")
            # do NOT persist progress in dry-run; just continue to next file
            continue
        resp = upload_file_rdm(rec_id, token, local_path, zenodo_name)
        md5_local = md5_file(local_path)
        md5_remote = (resp.get("checksum") or "").replace("md5:", "")
        if md5_remote and md5_remote != md5_local:
            print(f"\nERROR: MD5 mismatch for {zenodo_name}: local={md5_local} remote={md5_remote}",
                  file=sys.stderr)
            sys.exit(1)
        print(f" done  md5={md5_local[:8]}…")
        uploaded.add(zenodo_name)
        prog["uploaded"] = list(uploaded)
        save_progress(prog)

    # ── done ─────────────────────────────────────────────────────────────────
    if args.dry_run:
        print("\nDry-run complete. No network calls made.")
    else:
        zenodo_url = f"https://zenodo.org/uploads/{rec_id}"
        prog["draft_url"] = zenodo_url
        save_progress(prog)
        print(f"\nAll {len(files)} files uploaded. Draft record: {zenodo_url}")
        print("Review and publish manually at the URL above, or via the Zenodo web UI.")
        print("Progress saved to", PROGRESS_FILE)


if __name__ == "__main__":
    main()
