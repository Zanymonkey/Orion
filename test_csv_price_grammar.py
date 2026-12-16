from datetime import date
import unittest

from import_ohlc_csv import convert


class CsvPriceGrammarTests(unittest.TestCase):
    def history(self, value, column):
        prices = ["10", "12", "9", "11"]
        prices[column] = value
        rows = [f"2026-01-{i:02},10,12,9,11" for i in range(1, 15)]
        rows.append("2026-01-15," + ",".join(prices))
        return convert(("date,open,high,low,close\n" + "\n".join(rows)).encode(),
                       symbol="TEST:FAKE", currency="EUR", source="Synthetic",
                       today=date(2026, 1, 31))

    def test_refuse_nonportable_decimal_syntax(self):
        for value in ("1_0", "\u0661\u0660", "+10", "10.", "0" * 39 + "10"):
            with self.subTest(value=value), self.assertRaises(ValueError):
                self.history(value, 0)

    def test_valid_decimal_and_exponent(self):
        for value in ("10", "10.00", "1e1", "1E+1", "100e-1", "0" * 38 + "10"):
            with self.subTest(value=value):
                self.assertEqual(self.history(value, 0)["bars"][-1]["open"], 10.0)

    def test_numeric_bounds_and_ohlc_order_unchanged(self):
        for value, column in (("1e309", 1), ("1e-999", 2), ("0", 2), ("13", 0), ("NaN", 1)):
            with self.subTest(value=value, column=column), self.assertRaises(ValueError):
                self.history(value, column)

    def test_grammar_applies_to_every_price(self):
        for column, value in enumerate(("1_0", "1_2", "0_9", "1_1")):
            with self.subTest(column=column), self.assertRaises(ValueError):
                self.history(value, column)
