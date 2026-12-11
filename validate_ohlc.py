"""Ephemeral BTC-USD daily candle validation; no raw data publication.
Coinbase Exchange public candles endpoint, max 300 candles per request.
Provider terms must be reviewed before production ingestion.
"""
import json
import urllib.request
from datetime import datetime, timezone, timedelta
from urllib.parse import urlencode
from backtest import backtest, metrics

def validate_asset(asset):
    end=datetime.now(timezone.utc).replace(hour=0,minute=0,second=0,microsecond=0)
    start=end-timedelta(days=290)
    url="https://api.exchange.coinbase.com/products/"+asset+"/candles?"+urlencode({"granularity":86400,"start":start.isoformat(),"end":end.isoformat()})
    req=urllib.request.Request(url,headers={"User-Agent":"ORION research validation","Accept":"application/json"})
    with urllib.request.urlopen(req,timeout=30) as response:
        raw=json.loads(response.read(2_000_000))
    bars=[dict(date=datetime.fromtimestamp(x[0],timezone.utc).date().isoformat(),low=x[1],high=x[2],open=x[3],close=x[4]) for x in sorted(raw) if start.timestamp()<=x[0]<end.timestamp()]
    if len(bars)<250:
        raise ValueError("Insufficient candles")
    dates=[datetime.fromisoformat(x["date"]) for x in bars]
    if any((b-a).days!=1 for a,b in zip(dates,dates[1:])):
        raise ValueError("Missing daily candles")
    result=backtest(bars)
    m=metrics(result["equity"],periods_per_year=365)
    assert m["observations"]==result["observations"]
    print(json.dumps({"status":"ohlc_backtest_executed","observations":len(bars),"asset":asset,"closed_trades":len(result["trades"]),"limitations":"One asset, short window, not out-of-sample validation"}))

if __name__=="__main__":
    for asset in ("BTC-USD","ETH-USD","SOL-USD"):
        validate_asset(asset)
