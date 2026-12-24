# The showcase (GitHub Pages)

Read before touching `showcase/`, `scripts/`, `test/` or `pages.yml`.

- 2026-12-24 — **One template, two dictionaries.** `showcase/index.html` and `showcase/strings.mjs`, put together by `scripts/showcase.mjs` into `_site/`: `/` in English, `/fr/` in French, two real pages so that each is found and shared in its own language. The script refuses a key that only one language has. A sentence goes in both, and the facts also in `showcase/llms.txt`.
- 2026-12-24 — **It proves the Back key instead of telling it**: a remote drives a small state machine over still screens. Those screens were drawn off the television by the app's own code on a made-up library: a changed screen is redrawn the same way, never photographed from the real one.
- 2026-12-24 — **Nothing is counted, and the page says so** in its legal notice; its CSP (`default-src 'none'`, scripts from itself alone) would refuse a tracker. Umami needs a website id only the owner can create; the day it comes, the notice, the CSP and `test/showcase.test.mjs` change in the same commit, and a visitor can decline.
- 2026-12-24 — **Icons**: `icon.svg`, a 32 px PNG and an opaque 180 px touch icon, drawn by `scripts/gen-icons.mjs` and committed. No web manifest and no 192/512 set, on purpose, as for MeTube Web's showcase: installing the page would pass for installing the app.
- 2026-12-24 — **Pages publishes on `package.json` too**, since the footer shows the version.
