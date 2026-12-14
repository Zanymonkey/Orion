"""Published TWSE closure dates for classifying daily collection logs.

TWSE / FSC dataset 11761 (Open Government Data License v1.0).
https://data.gov.tw/en/datasets/11761
Dates only, normalized to ISO and weekends omitted; checked 2026-12-14.
2026-12-25: TWSE notice 1150207467.
https://wwwc.twse.com.tw/IIH2/en/announce/
2027: TWSE ROC year 116 schedule (planned, not actual market status).
https://www.twse.com.tw/holidaySchedule/holidaySchedule?response=html
"""

from datetime import date, timedelta

FIRST = date(2026, 12, 24)
LAST = date(2027, 12, 31)
CLOSED = frozenset(map(date.fromisoformat, (
    "2026-12-25",
    "2027-01-01",
    "2027-02-02", "2027-02-03", "2027-02-04", "2027-02-05",
    "2027-02-08", "2027-02-09", "2027-02-10",
    "2027-03-01", "2027-04-05", "2027-04-06", "2027-04-30",
    "2027-06-09", "2027-09-15", "2027-09-28", "2027-10-11", "2027-10-25",
    "2027-12-24", "2027-12-31",
)))


def known_market_day(day):
    if not FIRST <= day <= LAST:
        return None
    return day.weekday() < 5 and day not in CLOSED


def session_status(session, today):
    """Classify a validated session against the planned Taipei calendar."""
    market_today = known_market_day(today)
    if session == today:
        return "unexpected_on_planned_closure" if market_today is False else "same_day"
    if market_today is None:
        return "prior_session_calendar_unknown"
    if market_today:
        return "prior_session_on_planned_trading_day"

    previous = today - timedelta(days=1)
    while known_market_day(previous) is False:
        previous -= timedelta(days=1)
    if known_market_day(previous) is None:
        return "prior_session_calendar_unknown"
    if session == previous:
        return "last_planned_session_on_closure"
    return "unexpected_session_on_planned_closure"
