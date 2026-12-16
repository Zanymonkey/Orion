from analytics import validate, finite
from strategy import candidate

def backtest(bars, capital=10000, risk_fraction=.01, fee=.001):
    validate(bars)
    if len(bars)<62 or finite(capital)<=0 or not 0<risk_fraction<=1 or not 0<=fee<.1:
        raise ValueError("Invalid backtest parameters")
    cash=capital
    position=None
    trades=[]
    equity=[capital]
    for i in range(60,len(bars)):
        b=bars[i]
        if position is None:
            plan=candidate(bars[:i],cash,risk_fraction)
            if plan["status"]=="technical_candidate":
                entry=b["open"]
                stop=plan["stop"]
                target=plan["targets"][0]
                if stop<entry<target and (target-entry)/(entry-stop)>=2:
                    units=min(int(finite(cash*risk_fraction/(entry-stop))),int(finite(cash/(entry*(1+fee)))))
                    if units:
                        cost=finite(units*entry*(1+fee))
                        cash-=cost
                        position=(units,entry,stop,target,cost,b["date"])
        if position:
            units,entry,stop,target,cost,opened=position
            price=None
            if b["open"]<=stop: price=b["open"]
            elif b["open"]>=target: price=target
            elif b["low"]<=stop: price=stop
            elif b["high"]>=target: price=target
            if price is not None:
                proceeds=finite(units*price*(1-fee))
                cash=finite(cash+proceeds)
                trades.append(dict(opened=opened,closed=b["date"],pnl=proceeds-cost))
                position=None
        equity.append(finite(cash+(position[0]*b["close"]*(1-fee) if position else 0)))
    peak=capital
    drawdown=0
    for v in equity:
        peak=max(peak,v)
        drawdown=max(drawdown,1-v/peak)
    return dict(return_fraction=finite(equity[-1]/capital-1),max_drawdown=finite(drawdown),trades=trades,
                benchmark_fraction=finite(bars[-1]["close"]/bars[60]["open"]*(1-fee)/(1+fee)-1),
                open_position=position is not None,observations=len(bars)-60, equity=equity,
                limitations="Single asset, fixed fees, no spread or liquidity model, conservative stop-first intraday ordering")

def metrics(equity, periods_per_year=252, annual_risk_free=0):
    import math
    import statistics
    if len(equity)<3 or any(not math.isfinite(x) or x<=0 for x in equity) or periods_per_year<=0 or annual_risk_free<=-1:
        raise ValueError("Invalid equity history")
    returns=[b/a-1 for a,b in zip(equity,equity[1:])]
    rf=(1+annual_risk_free)**(1/periods_per_year)-1
    excess=[x-rf for x in returns]
    vol=statistics.stdev(returns)
    downside=math.sqrt(sum(min(x,0)**2 for x in excess)/len(excess))
    return dict(annualized_return=(equity[-1]/equity[0])**(periods_per_year/len(returns))-1,
                annualized_volatility=vol*math.sqrt(periods_per_year),
                sharpe=statistics.mean(excess)/vol*math.sqrt(periods_per_year) if vol else None,
                sortino=statistics.mean(excess)/downside*math.sqrt(periods_per_year) if downside else None,
                observations=len(returns), annual_risk_free=annual_risk_free)
