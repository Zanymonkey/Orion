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
        self.assertLess(r["benchmark_fraction"],0)
    def test_short(self):
        with self.assertRaises(ValueError):
            backtest(self.bars()[:20])
