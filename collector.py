"""Public RSS and disclosure collector. No credentials, paid APIs or trading."""
import csv
import datetime as dt
import hashlib
import json
import os
import pathlib
import re
import tempfile
import urllib.request
import xml.etree.ElementTree as ET
from contextlib import suppress
from email.utils import parsedate_to_datetime
from http.client import HTTPException
from urllib.error import HTTPError

import twse_disclosures

SEC_SOURCE = "SEC filings"

SOURCES = {
    "Federal Reserve": "https://www.federalreserve.gov/feeds/press_all.xml",
    "ECB": "https://www.ecb.europa.eu/rss/press.html",
    SEC_SOURCE: "https://www.sec.gov/cgi-bin/browse-edgar?action=getcurrent&type=8-K&output=atom",
    twse_disclosures.SOURCE: twse_disclosures.URL,
    "GlobeNewswire": "https://www.globenewswire.com/RssFeed/subjectcode/01-Financial%20Information/feedTitle/GlobeNewswire%20-%20Financial%20Information"
}
OUT = pathlib.Path("data/radar.json")
UTC = dt.timezone.utc
MAX_BYTES = 4_000_000
MAX_ITEMS = 500

def parse(raw, source):
    root = ET.fromstring(raw)
    if root.tag == "rss" and root.find("channel") is not None:
        nodes = root.findall("./channel/item")
    elif root.tag in ("feed", "{http://www.w3.org/2005/Atom}feed"):
        nodes = root.findall("./{*}entry")
    else:
        raise ValueError("Unsupported RSS/Atom document")
    for node in nodes:
        def get(name):
            child = node.find("{*}" + name)
            return (child.text or "").strip() if child is not None else ""
        title = get("title")
        link = get("link")
        if not link:
            el = node.find("{*}link")
            link = el.get("href", "") if el is not None else ""
        if not title or not link.startswith(("https://", "http://")):
            continue
        date = get("pubDate") or get("published") or get("updated")
        try:
            stamp = parsedate_to_datetime(date)
        except (ValueError, TypeError):
            try:
                stamp = dt.datetime.fromisoformat(date.replace("Z", "+00:00"))
            except ValueError:
                stamp = None
        published = stamp.astimezone(UTC).isoformat() if stamp and stamp.tzinfo else None
        yield {"id": hashlib.sha256(link.encode()).hexdigest(), "title": title,
               "url": link, "source": source, "published": published,
               "status": "unreviewed"}

def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "ORION research public feed reader"})
    with urllib.request.urlopen(req, timeout=20) as res:
        return res.read(MAX_BYTES + 1)


def collect_tpex(previous, now, retrieve):
    """Keep aggregate coverage independent of the news-feed health contract."""
    result = {"ok": False, "url": twse_disclosures.TPEX_CATALOG,
              "attribution": ("Securities and Futures Bureau, Financial Supervisory Commission (Taiwan), 2015 — "
                              "Important daily information for OTC companies (dataset 18418)"),
              "license": twse_disclosures.LICENSE}
    if isinstance(previous, dict):
        try:
            edition = dt.date.fromisoformat(previous["edition_date"])
            last = dt.datetime.fromisoformat(previous["last_ok_at"])
            count = previous["distinct_issuer_codes"]
            if type(count) is int and 0 < count <= twse_disclosures.MAX_ROWS and last.tzinfo:
                if last <= now and edition <= last.astimezone(twse_disclosures.TAIPEI).date():
                    result.update(edition_date=edition.isoformat(),
                                  last_ok_at=last.astimezone(UTC).isoformat(),
                                  distinct_issuer_codes=count)
        except (KeyError, TypeError, ValueError, OverflowError):
            pass
    try:
        raw = retrieve(twse_disclosures.TPEX_URL)
        if len(raw) > MAX_BYTES:
            raise ValueError("Feed too large")
        edition, count = twse_disclosures.tpex_coverage(raw, now)
        if edition < result.get("edition_date", ""):
            raise ValueError("Edition older than last accepted")
    except (OSError, ValueError, csv.Error, HTTPException):
        return result
    return dict(result, ok=True, last_ok_at=now.astimezone(UTC).isoformat(),
                edition_date=edition, distinct_issuer_codes=count)


def is_html_document(raw):
    # A provider error may still have HTTP 200. This isn't RSS and isn't
    # a confirmed HTTP refusal. Detect a bounded document prefix only.
    prefix = raw[:1024].removeprefix(b"\xef\xbb\xbf").lstrip()
    return re.match(rb"<(?:!doctype[ \t\r\n]+html|html|head|body)(?=[ \t\r\n>/])",
                    prefix, re.IGNORECASE) is not None


def retained_disclosure_edition(previous):
    """Keep only a canonical edition supported by a dated prior success."""
    try:
        text = previous["edition_date"]
        edition = dt.date.fromisoformat(text)
        last = dt.datetime.fromisoformat(previous["last_ok_at"])
        if text == edition.isoformat() and last.tzinfo and edition <= last.astimezone(twse_disclosures.TAIPEI).date():
            return text
    except (KeyError, TypeError, ValueError, OverflowError):
        pass
    return None


def disclosure_failure_code(exc):
    """Only log fixed codes. Exception text may contain untrusted feed data."""
    if isinstance(exc, UnicodeDecodeError):
        return "encoding"
    if isinstance(exc, csv.Error):
        return "csv_syntax"
    return {
        "Unknown disclosure CSV header": "header",
        "Invalid disclosure row": "row_shape_or_limit",
        "Invalid ROC date": "roc_date",
        "Stale, future or mixed disclosure export": "edition_dates",
        "No verifiable export date": "empty_export",
        "Invalid disclosure time": "time",
        "Future disclosure": "future_disclosure",
        "Edition older than last accepted": "edition_regression",
        "day is out of range for month": "calendar_day",
        "month must be in 1..12": "calendar_month",
    }.get(str(exc), "unclassified")


def collect(previous, now, retrieve=fetch, sources=None):
    """Reuse the last good items; advance each source clock only on success."""
    use_tpex = sources is None
    sources = SOURCES if sources is None else sources
    checked_at = now.astimezone(UTC).isoformat()
    items = {x["id"]: x for x in previous.get("items", [])}
    old_health = previous.get("sources", {})
    health = {}
    for source, url in sources.items():
        last_ok_at = old_health.get(source, {}).get("last_ok_at")
        # No accountable contact was configured for this public job. Keep
        # the source visible as unavailable without making a generic request.
        failed = {"ok": False, "last_ok_at": last_ok_at}
        is_disclosure = source == twse_disclosures.SOURCE and url == twse_disclosures.URL
        previous_edition = retained_disclosure_edition(old_health.get(source, {})) if is_disclosure else None
        if previous_edition is not None:
            failed["edition_date"] = previous_edition
        if source == SEC_SOURCE:
            health[source] = dict(failed, error="client_contact_required", error_kind="configuration")
            continue
        try:
            raw = retrieve(url)
        except HTTPError as exc:
            status = exc.code
            health[source] = dict(failed, error="HTTPError", error_kind="http")
            if type(status) is int and 100 <= status <= 599:
                health[source]["http_status"] = status
            # Never include the reason, response headers, body or exception URL.
            with suppress(OSError):
                exc.close()
            continue
        except (OSError, HTTPException) as exc:
            health[source] = dict(failed, error=type(exc).__name__, error_kind="transport")
            continue
        if len(raw) > MAX_BYTES:
            health[source] = dict(failed, error="feed_too_large", error_kind="limit")
            continue
        if is_disclosure and is_html_document(raw):
            health[source] = dict(failed, error="unexpected_html", error_kind="response_format")
            continue
        edition = None
        try:
            if is_disclosure:
                found, edition = twse_disclosures.parse(raw, now)
                if previous_edition is not None and edition < previous_edition:
                    raise ValueError("Edition older than last accepted")
            else:
                found = list(parse(raw, source))
        except (ValueError, ET.ParseError, csv.Error, OverflowError) as exc:
            if is_disclosure:
                print("TWSE 18415 parse failure:", disclosure_failure_code(exc))
            health[source] = dict(failed, error=type(exc).__name__, error_kind="parse")
            continue
        for item in found:
            items.setdefault(item["id"], item)
        health[source] = {"ok": True, "entries": len(found), "last_ok_at": checked_at}
        if edition is not None:
            health[source]["edition_date"] = edition
    ordered = sorted(items.values(), key=lambda x: x["published"] or "", reverse=True)[:MAX_ITEMS]
    snapshot = {"checked_at": checked_at, "sources": health, "items": ordered}
    if use_tpex:
        snapshot["tpex_coverage"] = collect_tpex(previous.get("tpex_coverage", {}), now, retrieve)
    return snapshot


def write_atomic(path, payload):
    """Replace the snapshot only after the new data is complete and on disk."""
    path.parent.mkdir(parents=True, exist_ok=True)
    name = None
    try:
        with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=path.parent,
                                         prefix=".radar-", delete=False) as handle:
            name = handle.name
            json.dump(payload, handle, ensure_ascii=False, indent=2)
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(name, path)
    finally:
        if name is not None:
            pathlib.Path(name).unlink(missing_ok=True)


def run(path, now, retrieve=fetch, sources=None):
    previous = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    snapshot = collect(previous, now, retrieve, sources)
    write_atomic(path, snapshot)
    return any(s["ok"] for s in snapshot["sources"].values())


def main():
    if not run(OUT, dt.datetime.now(UTC)):
        raise SystemExit("All feeds failed; check source health")


if __name__ == "__main__":
    main()
