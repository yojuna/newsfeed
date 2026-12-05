#!/usr/bin/env python3
"""Fetches every feed in sources.json and reports whether it answered, how many
items it had and how old its newest item is. Writes a Markdown table to stdout
(and to $GITHUB_STEP_SUMMARY in CI). Never fails the build: feeds come and go.

Usage: scripts/feedcheck.py [--validate] [path/to/sources.json]
  --validate  only check the file itself (unique ids, known types); exits 1 on errors
"""
import concurrent.futures as cf
import json
import os
import re
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone
from email.utils import parsedate_to_datetime

UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
DATE = re.compile(rb"<(pubDate|dc:date|updated|published)>\s*(?:<!\[CDATA\[)?([^<\]]+)")


def parse_date(s):
    try:
        d = parsedate_to_datetime(s)
    except Exception:
        try:
            d = datetime.fromisoformat(s.replace("Z", "+00:00"))
        except Exception:
            return None
    return d if d.tzinfo else d.replace(tzinfo=timezone.utc)


def check(src):
    req = urllib.request.Request(src["url"], headers={"User-Agent": UA})
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            body = r.read()
    except urllib.error.HTTPError as e:
        return src, f"HTTP {e.code}", None, None
    except Exception as e:
        return src, type(e).__name__, None, None
    items = len(re.findall(rb"<item[\s>]|<entry[\s>]", body))
    if not items:
        return src, "no items", 0, None
    now = datetime.now(timezone.utc)
    dates = [d for m in DATE.finditer(body) if (d := parse_date(m.group(2).decode("utf8", "ignore").strip()))]
    past = [d for d in dates if d <= now]
    age = (now - max(past)).days if past else None
    return src, "ok", items, age


def validate(sources):
    errors, seen = [], set()
    for s in sources:
        for key in ("id", "name", "url", "type", "region"):
            if not s.get(key):
                errors.append(f"{s.get('id', s)}: missing {key}")
        if s.get("type") not in ("news", "primary", "policy"):
            errors.append(f"{s.get('id')}: unknown type {s.get('type')!r}")
        if s.get("id") in seen:
            errors.append(f"{s.get('id')}: duplicate id")
        seen.add(s.get("id"))
    return errors


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    path = args[0] if args else "app/src/main/assets/sources.json"
    sources = json.load(open(path))
    errors = validate(sources)
    for e in errors:
        print(f"::error::{e}")
    if "--validate" in sys.argv:
        print(f"{len(sources)} sources, {len(errors)} errors")
        sys.exit(1 if errors else 0)
    with cf.ThreadPoolExecutor(16) as ex:
        results = list(ex.map(check, sources))
    lines = ["| | Source | Type | Region | Items | Newest |", "|---|---|---|---|---|---|"]
    bad = 0
    for src, status, items, age in results:
        stale = age is not None and age > 30
        mark = "✅" if status == "ok" and not stale else ("🕸️" if status == "ok" else "❌")
        if mark != "✅":
            bad += 1
        newest = "undated" if status == "ok" and age is None else (f"{age}d" if age is not None else status)
        lines.append(f"| {mark} | {src['name']} (`{src['id']}`) | {src['type']} | {src['region']} | {items or ''} | {newest} |")
    summary = f"**{len(results) - bad}/{len(results)} feeds healthy** (❌ failed, 🕸️ newest item over 30 days old)\n\n"
    text = summary + "\n".join(lines) + "\n"
    print(text)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
            f.write(text)


if __name__ == "__main__":
    main()
