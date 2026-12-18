"""Write explicitly synthetic TWSE v3 fixtures for the exporter integration test."""
from datetime import date
import json
from pathlib import Path
import sys

# Fifteen rows, one deliberate gap at 2021-01-11; no actual market data.
DAYS = (4, 5, 6, 7, 8, 12, 13, 14, 15, 18, 19, 20, 21, 22, 25)


def create(folder, code="2330"):
    if code not in ("2330", "2317", "2454"):
        raise ValueError("Unsupported synthetic pilot code")
    prefix = {"2330": "twse-v3-", "2317": "twse-2317-v3-", "2454": "twse-2454-v3-"}[code]
    folder.mkdir()
    for i, day in enumerate(DAYS):
        session = date(2021, 1, day).isoformat()
        close = {"2330": 111, "2317": 211, "2454": 311}[code] + i
        document = {
            "fixture": "SYNTHETIC AND NOT MARKET DATA",
            "schema": "orion.twse.session.v3",
            "date": session,
            "currency": "TWD",
            "adjusted": False,
            "source": {
                "dataset": "https://data.gov.tw/en/datasets/11549",
                "csv": "https://www.twse.com.tw/exchangeReport/STOCK_DAY_ALL?response=open_data",
                "license": "Open Government Data License, version 1.0",
                "csv_sha256": "0" * 64,
            },
            "rows": [{
                "symbol": f"XTAI:{code}",
                "open": close - 1,
                "high": close + 2,
                "low": close - 2,
                "close": close,
                "comparison_hint": "not_compared" if i == 14 else "unknown",
            }],
        }
        (folder / f"{prefix}{session}.json").write_text(json.dumps(document), encoding="utf-8")


if __name__ == "__main__":
    create(Path(sys.argv[1]), *sys.argv[2:])
