"""Convert local TWSE v3 snapshots to a read-only Android history (no network)."""
import argparse
from datetime import date
import json
import math
from pathlib import Path
import re

from import_ohlc_csv import REPO, write_private_output
from collect_twse import ARCHIVE_PREFIX, FIRST_LICENSED_SESSION, VERIFIED_TWD_CODES, taipei_today

MAX_SESSIONS = 2000
MAX_SNAPSHOT_BYTES = 16384
SOURCE = ("TWSE / FSC, jeu 11549 (2017), https://data.gov.tw/en/datasets/11549 ; "
          "Open Government Data License v1.0, https://data.gov.tw/license ; "
          "OHLC bruts non certifiés pour les seuils ; séances disponibles uniquement.")


def unique_object(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise ValueError("Clé JSON en double.")
        obj[key] = value
    return obj


def read_archive_bars(directory, today, selected_code="2330", *, allow_empty=False):
    """Read validated v3 snapshots, not a standalone Android history."""
    if selected_code not in ARCHIVE_PREFIX:
        raise ValueError("Cotation TWD non vérifiée.")
    prefix = ARCHIVE_PREFIX[selected_code]
    requested = Path(directory).expanduser()
    if requested.is_symlink():
        raise ValueError("Lien symbolique de dossier refusé.")
    directory = requested.resolve(strict=True)
    if (not directory.is_dir() or directory == REPO or REPO in directory.parents
            or any((p / ".git").exists() or (p / ".git").is_symlink()
                   for p in (directory, *directory.parents))):
        raise ValueError("Dossier d’archives privé hors Git requis.")
    bars = []
    for path in directory.glob(f"{prefix}*.json"):
        if len(bars) >= MAX_SESSIONS or path.is_symlink() or not path.is_file():
            raise ValueError("Archive non régulière ou plus de 2 000 séances.")
        with path.open("rb") as stream:
            raw = stream.read(MAX_SNAPSHOT_BYTES + 1)
        if len(raw) > MAX_SNAPSHOT_BYTES:
            raise ValueError("Archive trop volumineuse.")
        obj = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_object)
        if not isinstance(obj, dict):
            raise ValueError("Objet d’archive requis.")
        day = obj.get("date")
        if (not isinstance(day, str) or not re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", day)
                or path.name != f"{prefix}{day}.json" or date.fromisoformat(day) > today
                or date.fromisoformat(day) < FIRST_LICENSED_SESSION):
            raise ValueError("Séance invalide ou incompatible avec le nom de fichier.")
        source, rows = obj.get("source"), obj.get("rows")
        if (obj.get("schema") != "orion.twse.session.v3" or obj.get("currency") != "TWD"
                or obj.get("adjusted") is not False or not isinstance(source, dict)
                or source.get("dataset") != "https://data.gov.tw/en/datasets/11549"
                or source.get("csv") != "https://www.twse.com.tw/exchangeReport/STOCK_DAY_ALL?response=open_data"
                or source.get("license") != "Open Government Data License, version 1.0"
                or not isinstance(source.get("csv_sha256"), str)
                or not re.fullmatch(r"[0-9a-f]{64}", source["csv_sha256"])
                or not isinstance(rows, list) or len(rows) != 1 or not isinstance(rows[0], dict)):
            raise ValueError("Schéma ou provenance de l’archive incompatible.")
        row = rows[0]
        if row.get("symbol") != f"XTAI:{selected_code}" or row.get("comparison_hint") not in (
                "unknown", "not_compared", "unflagged_numeric"):
            raise ValueError("Titre ou marqueur de comparaison non reconnu.")
        values = [row.get(k) for k in ("open", "high", "low", "close")]
        if not all(type(v) in (int, float) and math.isfinite(v) and v > 0 for v in values):
            raise ValueError("Prix non numérique ou non positif.")
        if any(float(v) != v for v in values):
            raise ValueError("Prix hors précision représentable sur Android.")
        opening, high, low, close = values
        if not low <= min(opening, close) <= max(opening, close) <= high:
            raise ValueError("OHLC incohérent.")
        bars.append(dict(date=day, open=opening, high=high, low=low, close=close,
                         csv_sha256=source["csv_sha256"], comparison_hint=row["comparison_hint"]))
    if not bars and not allow_empty:
        raise ValueError("Au moins une séance v3 valide requise.")
    bars.sort(key=lambda bar: bar["date"])
    return bars


def history(directory, today, selected_code="2330"):
    bars = read_archive_bars(directory, today, selected_code)
    if len(bars) < 15:
        raise ValueError("Au moins 15 séances v3 distinctes requises.")
    # Deliberately omit price_basis: not safe for position association or adjusted strategies.
    return dict(symbol=f"XTAI:{selected_code}", currency="TWD", source=SOURCE, adjusted=False, bars=bars)


def inspect_archives(directory, today, codes):
    """Report export readiness without writing, networking or revealing prices."""
    reports = []
    for code in codes:
        try:
            bars = read_archive_bars(directory, today, selected_code=code, allow_empty=True)
            count = len(bars)
            reports.append(dict(code=code, status="ready" if count >= 15 else
                                "insufficient" if count else "empty",
                                sessions=count, sessions_missing=max(0, 15 - count),
                                first_date=bars[0]["date"] if count else None,
                                last_date=bars[-1]["date"] if count else None))
        except (ValueError, OSError, RuntimeError, OverflowError, RecursionError) as exc:
            # One invalid pilot must not hide the status of the other.
            reports.append(dict(code=code, status="refused", error_type=type(exc).__name__))
    return reports


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive-dir", required=True)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--output", help="JSON privé hors Git, distinct des archives")
    mode.add_argument("--inspect", action="store_true", help="Bilan local sans export ni cours")
    parser.add_argument("--code", choices=sorted(ARCHIVE_PREFIX))
    args = parser.parse_args()
    try:
        if args.inspect:
            codes = [args.code] if args.code else sorted(VERIFIED_TWD_CODES)
            reports = inspect_archives(args.archive_dir, taipei_today(), codes)
            print(json.dumps(dict(pilots=reports), ensure_ascii=False))
            if any(item["status"] == "refused" for item in reports):
                parser.exit(2)
            return
        requested_directory = Path(args.archive_dir).expanduser()
        if requested_directory.is_symlink():
            raise ValueError("Lien symbolique de dossier refusé.")
        directory = requested_directory.resolve(strict=True)
        output = Path(args.output).expanduser()
        resolved_output = output.resolve()
        if (resolved_output == directory or directory in resolved_output.parents
                or resolved_output.name.startswith(tuple(ARCHIVE_PREFIX.values()))):
            raise ValueError("Utiliser un fichier de sortie distinct, hors du dossier d’archives.")
        data = history(directory, taipei_today(), selected_code=args.code or "2330")
        payload = (json.dumps(data, ensure_ascii=False, allow_nan=False, separators=(",", ":")) + "\n").encode()
        write_private_output(output, payload)
    except (ValueError, OSError, RuntimeError, OverflowError) as exc:
        parser.exit(2, f"Export refusé : {type(exc).__name__}\n")


if __name__ == "__main__":
    main()
