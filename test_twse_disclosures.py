import csv
import datetime as dt
import io
import unittest
from urllib.error import URLError

from collector import collect
from twse_disclosures import CATALOG, HEADER, SOURCE, URL, parse

NOW = dt.datetime(2026, 12, 14, 17, tzinfo=dt.timezone.utc)
ROW = ("1151214", "1151214", "153544", "2330", "Private name fixture",
       "Unpublished subject fixture", "第10款", "1151214", "Private description fixture")


def fixture(*rows):
    buf = io.StringIO(newline="")
    writer = csv.writer(buf)
    writer.writerow(HEADER)
    writer.writerows(rows)
    return buf.getvalue().encode("utf-8-sig")


class DisclosuresTests(unittest.TestCase):
    def test_selects_pilot_without_publishing_source_text(self):
        other = ROW[:3] + ("1111",) + ROW[4:]
        notices, date = parse(fixture(ROW, ROW, other), NOW)
        self.assertEqual(date, "2026-12-14")
        self.assertEqual(len(notices), 1)
        self.assertEqual(notices[0]["published"], "2026-12-14T07:35:44+00:00")
        self.assertEqual(notices[0]["url"], CATALOG)
        self.assertEqual(notices[0]["status"], "unreviewed")
        self.assertEqual(notices[0]["source"], SOURCE)
        self.assertTrue(notices[0]["title"].endswith("(clause 10)"))
        self.assertNotIn("fixture", repr(notices))

    def test_no_pilot_disclosure_is_valid_not_news(self):
        other = ROW[:3] + ("1111",) + ROW[4:]
        self.assertEqual(parse(fixture(other), NOW), ([], "2026-12-14"))

    def test_unknown_edition_and_future_announcement_rejected(self):
        future = (ROW[0], "1151215", "020000") + ROW[3:]
        stale = ("1151210",) + ROW[1:]
        for raw in (b"<html>not a CSV</html>", fixture(), fixture(future), fixture(stale)):
            with self.subTest(raw=raw[:12]), self.assertRaises(ValueError):
                parse(raw, NOW)

    def test_network_failure_does_not_remove_existing_notice(self):
        prev = collect({}, NOW, lambda _: fixture(ROW), {SOURCE: URL})
        def down(_):
            raise URLError("unavailable")
        result = collect(prev, NOW + dt.timedelta(hours=1), down, {SOURCE: URL})
        self.assertFalse(result["sources"][SOURCE]["ok"])
        self.assertEqual(prev["items"], result["items"])
        self.assertEqual(result["sources"][SOURCE]["last_ok_at"], NOW.isoformat())
