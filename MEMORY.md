# Project memory — decisions, reasons, traps

Long-term memory of this repo, read at the start of **every** agent session (imported by `CLAUDE.md`). It holds what the code and `git log` cannot tell you: the choices made and their reasons, what was tried and rejected, the traps that cost time, how the maintainer likes to work.

This file is the **always-loaded index**. The detail lives in `docs/memory/<topic>.md`, one file per area, loaded **on demand**: read the topic file(s) matching the area you are about to touch **before** acting (table at the bottom). Do not `@import` them into `CLAUDE.md`.

**Opened on 2026-12-24**, when the repository took the portfolio's standard, and seeded from the README, the code's own comments, the commits and the project's page on steevepommier.com. An entry marked "read off the code" was not discussed with the maintainer: correct it rather than adding a second one beside it.

## How to maintain (mandatory — CLAUDE.md rule 2)

- **When**: at the end of every task, before its commit, in the same commit. Writing is the **default**; only skip if there is truly nothing a future agent could use, and say so explicitly in the final message.
- **What**: a design/product decision, a non-obvious technical choice, an explicit rejection ("the maintainer did not want X because Y"), a trap (television, tooling, framework) and its remedy, a working preference. Not implementation detail readable in the diff, not what `git log` or the README already say.
- **Where**: the matching `docs/memory/<topic>.md`; a new file only when no topic fits (kebab-case name, add it to the table below with a "read when"). Cross-cutting rules, working style, decisions-at-a-glance and open items stay in this index.
- **How**: search first and **update** the existing entry rather than adding a near-duplicate; delete what became false. One entry = one short paragraph: *decision → why → how to apply*, dated `YYYY-MM-DD` on first write and on each revision. Say the same thing **once**.
- **Language**: **English**, dense, factual. No session narration. No test counts (they rot).
- Budget: keep this index under ~200 lines and each topic file under ~150; if one outgrows that, split it.

## Working with Steeve Pommier

- 2026-12-24 — As in the rest of the portfolio: he writes in French and is answered in French, short, results first; he does not write code; he decides, and tests by hand on his television, the one place where a focus, a decoder or a Back key can be judged. **How to apply**: end a task on the app with the build command and what to press.
- 2026-12-24 — What he cares about most here is the **Back** key (his page on the project): he pauses to look at a picture, the controls sit on it, and clearing them must not throw him out of the video. Any change to navigation is measured against that.

## Direction in five lines

- MeTube's library on the best screen of the house, driven by a remote alone.
- Back takes one thing away at a time, and leaving a video that plays does not stop it.
- Internet as the one declared permission, no background service, no account: the app talks to the owner's MeTube, and to YouTube for thumbnails and channel names.
- MeTube stays the source of truth; the TV keeps positions, favourites, channel names and settings, never backed up.
- One family with MeTube Sender (sends) and MeTube Web (the browser), which read the same API by the same rules.

## Decisions at a glance (details in the topic files)

- What can be decided apart from Android is pure Kotlin with unit tests; the screens adapt it → `app.md`.
- One ExoPlayer held by `Playback`, handed from the full screen to the small window without a cut; no service, so it stops with the app → `app.md`.
- The small window's video sits **over** its button, never inside it → `app.md`.
- The settings can be sent over ADB through an activity only ADB's shell may open → `app.md`.
- The version lives in `package.json` alone; `versionName`, `versionCode` and the showcase read it → `release.md`.
- No APK is published: it is signed with the machine's own debug key → `release.md`.
- The showcase is one template and two dictionaries, its screens drawn by the app's own code on a made-up library; it counts nobody → `showcase.md`.
- The portfolio standard (`COMMON-PROJECT-SPEC.md` in `second-brain`), adopted 2026-12-24: the agent scaffold, the Registry report, Biome on the JavaScript and Android Lint on the app in a pull request gate, Dependabot, SemVer with a changelog and releases made by CI → `release.md`.

## Open items (dated; remove when done)

- 2026-12-24 — **Not wired to the register yet**: the owner runs `bin/registry-setup.sh metube-tv` in `second-brain` (his token, his machine); until then `registry.yml`'s `send` job says so and stays green.
- 2026-12-24 — **The codenames are his to confirm**: words of the television set, French, alphabetical (0.3.1 Antenne).
- 2026-12-24 — **An APK on each release** needs a signing key of its own, kept as a repository secret, and his go: the app installed today is signed with a debug key, so the first APK signed otherwise asks for an uninstall, which loses the settings, the positions and the favourites → `release.md`.
- 2026-12-24 — **No visitor count on the showcase**: it needs a website id only the owner can create in Umami; the legal notice says nothing is counted, and both change together → `showcase.md`.
- 2026-12-24 — **"One permission" is not quite true of the APK**: Media3 adds `ACCESS_NETWORK_STATE` (`app.md`). His call: say it in the README and the showcase, or remove it from the merged manifest once a television shows that playback does not mind.
- 2026-12-24 — Tried on one television only (Philips, Google TV, Android 14).

## Topic files — read before touching the area

| File | Read when you touch… |
| --- | --- |
| `docs/memory/app.md` | anything under `app/`: the player, the small window, the focus, MeTube's API, the settings |
| `docs/memory/release.md` | the version, `CHANGELOG.md`, `.github/`, Gradle, signing, building in a cloud session |
| `docs/memory/showcase.md` | `showcase/`, `scripts/`, `test/`, GitHub Pages |
