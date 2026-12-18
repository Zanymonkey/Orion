"""Private SEC or TWSE identity registry export. No public dataset or contact logging."""
import argparse
import csv
import io
import re
from hashlib import sha256
import json
import os
import pathlib
import tempfile
import unicodedata
import urllib.request
from datetime import date, datetime, timezone

import collect_twse

URL = "https://www.sec.gov/files/company_tickers_exchange.json"
MAX_BYTES = 20_000_000
MAX_EXPORT_BYTES = 5_000_000
MAX_ENTRIES = 20_000
REPO = pathlib.Path(__file__).resolve().parent


class NoRedirect(urllib.request.HTTPRedirectHandler):
    """Never forward the declared contact to a redirected destination."""
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def clean_identity(value, limit):
    if not isinstance(value, str) or not value.strip():
        raise ValueError("Invalid SEC identity")
    if len(value.encode("utf-16-le")) // 2 > limit or any(
            unicodedata.category(c) in ("Cc", "Cf") for c in value):
        raise ValueError("Invalid SEC identity")
    return value.strip()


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
        name, ticker, market = (clean_identity(v, limit) for v, limit in zip(values, (300, 64, 100)))
        cik = d["cik"]
        if isinstance(cik, bool) or not isinstance(cik, (int, str)) or not str(cik).isascii() or not str(cik).isdigit() or len(str(cik)) > 10 or int(cik) <= 0:
            raise ValueError("Invalid SEC CIK")
        # Preserve distinct names; Android can then refuse ambiguous linked histories.
        key = (int(cik), name, ticker, market)
        if key in seen:
            continue
        seen.add(key)
        if len(assets) >= MAX_ENTRIES:
            raise ValueError("Registry exceeds Android entry limit")
        assets.append(dict(cik=int(cik), name=name, ticker=ticker, market=market))
    if not assets:
        raise ValueError("Empty registry")
    return assets


def private_output(value):
    requested = pathlib.Path(value).expanduser()
    if requested.is_symlink():
        raise ValueError("Output must not be a symlink")
    p = requested.resolve()
    # Reject the source checkout and other Git worktrees, including symlink targets.
    if p == REPO or REPO in p.parents or any((parent / ".git").exists() or (parent / ".git").is_symlink() for parent in p.parents):
        raise ValueError("Output must be outside Git worktrees")
    if p.exists() and not p.is_file():
        raise ValueError("Output must be a regular file")
    return p


def export(path, contact):
    p = private_output(path)
    if not contact or "@" not in contact or any(c in contact for c in "\r\n"):
        raise ValueError("SEC_CONTACT required for declared contact; no request sent")
    req = urllib.request.Request(URL, headers={"User-Agent": "ORION research " + contact, "Accept": "application/json"})
    opener = urllib.request.build_opener(NoRedirect())
    with opener.open(req, timeout=30) as response:
        raw = response.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise ValueError("SEC response too large")
    assets = transform(json.loads(raw))
    return write_export(path, p, assets, URL)


def write_export(path, p, assets, source):
    payload = json.dumps({"source": source, "updated_at": datetime.now(timezone.utc).isoformat(), "assets": assets}, ensure_ascii=False).encode("utf-8")
    if len(payload) > MAX_EXPORT_BYTES:
        raise ValueError("Registry exceeds Android byte limit")
    if private_output(path) != p:
        raise ValueError("Output changed during collection")
    p.parent.mkdir(parents=True, exist_ok=True)
    tmp = None
    try:
        with tempfile.NamedTemporaryFile(mode="wb", dir=p.parent, delete=False) as handle:
            tmp = pathlib.Path(handle.name)
            handle.write(payload)
            handle.flush()
            os.fsync(handle.fileno())
        tmp.replace(p)
    finally:
        if tmp is not None:
            tmp.unlink(missing_ok=True)
    return len(assets)


def twse_identities(raw, today):
    """The daily file identifies listings, not currency, adjustment or security type."""
    if len(raw) > collect_twse.MAX_BYTES:
        raise ValueError("TWSE response too large")
    reader = csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""), strict=True)
    if tuple(next(reader, ())) != collect_twse.HEADER:
        raise ValueError("Unexpected TWSE schema")
    day, seen, assets = None, set(), []
    for row in reader:
        if not row:
            continue
        if len(row) != len(collect_twse.HEADER) or len(seen) >= min(collect_twse.MAX_ROWS, MAX_ENTRIES):
            raise ValueError("Invalid TWSE row or registry limit")
        roc, code, name = row[:3]
        if not re.fullmatch(r"[0-9]{7}", roc) or not re.fullmatch(r"[0-9A-Z]{4,8}", code):
            raise ValueError("Invalid TWSE date or ticker")
        session = date(int(roc[:3]) + 1911, int(roc[3:5]), int(roc[5:7]))
        if (session < collect_twse.FIRST_LICENSED_SESSION or session > today
                or (day is not None and session != day) or code in seen):
            raise ValueError("Invalid TWSE session or duplicate ticker")
        day = session
        seen.add(code)
        assets.append(dict(name=clean_identity(name, 300), ticker=code, market="XTAI"))
    if not assets:
        raise ValueError("Empty TWSE registry")
    return day, sorted(assets, key=lambda row: row["ticker"])


def export_twse(path):
    p = private_output(path)
    return write_twse_snapshot(path, p, collect_twse.fetch(), collect_twse.taipei_today())


def twse_source(day, digest):
    return (f"TWSE dataset 11549 | {collect_twse.DATASET} | session {day} | "
            f"Open Government Data License 1.0 | {collect_twse.LICENSE} | "
            f"CSV SHA-256 {digest} | identities only")


def unique_registry_object(pairs):
    """Reject ambiguous JSON before trusting a prior registry's provenance."""
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("Duplicate key in previous registry")
        result[key] = value
    return result


def check_registry_depth(value, depth=0):
    """Bound nesting independently of the Python JSON parser's recursion limit."""
    if depth > 32:
        raise ValueError("Previous registry nesting exceeds limit")
    if isinstance(value, dict):
        for child in value.values():
            check_registry_depth(child, depth + 1)
    elif isinstance(value, list):
        for child in value:
            check_registry_depth(child, depth + 1)


def check_twse_replacement(path, p, day, digest):
    """Do not regress a previously exported TWSE session or silently replace its source."""
    if private_output(path) != p:
        raise ValueError("Output changed during collection")
    if not p.exists():
        return
    with p.open("rb") as handle:
        previous = handle.read(MAX_EXPORT_BYTES + 1)
    if len(previous) > MAX_EXPORT_BYTES:
        raise ValueError("Previous registry exceeds Android byte limit")
    try:
        payload = json.loads(previous, object_pairs_hook=unique_registry_object)
    except (json.JSONDecodeError, UnicodeError):
        # Preserve the existing ability to replace a non-registry file explicitly.
        return
    check_registry_depth(payload)
    source = payload.get("source") if isinstance(payload, dict) else None
    if not isinstance(source, str) or not source.startswith("TWSE dataset 11549 | "):
        return
    match = re.fullmatch(r"TWSE dataset 11549 \| .*? \| session ([0-9]{4}-[0-9]{2}-[0-9]{2}) \| .*? \| CSV SHA-256 ([0-9a-f]{64}) \| identities only", source)
    if not match:
        raise ValueError("Previous TWSE registry provenance is invalid")
    old_day, old_digest = date.fromisoformat(match[1]), match[2]
    if source != twse_source(old_day, old_digest) or old_day < collect_twse.FIRST_LICENSED_SESSION:
        raise ValueError("Previous TWSE registry provenance is invalid")
    if old_day > day or (old_day == day and old_digest != digest):
        raise ValueError("Older or conflicting TWSE registry; use a distinct private output")


def write_twse_snapshot_details(path, p, raw, today):
    """Return only validated session metadata after a successful private write."""
    day, assets = twse_identities(raw, today)
    digest = sha256(raw).hexdigest()
    check_twse_replacement(path, p, day, digest)
    count = write_export(path, p, assets, twse_source(day, digest))
    return dict(status="exported", identities=count, date=day.isoformat(),
                session_age_days=(today - day).days,
                session_status=collect_twse.session_status(day, today),
                csv_sha256=digest)


def write_twse_snapshot(path, p, raw, today):
    return write_twse_snapshot_details(path, p, raw, today)["identities"]


def collect_twse_bundle(path, archive_dir):
    """One HTTP request, independently validated private registry and pilot archives."""
    p = private_output(path)
    directory = collect_twse.private_archive_directory(archive_dir)
    if (p == directory or directory in p.parents or p in directory.parents
            or p.name.startswith(tuple(collect_twse.ARCHIVE_PREFIX.values()))):
        raise ValueError("Registry output must be distinct from pilot archives")
    today = collect_twse.taipei_today()
    raw = collect_twse.fetch()
    try:
        registry_result = write_twse_snapshot_details(path, p, raw, today)
    except (ValueError, OSError, csv.Error, RecursionError) as exc:
        registry_result = dict(status="refused", error_type=type(exc).__name__)
    try:
        if collect_twse.private_archive_directory(archive_dir) != directory:
            raise ValueError("Archive directory changed during collection")
        pilots = collect_twse.archive_pilots(raw, directory, today)
    except (ValueError, OSError, csv.Error) as exc:
        pilots = [dict(code=code, status="refused", error_type=type(exc).__name__)
                  for code in sorted(collect_twse.VERIFIED_TWD_CODES)]
    refused = (registry_result["status"] == "refused") + sum(
        item["status"] == "refused" for item in pilots)
    return dict(status="refused" if refused == 1 + len(pilots) else "partial" if refused else "ok",
                registry=registry_result, pilots=pilots)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, help="Private JSON path outside all Git worktrees")
    parser.add_argument("--twse", action="store_true", help="Export identities only from the official TWSE daily snapshot instead of SEC")
    parser.add_argument("--archive-dir", help="With --twse, also archive the two verified TWD pilots from the same request")
    args = parser.parse_args()
    if args.archive_dir is not None and not args.twse:
        parser.error("--archive-dir requires --twse")
    try:
        if args.archive_dir is not None:
            report = collect_twse_bundle(args.output, args.archive_dir)
            print(json.dumps(report))
            if report["status"] != "ok":
                parser.exit(2)
            return
        count = export_twse(args.output) if args.twse else export(args.output, os.environ.get("SEC_CONTACT", "").strip())
    except (ValueError, KeyError, TypeError, OSError, RuntimeError, csv.Error) as exc:
        # Do not log request headers, contact, paths or provider response contents.
        raise SystemExit("Private export failed: " + type(exc).__name__) from None
    print(f"Private registry exported: {count} identities")


if __name__ == "__main__":
    main()
