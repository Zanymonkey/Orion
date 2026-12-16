import unittest
from datetime import date, timedelta
from analytics import indicators
from backtest import backtest


def flat(count, price):
    return [dict(date=str(date(2025, 1, 1) + timedelta(days=i)),
                 open=price, high=price, low=price, close=price) for i in range(count)]


class NumericSafetyTests(unittest.TestCase):
    def test_normal_history(self):
        result = indicators(flat(65, 100))
        self.assertEqual(result['sma50'], 100)
        self.assertIsNone(result['sma200'])
        self.assertEqual(backtest(flat(62, 100))['return_fraction'], 0)

    def test_moving_average_overflow(self):
        with self.assertRaises(ValueError):
            indicators(flat(65, 1e308))

    def test_wilder_overflow(self):
        bars = flat(65, 1)
        for b in bars[1::2]:
            b.update(open=1e308, high=1e308, low=1e308, close=1e308)
        with self.assertRaises(ValueError):
            indicators(bars)
        with self.assertRaises(ValueError):
            backtest(bars)

    def test_benchmark_overflow(self):
        bars = flat(62, 1e-200)
        bars[-1].update(open=1e200, high=1e200, low=1e200, close=1e200)
        with self.assertRaises(ValueError):
            backtest(bars)

    def test_nonfinite_capital(self):
        for capital in (float('nan'), float('inf')):
            with self.subTest(capital=capital), self.assertRaises(ValueError):
                backtest(flat(62, 100), capital=capital)
