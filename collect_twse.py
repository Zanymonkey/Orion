"""Archive one official TWSE daily snapshot outside the repository."""
import argparse
import csv
from datetime import date, datetime, timezone
from hashlib import sha256
import io
import json
import math
import os
from pathlib import Path
import re
import sys
import tempfile
import urllib.error
import urllib.request
from zoneinfo import ZoneInfo

from twse_calendar import session_status

CSV_URL = "https://www.twse.com.tw/exchangeReport/STOCK_DAY_ALL?response=open_data"
DATASET = "https://data.gov.tw/en/datasets/11549"
LICENSE = "https://data.gov.tw/license"
PROVIDER = "Taiwan Stock Exchange (TWSE); Securities and Futures Bureau, Financial Supervisory Commission, Taiwan; Daily Trading Information of Listed Stocks, dataset 11549 (2017)"
REPO = Path(__file__).resolve().parent
MAX_BYTES = 2_000_000
MAX_ROWS = 10_000
# The publisher confirms automated download is permitted for this dataset from May 2017.
FIRST_LICENSED_SESSION = date(2017, 5, 23)
# The existing automatic two-pilot scope is intentionally unchanged.
# The CSV has no currency field: only individually checked listings are admitted.
VERIFIED_TWD_CODES = frozenset({"2330", "2317"})
EXPLICIT_TWD_CODES = VERIFIED_TWD_CODES | {"2454"}
ARCHIVE_PREFIX = {"2330": "twse-v3-", "2317": "twse-2317-v3-", "2454": "twse-2454-v3-"}
HEADER = ("日期", "證券代號", "證券名稱", "成交股數", "成交金額", "開盤價", "最高價",
          "最低價", "收盤價", "漲跌價差", "成交筆數")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def fetch():
    request = urllib.request.Request(CSV_URL, headers={
        "Accept": "text/csv", "User-Agent": "ORION/1 (TWSE dataset 11549)"
    })
    with urllib.request.build_opener(NoRedirect()).open(request, timeout=15) as result:
        if result.status != 200 or result.headers.get_content_type() != "text/csv":
            raise ValueError("Réponse TWSE inattendue : CSV HTTP 200 requis.")
        return result.read(MAX_BYTES + 1)


def taipei_today():
    return datetime.now(timezone.utc).astimezone(ZoneInfo("Asia/Taipei")).date()


def comparison_hint(value):
    cell = value.strip()
    if re.fullmatch(r"X(?:0(?:\.0{1,6})?)?", cell):
        return "not_compared"
    if re.fullmatch(r"[+-]?[0-9]{1,10}(?:\.[0-9]{1,6})?", cell):
        return "unflagged_numeric"
    return "unknown"


def parse(raw, today, selected_code="2330"):
    if selected_code not in EXPLICIT_TWD_CODES:
        raise ValueError("Cotation TWD non vérifiée.")
    if len(raw) > MAX_BYTES:
        raise ValueError("CSV TWSE supérieur à 2 Mo.")
    reader = csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""), strict=True)
    if tuple(next(reader, ())) != HEADER:
        raise ValueError("En-tête CSV TWSE non reconnu (jeu 11549).")
    day, bars, seen, missing, unverified = None, [], set(), 0, 0
    for row in reader:
        if not row:
            continue
        if len(row) != len(HEADER) or len(seen) >= MAX_ROWS:
            raise ValueError(f"Ligne TWSE {reader.line_num} invalide ou trop de lignes.")
        roc, code = row[0], row[1]
        if not re.fullmatch(r"[0-9]{7}", roc) or not re.fullmatch(r"[0-9A-Z]{4,8}", code):
            raise ValueError(f"Date ou code invalide à la ligne {reader.line_num}.")
        item_day = date(int(roc[:3]) + 1911, int(roc[3:5]), int(roc[5:7]))
        if item_day < FIRST_LICENSED_SESSION:
            raise ValueError("Séance antérieure à la couverture autorisée du jeu 11549.")
        if item_day > today or (day is not None and item_day != day) or code in seen:
            raise ValueError("CSV multi-séance, séance future ou code en double.")
        day = item_day
        seen.add(code)
        if code != selected_code:
            unverified += 1
            continue
        values = row[5:9]
        if all(value == "" for value in values):
            missing += 1
            continue
        if not all(re.fullmatch(r"[0-9]+(?:\.[0-9]+)?", v) for v in values):
            raise ValueError(f"OHLC mal formé à la ligne {reader.line_num}.")
        opening, high, low, close = map(float, values)
        if not all(math.isfinite(v) for v in (opening, high, low, close)) or not (
            0 < low <= min(opening, close) <= max(opening, close) <= high
        ):
            raise ValueError(f"OHLC incohérent à la ligne {reader.line_num}.")
        bars.append(dict(symbol=f"XTAI:{code}", open=opening, high=high, low=low, close=close,
                         comparison_hint=comparison_hint(row[9])))
    if day is None or not bars:
        raise ValueError("CSV TWSE sans cotation exploitable dans le pilote TWD.")
    return dict(schema="orion.twse.session.v3", date=day.isoformat(), currency="TWD", adjusted=False,
                source=dict(name=PROVIDER, dataset=DATASET, csv=CSV_URL,
                            license="Open Government Data License, version 1.0", license_url=LICENSE,
                            csv_sha256=sha256(raw).hexdigest(),
                            transformation="Date ROC → ISO; OHLC non ajustés; codes vérifiés en TWD; indice de comparaison typé."),
                missing_ohlc=missing, unverified_currency=unverified, rows=sorted(bars, key=lambda row: row["symbol"]))


def private_archive_directory(directory):
    """Validate a local destination before fetching or writing any market data."""
    requested = Path(directory).expanduser()
    if requested.is_symlink():
        raise ValueError("Lien symbolique de dossier refusé.")
    resolved = requested.resolve()
    if resolved == REPO or REPO in resolved.parents:
        raise ValueError("Choisir un dossier d’archives en dehors du code ORION.")
    for level in (resolved, *resolved.parents):
        marker = level / ".git"
        if marker.exists() or marker.is_symlink():
            raise ValueError("Choisir un dossier d’archives en dehors de tout dépôt Git.")
        if level.exists() and not level.is_dir():
            raise ValueError("Le chemin d’archives doit être un dossier.")
    return resolved


def archive(snapshot, directory, selected_code="2330"):
    if (selected_code not in EXPLICIT_TWD_CODES
            or [row.get("symbol") for row in snapshot["rows"]] != [f"XTAI:{selected_code}"]):
        raise ValueError("Titre de l’archive incompatible avec la sélection.")
    day = snapshot.get("date")
    if (not isinstance(day, str) or not re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", day)
            or date.fromisoformat(day) < FIRST_LICENSED_SESSION):
        raise ValueError("Date d’archive invalide ou antérieure à la couverture autorisée.")
    directory = private_archive_directory(directory)
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    path = directory / f"{ARCHIVE_PREFIX[selected_code]}{snapshot['date']}.json"
    payload = (json.dumps(snapshot, ensure_ascii=False, allow_nan=False, sort_keys=True,
                          separators=(",", ":")) + "\n").encode()
    fd, temporary = tempfile.mkstemp(prefix=".twse-", dir=directory)
    try:
        with os.fdopen(fd, "wb") as stream:
            stream.write(payload)
            stream.flush()
            os.fsync(stream.fileno())
        try:
            os.link(temporary, path)
        except FileExistsError:
            if (path.is_symlink() or not path.is_file()
                    or path.stat().st_size != len(payload) or path.read_bytes() != payload):
                raise ValueError("Une archive différente existe déjà pour cette séance; rien n’a été remplacé.")
            return "already_archived"
        return "archived"
    finally:
        os.unlink(temporary)


def collect_pilots(directory, today):
    """One request, independently validated immutable archives for each pilot."""
    directory = private_archive_directory(directory)
    return archive_pilots(fetch(), directory, today)


def archive_pilots(raw, directory, today):
    """Archive each verified pilot from a shared, already downloaded snapshot."""
    directory = private_archive_directory(directory)
    results = []
    for code in sorted(VERIFIED_TWD_CODES):
        try:
            snapshot = parse(raw, today, selected_code=code)
            status = archive(snapshot, directory, selected_code=code)
            session = date.fromisoformat(snapshot["date"])
            results.append(dict(code=code, status=status, date=snapshot["date"],
                                session_age_days=(today - session).days,
                                session_status=session_status(session, today),
                                csv_sha256=snapshot["source"]["csv_sha256"]))
        except (ValueError, OSError, csv.Error) as exc:
            results.append(dict(code=code, status="refused", error_type=type(exc).__name__))
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive-dir", required=True, help="Dossier privé, en dehors du dépôt.")
    selection = parser.add_mutually_exclusive_group()
    selection.add_argument("--code", choices=sorted(EXPLICIT_TWD_CODES))
    selection.add_argument("--all-pilots", action="store_true", help="Deux pilotes, une seule requête.")
    args = parser.parse_args()
    try:
        today = taipei_today()
        if args.all_pilots:
            results = collect_pilots(args.archive_dir, today)
            refused = sum(item["status"] == "refused" for item in results)
            status = "refused" if refused == len(results) else "partial" if refused else "ok"
            print(json.dumps(dict(status=status, pilots=results)))
            if refused:
                parser.exit(2)
            return
        # argparse on Python 3.12 can ignore an explicit value equal to its default
        # when checking a mutually exclusive group. Apply the default only after parsing.
        code = args.code if args.code is not None else "2330"
        directory = private_archive_directory(args.archive_dir)
        snapshot = parse(fetch(), today, selected_code=code)
        status = archive(snapshot, directory, selected_code=code)
    except (ValueError, OSError, csv.Error, urllib.error.URLError) as exc:
        parser.exit(2, f"TWSE : {exc}\n")
    session = date.fromisoformat(snapshot["date"])
    print(json.dumps(dict(status=status, date=snapshot["date"],
                          session_age_days=(today - session).days,
                          session_status=session_status(session, today),
                          quoted_instruments=len(snapshot["rows"]), missing_ohlc=snapshot["missing_ohlc"],
                          unverified_currency=snapshot["unverified_currency"],
                          csv_sha256=snapshot["source"]["csv_sha256"])))


if __name__ == "__main__":
    main()
