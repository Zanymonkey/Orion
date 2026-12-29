import unittest
from datetime import date,timedelta
from backtest import backtest

class BacktestTests(unittest.TestCase):
    def bars(self):
        return [dict(date=str(date(2025,1,1)+timedelta(days=i)),open=100,high=101,low=99,close=100) for i in range(100)]
    def test_flat(self):
        r=backtest(self.bars())
        self.assertEqual(r["return_fraction"],0)
        self.assertEqual(r["max_drawdown"],0)
        self.assertEqual(r["trades"],[])
        self.assertIsNone(r["final_trade"])
        self.assertLess(r["benchmark_fraction"],0)
    def test_rejects_sorted_non_session_date(self):
        bars = self.bars()
        bars[1]["date"] = "2025-01-02T00:00:00"
        with self.assertRaises(ValueError):
            backtest(bars)

    def test_rejects_impossible_session_in_order(self):
        bars = self.bars()
        bars.insert(59, dict(bars[58], date="2025-02-29"))
        with self.assertRaises(ValueError):
            backtest(bars)

    def test_invalid_backtest_numeric_types(self):
        for key in ("capital", "risk_fraction", "fee"):
            for bad in (True, False, "1", None, 10**400):
                with self.subTest(key=key, bad=bad), self.assertRaises(ValueError):
                    backtest(self.bars(), **{key: bad})

    def test_short(self):
        with self.assertRaises(ValueError):
            backtest(self.bars()[:20])

    def scenario(self):
        b=self.bars()[:62]
        for i in range(60):
            c=100+i*.1
            b[i].update(open=c,high=c+1,low=c-1,close=c)
        b[0]["high"]=150
        return b
    def test_stop_first(self):
        b=self.scenario()
        b[60].update(open=105.9,high=125,low=98,close=110)
        b[61].update(open=110,high=111,low=109,close=110)
        r=backtest(b)
        self.assertEqual(len(r["trades"]),1)
        self.assertLess(r["trades"][0]["pnl"],0)
        self.assertGreater(r["max_drawdown"],0)
    def gross_risk_fixture(self):
        bars = self.scenario()
        bars[60].update(open=104,high=105,low=98,close=100)
        bars[61].update(open=200,high=201,low=199,close=200)
        return bars

    def test_gross_risk_budget_before_fees(self):
        bars = self.gross_risk_fixture()
        for fee, expected in ((0,-100),(.001,-104.06)):
            trades = backtest(bars, fee=fee)["trades"]
            self.assertEqual(len(trades),1)
            self.assertAlmostEqual(trades[0]["pnl"],expected)

    def test_rejects_inexact_whole_unit_quantity(self):
        bars = self.gross_risk_fixture()
        for b in bars:
            for field in ("open", "high", "low", "close"):
                b[field] *= 1e-20
        from strategy import candidate
        self.assertEqual(candidate(bars[:60], 10000, .01)["status"], "technical_candidate")
        with self.assertRaisesRegex(ValueError, "exact whole-unit range"):
            backtest(bars)

    def test_target_and_fees(self):
        b=self.scenario()
        b[60].update(open=105.9,high=125,low=105,close=120)
        b[61].update(open=120,high=121,low=119,close=120)
        a=backtest(b,fee=0)
        z=backtest(b,fee=.001)
        self.assertGreater(a["return_fraction"],0)
        self.assertLess(z["return_fraction"],a["return_fraction"])
    def test_gap_stop(self):
        b=self.scenario()
        b[60].update(open=105.9,high=107,low=104,close=106)
        b[61].update(open=90,high=92,low=89,close=91)
        r=backtest(b,fee=0)
        self.assertEqual(len(r["trades"]),1)
        self.assertAlmostEqual(r["trades"][0]["pnl"],14*(90-105.9))

    def test_execution_audit(self):
        from strategy import candidate
        cases = (
            ((105.9, 125, 98, 110), (110, 111, 109, 110), "STOP"),
            ((105.9, 125, 105, 120), (120, 121, 119, 120), "TARGET"),
            ((105.9, 107, 104, 106), (90, 92, 89, 91), "STOP_GAP"),
            ((105.9, 107, 104, 106), (130, 131, 129, 130), "TARGET_GAP"),
            ((105.9, 107, 104, 106), (106, 107, 105, 106), None),
        )
        for first, last, reason in cases:
            bars = self.scenario()
            plan = candidate(bars[:60], 10000, .01)
            self.assertEqual(plan["status"], "technical_candidate")
            for bar, values in zip(bars[-2:], (first, last)):
                bar.update(zip(("open", "high", "low", "close"), values))
            for fee in (0, .001):
                with self.subTest(reason=reason, fee=fee):
                    result = backtest(bars, fee=fee)
                    mark = result["final_trade"]
                    self.assertEqual(mark is not None, result["open_position"])
                    if reason in (None, "STOP"):
                        self.assertIsNotNone(mark)
                        reentered = reason == "STOP"
                        self.assertEqual(mark["units"], 9 if reentered else 14)
                        self.assertEqual(mark["opened"], bars[61 if reentered else 60]["date"])
                        self.assertEqual(mark["marked"], bars[-1]["date"])
                        self.assertEqual(mark["entry"], last[0] if reentered else first[0])
                        self.assertEqual(mark["last_close"], last[3])
                        self.assertEqual(mark["stop"], 99 if reentered else plan["stop"])
                        self.assertEqual(mark["target"], 132 if reentered else plan["targets"][0])
                        value = mark["units"] * last[3] * (1 - fee)
                        self.assertEqual(mark["net_value"], value)
                        self.assertEqual(mark["net_pnl"], value - mark["units"] * mark["entry"] * (1 + fee))
                        self.assertAlmostEqual(result["equity"][-1], 10000 + sum(t["pnl"] for t in result["trades"])
                                               + mark["net_pnl"], places=10)
                    else:
                        self.assertIsNone(mark)
                    if reason is None:
                        self.assertTrue(result["open_position"])
                        self.assertEqual(result["trades"], [])
                        continue
                    self.assertEqual(len(result["trades"]), 1)
                    trade = result["trades"][0]
                    exit_price = (last[0] if reason == "STOP_GAP" else
                                  plan["stop"] if reason == "STOP" else plan["targets"][0])
                    self.assertEqual(trade["reason"], reason)
                    self.assertEqual(trade["units"], 14)
                    self.assertEqual(trade["entry"], first[0])
                    self.assertEqual(trade["exit"], exit_price)
                    self.assertAlmostEqual(trade["pnl"], 14 * exit_price * (1 - fee)
                                           - 14 * first[0] * (1 + fee), places=10)
