"""Fetch real daily FX observations for validation; never publish raw data.
FRED series DEXUSEU: US dollars per euro. Daily reference observations,
not executable OHLC. Close-only proxy is deliberately not used to validate
intraday stop execution.
"""
import csv
import io
import json
import urllib.request
from backtest import metrics

def main():
    url="https://fred.stlouisfed.org/graph/fredgraph.csv?id=DEXUSEU&cosd=2010-01-01"
    req=urllib.request.Request(url,headers={"User-Agent":"ORION research validation"})
    with urllib.request.urlopen(req,timeout=30) as response:
        raw=response.read(5_000_001)
    if len(raw)>5_000_000:
        raise ValueError("Unexpected response size")
    rows=list(csv.DictReader(io.StringIO(raw.decode("utf-8-sig"))))
    values=[float(r["DEXUSEU"]) for r in rows if r.get("DEXUSEU") not in ("",".",None)]
    if len(values)<1000 or any(v<=0 for v in values):
        raise ValueError("Insufficient valid FX history")
    result=metrics([v/values[0]*10000 for v in values])
    print(json.dumps({"status":"real_close_series_validated","series":"DEXUSEU","observations":len(values),"limitations":"Reference FX rates only; not OHLC, no trading strategy validation"}))
    assert result["observations"]==len(values)-1

if __name__=="__main__":
    main()
