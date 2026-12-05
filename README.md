# Newsfeed

A small Android app that pulls headlines straight from a curated set of primary
news sources and shows them as one list. Tap an article to open it in a Chrome
Custom Tab. There is no server: the phone fetches the feeds itself when you pull
to refresh.

**Install:** [newsfeed.apk](https://github.com/yojuna/newsfeed/releases/latest/download/newsfeed.apk)
(Android 10+). Add the repo to Obtainium to get updates.

## Sources

The list is in [`sources.json`](app/src/main/assets/sources.json): 93 feeds, each
with a type (news, primary, policy) and a region. The app has a tab per type and
filters by region and source. The aim is outlets and institutions that publish
their own work, not aggregators.

### News

| Region | On by default | Off by default |
|---|---|---|
| World |  | The Conversation |
| India | The Hindu | Indian Express, Scroll.in, Mint |
| US | NPR, PBS NewsHour, New York Times, Washington Post, Christian Science Monitor, ProPublica |  |
| Europe | BBC News, DW, France 24, ANSA, The Guardian, Bellingcat | Euronews, Tagesschau |
| Asia-Pacific | ABC Australia, Yonhap | RNZ, The Diplomat |
| Middle East | Al Jazeera |  |
| Americas | CBC |  |

### Primary sources

| Region | On by default | Off by default |
|---|---|---|
| World | UN News, IMF, WTO | UN Secretary-General, BIS speeches, BIS press releases, IAEA, International Criminal Court |
| India | RBI press releases, SEBI | RBI notifications |
| US | White House, State Department, Federal Reserve, CBO | Federal Reserve speeches, SEC, Justice Department, Defense Department, GAO, BLS, Census economic indicators, NASA |
| Europe | European Commission, European Parliament, ECB | Council of the EU, UK Government, Bank of England, Bundesregierung, Élysée |

### Policy and think tanks

| Region | On by default | Off by default |
|---|---|---|
| World | International Crisis Group, Project Syndicate | Our World in Data, Human Rights Watch, Amnesty International |
| India | Takshashila Institution, Gateway House, CPR India, ICRIER | CEEW |
| US | Brookings, Council on Foreign Relations, Foreign Affairs, RAND, Pew Research Center | Atlantic Council, AEI, Heritage Foundation, Hoover Institution, Stimson Center, War on the Rocks, Lawfare, KFF, NBER working papers |
| Europe | Chatham House, ECFR, Bruegel, Centre for European Reform | EU Institute for Security Studies, SWP Berlin, RUSI, SIPRI, Clingendael, CEPS, CEPR VoxEU, Carbon Brief |
| Asia-Pacific | Lowy Institute Interpreter |  |

Not included:
- **AP, Reuters, AFP.** No free feeds; their feeds are paid products.
- **No working feed found:** ORF, Carnegie, PRS Legislative Research, India's
  MEA, English PIB press releases, World Bank, NATO, OECD, CSIS. Revisit later.
- NHK, Kyodo, WHO and US Treasury feeds are dead or stale.
- Some sites (IMF, Brookings, Chatham House, Bruegel, AEI) block datacenter
  networks; whether they load on a phone shows on the Sources screen.

## Adding a source

Add one line to `sources.json` with `id`, `name`, `url`, `type`, `region`, `on`
and an optional `note`. A push runs the **feeds** workflow, which fetches every
feed from GitHub's network and writes a health table to the run summary; it also
runs every Monday. Locally: `python3 scripts/feedcheck.py`.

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
