"""Minimal public outputs from the official TWSE and TPEx disclosure exports."""
import csv
import datetime as dt
import hashlib
import io
import re
from zoneinfo import ZoneInfo

SOURCE = "TWSE/FSC — informations réglementaires (jeu 18415)"
URL = "https://mopsfin.twse.com.tw/opendata/t187ap04_L.csv"
CATALOG = "https://data.gov.tw/en/datasets/18415"
TPEX_URL = "https://mopsfin.twse.com.tw/opendata/t187ap04_O.csv"
TPEX_CATALOG = "https://data.gov.tw/en/datasets/18418"
LICENSE = "https://data.gov.tw/en/license"
HEADER = ("出表日期", "發言日期", "發言時間", "公司代號", "公司名稱", "主旨", "符合條款", "事實發生日", "說明")
TAIPEI = ZoneInfo("Asia/Taipei")
MAX_ROWS = 5_000
CODE = "2330"


def roc(value):
    if not re.fullmatch(r"[0-9]{7}", value) or int(value[:3]) < 1:
        raise ValueError("Invalid ROC date")
    return dt.date(int(value[:3]) + 1911, int(value[3:5]), int(value[5:7]))


def edition_rows(raw, now):
    reader = csv.reader(io.StringIO(raw.decode("utf-8-sig"), newline=""), strict=True)
    if tuple(next(reader, ())) != HEADER:
        raise ValueError("Unknown disclosure CSV header")
    today = now.astimezone(TAIPEI).date()
    edition = None
    for index, row in enumerate(reader, 1):
        if index > MAX_ROWS or len(row) != len(HEADER):
            raise ValueError("Invalid disclosure row")
        day = roc(row[0])
        if not today - dt.timedelta(days=3) <= day <= today or edition not in (None, day):
            raise ValueError("Stale, future or mixed disclosure export")
        edition = day
        yield day, row
    if edition is None:
        raise ValueError("No verifiable export date")


def tpex_coverage(raw, now):
    """Count distinct codes in one edition, not all listings or all SMEs."""
    codes = set()
    for edition, row in edition_rows(raw, now):
        code = row[3]
        if not re.fullmatch(r"[0-9][0-9A-Z]{3,5}", code):
            raise ValueError("Invalid OTC issuer code")
        codes.add(code)
    return edition.isoformat(), len(codes)


def parse(raw, now):
    notices = {}
    for day, row in edition_rows(raw, now):
        if row[3] != CODE:
            continue
        posted = roc(row[1])
        if not re.fullmatch(r"[0-9]{6}", row[2]):
            raise ValueError("Invalid disclosure time")
        hour, minute, second = (int(row[2][i:i + 2]) for i in (0, 2, 4))
        local = dt.datetime.combine(posted, dt.time(hour, minute, second), TAIPEI)
        if local > now or posted > day:
            raise ValueError("Future disclosure")
        published = local.astimezone(dt.timezone.utc).isoformat()
        clause = re.fullmatch(r"第([0-9]{1,3})款", row[6].strip())
        clause = clause.group(1) if clause else ""
        key = hashlib.sha256(f"{CODE}:{published}:{clause}".encode()).hexdigest()
        title = "TSMC (2330) : déclaration réglementaire publiée" + (f" (clause {clause})" if clause else "")
        # Do not publish free text, names or descriptions. No signal is inferred.
        notices[key] = dict(id=key, title=title, url=CATALOG, source=SOURCE,
                            published=published, status="unreviewed", license=LICENSE)
    return list(notices.values()), day.isoformat()
