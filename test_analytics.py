import unittest
from analytics import indicators, long_plan, validate

class AnalyticsTests(unittest.TestCase):
    def bars(self, rising=False):
        return [dict(date=f"2026-01-{i+1:02d}",open=100+i*rising,high=101+i*rising,low=99+i*rising,close=100+i*rising) for i in range(25)]
    def test_flat(self):
        r=indicators(self.bars())
        self.assertEqual(r["rsi"],50)
        self.assertEqual(r["atr"],2)
        self.assertEqual(r["sma20"],100)
        self.assertIsNone(r["sma200"])
    def test_rising(self):
        self.assertEqual(indicators(self.bars(True))["rsi"],100)
    def test_calendar_rejects_noncanonical_or_impossible_sessions(self):
        for day in ("2025-02-29", "2025-02-30", "2025-2-03", "2025-W09-5",
                    "20250228", "2025-02-28T00:00:00", "0000-01-01",
                    "2025-02-28 ", "not-a-date", "2025-02-28\n"):
            with self.subTest(day=day), self.assertRaises(ValueError):
                validate([dict(self.bars()[0], date=day)])

    def test_calendar_accepts_leap_day_and_session_gaps(self):
        for days in (("2024-02-29", "2024-03-01"),
                     ("2025-02-28", "2025-03-03"), ("2025-12-31", "2026-01-01")):
            with self.subTest(days=days):
                bars = [dict(self.bars()[0], date=day) for day in days]
                self.assertIs(validate(bars), bars)

    def test_indicators_reject_sorted_timestamp(self):
        bars = self.bars()
        bars[1]["date"] = "2026-01-02T00:00:00"
        with self.assertRaises(ValueError):
            indicators(bars)

    def test_invalid_numeric_ohlc(self):
        base = dict(date="2026-01-01", open=1, high=2, low=.5, close=1)
        for key in ("open", "high", "low", "close"):
            for bad in (True, False, "1", None, 10**400, float("nan"), float("inf"), 0, -1):
                with self.subTest(key=key, bad=bad), self.assertRaises(ValueError):
                    validate([dict(base, **{key: bad})])
        self.assertEqual(validate([base]), [base])
        validate([dict(base, open=1.5, close=1.25)])

    def test_invalid_indicator_period(self):
        for bad in (True, False, 14.0, "14", None, 1):
            with self.subTest(period=bad), self.assertRaises(ValueError):
                indicators(self.bars(), period=bad)

    def test_invalid_plan_numeric_types(self):
        for bad in (True, False, "1", None, 10**400):
            for args in ((bad, 90, [120], 10000, .01),
                         (100, bad, [120], 10000, .01),
                         (100, 90, [bad], 10000, .01),
                         (100, 90, [120], bad, .01),
                         (100, 90, [120], 10000, bad)):
                with self.subTest(args=args), self.assertRaises(ValueError):
                    long_plan(*args)

    def test_short(self):
        with self.assertRaises(ValueError):
            indicators(self.bars()[:3])
    def test_plan(self):
        r=long_plan(100,90,[120,130],10000,.01)
        self.assertEqual(r["max_units"],10)
        self.assertEqual(r["reward_risk"],[2,3])
    def test_invalid(self):
        with self.assertRaises(ValueError):
            long_plan(100,110,[120],10000,.01)

if __name__=="__main__":
    unittest.main()
