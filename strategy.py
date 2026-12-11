from analytics import indicators, long_plan

def candidate(bars, capital, risk_fraction):
    if len(bars)<60:
        return {"status":"insufficient_history"}
    m=indicators(bars)
    close=m["close"]
    atr=m["atr"]
    prior=bars[-61:-1]
    support=min(b["low"] for b in prior)
    resistance=max(b["high"] for b in prior)
    base={"as_of":m["as_of"],"indicators":m,"support":support,"resistance":resistance,
          "method":"Experimental 60-session range; technical only; not validated"}
    if atr<=0 or m["sma20"]<=m["sma50"] or close<=support or close>=resistance:
        return dict(base,status="no_candidate")
    entry=close
    stop=min(support,entry-2*atr)
    if stop<=0 or (resistance-entry)/(entry-stop)<2:
        return dict(base,status="no_candidate",reason="Insufficient reward/risk to observed resistance")
    risk=entry-stop
    targets=[entry+2*risk,resistance]
    return dict(base,status="technical_candidate",entry=entry,stop=stop,targets=targets,
                sizing=long_plan(entry,stop,targets,capital,risk_fraction),
                limitations=["No fundamental validation","No freshness or corporate-action verification","No backtest","No execution guarantee"])
