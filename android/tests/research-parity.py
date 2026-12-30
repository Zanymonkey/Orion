"""Compare Android results to the Python reference on deterministic test inputs."""
import math
from pathlib import Path
import subprocess
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
from analytics import indicators
from backtest import backtest, metrics
from strategy import candidate
import test_backtest


def android_results(bars, fee):
    keys = ("date", "open", "high", "low", "close")
    data = "\n".join(",".join(str(bar[key]) for key in keys) for bar in bars)
    return subprocess.run(
        ["java", "-cp", CLASS_PATH, "org.orion.radar.PriceResearchCheck", str(fee)],
        input=data, text=True, capture_output=True, check=True,
    ).stdout.splitlines()


def expected_closed_trades(trades):
    """Independent oracle based only on the reference engine's closed trades."""
    pnl = [trade["pnl"] for trade in trades]
    wins = [value for value in pnl if value > 0]
    losses = [value for value in pnl if value < 0]
    gains = math.fsum(wins)
    loss_amount = -math.fsum(losses)
    return (len(wins), len(losses), len(pnl) - len(wins) - len(losses),
            math.fsum(pnl), len(wins) / len(pnl) if pnl else None,
            gains / loss_amount if loss_amount else None)


class ResearchParity(unittest.TestCase):
    def assert_numbers(self, actual, expected):
        self.assertEqual(len(actual), len(expected))
        for value, reference in zip(actual, expected):
            if reference is None:
                self.assertTrue(math.isnan(float(value)))
            else:
                self.assertTrue(
                    math.isclose(float(value), reference, rel_tol=1e-10, abs_tol=1e-12),
                    (value, reference),
                )

    def compare(self, bars, fee=.001):
        indicator_line, plan, *lines = android_results(bars, fee)
        reference = indicators(bars)
        self.assert_numbers(indicator_line.split(","), [
            reference[k] for k in ("atr", "rsi", "sma20", "sma50", "sma200")
        ])
        setup = candidate(bars, 10_000, .01)
        if setup["status"] == "technical_candidate":
            self.assert_numbers(plan.split(","), [setup["entry"], setup["stop"], *setup["targets"]])
        else:
            self.assertEqual(plan, "-")
        if len(bars) < 62:
            self.assertEqual(lines, [])
            return
        expected = backtest(bars, fee=fee)
        stats, risk, equity_line, closed_summary, final_mark, *trades = lines
        self.assert_numbers(equity_line.split(","), expected["equity"])
        reference_risk = metrics(expected["equity"], periods_per_year=1)
        risk_values = risk.split(",")
        self.assertEqual(len(risk_values), 4)
        equity = expected["equity"]
        returns = [b / a - 1 for a, b in zip(equity, equity[1:])]
        downside = math.sqrt(math.fsum(min(value, 0) ** 2 for value in returns) / len(returns))
        self.assert_numbers(risk_values[3:], [downside])
        for actual, key in zip(risk_values[:3], ("annualized_volatility", "sharpe", "sortino")):
            reference_value = reference_risk[key]
            if reference_value is None:
                self.assertEqual(actual, "null")
            else:
                self.assert_numbers([actual], [reference_value])
        performance, benchmark, drawdown, open_position, observations = stats.split(",")
        self.assert_numbers([performance, benchmark, drawdown], [
            expected[k] for k in ("return_fraction", "benchmark_fraction", "max_drawdown")
        ])
        self.assertEqual(open_position, str(expected["open_position"]).lower())
        self.assertEqual(int(observations), expected["observations"])
        closed_values = closed_summary.split(",")
        closed_reference = expected_closed_trades(expected["trades"])
        self.assertEqual(len(closed_values), len(closed_reference))
        self.assertEqual(tuple(map(int, closed_values[:3])), closed_reference[:3])
        for actual, reference_value in zip(closed_values[3:], closed_reference[3:]):
            if reference_value is None:
                self.assertEqual(actual, "null")
            else:
                self.assert_numbers([actual], [reference_value])
        mark = expected["final_trade"]
        if mark is None:
            self.assertEqual(final_mark, "-")
        else:
            opened, marked, *values = final_mark.split(",")
            self.assertEqual((opened, marked), (mark["opened"], mark["marked"]))
            self.assertEqual(float(values[0]), mark["units"])
            self.assert_numbers(values, [mark[key] for key in
                                ("units", "entry", "stop", "target", "last_close", "net_value", "net_pnl")])
        self.assertEqual(len(trades), len(expected["trades"]))
        for actual, trade in zip(trades, expected["trades"]):
            opened, closed, pnl, units, entry, exit_price, reason = actual.split(",")
            self.assertEqual((opened, closed), (trade["opened"], trade["closed"]))
            self.assertEqual(reason, trade["reason"])
            self.assertEqual(float(units), trade["units"])
            self.assert_numbers([pnl, entry, exit_price], [trade["pnl"], trade["entry"], trade["exit"]])

    def test_short_flat_and_candidate(self):
        fixture = test_backtest.BacktestTests()
        for bars in (fixture.bars()[:15], fixture.bars(), fixture.scenario()[:60]):
            with self.subTest(sessions=len(bars)):
                self.compare(bars)

    def test_stop_first_gap_and_targets(self):
        for first, last in (
            ((105.9, 125, 98, 110), (110, 111, 109, 110)),
            ((105.9, 125, 105, 120), (120, 121, 119, 120)),
            ((105.9, 107, 104, 106), (90, 92, 89, 91)),
            ((105.9, 107, 104, 106), (130, 131, 129, 130)),
            ((105.9, 107, 104, 106), (106, 107, 105, 106)),
        ):
            with self.subTest(first=first, last=last):
                bars = test_backtest.BacktestTests().scenario()
                for bar, values in zip(bars[-2:], (first, last)):
                    bar.update(zip(("open", "high", "low", "close"), values))
                self.compare(bars)
                self.compare(bars, fee=0)

    def test_gross_risk_budget_before_fees(self):
        bars = test_backtest.BacktestTests().gross_risk_fixture()
        self.compare(bars, fee=0)
        self.compare(bars)
        for fee, expected in ((0, -100), (.001, -104.06)):
            _, _, _, _, _, _, final_mark, trade = android_results(bars, fee)
            self.assertEqual(final_mark, "-")
            self.assert_numbers([trade.split(",")[2]], [expected])

    def test_long_series_with_sma200(self):
        from datetime import date, timedelta
        bars = []
        for i in range(240):
            close = 100 + (i % 40) * .125 + (i // 40) * .5
            bars.append(dict(date=str(date(2025, 1, 1) + timedelta(days=i)),
                             open=close, high=close + 1, low=close - 1, close=close))
        for fee in (0, .001):
            with self.subTest(fee=fee):
                self.compare(bars, fee)

    def test_invalid_calendar_and_ohlc(self):
        for invalid in ({"date": "2025-02-30"}, {"low": 1000}, {"date": "2025-01-01"}):
            with self.subTest(invalid=invalid):
                bars = test_backtest.BacktestTests().bars()
                bars[1].update(invalid)
                with self.assertRaises(subprocess.CalledProcessError):
                    android_results(bars, .001)


if __name__ == "__main__":
    CLASS_PATH = sys.argv.pop(1)
    unittest.main()
