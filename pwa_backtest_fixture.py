"""Synthetic parity fixtures for the PWA backtest; no market data."""
import json
from backtest import backtest
from test_backtest import BacktestTests

def main():
    t = BacktestTests()
    cases = {"flat": t.bars(), "gross_risk": t.gross_risk_fixture()}
    changes = {
        "stop_first": ((105.9, 125, 98, 110), (110, 111, 109, 110)),
        "target": ((105.9, 125, 105, 120), (120, 121, 119, 120)),
        "gap_stop": ((105.9, 107, 104, 106), (90, 92, 89, 91)),
        "gap_target": ((105.9, 107, 104, 106), (130, 131, 129, 130)),
        "open_end": ((105.9, 107, 104, 106), (106, 107, 104, 106)),
    }
    for name, updates in changes.items():
        bars = t.scenario()
        for b, vals in zip(bars[60:], updates):
            b.update(zip(("open", "high", "low", "close"), vals))
        cases[name] = bars
    print(json.dumps([{"name": name, "bars": bars, "expected": backtest(bars)}
                      for name, bars in cases.items()], allow_nan=False))

if __name__ == "__main__":
    main()
