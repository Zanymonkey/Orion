"""Private SEC ticker registry export. No public dataset or contact logging."""
import argparse
import json
import os
import pathlib
import tempfile
import urllib.request
from datetime import datetime, timezone

URL = "https://www.sec.gov/files/company_tickers_exchange.json"
MAX_BYTES = 20_000_000
REPO = pathlib.Path(__file__).resolve().parent


def transform(raw):
    fields = raw["fields"]
    required = ("cik", "name", "ticker", "exchange")
    if not isinstance(fields, list) or len(set(fields)) != len(fields) or not all(k in fields for k in required):
        raise ValueError("Unexpected SEC schema")
    assets = []
    seen = set()
    for row in raw["data"]:
        if not isinstance(row, list) or len(row) != len(fields):
            raise ValueError("Unexpected SEC row")
        d = dict(zip(fields, row))
        values = [d[k] for k in ("name", "ticker", "exchange")]
        if any(v is None or v == "" for v in values):
            continue
        if not all(isinstance(v, str) and v.strip() for v in values):
            raise ValueError("Invalid SEC identity")
        cik = d["cik"]
        if isinstance(cik, bool) or not isinstance(cik, (int, str)) or not str(cik).isascii() or not str(cik).isdigit() or int(cik) <= 0:
            raise ValueError("Invalid SEC CIK")
        name, ticker, market = (v.strip() for v in values)
        key = (int(cik), ticker, market)
        if key in seen:
            continue
        seen.add(key)
        assets.append(dict(cik=int(cik), name=name, ticker=ticker, market=market))
    if not assets:
        raise ValueError("Empty registry")
    return assets


def private_output(value):
    p = pathlib.Path(value).expanduser().resolve()
    # Reject the source checkout and other Git worktrees, including symlink targets.
    if p == REPO or REPO in p.parents or any((parent / ".git").exists() for parent in p.parents):
        raise ValueError("Output must be outside Git worktrees")
    return p


def export(path, contact):
    p = private_output(path)
    if not contact or "@" not in contact or any(c in contact for c in "\r\n"):
        raise ValueError("SEC_CONTACT required for declared contact; no request sent")
    req = urllib.request.Request(URL, headers={"User-Agent": "ORION research " + contact, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=30) as response:
        raw = response.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise ValueError("SEC response too large")
    assets = transform(json.loads(raw))
    p.parent.mkdir(parents=True, exist_ok=True)
    tmp = None
    try:
        with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=p.parent, delete=False) as handle:
            tmp = pathlib.Path(handle.name)
            json.dump({"source": URL, "updated_at": datetime.now(timezone.utc).isoformat(), "assets": assets}, handle, ensure_ascii=False)
        tmp.replace(p)
    finally:
        if tmp is not None:
            tmp.unlink(missing_ok=True)
    return len(assets)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, help="Private JSON path outside all Git worktrees")
    args = parser.parse_args()
    try:
        count = export(args.output, os.environ.get("SEC_CONTACT", "").strip())
    except (ValueError, KeyError, TypeError, OSError) as exc:
        # Do not log request headers, contact, paths or provider response contents.
        raise SystemExit("Private export failed: " + type(exc).__name__) from None
    print(f"Private registry exported: {count} identities")


if __name__ == "__main__":
    main()
