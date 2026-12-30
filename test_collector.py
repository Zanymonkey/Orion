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


    def test_retained_success_clock_and_types(self):
        from collector import retained_success
        for value in (None, True, 123, [], {}, "untrusted metadata", "x" * 65,
                      "2026-12-14T07:00:00", "2026-12-14T07:00:00+00:60",
                      "2026-02-30T01:00:00Z", FIRST.isoformat().replace("08:", "08:30:", 1),
                      (FIRST + dt.timedelta(seconds=1)).isoformat(), LATER.isoformat(),
                      (LATER + dt.timedelta(seconds=1)).isoformat(),
                      "0001-01-01T00:00:00+01:00", "2026-12-14T07:00:00+24:00"):
            with self.subTest(value=value):
                self.assertIsNone(retained_success({"last_ok_at": value}, LATER, FIRST))
        for value in (FIRST.isoformat(), "2026-12-14T09:00:00+01:00", "2026-12-14T08:00:00Z"):
            self.assertEqual(retained_success({"last_ok_at": value}, LATER, FIRST), FIRST.isoformat())
        self.assertIsNone(retained_success({"last_ok_at": LATER.isoformat()}, LATER))
        self.assertEqual(retained_success({"last_ok_at": FIRST.isoformat()}, LATER), FIRST.isoformat())
        self.assertEqual(retained_success({"last_ok_at": LATER.isoformat()}, LATER, LATER), LATER.isoformat())
        self.assertIsNone(retained_success([], LATER, FIRST))

    def test_failed_source_cannot_republish_impossible_cached_success(self):
        retrieve = simulate({SOURCES["first"]: TimeoutError(), SOURCES["second"]: rss("new")})
        for row in ({"ok": False, "last_ok_at": LATER.isoformat()},
                    {"ok": True, "last_ok_at": (FIRST + dt.timedelta(seconds=1)).isoformat()},
                    {"ok": False, "last_ok_at": "untrusted metadata"}, []):
            with self.subTest(row=row):
                prior = dict(self.seed, sources=dict(self.seed["sources"], first=row))
                result = collect(prior, LATER, retrieve, SOURCES)
                self.assertFalse(result["sources"]["first"]["ok"])
                self.assertIsNone(result["sources"]["first"]["last_ok_at"])
                self.assertTrue(result["sources"]["second"]["ok"])
                self.assertEqual({i["title"] for i in result["items"]}, {"first", "second", "new"})
                self.assertNotIn("untrusted metadata", json.dumps(result))
                recovered = collect(result, LATER, self.ok, SOURCES)
                self.assertEqual(recovered["sources"]["first"]["last_ok_at"], LATER.isoformat())

    def test_disclosure_and_tpex_invalid_prior_clocks_do_not_keep_editions(self):
        import twse_disclosures as feed
        from collector import collect_tpex
        def down(_):
            raise TimeoutError()
        for stamp in (LATER.isoformat(), (FIRST + dt.timedelta(seconds=1)).isoformat(),
                      "untrusted metadata"):
            with self.subTest(stamp=stamp):
                row = {"ok": False, "last_ok_at": stamp, "edition_date": "2026-12-14"}
                prior = dict(self.seed, sources={feed.SOURCE: row})
                result = collect(prior, LATER, down, {feed.SOURCE: feed.URL})
                self.assertIsNone(result["sources"][feed.SOURCE]["last_ok_at"])
                self.assertNotIn("edition_date", result["sources"][feed.SOURCE])
                tpex = collect_tpex(dict(row, distinct_issuer_codes=3), LATER, down, prior_check=FIRST)
                self.assertEqual(set(tpex), {"ok", "url", "license", "attribution"})
        tpex = collect_tpex({"ok": True, "last_ok_at": FIRST.isoformat(),
                             "edition_date": "2026-12-14", "distinct_issuer_codes": 3},
                            LATER, down, prior_check=FIRST)
        self.assertFalse(tpex["ok"])
        self.assertEqual(tpex["last_ok_at"], FIRST.isoformat())
        self.assertEqual(tpex["distinct_issuer_codes"], 3)

    def test_invalid_or_oversize_response_is_not_a_success(self):
        for bad in (b"<html>not a feed</html>", b"<rss broken", b"x" * (MAX_BYTES + 1)):
            with self.subTest(size=len(bad)):
                retrieve = simulate({"https://first.example": bad, "https://second.example": rss("valid")})
                result = collect({}, FIRST, retrieve, SOURCES)
                self.assertIsNone(result["sources"]["first"]["last_ok_at"])
                self.assertEqual([x["title"] for x in result["items"]], ["valid"])

    def test_invalid_nonempty_feed_or_encoding_isolated(self):
        bad_feeds = (
            b'<?xml version="1.0" encoding="orion-unknown"?><rss><channel/></rss>',
            b'<rss><channel><item><title>missing link</title></item></channel></rss>',
            b'<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>missing link</title></entry></feed>',
        )
        for bad in bad_feeds:
            with self.subTest(feed=bad):
                retrieve = simulate({SOURCES["first"]: bad, SOURCES["second"]: rss("new")})
                result = collect(self.seed, LATER, retrieve, SOURCES)
                health = result["sources"]["first"]
                self.assertFalse(health["ok"])
                self.assertEqual(health["error_kind"], "parse")
                self.assertEqual(health["last_ok_at"], FIRST.isoformat())
                self.assertTrue(result["sources"]["second"]["ok"])
                self.assertEqual({i["title"] for i in result["items"]}, {"first", "second", "new"})

    def test_invisible_titles_do_not_poison_android_bulletin(self):
        bad = (b'<rss><channel><item><title>&#x200B;&#x200E;&#xFEFF;</title>'
               b'<link>https://example.com/invisible</link></item></channel></rss>')
        good = rss("new")
        mixed = bad.replace(b'</channel>', good.split(b'<channel>')[1].split(b'</channel>')[0]
                            + b'</channel>')
        previous = dict(self.seed, items=self.seed["items"] + [
            dict(self.seed["items"][0], id="synthetic-invisible", title="\u200b\ufeff")])
        result = collect(previous, LATER,
                         simulate({SOURCES["first"]: mixed, SOURCES["second"]: good}), SOURCES)
        self.assertTrue(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["entries"], 1)
        self.assertEqual({row["title"] for row in result["items"]}, {"first", "second", "new"})
        self.assertEqual(len(previous["items"]), 3)
        failed = collect(previous, LATER,
                         simulate({SOURCES["first"]: bad, SOURCES["second"]: good}), SOURCES)
        self.assertFalse(failed["sources"]["first"]["ok"])
        self.assertEqual(failed["sources"]["first"]["error_kind"], "parse")
        self.assertEqual(failed["sources"]["first"]["last_ok_at"], FIRST.isoformat())
        self.assertTrue(failed["sources"]["second"]["ok"])
        self.assertEqual({row["title"] for row in failed["items"]}, {"first", "second", "new"})

    def test_visible_unicode_titles_are_not_rewritten(self):
        atom = ('<feed xmlns="http://www.w3.org/2005/Atom"><entry>'
                '<title>市場 👩‍💻</title><link href="https://example.com/visible"/>'
                '</entry><entry><title>&#x200B; &#xFEFF;</title>'
                '<link href="https://example.com/invisible"/></entry></feed>').encode()
        result = collect({}, FIRST,
                         simulate({SOURCES["first"]: atom, SOURCES["second"]: rss("second")}), SOURCES)
        self.assertTrue(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["entries"], 1)
        self.assertIn("市場 👩‍💻", [row["title"] for row in result["items"]])
        self.assertNotIn("https://example.com/invisible", [row["url"] for row in result["items"]])

    def test_public_feed_link_rejects_malformed_or_credential_urls(self):
        from collector import public_feed_link
        bad = ('https://', 'https://user:pass@example.com/a',
               'https://example.com:bad/a', 'https://[bad',
               'https://example.com/a b', 'https://example.com\\@other.example/a',
               'https://example.com/a\u00a0b', 'https://%65xample.com/a',
               'https://example.com:0/a', 'https://example.com/a\t',
               'https:///example.com', 'javascript:alert(1)')
        good = ('https://example.com/a', 'http://example.com:8080/a',
                'https://example.com/a%20b', 'https://example.com/a?x=1&y=2',
                'https://example.com/a#section')
        for link in bad:
            with self.subTest(link=link):
                self.assertFalse(public_feed_link(link))
        for link in good:
            with self.subTest(link=link):
                self.assertTrue(public_feed_link(link))

    def test_invalid_links_do_not_publish_or_refresh_a_source(self):
        bad = (b'<rss><channel><item><title>bad</title>'
               b'<link>https://user:pass@example.com/invalid</link></item></channel></rss>')
        result = collect(self.seed, LATER,
                         simulate({SOURCES["first"]: bad, SOURCES["second"]: rss("new")}), SOURCES)
        self.assertFalse(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["error_kind"], "parse")
        self.assertEqual(result["sources"]["first"]["last_ok_at"], FIRST.isoformat())
        self.assertTrue(result["sources"]["second"]["ok"])
        self.assertEqual({i["title"] for i in result["items"]}, {"first", "second", "new"})
        mixed = bad.replace(b'</channel>', b'<item><title>valid</title>'
                            b'<link>https://example.com/valid</link></item></channel>')
        result = collect({}, FIRST, simulate({SOURCES["first"]: mixed,
                         SOURCES["second"]: rss("new")}), SOURCES)
        self.assertTrue(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["entries"], 1)
        self.assertEqual({i["title"] for i in result["items"]}, {"valid", "new"})


    def test_rss_extensions_cannot_override_article_metadata(self):
        from collector import parse
        raw = (b'<rss xmlns:x="urn:other" xmlns:atom="http://www.w3.org/2005/Atom"><channel>'
               b'<item><x:title>wrong</x:title><title>real</title>'
               b'<atom:link rel="self" href="https://example.com/feed"/>'
               b'<link>https://example.com/real</link>'
               b'<x:pubDate>2099-01-01T00:00:00Z</x:pubDate>'
               b'<pubDate>Mon, 14 Dec 2026 07:00:00 GMT</pubDate></item>'
               b'<item><title>undated</title><link>https://example.com/undated</link>'
               b'<x:updated>2026-12-14T07:00:00Z</x:updated></item></channel></rss>')
        rows = list(parse(raw, "first"))
        self.assertEqual([(r["title"], r["url"], r["published"]) for r in rows],
                         [("real", "https://example.com/real", "2026-12-14T07:00:00+00:00"),
                          ("undated", "https://example.com/undated", None)])
        legacy = b'<rss><channel><item><title>legacy</title><link href="https://example.com/legacy"/></item></channel></rss>'
        self.assertEqual(list(parse(legacy, "first"))[0]["url"], "https://example.com/legacy")
        self.assertEqual(list(parse(b'<rss><channel/></rss>', "first")), [])

    def test_rss_foreign_only_link_preserves_cache_and_other_source(self):
        raw = (b'<rss xmlns:atom="http://www.w3.org/2005/Atom"><channel><item>'
               b'<title>not article</title><atom:link rel="self" href="https://example.com/feed"/>'
               b'</item></channel></rss>')
        result = collect(self.seed, LATER,
                         simulate({SOURCES["first"]: raw, SOURCES["second"]: rss("new")}), SOURCES)
        self.assertFalse(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["error_kind"], "parse")
        self.assertEqual(result["sources"]["first"]["last_ok_at"], FIRST.isoformat())
        self.assertTrue(result["sources"]["second"]["ok"])
        self.assertEqual({row["title"] for row in result["items"]}, {"first", "second", "new"})

    def test_atom_article_link_selection(self):
        from collector import parse
        def atom(links, ns=' xmlns="http://www.w3.org/2005/Atom"'):
            return f'<feed{ns}><entry><title>article</title>{links}</entry></feed>'.encode()
        valid = '<link href="https://example.com/article"/>'
        wrong = ('<link rel="self" href="https://example.com/self"/>'
                 '<link rel="enclosure" href="https://example.com/media"/>')
        for raw in (
                atom(wrong + valid),
                atom('<link rel="alternate" href="https://user:pass@example.com/invalid"/>' + valid),
                atom(valid), atom(valid, ''),
                atom('<link rel="http://www.iana.org/assignments/relation/alternate" href="https://example.com/article"/>'),
                atom('<link xmlns="urn:other" href="https://example.com/wrong"/>' + valid)):
            with self.subTest(raw=raw):
                rows = list(parse(raw, "first"))
                self.assertEqual([row["url"] for row in rows], ["https://example.com/article"])
        for raw in (atom(wrong), atom('<link>https://example.com/article</link>'),
                    atom('<link rel="" href="https://example.com/article"/>')):
            with self.subTest(raw=raw), self.assertRaises(ValueError):
                list(parse(raw, "first"))
        self.assertEqual(list(parse(rss("rss"), "first"))[0]["url"], "https://example.com/rss")

    def test_atom_extensions_cannot_override_entry_metadata(self):
        from collector import parse
        for ns in (' xmlns="http://www.w3.org/2005/Atom"', ''):
            raw = (f'<feed{ns} xmlns:x="urn:other">'
                   '<x:entry><title>not article</title>'
                   '<link href="https://example.com/extension"/></x:entry>'
                   '<entry><x:title>wrong</x:title><title>real</title>'
                   '<x:published>2099-01-01T00:00:00Z</x:published>'
                   '<published>2026-12-14T07:00:00Z</published>'
                   '<link href="https://example.com/real"/></entry>'
                   '<entry><title>unknown date</title>'
                   '<x:updated>2026-12-14T07:00:00Z</x:updated>'
                   '<link href="https://example.com/unknown"/></entry></feed>').encode()
            with self.subTest(ns=ns):
                rows = list(parse(raw, "first"))
                self.assertEqual([row["title"] for row in rows], ["real", "unknown date"])
                self.assertEqual(rows[0]["published"], "2026-12-14T07:00:00+00:00")
                self.assertIsNone(rows[1]["published"])

    def test_atom_extension_only_title_keeps_cache_and_other_source(self):
        raw = (b'<feed xmlns="http://www.w3.org/2005/Atom" xmlns:x="urn:other">'
               b'<entry><x:title>not article</x:title>'
               b'<link href="https://example.com/extension"/></entry></feed>')
        result = collect(self.seed, LATER,
                         simulate({SOURCES["first"]: raw, SOURCES["second"]: rss("new")}), SOURCES)
        self.assertFalse(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["error_kind"], "parse")
        self.assertEqual(result["sources"]["first"]["last_ok_at"], FIRST.isoformat())
        self.assertTrue(result["sources"]["second"]["ok"])
        self.assertEqual({row["title"] for row in result["items"]}, {"first", "second", "new"})

    def test_atom_without_article_keeps_cache_and_other_source(self):
        raw = (b'<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>not article</title>'
               b'<link rel="enclosure" href="https://example.com/media"/></entry></feed>')
        result = collect(self.seed, LATER,
                         simulate({SOURCES["first"]: raw, SOURCES["second"]: rss("new")}), SOURCES)
        self.assertFalse(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["error_kind"], "parse")
        self.assertEqual(result["sources"]["first"]["last_ok_at"], FIRST.isoformat())
        self.assertTrue(result["sources"]["second"]["ok"])
        self.assertEqual({row["title"] for row in result["items"]}, {"first", "second", "new"})

    def test_mixed_entries_and_empty_atom_remain_valid(self):
        mixed = (b'<rss><channel><item><title>missing link</title></item>'
                 b'<item><title>valid</title><link>https://example.com/valid</link></item></channel></rss>')
        empty = b'<feed xmlns="http://www.w3.org/2005/Atom"/>'
        result = collect({}, FIRST, simulate({SOURCES["first"]: mixed, SOURCES["second"]: empty}), SOURCES)
        self.assertTrue(result["sources"]["first"]["ok"])
        self.assertEqual(result["sources"]["first"]["entries"], 1)
        self.assertTrue(result["sources"]["second"]["ok"])
        self.assertEqual(result["sources"]["second"]["entries"], 0)
        self.assertEqual([i["title"] for i in result["items"]], ["valid"])

    def test_publication_stamp_outside_utc_range_is_unknown(self):
        from collector import publication_stamp
        for date, expected in (
                ("0001-01-01T00:00:00+01:00", None),
                ("9999-12-31T23:59:59-01:00", None),
                ("Fri, 31 Dec 9999 23:59:59 -0100", None),
                ("2026-02-30T00:00:00Z", None), ("", None),
                ("2026-12-14T07:00:00", None), ("invalid", None),
                ("2026-12-14T07:00:00Z", "2026-12-14T07:00:00+00:00"),
                ("2026-12-14T08:00:00+01:00", "2026-12-14T07:00:00+00:00"),
                ("Mon, 14 Dec 2026 07:00:00 GMT", "2026-12-14T07:00:00+00:00")):
            with self.subTest(date=date):
                self.assertEqual(publication_stamp(date), expected)

    def test_unrepresentable_date_does_not_drop_valid_articles(self):
        bad_rss = rss("undated").replace(b"Mon, 14 Dec 2026 07:00:00 GMT",
                                         b"Fri, 31 Dec 9999 23:59:59 -0100")
        mixed_rss = bad_rss.replace(b"</channel></rss>", rss("valid").split(b"<channel>")[1])
        mixed_atom = (b'<feed xmlns="http://www.w3.org/2005/Atom">'
                      b'<entry><title>undated</title><link href="https://example.com/undated"/>'
                      b'<published>0001-01-01T00:00:00+01:00</published></entry>'
                      b'<entry><title>valid</title><link href="https://example.com/valid"/>'
                      b'<published>2026-12-14T07:00:00Z</published></entry></feed>')
        for raw in (mixed_rss, mixed_atom):
            with self.subTest(raw=raw):
                result = collect(self.seed, LATER,
                                 simulate({SOURCES["first"]: raw, SOURCES["second"]: rss("new")}), SOURCES)
                self.assertTrue(result["sources"]["first"]["ok"])
                self.assertEqual(result["sources"]["first"]["entries"], 2)
                self.assertTrue(result["sources"]["second"]["ok"])
                rows = {row["title"]: row["published"] for row in result["items"]}
                self.assertIsNone(rows["undated"])
                self.assertEqual(rows["valid"], "2026-12-14T07:00:00+00:00")
                self.assertIn("new", rows)
                self.assertIn("first", rows)

    def test_future_publication_isolated_in_rss_and_atom(self):
        future_rss = rss("future").replace(b"Mon, 14 Dec 2026 07:00:00 GMT",
                                           b"Mon, 14 Dec 2026 10:00:00 GMT")
        mixed_rss = future_rss.replace(b"</channel></rss>", rss("valid").split(b"<channel>")[1])
        future_atom = (b'<feed><entry><title>future</title>'
                       b'<link href="https://example.com/future"/>'
                       b'<published>2026-12-14T11:00:00+01:00</published></entry></feed>')
        mixed_atom = future_atom.replace(b"</feed>",
            b'<entry><title>valid</title><link href="https://example.com/valid"/>'
            b'<published>2026-12-14T09:00:00Z</published></entry></feed>')
        for raw, count in ((future_rss, 0), (future_atom, 0), (mixed_rss, 1), (mixed_atom, 1)):
            with self.subTest(raw=raw):
                result = collect(self.seed, LATER,
                                 simulate({SOURCES["first"]: raw, SOURCES["second"]: rss("new")}), SOURCES)
                health = result["sources"]["first"]
                self.assertEqual(health["ok"], bool(count))
                self.assertEqual(health["last_ok_at"], (LATER if count else FIRST).isoformat())
                if count:
                    self.assertEqual(health["entries"], count)
                else:
                    self.assertEqual(health["error_kind"], "parse")
                self.assertTrue(result["sources"]["second"]["ok"])
                self.assertEqual({row["title"] for row in result["items"]},
                                 {"first", "second", "new"} | ({"valid"} if count else set()))

    def test_legacy_future_item_removed_and_later_collection_recovers(self):
        from collector import parse
        future = rss("future").replace(b"Mon, 14 Dec 2026 07:00:00 GMT",
                                      b"Mon, 14 Dec 2026 10:00:00 GMT")
        old_future = list(parse(future, "first"))[0]
        prior = dict(self.seed, items=self.seed["items"] + [old_future])
        result = collect(prior, LATER, self.ok, SOURCES)
        self.assertEqual(result["items"], self.seed["items"])
        self.assertIn(old_future, prior["items"])
        recovered = collect(result, LATER + dt.timedelta(hours=1),
                            simulate({SOURCES["first"]: future, SOURCES["second"]: rss("second")}), SOURCES)
        self.assertIn(old_future, recovered["items"])

    def test_clock_regression_keeps_snapshot_and_avoids_network(self):
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder) / "radar.json"
            write_atomic(out, self.seed)
            before = out.read_bytes()
            with self.assertRaisesRegex(ValueError, "clock regression"):
                run(out, FIRST - dt.timedelta(seconds=1), lambda _: self.fail("unexpected fetch"), SOURCES)
            self.assertEqual(out.read_bytes(), before)

    def test_undated_item_recovers_date_without_changing_identity(self):
        raw = rss("undated")
        unknown = raw.replace(b"Mon, 14 Dec 2026 07:00:00 GMT", b"unknown")
        seed = collect({}, FIRST, simulate({SOURCES["first"]: unknown,
                       SOURCES["second"]: rss("second")}), SOURCES)
        old = next(row for row in seed["items"] if row["title"] == "undated")
        self.assertIsNone(old["published"])
        # A different source cannot assign the original source's missing date.
        other = collect(seed, LATER, simulate({SOURCES["first"]: unknown,
                        SOURCES["second"]: raw}), SOURCES)
        self.assertIn(old, other["items"])
        future = raw.replace(b"Mon, 14 Dec 2026 07:00:00 GMT",
                             b"Mon, 14 Dec 2026 10:00:00 GMT")
        premature = collect(seed, LATER, simulate({SOURCES["first"]: future,
                             SOURCES["second"]: rss("second")}), SOURCES)
        self.assertIn(old, premature["items"])
        recovered = collect(seed, LATER, simulate({SOURCES["first"]: raw,
                            SOURCES["second"]: rss("second")}), SOURCES)
        expected = dict(old, published="2026-12-14T07:00:00+00:00")
        self.assertIn(expected, recovered["items"])
        self.assertIsNone(old["published"])
        self.assertEqual(len(recovered["items"]), len(seed["items"]))
        changed = raw.replace(b"Mon, 14 Dec 2026 07:00:00 GMT",
                              b"Mon, 14 Dec 2026 06:00:00 GMT")
        for next_raw in (unknown, changed):
            again = collect(recovered, LATER + dt.timedelta(hours=1),
                            simulate({SOURCES["first"]: next_raw,
                                      SOURCES["second"]: rss("second")}), SOURCES)
            self.assertIn(expected, again["items"])

    def test_recovered_date_persists_on_disk(self):
        raw = rss("undated")
        unknown = raw.replace(b"Mon, 14 Dec 2026 07:00:00 GMT", b"unknown")
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder) / "radar.json"
            self.assertTrue(run(out, FIRST, simulate({SOURCES["first"]: unknown,
                                SOURCES["second"]: rss("second")}), SOURCES))
            self.assertTrue(run(out, LATER, simulate({SOURCES["first"]: raw,
                                SOURCES["second"]: rss("second")}), SOURCES))
            snapshot = json.loads(out.read_text())
            self.assertEqual(next(row["published"] for row in snapshot["items"]
                                  if row["title"] == "undated"),
                             "2026-12-14T07:00:00+00:00")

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

    def test_snapshot_byte_budget_and_atomic_refusal(self):
        from collector import SNAPSHOT_LIMIT, encode_snapshot
        fresh = {"title": "Économie", "id": "fresh"}
        large = {"title": "界" * 100000, "id": "large"}
        huge = {"title": "界" * 200000, "id": "huge"}
        source = dict(self.seed, items=[huge, large, dict(large, id="older"), fresh])
        raw = encode_snapshot(source)
        self.assertLessEqual(len(raw), SNAPSHOT_LIMIT)
        result = json.loads(raw)
        self.assertEqual(result["items"], [large, fresh])
        self.assertEqual(result["items_omitted"], 2)
        self.assertEqual(result["sources"], self.seed["sources"])
        self.assertEqual(len(source["items"]), 4)
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory) / "radar.json"
            write_atomic(out, self.seed)
            before = out.read_bytes()
            with self.assertRaises(ValueError):
                write_atomic(out, dict(self.seed, metadata="x" * SNAPSHOT_LIMIT))
            self.assertEqual(out.read_bytes(), before)
            self.assertEqual(list(out.parent.iterdir()), [out])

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


    def test_sec_contact_is_scoped_and_not_published(self):
        import collector as c
        contact = "ops+feeds@example.org"
        link = "https://www.sec.gov/Archives/edgar/data/123/123456/0000123456-26-000001-index.htm"
        atom = ('<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>8-K - TEST</title>'
                f'<link href="{link}"/><updated>2026-12-14T08:00:00Z</updated></entry></feed>').encode()
        with patch("collector.urllib.request.build_opener") as opener:
            read = opener.return_value.open.return_value.__enter__.return_value.read
            read.return_value = atom
            result = collect({}, FIRST, simulate({SOURCES["first"]: rss("other")}),
                             {c.SEC_SOURCE: c.SEC_URL, "first": SOURCES["first"]}, sec_contact=contact)
            self.assertEqual(opener.return_value.open.call_count, 1)
            req = opener.return_value.open.call_args.args[0]
            self.assertEqual(req.full_url, c.SEC_URL)
            self.assertEqual(req.get_header("User-agent"), "ORION research " + contact)
            self.assertFalse(req.headers)
            self.assertIsNone(opener.call_args.args[0].redirect_request())
            read.assert_called_once_with(MAX_BYTES + 1)
        self.assertEqual(result["sources"][c.SEC_SOURCE]["entries"], 1)
        self.assertTrue(result["sources"]["first"]["ok"])
        self.assertNotIn(contact, json.dumps(result))

    def test_sec_refuses_invalid_configuration(self):
        import collector as c
        with patch("collector.fetch_sec") as send:
            for contact, url in [(None, c.SEC_URL), ("", c.SEC_URL), ("ops", c.SEC_URL),
                                 ("ops@example.org\r\nX: injected", c.SEC_URL),
                                 ("ops@example.org", "https://example.org/redirect")]:
                result = collect({}, FIRST, sources={c.SEC_SOURCE: url}, sec_contact=contact)
                self.assertEqual(result["sources"][c.SEC_SOURCE]["error"], "client_contact_required")
            send.assert_not_called()

    def test_sec_rejects_untrusted_link_or_reflected_contact(self):
        import collector as c
        from urllib.error import HTTPError
        contact = "ops+feeds@example.org"
        link = "https://www.sec.gov/Archives/edgar/data/123/123456/0000123456-26-000001-index.htm"
        feeds = {c.SEC_SOURCE: c.SEC_URL}
        for data in (rss("other"), f'<feed><entry><title>{contact}</title><link href="{link}"/></entry></feed>'.encode(),
                     HTTPError(c.SEC_URL, 403, contact, {}, None)):
            with patch("collector.fetch_sec", side_effect=[data]):
                result = collect(self.seed, LATER, sources=feeds, sec_contact=contact)
                self.assertFalse(result["sources"][c.SEC_SOURCE]["ok"])
                self.assertNotIn(contact, json.dumps(result))
                self.assertEqual(result["items"], self.seed["items"])

    def test_globe_refusal_waits_one_day_without_resetting_clock(self):
        import collector as c
        from urllib.error import HTTPError
        feeds = {"GlobeNewswire": c.GLOBE_URL}
        self.assertIn("/13-Earnings", c.GLOBE_URL)
        for status in (403, 429):
            failed = collect(self.seed, FIRST, simulate({c.GLOBE_URL: HTTPError(
                c.GLOBE_URL, status, "private", {}, None)}), feeds)
            self.assertNotIn("private", json.dumps(failed))
            waiting = collect(failed, LATER, lambda _: self.fail("unexpected retry"), feeds)
            self.assertEqual(waiting["sources"], failed["sources"])
            self.assertEqual(waiting["items"], self.seed["items"])
            recovered = collect(waiting, FIRST + dt.timedelta(days=1), lambda _: rss("new"), feeds)
            self.assertTrue(recovered["sources"]["GlobeNewswire"]["ok"])
            self.assertNotIn("retry_after", recovered["sources"]["GlobeNewswire"])

    def test_globe_honors_longer_retry_after_and_preserves_deadline(self):
        import collector as c
        from urllib.error import HTTPError
        from email.utils import format_datetime
        feeds = {"GlobeNewswire": c.GLOBE_URL, "first": SOURCES["first"]}
        two_days = FIRST + dt.timedelta(days=2)
        for status in (403, 429):
            for header, deadline in (
                    ("172800", two_days), (format_datetime(two_days, usegmt=True), two_days),
                    ("60", FIRST + dt.timedelta(days=1)),
                    ("invalid private header", FIRST + dt.timedelta(days=1)),
                    ("9" * 5000, dt.datetime.max.replace(tzinfo=UTC))):
                with self.subTest(status=status, header_kind=len(header)):
                    failed = collect(self.seed, FIRST, simulate({
                        c.GLOBE_URL: HTTPError(c.GLOBE_URL, status, "private reason",
                                               {"Retry-After": header}, None),
                        SOURCES["first"]: rss("other")}), feeds)
                    health = failed["sources"]["GlobeNewswire"]
                    self.assertEqual(health["retry_after"], deadline.isoformat())
                    self.assertNotIn("private", json.dumps(failed))
                    self.assertTrue(failed["sources"]["first"]["ok"])

                    def retrieve_other(url):
                        self.assertEqual(url, SOURCES["first"])
                        return rss("other")
                    waiting = collect(failed, deadline - dt.timedelta(seconds=1), retrieve_other, feeds)
                    self.assertEqual(waiting["sources"]["GlobeNewswire"], health)
                    self.assertTrue(waiting["sources"]["first"]["ok"])
                    if deadline != dt.datetime.max.replace(tzinfo=UTC):
                        recovered = collect(waiting, deadline, simulate({
                            c.GLOBE_URL: rss("recovered"), SOURCES["first"]: rss("other")}), feeds)
                        self.assertTrue(recovered["sources"]["GlobeNewswire"]["ok"])
                        self.assertNotIn("retry_after", recovered["sources"]["GlobeNewswire"])
