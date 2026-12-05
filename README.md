# Newsfeed

A small Android app that pulls headlines straight from a curated set of primary
news sources and shows them as one list. Tap an article to open it in a Chrome
Custom Tab. There is no server: the phone fetches the feeds itself when you pull
to refresh.

**Install:** [newsfeed.apk](https://github.com/yojuna/newsfeed/releases/latest/download/newsfeed.apk)
(Android 10+). Add the repo to Obtainium to get updates.

## Sources

The list is in [`Sources.kt`](app/src/main/java/io/github/yojuna/newsfeed/Sources.kt).
Each feed was checked on 2026-12-05. The goal is outlets that do their own
reporting, not aggregators that rewrite wire copy.

| Group | On by default | Off by default |
|---|---|---|
| Broadcasters | BBC, NPR, PBS NewsHour, DW, France 24, ABC Australia, CBC, Al Jazeera | RNZ, Euronews |
| Agencies | Yonhap, ANSA | |
| Papers | NYT, Washington Post (both paywalled), Christian Science Monitor, ProPublica, Bellingcat | The Conversation |
| Primary | UN News | Federal Reserve |
| Regional | | Indian Express, Scroll.in, Tagesschau |
| Experimental | The Guardian, The Hindu | |

Not included:
- **AP, Reuters, AFP.** No free feeds; their feeds are paid products.
- **The Guardian and The Hindu** blocked server requests, so they are marked
  experimental. They may still load from a phone's own connection; the Sources
  screen shows whether each feed loaded on the last refresh.
- NHK, Kyodo and WHO feeds are dead or stale, and PIB's feed was unreliable.

## Why an app and not a PWA

A web page can only read another site's feed if that site sends CORS headers.
Of these feeds only DW, NYT and Tagesschau do, so a client-only PWA would need a
proxy server. A native app has no such limit.

## Build

GitHub Actions builds every push to `main`: unit tests for the feed parser, a
signed release APK published as a GitHub Release, and a run on an Android 15
emulator that saves screenshots and the per-source fetch results as the artifact
`screenshots-<version>`. Signing uses a committed prototype key; see
[`signing/README.md`](signing/README.md).
