"""Public RSS and disclosure collector. No credentials, paid APIs or trading."""
import csv
import datetime as dt
import hashlib
import json
import os
import pathlib
import re
import tempfile
import unicodedata
import urllib.request
import xml.etree.ElementTree as ET
from contextlib import suppress
from email.utils import parsedate_to_datetime
from http.client import HTTPException
from urllib.error import HTTPError
from urllib.parse import urlsplit

import twse_disclosures

SEC_SOURCE = "SEC filings"

SEC_URL = "https://www.sec.gov/cgi-bin/browse-edgar?action=getcurrent&type=8-K&output=atom"
# Official Earnings Releases and Operating Results RSS at globenewswire.com/rss/list.
GLOBE_URL = ("https://www.globenewswire.com/RssFeed/subjectcode/"
             "13-Earnings%20Releases%20and%20Operating%20Results/feedTitle/"
             "GlobeNewswire%20-%20Earnings%20Releases%20and%20Operating%20Results")
SOURCES = {
    "Federal Reserve": "https://www.federalreserve.gov/feeds/press_all.xml",
    "ECB": "https://www.ecb.europa.eu/rss/press.html",
    SEC_SOURCE: SEC_URL,
    twse_disclosures.SOURCE: twse_disclosures.URL,
    "GlobeNewswire": GLOBE_URL
}
OUT = pathlib.Path("data/radar.json")
UTC = dt.timezone.utc
MAX_BYTES = 4_000_000
MAX_ITEMS = 500

def public_feed_link(link):
    if not link.startswith(('https://', 'http://')) or '\\' in link:
        return False
    if any(ch.isspace() or ord(ch) < 32 or ord(ch) == 127 for ch in link):
        return False
    try:
        parts = urlsplit(link)
        port = parts.port
        return bool(parts.hostname and parts.username is None and parts.password is None
                    and '%' not in parts.netloc and (port is None or port > 0))
    except ValueError:
        return False

def publication_stamp(date):
    try:
        try:
            stamp = parsedate_to_datetime(date)
        except (ValueError, TypeError):
            stamp = dt.datetime.fromisoformat(date.replace("Z", "+00:00"))
        return stamp.astimezone(UTC).isoformat() if stamp and stamp.tzinfo else None
    except (ValueError, TypeError, OverflowError):
        # An unusable date is unknown, not a reason to drop other articles.
        return None


def displayable_title(row):
    """Reject titles that would become empty in the Android headline reader."""
    value = row.get("title")
    return isinstance(value, str) and any(
        not ch.isspace() and unicodedata.category(ch) not in ("Cc", "Cf")
        for ch in value
    )


def publication_not_future(row, now):
    """Unknown dates are allowed; known dates must not exceed the check time."""
    try:
        value = row["published"]
        if value is None:
            return True
        stamp = dt.datetime.fromisoformat(value)
        return stamp.tzinfo is not None and stamp <= now
    except (KeyError, TypeError, ValueError, OverflowError):
        return False


def parse(raw, source):
    try:
        root = ET.fromstring(raw)
    except LookupError:
        raise ValueError("Unsupported XML encoding") from None
    if root.tag == "rss" and root.find("channel") is not None:
        nodes = root.findall("./channel/item")
    elif root.tag in ("feed", "{http://www.w3.org/2005/Atom}feed"):
        atom_ns = "{http://www.w3.org/2005/Atom}" if root.tag.startswith("{") else ""
        nodes = root.findall("./" + atom_ns + "entry")
    else:
        raise ValueError("Unsupported RSS/Atom document")
    usable = False
    for node in nodes:
        def get(name):
            # Extensions must not override article metadata or its timestamp.
            child = node.find(("" if root.tag == "rss" else atom_ns) + name)
            return (child.text or "").strip() if child is not None else ""
        title = get("title")
        if root.tag == "rss":
            link = get("link")
            if not link:
                el = node.find("link")
                link = el.get("href", "") if el is not None else ""
        else:
            # Atom's absent rel means alternate (RFC 4287 section 4.2.7.2).
            # Ignore self, enclosure and other non-article relations.
            link = ""
            tag = "{http://www.w3.org/2005/Atom}link" if root.tag.startswith("{") else "link"
            for el in node.findall(tag):
                href = el.get("href", "")
                if el.get("rel", "alternate") in ("alternate", "http://www.iana.org/assignments/relation/alternate") and public_feed_link(href):
                    link = href
                    break
        if not title or not public_feed_link(link):
            continue
        date = get("pubDate") or get("published") or get("updated")
        published = publication_stamp(date)
        usable = True
        yield {"id": hashlib.sha256(link.encode()).hexdigest(), "title": title,
               "url": link, "source": source, "published": published,
               "status": "unreviewed"}
    if nodes and not usable:
        raise ValueError("Feed contains no usable entries")

def valid_sec_contact(value):
    """Conservative syntax check for a monitored ASCII role mailbox."""
    if not value or len(value) > 254 or value.count("@") != 1:
        return False
    local, domain = value.split("@")
    return (len(local) <= 64 and not local.startswith(".") and not local.endswith(".")
            and ".." not in local and bool(re.fullmatch(r"[a-zA-Z0-9._%+-]+", local))
            and bool(re.fullmatch(r"(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\.)+[a-zA-Z]{2,63}", domain)))


class NoSecRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def fetch_sec(contact):
    # The mailbox never goes into a URL, a generic request or a redirect.
    if not valid_sec_contact(contact):
        raise ValueError("Invalid SEC contact")
    req = urllib.request.Request(SEC_URL)
    req.add_unredirected_header("User-Agent", "ORION research " + contact)
    with urllib.request.build_opener(NoSecRedirect()).open(req, timeout=20) as res:
        return res.read(MAX_BYTES + 1)


def globe_cooling_down(old, now):
    if old.get("http_status") not in (403, 429):
        return False
    try:
        retry = dt.datetime.fromisoformat(old["retry_after"])
        return retry.tzinfo is not None and now < retry
    except (TypeError, ValueError, KeyError, OverflowError):
        return False


def globe_retry_deadline(now, value):
    """Honor a longer server Retry-After without shortening the one-day pause."""
    now = now.astimezone(UTC)
    minimum = now + dt.timedelta(days=1)
    if not isinstance(value, str):
        return minimum
    value = value.strip()
    if value.isascii() and value.isdecimal():
        digits = value.lstrip("0") or "0"
        try:
            if len(digits) > 12:
                raise OverflowError
            requested = now + dt.timedelta(seconds=int(digits))
        except OverflowError:
            requested = dt.datetime.max.replace(tzinfo=UTC)
    else:
        try:
            requested = parsedate_to_datetime(value)
            if requested.tzinfo is None:
                return minimum
            requested = requested.astimezone(UTC)
        except (ValueError, TypeError, OverflowError):
            return minimum
    return max(minimum, requested)


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "ORION research public feed reader"})
    with urllib.request.urlopen(req, timeout=20) as res:
        return res.read(MAX_BYTES + 1)


def retained_success(previous, now, prior_check=None):
    """Never republish a success later than its own observation or the new check."""
    if not isinstance(previous, dict):
        return None
    value = previous.get("last_ok_at")
    if not isinstance(value, str) or len(value) > 64 or not re.fullmatch(
            r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(?:\.[0-9]{1,6})?(?:Z|[+-](?:(?:0[0-9]|1[0-7]):[0-5][0-9]|18:00))", value):
        return None
    try:
        stamp = dt.datetime.fromisoformat(value.replace("Z", "+00:00")).astimezone(UTC)
        if stamp > now or (prior_check is not None and stamp > prior_check):
            return None
        # A legacy undated snapshot cannot establish a success at this new check.
        if stamp == now and prior_check != now:
            return None
        return stamp.isoformat()
    except (ValueError, TypeError, OverflowError):
        return None


def collect_tpex(previous, now, retrieve, *, prior_check=None):
    """Keep aggregate coverage independent of the news-feed health contract."""
    result = {"ok": False, "url": twse_disclosures.TPEX_CATALOG,
              "attribution": ("Securities and Futures Bureau, Financial Supervisory Commission (Taiwan), 2015 — "
                              "Important daily information for OTC companies (dataset 18418)"),
              "license": twse_disclosures.LICENSE}
    stamp = retained_success(previous, now, prior_check)
    if stamp is not None:
        try:
            edition = dt.date.fromisoformat(previous["edition_date"])
            last = dt.datetime.fromisoformat(stamp)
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


def remember_item(items, item):
    """Enrich an undated entry only with a date from its original source and link."""
    previous = items.setdefault(item["id"], item)
    if (previous["published"] is None and item["published"] is not None
            and previous["source"] == item["source"] and previous["url"] == item["url"]):
        items[item["id"]] = dict(previous, published=item["published"])


def collect(previous, now, retrieve=fetch, sources=None, *, sec_contact=None):
    """Reuse the last good items; advance each source clock only on success."""
    use_tpex = sources is None
    sources = SOURCES if sources is None else sources
    checked_at = now.astimezone(UTC).isoformat()
    prior_check = None
    if "checked_at" in previous:
        prior_check = dt.datetime.fromisoformat(previous["checked_at"])
        if prior_check.tzinfo is None or prior_check > now:
            raise ValueError("Radar check clock regression")
    # Earlier versions could publish a future date that poisons the entire Android list.
    items = {x["id"]: x for x in previous.get("items", [])
             if publication_not_future(x, now) and displayable_title(x)}
    old_health = previous.get("sources", {})
    health = {}
    for source, url in sources.items():
        old = old_health.get(source, {})
        if not isinstance(old, dict):
            old = {}
        last_ok_at = retained_success(old, now, prior_check)
        failed = {"ok": False, "last_ok_at": last_ok_at}
        is_disclosure = source == twse_disclosures.SOURCE and url == twse_disclosures.URL
        previous_edition = (retained_disclosure_edition(dict(old, last_ok_at=last_ok_at))
                            if is_disclosure and last_ok_at is not None else None)
        if previous_edition is not None:
            failed["edition_date"] = previous_edition
        is_globe = source == "GlobeNewswire" and url == GLOBE_URL
        if is_globe and globe_cooling_down(old, now):
            health[source] = dict(failed, error="HTTPError", error_kind="http",
                                  http_status=old["http_status"], retry_after=old["retry_after"])
            continue
        if source == SEC_SOURCE and (url != SEC_URL or not valid_sec_contact(sec_contact)):
            health[source] = dict(failed, error="client_contact_required", error_kind="configuration")
            continue
        try:
            raw = fetch_sec(sec_contact) if source == SEC_SOURCE else retrieve(url)
        except HTTPError as exc:
            status = exc.code
            health[source] = dict(failed, error="HTTPError", error_kind="http")
            if type(status) is int and 100 <= status <= 599:
                health[source]["http_status"] = status
                if is_globe and status in (403, 429):
                    retry_header = exc.headers.get("Retry-After") if exc.headers is not None else None
                    health[source]["retry_after"] = globe_retry_deadline(now, retry_header).isoformat()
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
                if source == SEC_SOURCE:
                    # Only publish EDGAR index metadata. Fail closed on echoes.
                    for row in found:
                        if (not re.fullmatch(r"https://www\.sec\.gov/Archives/edgar/data/[0-9]+/[0-9]+/[0-9-]+-index\.html?", row["url"])
                                or "@" in row["title"] or "%" in row["title"]):
                            raise ValueError("Unexpected EDGAR metadata")
            # Ignore future announcements, not the healthy entries in the same feed.
            # A nonempty feed with no admissible entries is not a successful check.
            admissible = [row for row in found
                          if publication_not_future(row, now) and displayable_title(row)]
            if found and not admissible:
                raise ValueError("No current radar publications")
            found = admissible
        except (ValueError, ET.ParseError, csv.Error, OverflowError) as exc:
            if is_disclosure:
                print("TWSE 18415 parse failure:", disclosure_failure_code(exc))
            health[source] = dict(failed, error=type(exc).__name__, error_kind="parse")
            continue
        for item in found:
            remember_item(items, item)
        health[source] = {"ok": True, "entries": len(found), "last_ok_at": checked_at}
        if edition is not None:
            health[source]["edition_date"] = edition
    ordered = sorted(items.values(), key=lambda x: x["published"] or "", reverse=True)[:MAX_ITEMS]
    snapshot = {"checked_at": checked_at, "sources": health, "items": ordered}
    if use_tpex:
        snapshot["tpex_coverage"] = collect_tpex(previous.get("tpex_coverage", {}), now, retrieve,
                                                 prior_check=prior_check)
    return snapshot


SNAPSHOT_LIMIT = 524288  # Same byte ceiling as Android and the web reader.


def encode_snapshot(payload):
    """Keep the freshest complete items that fit, even after a huge upstream title."""
    def encode(data):
        return json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf-8")

    original = payload["items"]
    data = dict(payload, items=[])
    encoded = encode(data)
    if len(encoded) > SNAPSHOT_LIMIT:
        raise ValueError("Radar metadata exceeds publication limit")
    reserve = len(encode(dict(data, items_omitted=len(original)))) - len(encoded)
    remaining = SNAPSHOT_LIMIT - len(encoded) - reserve
    for item in original:
        cost = len(encode(item)) + int(bool(data["items"]))
        if cost <= remaining:
            data["items"].append(item)
            remaining -= cost
    if len(data["items"]) < len(original):
        data["items_omitted"] = len(original) - len(data["items"])
    result = encode(data)
    if len(result) > SNAPSHOT_LIMIT:
        raise ValueError("Radar exceeds publication limit")
    return result


def write_atomic(path, payload):
    """Replace the snapshot only after the new data is complete and on disk."""
    path.parent.mkdir(parents=True, exist_ok=True)
    name = None
    try:
        with tempfile.NamedTemporaryFile(mode="wb", dir=path.parent,
                                         prefix=".radar-", delete=False) as handle:
            name = handle.name
            handle.write(encode_snapshot(payload))
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(name, path)
    finally:
        if name is not None:
            pathlib.Path(name).unlink(missing_ok=True)


def run(path, now, retrieve=fetch, sources=None, *, sec_contact=None):
    previous = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    snapshot = collect(previous, now, retrieve, sources, sec_contact=sec_contact)
    write_atomic(path, snapshot)
    return any(s["ok"] for s in snapshot["sources"].values())


def main():
    if not run(OUT, dt.datetime.now(UTC), sec_contact=os.environ.get("ORION_SEC_CONTACT")):
        raise SystemExit("All feeds failed; check source health")


if __name__ == "__main__":
    main()
