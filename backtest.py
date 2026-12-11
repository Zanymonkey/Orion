from analytics import validate
from strategy import candidate

def backtest(bars, capital=10000, risk_fraction=.01, fee=.001):
    validate(bars)
    if len(bars)<62 or capital<=0 or not 0<risk_fraction<=1 or not 0<=fee<.1:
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
                    units=min(int(cash*risk_fraction/(entry-stop)),int(cash/(entry*(1+fee))))
                    if units:
                        cost=units*entry*(1+fee)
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
                proceeds=units*price*(1-fee)
                cash+=proceeds
                trades.append(dict(opened=opened,closed=b["date"],pnl=proceeds-cost))
                position=None
        equity.append(cash+(position[0]*b["close"]*(1-fee) if position else 0))
    peak=capital
    drawdown=0
    for v in equity:
        peak=max(peak,v)
        drawdown=max(drawdown,1-v/peak)
    return dict(return_fraction=equity[-1]/capital-1,max_drawdown=drawdown,trades=trades,
                benchmark_fraction=bars[-1]["close"]/bars[60]["open"]*(1-fee)/(1+fee)-1,
                open_position=position is not None,observations=len(bars)-60,
                limitations="Single asset, fixed fees, no spread or liquidity model, conservative stop-first intraday ordering")
