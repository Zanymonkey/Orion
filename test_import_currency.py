"""Synthetic checks for the individually verified Android history listings."""
from datetime import date
import pathlib
import subprocess
import sys
import tempfile
import unittest

from import_ohlc_csv import convert

CSV = ("date,open,high,low,close\n" + "".join(
    f"2000-01-{i:02},10,12,9,11\n" for i in range(1, 16))).encode()


class PilotCurrencyTests(unittest.TestCase):
    def convert(self, symbol, currency, **basis):
        return convert(CSV, symbol=symbol, currency=currency, source="Synthetic fixture",
                       today=date(2000, 1, 31), **basis)

    def test_pilot_rejects_other_currencies_in_all_price_bases(self):
        for symbol in ("XTAI:2330", "XTAI:2317", "XTAI:2454", "xtai:2330", " Xtai:2317 ", " xtai:2454 "):
            for currency in ("USD", "EUR"):
                for basis in ({}, {"adjusted": True}, {"declared_raw": True}):
                    with self.subTest(symbol=symbol, currency=currency, basis=basis):
                        with self.assertRaisesRegex(ValueError, "Devise incompatible"):
                            self.convert(symbol, currency, **basis)

    def test_pilot_preserves_declared_identity_and_price_basis(self):
        for symbol in ("XTAI:2330", "XTAI:2317", "XTAI:2454", " xtai:2330 ", " xtai:2454 "):
            for basis in ({}, {"adjusted": True}, {"declared_raw": True}):
                with self.subTest(symbol=symbol, basis=basis):
                    result = self.convert(symbol, "TWD", **basis)
                    self.assertEqual(result["symbol"], symbol.strip())
                    self.assertEqual(result["currency"], "TWD")
                    self.assertEqual(len(result["bars"]), 15)
                    self.assertEqual(result["adjusted"], basis.get("adjusted", False))
                    self.assertEqual(result.get("price_basis"), "raw" if basis.get("declared_raw") else None)

    def test_no_inferred_currency_for_other_instruments(self):
        for symbol in ("XNYS:TSM", "NYSE:TSM", "XTAI:9999", "XPAR:2330", "2330", "XNYS:2454", "2454"):
            with self.subTest(symbol=symbol):
                self.assertEqual(self.convert(symbol, "USD")["currency"], "USD")

    def test_cli_preserves_previous_private_output(self):
        script = pathlib.Path(__file__).with_name("import_ohlc_csv.py")
        with tempfile.TemporaryDirectory() as folder:
            output = pathlib.Path(folder) / "history.json"
            output.write_bytes(b"previous")
            args = [sys.executable, str(script), "--symbol", "XTAI:2317",
                    "--currency", "USD", "--source", "Synthetic fixture"]
            failed = subprocess.run([*args, "--output", str(output)], input=CSV, capture_output=True, check=False)
            self.assertEqual(failed.returncode, 2)
            self.assertEqual(failed.stdout, b"")
            self.assertEqual(output.read_bytes(), b"previous")
            failed = subprocess.run(args, input=CSV, capture_output=True, check=False)
            self.assertEqual(failed.returncode, 2)
            self.assertEqual(failed.stdout, b"")


if __name__ == "__main__":
    unittest.main()
