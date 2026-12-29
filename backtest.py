from analytics import validate, finite, is_finite_number
from strategy import candidate

def backtest(bars, capital=10000, risk_fraction=.01, fee=.001):
    validate(bars)
    if (len(bars)<62 or not all(is_finite_number(x) for x in (capital, risk_fraction, fee))
            or capital<=0 or not 0<risk_fraction<=1 or not 0<=fee<.1):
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
                    if not 0 <= units <= 9_007_199_254_740_991:
                        raise ValueError("Simulated quantity outside exact whole-unit range")
                    if units:
                        cost=finite(units*entry*(1+fee))
                        cash-=cost
                        position=(units,entry,stop,target,cost,b["date"])
        if position:
            units,entry,stop,target,cost,opened=position
            price=None
            if b["open"]<=stop: price,reason=b["open"],"STOP_GAP"
            elif b["open"]>=target: price,reason=target,"TARGET_GAP"
            elif b["low"]<=stop: price,reason=stop,"STOP"
            elif b["high"]>=target: price,reason=target,"TARGET"
            if price is not None:
                proceeds=finite(units*price*(1-fee))
                cash=finite(cash+proceeds)
                trades.append(dict(opened=opened,closed=b["date"],pnl=proceeds-cost,
                                   units=units,entry=entry,exit=price,reason=reason))
                position=None
        equity.append(finite(cash+(position[0]*b["close"]*(1-fee) if position else 0)))
    peak=capital
    drawdown=0
    for v in equity:
        peak=max(peak,v)
        drawdown=max(drawdown,1-v/peak)
    final_trade=None
    if position is not None:
        units,entry,stop,target,cost,opened=position
        last=bars[-1]
        net_value=finite(units*last["close"]*(1-fee))
        final_trade=dict(opened=opened,marked=last["date"],units=units,entry=entry,
                         stop=stop,target=target,last_close=last["close"],
                         net_value=net_value,net_pnl=finite(net_value-cost))
    return dict(return_fraction=finite(equity[-1]/capital-1),max_drawdown=finite(drawdown),trades=trades,
                benchmark_fraction=finite(bars[-1]["close"]/bars[60]["open"]*(1-fee)/(1+fee)-1),
                open_position=position is not None,final_trade=final_trade,observations=len(bars)-60, equity=equity,
                limitations="Single asset, fixed fees, no spread or liquidity model, conservative stop-first intraday ordering")

def metrics(equity, periods_per_year=252, annual_risk_free=0):
    import math
    import statistics
    if (len(equity) < 3 or any(not is_finite_number(x) or x <= 0 for x in equity)
            or not is_finite_number(periods_per_year) or periods_per_year <= 0
            or not is_finite_number(annual_risk_free) or annual_risk_free <= -1):
        raise ValueError("Invalid equity history")
    try:
        returns = [finite(b / a - 1) for a, b in zip(equity, equity[1:])]
        rf = finite((1 + annual_risk_free) ** (1 / periods_per_year) - 1)
        excess = [finite(x - rf) for x in returns]
        vol = finite(statistics.stdev(returns))
        downside = finite(math.sqrt(sum(min(x, 0) ** 2 for x in excess) / len(excess)))
        scale = math.sqrt(periods_per_year)
        ratio = finite(equity[-1] / equity[0])
        return dict(annualized_return=finite(ratio ** (periods_per_year / len(returns)) - 1),
                    annualized_volatility=finite(vol * scale),
                    sharpe=finite(statistics.mean(excess) / vol * scale) if vol else None,
                    sortino=finite(statistics.mean(excess) / downside * scale) if downside else None,
                    observations=len(returns), annual_risk_free=annual_risk_free)
    except OverflowError as exc:
        raise ValueError("Calculation outside finite numeric range") from exc
