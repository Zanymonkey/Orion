"""Merge explicitly selected private TWSE JSON histories without network."""
import argparse
from datetime import date
import json
import math
from pathlib import Path
import re

from collect_twse import ARCHIVE_PREFIX, FIRST_LICENSED_SESSION, taipei_today
from export_twse_history import MAX_SESSIONS, SOURCE, history, unique_object
from import_ohlc_csv import MAX_BYTES, REPO, write_private_output

MAX_INPUTS = 16
FIELDS = ("open", "high", "low", "close")
HINTS = ("unknown", "not_compared", "unflagged_numeric")


def private_input(value):
    requested = Path(value).expanduser()
    if requested.is_symlink():
        raise ValueError("Lien symbolique refusé.")
    path = requested.resolve(strict=True)
    if (not path.is_file() or REPO in path.parents
            or any((p / ".git").exists() for p in path.parents)):
        raise ValueError("Fichier privé régulier hors Git requis.")
    return path


def read_history(path, code, today):
    with path.open("rb") as stream:
        raw = stream.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise ValueError("Historique trop volumineux.")
    obj = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_object)
    if (not isinstance(obj, dict)
            or set(obj) != {"symbol", "currency", "source", "adjusted", "bars"}
            or obj["symbol"] != f"XTAI:{code}" or obj["currency"] != "TWD"
            or obj["source"] != SOURCE or obj["adjusted"] is not False
            or not isinstance(obj["bars"], list)
            or not 15 <= len(obj["bars"]) <= MAX_SESSIONS):
        raise ValueError("Contrat TWSE descriptif incompatible.")
    previous = ""
    for row in obj["bars"]:
        if (not isinstance(row, dict)
                or set(row) != {"date", *FIELDS, "csv_sha256", "comparison_hint"}):
            raise ValueError("Séance incompatible.")
        day = row["date"]
        if (not isinstance(day, str) or not re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", day)
                or not FIRST_LICENSED_SESSION <= date.fromisoformat(day) <= today
                or day <= previous):
            raise ValueError("Séance hors période, répétée ou non triée.")
        previous = day
        digest = row["csv_sha256"]
        if (not isinstance(digest, str) or not re.fullmatch(r"[0-9a-f]{64}", digest)
                or row["comparison_hint"] not in HINTS):
            raise ValueError("Provenance incompatible.")
        values = [row[field] for field in FIELDS]
        if not all(type(v) in (int, float) and math.isfinite(v) and v > 0 for v in values):
            raise ValueError("Prix invalide.")
        if any(float(v) != v for v in values):
            raise ValueError("Prix hors précision représentable sur Android.")
        opening, high, low, close = values
        if not low <= min(opening, close) <= max(opening, close) <= high:
            raise ValueError("OHLC incohérent.")
        # Canonicalize numbers so 10 and 10.0 from the two writers agree.
        yield dict(date=day, **dict(zip(FIELDS, map(float, values))),
                   csv_sha256=digest, comparison_hint=row["comparison_hint"])


def merge(inputs, code, today, archive_dir=None):
    count = len(inputs) + (archive_dir is not None)
    if code not in ARCHIVE_PREFIX or not 2 <= count <= MAX_INPUTS:
        raise ValueError("Deux à seize sources du même pilote requises.")
    paths = [private_input(p) for p in inputs]
    if len(set(paths)) != len(paths):
        raise ValueError("Fichier répété.")
    bars = {}
    sources = [read_history(path, code, today) for path in paths]
    if archive_dir is not None:
        # A partial archive can supplement an already validated history; it
        # never becomes a standalone import with fewer than 15 sessions.
        sources.append(history(archive_dir, today, selected_code=code,
                               minimum_sessions=1)["bars"])
    for rows in sources:
        for row in rows:
            # Both archive snapshots and JSON exports use the same binary64 form.
            row = dict(row, **{field: float(row[field]) for field in FIELDS})
            day = row["date"]
            if day in bars and bars[day] != row:
                raise ValueError("Séance conflictuelle ; aucune révision automatique.")
            bars[day] = row
            if len(bars) > MAX_SESSIONS:
                raise ValueError("Plus de 2 000 séances distinctes.")
    if len(bars) < 15:
        raise ValueError("Au moins 15 séances distinctes requises en sortie.")
    return dict(symbol=f"XTAI:{code}", currency="TWD", source=SOURCE,
                adjusted=False, bars=[bars[day] for day in sorted(bars)])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--code", required=True, choices=sorted(ARCHIVE_PREFIX))
    parser.add_argument("--input", action="append", required=True,
                        help="JSON privé Android/Python, option répétée")
    parser.add_argument("--archive-dir", help="Dossier privé de séances v3, même incomplet")
    parser.add_argument("--output", required=True, help="Nouveau chemin privé distinct des entrées")
    args = parser.parse_args()
    try:
        output = Path(args.output).expanduser()
        if output.resolve() in [private_input(p) for p in args.input]:
            raise ValueError("La sortie doit être distincte des entrées.")
        if args.archive_dir is not None:
            directory = Path(args.archive_dir).expanduser().resolve(strict=True)
            if output.resolve() == directory or directory in output.resolve().parents:
                raise ValueError("Sortie hors du dossier d’archives requise.")
        if output.name.startswith(tuple(ARCHIVE_PREFIX.values())):
            raise ValueError("Nom d’archive de collecte réservé.")
        data = merge(args.input, args.code, taipei_today(), archive_dir=args.archive_dir)
        payload = (json.dumps(data, ensure_ascii=False, allow_nan=False,
                              separators=(",", ":")) + "\n").encode("utf-8")
        if len(payload) > MAX_BYTES:
            raise ValueError("Sortie trop volumineuse.")
        write_private_output(output, payload)
    except (ValueError, OSError, RuntimeError, OverflowError) as exc:
        # Never disclose paths, prices or JSON values to logs.
        parser.exit(2, f"Fusion refusée : {type(exc).__name__}\n")


if __name__ == "__main__":
    main()
