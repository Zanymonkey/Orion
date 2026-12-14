from datetime import date
import unittest

from twse_calendar import session_status


def status(session, today):
    return session_status(date.fromisoformat(session), date.fromisoformat(today))


class TwseCalendarTests(unittest.TestCase):
    def test_december_closure_and_weekend(self):
        for day in ("2026-12-25", "2026-12-26", "2026-12-27"):
            with self.subTest(day=day):
                self.assertEqual(status("2026-12-24", day), "last_planned_session_on_closure")
        self.assertEqual(status("2026-12-24", "2026-12-28"), "prior_session_on_planned_trading_day")
        self.assertEqual(status("2026-12-23", "2026-12-25"), "unexpected_session_on_planned_closure")
        self.assertEqual(status("2026-12-25", "2026-12-25"), "unexpected_on_planned_closure")

    def test_settlement_only_and_reopening(self):
        for day in ("2027-02-02", "2027-02-03", "2027-02-10"):
            with self.subTest(day=day):
                self.assertEqual(status("2027-02-01", day), "last_planned_session_on_closure")
        self.assertEqual(status("2027-02-01", "2027-02-11"), "prior_session_on_planned_trading_day")

    def test_same_day_is_based_on_data(self):
        self.assertEqual(status("2026-12-14", "2026-12-14"), "same_day")
        self.assertEqual(status("2027-02-11", "2027-02-11"), "same_day")

    def test_no_assumption_outside_coverage(self):
        self.assertEqual(status("2026-12-11", "2026-12-14"), "prior_session_calendar_unknown")
        self.assertEqual(status("2027-12-30", "2028-01-01"), "prior_session_calendar_unknown")
