"""Convert a locally authorized, single-instrument daily OHLC CSV to ORION JSON."""
import argparse
import csv
from datetime import date, datetime, timezone
import io
import json
import math
import os
import pathlib
import re
import sys
import tempfile
import unicodedata

MAX_BYTES = 5_000_000
MAX_BARS = 20_000
FIELDS = ("date", "open", "high", "low", "close")
# Match the native Android CSV price grammar before binary-float conversion.
DECIMAL = re.compile(r"[0-9]+(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?")
REPO = pathlib.Path(__file__).resolve().parent


def convert(raw, *, symbol, currency, source, adjusted=False, declared_raw=False, delimiter=",", today=None):
    if adjusted and declared_raw:
        raise ValueError("Base de prix contradictoire.")
    if len(raw) > MAX_BYTES:
        raise ValueError("CSV supérieur à 5 Mo.")
    for value, limit in ((symbol, 100), (source, 500)):
        if not value.strip() or len(value.encode("utf-16-le")) // 2 > limit or any(
            unicodedata.category(c) == "Cc" for c in value
        ):
            raise ValueError("Symbole ou provenance invalide.")
    if not re.fullmatch(r"[A-Z]{3}", currency):
        raise ValueError("Devise attendue : code à trois lettres majuscules.")
    # Same narrow currency restriction as Android HistorySelection; never infer identity.
    if symbol.strip().upper() in ("XTAI:2330", "XTAI:2317", "XTAI:2454") and currency != "TWD":
        raise ValueError("Devise incompatible avec la cotation connue : TWD requis.")
    rows = csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""),
                      delimiter=delimiter, strict=True)
    header = tuple(cell.strip().lower() for cell in next(rows, ()))
    if header not in (FIELDS, (*FIELDS, "volume")):
        raise ValueError("En-tête attendu : date,open,high,low,close[,volume].")
    bars = {}
    today = today or datetime.now(timezone.utc).date()
    for row in rows:
        if not row:
            continue
        if len(row) != len(header):
            raise ValueError(f"Ligne {rows.line_num} : nombre de champs invalide.")
        day = row[0].strip()
        if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", day, flags=re.ASCII):
            raise ValueError(f"Ligne {rows.line_num} : date ISO attendue.")
        try:
            session = date.fromisoformat(day)
        except ValueError as exc:
            raise ValueError(f"Ligne {rows.line_num} : date invalide.") from exc
        if session > today or day in bars:
            raise ValueError(f"Ligne {rows.line_num} : date future ou en double.")
        cells = [cell.strip() for cell in row[1:5]]
        if any(len(cell) > 40 or DECIMAL.fullmatch(cell) is None for cell in cells):
            raise ValueError(f"Ligne {rows.line_num} : prix invalide.")
        try:
            opening, high, low, close = prices = [float(cell) for cell in cells]
        except ValueError as exc:
            raise ValueError(f"Ligne {rows.line_num} : prix invalide.") from exc
        if not all(math.isfinite(p) and p > 0 for p in prices) or not (
            low <= min(opening, close) <= max(opening, close) <= high
        ):
            raise ValueError(f"Ligne {rows.line_num} : prix OHLC incohérents.")
        bars[day] = dict(zip(FIELDS, (day, *prices)))
        if len(bars) > MAX_BARS:
            raise ValueError("Plus de 20 000 séances.")
    if len(bars) < 15:
        raise ValueError("Au moins 15 séances sont nécessaires pour l’import Android.")
    result = dict(symbol=symbol.strip(), currency=currency, source=source.strip(),
                  adjusted=adjusted, bars=[bars[key] for key in sorted(bars)])
    if declared_raw:
        result["price_basis"] = "raw"
    return result


def write_private_output(value, payload):
    """Replace a private export only after successful conversion and complete write."""
    requested = pathlib.Path(value).expanduser()
    if requested.is_symlink():
        raise ValueError("La sortie ne doit pas être un lien symbolique.")
    path = requested.resolve()
    if path == REPO or REPO in path.parents or any((p / ".git").exists() for p in path.parents):
        raise ValueError("La sortie doit rester hors des dépôts Git.")
    if path.exists() and not path.is_file():
        raise ValueError("La sortie doit être un fichier régulier.")
    temporary = None
    try:
        with tempfile.NamedTemporaryFile(mode="wb", dir=path.parent, delete=False) as handle:
            temporary = pathlib.Path(handle.name)
            handle.write(payload)
            handle.flush()
            os.fsync(handle.fileno())
        temporary.replace(path)
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--symbol", required=True, help="Identifiant vérifié, idéalement PLACE:TICKER")
    parser.add_argument("--currency", required=True)
    parser.add_argument("--source", required=True, help="Provenance du fichier ; aucun identifiant privé")
    basis = parser.add_mutually_exclusive_group()
    basis.add_argument("--adjusted", action="store_true",
                       help="Uniquement si le fournisseur documente l’ajustement des quatre prix.")
    basis.add_argument("--raw", dest="declared_raw", action="store_true",
                       help="Uniquement si le fournisseur documente une clôture brute non ajustée.")
    parser.add_argument("--delimiter", choices=(",", ";"), default=",")
    parser.add_argument("--output", help="Fichier JSON privé hors Git ; remplacement atomique après validation")
    args = parser.parse_args()
    output = vars(args).pop("output")
    try:
        converted = convert(sys.stdin.buffer.read(MAX_BYTES + 1), **vars(args))
        payload = json.dumps(converted, ensure_ascii=False, allow_nan=False, separators=(",", ":")).encode("utf-8") + b"\n"
        if len(payload) > MAX_BYTES:
            raise ValueError("JSON résultant supérieur à 5 Mo.")
    except (ValueError, csv.Error, OSError) as exc:
        parser.exit(2, f"Import refusé : {exc}\n")
    if output is None:
        sys.stdout.buffer.write(payload)
    else:
        try:
            write_private_output(output, payload)
        except (ValueError, OSError, RuntimeError) as exc:
            parser.exit(2, f"Écriture privée refusée : {type(exc).__name__}\n")


if __name__ == "__main__":
    main()
