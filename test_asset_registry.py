import json
import pathlib
import tempfile
import unittest
from unittest.mock import patch
import asset_registry as registry


def sample():
    return {"fields": ["cik", "name", "ticker", "exchange"], "data": [[1, "Example", "EX", "X"], [1, "Example", "EX", "X"], [1, "Example", "EX", "Y"], [2, "Other", None, "X"]]}


class RegistryTests(unittest.TestCase):
    def test_identity_dedup_and_distinct_markets(self):
        self.assertEqual(registry.transform(sample()), [dict(cik=1, name="Example", ticker="EX", market="X"), dict(cik=1, name="Example", ticker="EX", market="Y")])

    def test_invalid_rows(self):
        for row in ([1, "Example"], [True, "Example", "EX", "X"], [1.5, "Example", "EX", "X"], [1, " ", "EX", "X"], [1, "a\n", "EX", "X"], [1, "a\u202e", "EX", "X"], [1, "😀" * 151, "EX", "X"], [1, "Example", "T" * 65, "X"], [1, "Example", "EX", "X" * 101], [10**10, "Example", "EX", "X"]):
            data = sample()
            data["data"] = [row]
            with self.subTest(row=row), self.assertRaises(ValueError):
                registry.transform(data)

    def test_checkout_and_symlink_rejected_before_network(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            folder = pathlib.Path(root)
            (folder / "repo").mkdir()
            (folder / "repo" / ".git").touch()
            (folder / "alias").symlink_to(folder / "repo", target_is_directory=True)
            for path in (registry.REPO / "data/assets.json", folder / "alias/out.json"):
                with self.assertRaises(ValueError):
                    registry.export(path, "test@example.invalid")
            fetch.assert_not_called()

    def test_missing_contact_before_network(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            with self.assertRaises(ValueError):
                registry.export(pathlib.Path(root) / "out.json", "")
            fetch.assert_not_called()

    def test_atomic_export_and_no_contact_in_output(self):
        with tempfile.TemporaryDirectory() as root, patch.object(registry.urllib.request, "build_opener") as fetch:
            out = pathlib.Path(root) / "out.json"
            response = fetch.return_value.open.return_value.__enter__.return_value
            response.read.return_value = json.dumps(sample()).encode()
            self.assertEqual(registry.export(out, "test@example.invalid"), 2)
            self.assertIsInstance(fetch.call_args.args[0], registry.NoRedirect)
            saved = out.read_bytes()
            self.assertNotIn(b"example.invalid", saved)
            self.assertEqual(len(json.loads(saved)["assets"]), 2)
            with patch.object(registry, "MAX_EXPORT_BYTES", 10):
                with self.assertRaises(ValueError):
                    registry.export(out, "test@example.invalid")
            response.read.return_value = b"x" * (registry.MAX_BYTES + 1)
            with self.assertRaises(ValueError):
                registry.export(out, "test@example.invalid")
            self.assertEqual(out.read_bytes(), saved)
            self.assertEqual(list(pathlib.Path(root).iterdir()), [out])

    def test_entry_limit_rejects_without_truncating(self):
        with patch.object(registry, "MAX_ENTRIES", 2):
            self.assertEqual(len(registry.transform(sample())), 2)
            data = sample()
            data["data"].append([3, "Third", "TH", "X"])
            with self.assertRaises(ValueError):
                registry.transform(data)

    def test_redirect_is_not_followed(self):
        handler = registry.NoRedirect()
        req = registry.urllib.request.Request(registry.URL)
        for code in (301, 302, 303, 307, 308):
            with self.subTest(code=code):
                self.assertIsNone(handler.redirect_request(req, None, code, "redirect", {}, "https://example.invalid/"))


if __name__ == "__main__":
    unittest.main()
