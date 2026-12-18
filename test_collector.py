import datetime as dt
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from urllib.error import URLError

from collector import MAX_BYTES, UTC, collect, run, write_atomic


SOURCES = {"first": "https://first.example", "second": "https://second.example"}
FIRST = dt.datetime(2026, 12, 14, 8, tzinfo=UTC)
LATER = FIRST + dt.timedelta(hours=1)


def rss(title):
    return f"""<rss><channel><item><title>{title}</title>
        <link>https://example.com/{title}</link>
        <pubDate>Mon, 14 Dec 2026 07:00:00 GMT</pubDate></item></channel></rss>""".encode()


def simulate(responses):
    def fetch(url):
        response = responses[url]
        if isinstance(response, Exception):
            raise response
        return response
    return fetch


class CollectorTests(unittest.TestCase):
    def setUp(self):
        self.ok = simulate({"https://first.example": rss("first"), "https://second.example": rss("second")})
        self.seed = collect({}, FIRST, self.ok, SOURCES)

    def test_partial_outage_keeps_old_items_and_collects_other_source(self):
        retrieve = simulate({"https://first.example": URLError("unreachable"),
                             "https://second.example": rss("new")})
        result = collect(self.seed, LATER, retrieve, SOURCES)
        self.assertEqual({i["title"] for i in result["items"]}, {"first", "second", "new"})
        self.assertEqual(result["checked_at"], LATER.isoformat())
        self.assertFalse(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["last_ok_at"], FIRST.isoformat())
        self.assertEqual(result["sources"]["second"]["last_ok_at"], LATER.isoformat())

    def test_all_outage_and_restart_from_disk(self):
        down = simulate({u: TimeoutError() for u in SOURCES.values()})
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder) / "radar.json"
            self.assertTrue(run(out, FIRST, self.ok, SOURCES))
            self.assertFalse(run(out, LATER, down, SOURCES))
            failed = json.loads(out.read_text())
            self.assertEqual(failed["items"], self.seed["items"])
            self.assertTrue(all(not s["ok"] and s["last_ok_at"] == FIRST.isoformat()
                                for s in failed["sources"].values()))
            recovery = LATER + dt.timedelta(hours=1)
            self.assertTrue(run(out, recovery, self.ok, SOURCES))
            resumed = json.loads(out.read_text())
            self.assertEqual(resumed["items"], self.seed["items"])
            self.assertTrue(all(s["last_ok_at"] == recovery.isoformat() for s in resumed["sources"].values()))

    def test_invalid_or_oversize_response_is_not_a_success(self):
        for bad in (b"<html>not a feed</html>", b"<rss broken", b"x" * (MAX_BYTES + 1)):
            with self.subTest(size=len(bad)):
                retrieve = simulate({"https://first.example": bad, "https://second.example": rss("valid")})
                result = collect({}, FIRST, retrieve, SOURCES)
                self.assertIsNone(result["sources"]["first"]["last_ok_at"])
                self.assertEqual([x["title"] for x in result["items"]], ["valid"])

    def test_atom_and_empty_rss_are_valid(self):
        atom = b"""<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>Atom</title>
            <link href="https://example.com/atom"/><published>2026-12-14T07:00:00Z</published></entry></feed>"""
        retrieve = simulate({"https://first.example": atom, "https://second.example": b"<rss><channel/></rss>"})
        result = collect({}, FIRST, retrieve, SOURCES)
        self.assertEqual(result["items"][0]["published"], "2026-12-14T07:00:00+00:00")
        self.assertTrue(result["sources"]["second"]["ok"])
        self.assertEqual(result["sources"]["second"]["entries"], 0)

    def test_interrupted_write_keeps_previous_snapshot(self):
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder) / "radar.json"
            write_atomic(out, self.seed)
            before = out.read_bytes()
            with patch("collector.os.replace", side_effect=OSError("interrupted")), self.assertRaises(OSError):
                run(out, LATER, self.ok, SOURCES)
            self.assertEqual(out.read_bytes(), before)
            self.assertEqual(list(out.parent.iterdir()), [out])

    def test_corrupt_previous_cache_is_not_silently_discarded(self):
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder) / "radar.json"
            out.write_text("invalid", encoding="utf-8")
            with self.assertRaises(json.JSONDecodeError):
                run(out, FIRST, self.ok, SOURCES)
            self.assertEqual(out.read_text(), "invalid")

    def test_sanitized_http_transport_and_parse_diagnostics(self):
        from http.client import IncompleteRead
        from io import BytesIO
        from urllib.error import HTTPError
        for failure, kind, status in (
                (HTTPError("https://private.example/hint", 403, "private reason",
                           {"X-Private": "private key"}, BytesIO(b"private body")), "http", 403),
                (HTTPError("https://private.example/hint", 429, "private reason", {}, None), "http", 429),
                (TimeoutError("private reason"), "transport", None),
                (IncompleteRead(b"private body"), "transport", None),
                (b"<invalid>private body</invalid>", "parse", None),
                (b"x" * (MAX_BYTES + 1), "limit", None)):
            with self.subTest(kind=kind, status=status):
                calls = []
                base = simulate({SOURCES["first"]: failure, SOURCES["second"]: rss("new")})
                def retrieve(url):
                    calls.append(url)
                    return base(url)
                result = collect(self.seed, LATER, retrieve, SOURCES)
                self.assertEqual(calls, list(SOURCES.values()))
                error = result["sources"]["first"]
                self.assertEqual(error["error_kind"], kind)
                self.assertEqual(error.get("http_status"), status)
                self.assertEqual(error["last_ok_at"], FIRST.isoformat())
                self.assertNotIn("private", json.dumps(result))
                self.assertTrue(result["sources"]["second"]["ok"])
                self.assertIn("new", [item["title"] for item in result["items"]])
                if isinstance(failure, HTTPError) and failure.fp is not None:
                    self.assertTrue(failure.fp.closed)

    def test_disclosure_diagnostics_are_bounded_and_keep_cache(self):
        import twse_disclosures as feed
        header = (",".join(feed.HEADER) + "\n").encode()
        prior = {"sources": {feed.SOURCE: {"last_ok_at": FIRST.isoformat(),
                                          "edition_date": "2026-12-14"}},
                 "items": list(self.seed["items"])}
        for raw, code in ((b"private-header", "header"), (header, "empty_export"),
                          (header + b"private-row\n", "row_shape_or_limit"),
                          (b"\xff", "encoding"), (header + b'"private', "csv_syntax")):
            with self.subTest(code=code), patch("builtins.print") as log:
                result = collect(prior, LATER, lambda url: raw, {feed.SOURCE: feed.URL})
                log.assert_called_once_with("TWSE 18415 parse failure:", code)
                self.assertEqual(result["items"], self.seed["items"])
                health = result["sources"][feed.SOURCE]
                self.assertFalse(health["ok"])
                self.assertEqual(health["last_ok_at"], FIRST.isoformat())
                self.assertEqual(health["edition_date"], "2026-12-14")
                self.assertNotIn("private", json.dumps(result))

    def test_disclosure_unknown_error_is_redacted(self):
        from collector import disclosure_failure_code
        self.assertEqual(disclosure_failure_code(ValueError("untrusted detail")), "unclassified")
        self.assertEqual(disclosure_failure_code(ValueError("Edition older than last accepted")),
                         "edition_regression")

    def test_disclosure_html_is_distinct_from_an_invalid_csv(self):
        import twse_disclosures
        name, url = twse_disclosures.SOURCE, twse_disclosures.URL
        sources = {name: url, "second": SOURCES["second"]}
        old_health = {"last_ok_at": FIRST.isoformat(), "edition_date": "2026-12-14"}
        prior = {"sources": {name: old_health}, "items": self.seed["items"]}
        for body, kind in (
                (b"\xef\xbb\xbf \r\n<!DOCTYPE HTML><head>do not publish</head>", "response_format"),
                (b"<HTML lang='en'>do not publish</HTML>", "response_format"),
                (b"<body>do not publish</body>", "response_format"),
                (b"wrong,header\r\n1,2\r\n", "parse"),
                (b'"<html>",another,csv,column\r\n', "parse")):
            with self.subTest(kind=kind, prefix=body[:16]):
                result = collect(prior, LATER, simulate({url: body, SOURCES["second"]: rss("new")}), sources)
                self.assertEqual(result["sources"][name], dict(
                    old_health, ok=False, error_kind=kind,
                    error="unexpected_html" if kind == "response_format" else "ValueError"))
                self.assertTrue(result["sources"]["second"]["ok"])
                self.assertEqual({i["title"] for i in result["items"]}, {"first", "second", "new"})
                self.assertNotIn("do not publish", json.dumps(result))

    def test_sec_without_contact_retains_existing_cache_without_request(self):
        from collector import SEC_SOURCE
        previous = {"items": self.seed["items"],
                    "sources": {SEC_SOURCE: {"last_ok_at": FIRST.isoformat()}}}
        calls = []
        feeds = {SEC_SOURCE: "https://www.sec.gov/unused", "first": SOURCES["first"]}
        def retrieve(url):
            calls.append(url)
            self.assertEqual(url, SOURCES["first"])
            return rss("new")
        result = collect(previous, LATER, retrieve, feeds)
        self.assertEqual(calls, [SOURCES["first"]])
        self.assertEqual(result["sources"][SEC_SOURCE],
                         {"ok": False, "last_ok_at": FIRST.isoformat(),
                          "error": "client_contact_required", "error_kind": "configuration"})
        self.assertEqual({i["title"] for i in result["items"]}, {"first", "second", "new"})
