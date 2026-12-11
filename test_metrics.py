import unittest
from backtest import metrics
class MetricsTests(unittest.TestCase):
    def test_flat(self):
        r=metrics([100,100,100])
        self.assertEqual(r["annualized_return"],0)
        self.assertIsNone(r["sharpe"])
        self.assertIsNone(r["sortino"])
    def test_mixed(self):
        r=metrics([100,110,100,105],periods_per_year=3)
        self.assertAlmostEqual(r["annualized_return"],.05)
        self.assertGreater(r["annualized_volatility"],0)
        self.assertIsNotNone(r["sortino"])
    def test_invalid(self):
        with self.assertRaises(ValueError):
            metrics([100,0,100])
