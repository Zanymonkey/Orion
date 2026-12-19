import datetime as dt
import json
import unittest
from radar_due import due


class RadarFallback(unittest.TestCase):
    def test_only_recent_healthy_bulletin_push_can_skip(self):
        now = dt.datetime(2026, 12, 18, 19, tzinfo=dt.timezone.utc)
        paths = ["data/alerts.json", "data/alerts-archive/2026-12.json"]
        def snap(minutes, ok=True):
            return json.dumps({"checked_at": (now - dt.timedelta(minutes=minutes)).isoformat(),
                               "sources": {"ECB": {"ok": ok}}})
        self.assertFalse(due("push", paths, snap(119), now))
        for raw in (snap(120), snap(-1), snap(30, False), "{}", "bad"):
            self.assertTrue(due("push", paths, raw, now))
        for event in ("schedule", "workflow_dispatch"):
            self.assertTrue(due(event, paths, snap(5), now))
        for changes in ([], ["collector.py"], paths + ["collector.py"]):
            self.assertTrue(due("push", changes, snap(1), now))

    def test_bulletin_push_can_resume_expired_globe_pause(self):
        now = dt.datetime(2026, 12, 19, 22, tzinfo=dt.timezone.utc)
        paths = ["data/alerts.json"]
        def snapshot(status, retry, ok=False, source="GlobeNewswire"):
            return json.dumps({"checked_at": (now - dt.timedelta(minutes=5)).isoformat(),
                               "sources": {"ECB": {"ok": True}, source: {
                                   "ok": ok, "http_status": status, "retry_after": retry}}})
        for status in (403, 429):
            for seconds, expected in ((-1, True), (0, True), (1, False), (172800, False)):
                with self.subTest(status=status, seconds=seconds):
                    retry = (now + dt.timedelta(seconds=seconds)).isoformat()
                    self.assertEqual(due("push", paths, snapshot(status, retry), now), expected)
        for retry in (None, "invalid", "2026-12-19T21:59:59"):
            self.assertFalse(due("push", paths, snapshot(403, retry), now))
        self.assertFalse(due("push", paths, snapshot(503, now.isoformat()), now))
        self.assertFalse(due("push", paths, snapshot(403, now.isoformat(), ok=True), now))
        self.assertFalse(due("push", paths, snapshot(403, now.isoformat(), source="other"), now))
