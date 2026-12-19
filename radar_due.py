"""Use real bulletin pushes as a fallback. Scheduled and manual runs always collect."""
import datetime as dt
import json
import os
from pathlib import Path
import re
import subprocess


def globe_pause_expired(source, now):
    """An expired, dated refusal is eligible for the existing fallback."""
    if not isinstance(source, dict) or source.get("ok") is not False:
        return False
    if source.get("http_status") not in (403, 429):
        return False
    try:
        retry = dt.datetime.fromisoformat(source["retry_after"])
        return retry.tzinfo is not None and retry <= now
    except (ValueError, KeyError, TypeError, OverflowError):
        return False


def due(event, paths, raw, now):
    if event != "push" or "data/alerts.json" not in paths:
        return True
    if any(p in {"collector.py", "radar_due.py", "twse_disclosures.py", "publish_radar.py",
                 ".github/workflows/radar.yml"} for p in paths):
        return True
    try:
        snap = json.loads(raw)
        stamp = dt.datetime.fromisoformat(snap["checked_at"].replace("Z", "+00:00"))
        age = now - stamp
        if globe_pause_expired(snap["sources"].get("GlobeNewswire"), now):
            return True
        healthy = any(s.get("ok") is True for s in snap["sources"].values())
        return not (healthy and dt.timedelta() <= age < dt.timedelta(hours=2))
    except (ValueError, KeyError, TypeError, AttributeError, OverflowError):
        return True


def main():
    before = os.environ.get("BEFORE", "")
    paths = []
    if re.fullmatch("[0-9a-f]{40}", before) and before != "0" * 40:
        result = subprocess.run(["git", "diff", "--name-only", "-z", before, "HEAD", "--"],
                                capture_output=True)
        if result.returncode == 0:
            paths = result.stdout.decode("utf8", "replace").split("\0")
    path = Path("data/radar.json")
    raw = path.read_bytes() if path.is_file() else b""
    refresh = due(os.environ.get("GITHUB_EVENT_NAME"), paths, raw, dt.datetime.now(dt.timezone.utc))
    print("collect=" + str(refresh).lower())


if __name__ == "__main__":
    main()
