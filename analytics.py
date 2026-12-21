"""Deterministic technical indicators; no network or investment orders."""
import math
from datetime import date

def is_finite_number(value):
    """Accept JSON numbers, not booleans or coercible strings."""
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return False
    try:
        return math.isfinite(value)
    except OverflowError:
        return False

def finite(value):
    if not math.isfinite(value):
        raise ValueError("Calculation outside finite numeric range")
    return value

def validate(bars):
    if not bars:
        raise ValueError("No price history")
    previous = ""
    for b in bars:
        day = b["date"]
        if not isinstance(day, str) or day <= previous:
            raise ValueError("Dates must be unique and ascending")
        if len(day) != 10 or date.fromisoformat(day).isoformat() != day:
            raise ValueError("Expected a valid ISO session date (YYYY-MM-DD)")
        previous = day
        o,h,l,c = (b[k] for k in ("open","high","low","close"))
        if not all(is_finite_number(x) and x > 0 for x in (o,h,l,c)) or l > min(o,c) or h < max(o,c):
            raise ValueError("Invalid OHLC")
    return bars

def indicators(bars, period=14):
    validate(bars)
    if isinstance(period, bool) or not isinstance(period, int) or period < 2 or len(bars) < period+1:
        raise ValueError("Insufficient history")
    closes = [b["close"] for b in bars]
    tr = [max(b["high"]-b["low"],abs(b["high"]-p["close"]),abs(b["low"]-p["close"])) for p,b in zip(bars,bars[1:])]
    changes = [b-a for a,b in zip(closes,closes[1:])]
    def wilder(values):
        x = finite(sum(values[:period])/period)
        for v in values[period:]:
            x = finite((x*(period-1)+v)/period)
        return x
    gain = wilder([max(0,x) for x in changes])
    loss = wilder([max(0,-x) for x in changes])
    rsi = 50 if gain == loss == 0 else 100 if loss == 0 else 100-100/(1+gain/loss)
    return {"as_of":bars[-1]["date"],"close":closes[-1],"atr":wilder(tr),"rsi":rsi,
            "sma20":finite(sum(closes[-20:])/20) if len(closes)>=20 else None,
            "sma50":finite(sum(closes[-50:])/50) if len(closes)>=50 else None,
            "sma200":finite(sum(closes[-200:])/200) if len(closes)>=200 else None}

def long_plan(entry, stop, targets, capital, risk_fraction):
    if not all(is_finite_number(x) for x in [entry,stop,capital,risk_fraction,*targets]) or not (0<stop<entry and capital>0 and 0<risk_fraction<=1 and targets and all(t>entry for t in targets)):
        raise ValueError("Invalid long plan")
    risk = entry-stop
    return {"risk_per_unit":risk,"reward_risk":[finite((t-entry)/risk) for t in targets],
            "max_units":min(math.floor(finite(capital*risk_fraction/risk)),math.floor(finite(capital/entry))),
            "limitations":"Excludes fees, slippage and gaps; stop execution not guaranteed"}
