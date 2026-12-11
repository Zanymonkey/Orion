import unittest
from analytics import indicators, long_plan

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
