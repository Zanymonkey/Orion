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

    def test_nonfinite_parameters(self):
        for bad in (float('nan'), float('inf'), -float('inf')):
            for kwargs in ({'periods_per_year': bad}, {'annual_risk_free': bad}):
                with self.subTest(kwargs=kwargs), self.assertRaises(ValueError):
                    metrics([100, 110, 105], **kwargs)

    def test_numeric_overflow(self):
        cases = (
            ([1e-200, 1e200, 1e200], {}),
            ([100, 100, 200], {'periods_per_year': 1e308}),
            ([100, 110, 105], {'periods_per_year': .001, 'annual_risk_free': 1e308}),
            ([100, 110, 105], {'annual_risk_free': 1e308, 'periods_per_year': 1}),
        )
        for equity, kwargs in cases:
            with self.subTest(equity=equity, kwargs=kwargs), self.assertRaises(ValueError):
                metrics(equity, **kwargs)

    def test_invalid_metrics_numeric_types(self):
        for bad in (True, False, "1", None, 10**400):
            with self.subTest(equity=bad), self.assertRaises(ValueError):
                metrics([100, bad, 105])
            for kwargs in ({"periods_per_year": bad}, {"annual_risk_free": bad}):
                with self.subTest(kwargs=kwargs), self.assertRaises(ValueError):
                    metrics([100, 110, 105], **kwargs)
