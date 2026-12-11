import json
import os
import pathlib
import urllib.request
from datetime import datetime, timezone

URL = "https://www.sec.gov/files/company_tickers_exchange.json"

def transform(raw):
    fields = raw["fields"]
    required = ("cik", "name", "ticker", "exchange")
    if not all(k in fields for k in required):
        raise ValueError("Unexpected SEC schema")
    assets = []
    for row in raw["data"]:
        d = dict(zip(fields, row))
        if d["ticker"] and d["name"] and d["exchange"]:
            assets.append(dict(cik=int(d["cik"]), name=d["name"], ticker=d["ticker"], market=d["exchange"]))
    if not assets:
        raise ValueError("Empty registry")
    return assets

def main():
    contact = os.environ.get("SEC_CONTACT", "").strip()
    if not contact or "@" not in contact:
        raise SystemExit("SEC_CONTACT repository variable required for declared contact; no request sent")
    req = urllib.request.Request(URL, headers={"User-Agent": "ORION research " + contact, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=30) as response:
        raw = json.loads(response.read(20_000_001))
    assets = transform(raw)
    p = pathlib.Path("data/assets.json")
    p.parent.mkdir(exist_ok=True)
    tmp = p.with_suffix(".tmp")
    tmp.write_text(json.dumps({"source": URL, "updated_at": datetime.now(timezone.utc).isoformat(), "assets": assets}, ensure_ascii=False), encoding="utf-8")
    tmp.replace(p)

if __name__ == "__main__":
    main()
