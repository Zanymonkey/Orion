"""Generate an explicitly synthetic registry via the actual private exporter.

All names and prices are invented. The output is only a CI test input.
"""
from datetime import date
import csv
import io
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
import asset_registry


def create(output):
    rows = [("0050", "測試基金"), ("2317", "Fixture synthétique Beta"),
            ("2330", "Fixture synthétique Alpha")]
    rows.extend((str(4000 + i), "Fixture synthétique " + str(i)) for i in range(1398))
    stream = io.StringIO(newline="")
    writer = csv.writer(stream)
    writer.writerow(asset_registry.collect_twse.HEADER)
    for code, name in rows:
        writer.writerow(["1151217", code, name, "1", "2", "10", "20", "9", "15", "1", "2"])
    raw = stream.getvalue().encode("utf-8")
    target = asset_registry.private_output(output)
    count = asset_registry.write_twse_snapshot(output, target, raw, date(2026, 12, 18))
    if count != 1401:
        raise AssertionError("Unexpected synthetic registry size")
    print("Synthetic TWSE registry: 1401 identities, no market data")


if __name__ == "__main__":
    create(Path(sys.argv[1]))
