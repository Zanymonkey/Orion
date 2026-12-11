"""Public RSS collector. No credentials, paid APIs or trading."""
import datetime as dt
import hashlib
import json
import pathlib
import urllib.request
import xml.etree.ElementTree as ET
from email.utils import parsedate_to_datetime

SOURCES = {
    "Federal Reserve": "https://www.federalreserve.gov/feeds/press_all.xml",
    "ECB": "https://www.ecb.europa.eu/rss/press.html",
    "SEC filings": "https://www.sec.gov/cgi-bin/browse-edgar?action=getcurrent&type=8-K&output=atom",
    "GlobeNewswire": "https://www.globenewswire.com/RssFeed/subjectcode/01-Financial%20Information/feedTitle/GlobeNewswire%20-%20Financial%20Information"
}
OUT = pathlib.Path("data/radar.json")
UTC = dt.timezone.utc

def parse(raw, source):
    root = ET.fromstring(raw)
    for node in root.findall(".//item") + root.findall(".//{*}entry"):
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

def main():
    now = dt.datetime.now(UTC)
    old = json.loads(OUT.read_text()) if OUT.exists() else {}
    items = {x["id"]: x for x in old.get("items", [])}
    health = {}
    for source, url in SOURCES.items():
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "ORION research RSS reader"})
            with urllib.request.urlopen(req, timeout=20) as res:
                raw = res.read(4_000_001)
            if len(raw) > 4_000_000:
                raise ValueError("feed too large")
            found = list(parse(raw, source))
            for item in found:
                items.setdefault(item["id"], item)
            health[source] = {"ok": True, "entries": len(found)}
        except Exception as exc:
            health[source] = {"ok": False, "error": type(exc).__name__}
    ordered = sorted(items.values(), key=lambda x: x["published"] or "", reverse=True)[:500]
    OUT.parent.mkdir(exist_ok=True)
    OUT.write_text(json.dumps({"checked_at": now.isoformat(), "sources": health, "items": ordered}, ensure_ascii=False, indent=2))
    if not any(x["ok"] for x in health.values()):
        raise SystemExit("All feeds failed; check source health")

if __name__ == "__main__":
    main()
