# Instructions for LLM agents (Claude Code, Codex, Cursor, etc.)

Agents read this file at the start of every session. These rules override the agent's default behaviour and apply for the whole session, not only the first turn. They are cut from `COMMON-PROJECT-SPEC.md` in the private `second-brain` repository.

## Context

- **MeTube TV** — an Android TV app for a self-hosted [MeTube](https://github.com/alexta69/metube): browse what it downloaded in rows, resume, play, delete once watched, all with a remote. One of a family: [MeTube Sender](https://github.com/CostardRouge/metube-extension) (the Chrome extension that sends) and [MeTube Web](https://github.com/CostardRouge/metube-web) (the same library in a browser). `README.md` is the user documentation.
- **Owner**: Steeve Pommier (GitHub `CostardRouge`). He writes in **French**: answer in French. He wants results (a screen, green tests, something to try on the TV), not implementation walkthroughs. He does not write code: every line here is written by an agent from his prompts; he decides, reviews and tests by hand, on his Android TV.
- **Stack**: Kotlin, Compose for TV (`androidx.tv:tv-material`), Media3 ExoPlayer, Coil; `minSdk` 26, `compileSdk` 36 (`targetSdk` 34), JDK 17, Gradle through the committed wrapper. The showcase (`showcase/`) is plain HTML, CSS and JavaScript put together by `scripts/showcase.mjs`. Node (`.nvmrc` says 26, 22 the floor) serves that script, its tests and the release check only: `package.json` holds the version and the floor, no dependency and no script.
- Commands that exist: `./gradlew testDebugUnitTest lintDebug assembleDebug` (unit tests, Android Lint, a debug APK), `./gradlew assembleRelease` (R8, signed with the machine's own debug key), `node scripts/showcase.mjs [--serve]` (the showcase into `_site/`, served on :4340), `node --test` (the showcase's tests), `npx --yes @biomejs/biome@2.5.15 lint --error-on-warnings .` (Biome over the JavaScript, an exact version named here and in `ci.yml`: bump both together), `node .github/release.mjs check` (rule 4), `scripts/gen-icons.mjs` (the showcase's PNG icons, by hand, committed). **The gate** is what `ci.yml` runs on every pull request and on `main`: Biome, `node --test`, the showcase built, then the Gradle line with `assembleRelease` too.
- **Nothing deploys the app**: the owner builds the APK and installs it over ADB. `pages.yml` publishes the showcase at https://costardrouge.github.io/metube-tv/ on a push to `main` that touches it.
- **Data (C18): nothing here to back up.** The settings (MeTube's address and its credentials), the positions, the favourites and the channel names live in the app's private storage on the TV, backups and device transfer off on purpose (the settings hold a secret). Losing them loses where videos stopped and which were favourites; the videos are MeTube's.
- **This repository is PUBLIC** (measured 2026-12-24). So rule 3's public-repo restriction applies: a Registry block carries only `Project:`, ticked boxes and one `Log:` line — never a `Last point:` nor an open box. And **nothing written here, in a commit, a pull request or a screenshot names the address of the owner's own MeTube**, a person, or anything from his real library.
- Several agent sessions may run **in parallel** on this repo. Git history must stay readable: **one commit = one task**.
- **Local sessions: never `git push`** — the developer tests locally and pushes himself. **Cloud / web sessions (ephemeral container): push the working branch and open a pull request**, it is the only way the code gets out. Never push to `main` either way.

## Rule 1 — Automatic commit at the end of every task (MANDATORY)

As soon as a task requested by the user is finished (feature, fix, refactor, content…), the agent MUST create a commit before handing back. No need to ask permission: it is the expected behaviour.

### Exact procedure

1. **Check the state**: `git status --porcelain` and `git diff --stat`.
2. **Select only the task's files**:
   - Stage file by file with `git add <path>` (never `git add -A`, `git add .` or `git commit -a`).
   - A modified file unrelated to the task (parallel session, tooling noise) stays **unstaged**. Do not touch it, stash it or reset it.
   - If one file holds changes from this task AND another, prefer `git add -p <file>` to stage only the relevant hunks. If inextricable, stage the whole file and say so in the commit body ("also contains …").
   - Never stage: `local.properties`, `*.keystore`, `*.jks`, `.env` and any secret file, `.gradle/`, `.kotlin/`, `build/`, `_site/`, `.idea/`, `.vscode/`, `node_modules/`, `.DS_Store` — unless the task is explicitly about them. If one of these turns out to be *tracked*, say so: it must be untracked and gitignored, not carefully avoided at every commit.
   - Check with `git diff --cached --stat` before committing.
3. **Commit with a readable message** (format below). Always use a HEREDOC to keep title + body, and end it with the attribution trailer(s) your harness asks for:

   ```bash
   git commit -m "$(cat <<'EOF'
   Imperative title, ≤ 72 characters, no trailing period

   Why this change, what it does concretely, non-obvious decisions.
   One line per idea. Mention the files/areas touched if useful.

   Co-Authored-By: …
   EOF
   )"
   ```

4. **Push only from a cloud session** (see Context). End the reply with a recap: short hash + commit title + the list of files that were modified but deliberately **left uncommitted**, if any, so the user knows where every change comes from.
5. If a git hook changes or refuses something: read the output, fix, recommit. Never `--no-verify`. (There is no hook in this repo today.)

### Commit message format

- **Title**: English imperative, clear sentence, ≤ 72 chars, no `feat:`-style prefix, no trailing period, describing the user-visible effect. Example: `Keep the small window's video visible under the focus`.
- **Blank line**, then a **body**, mandatory whenever the title is not enough: the *why*, the *how* in 2–6 lines, the trade-offs, what remains to do. The body is what lets someone find, weeks later, which feature produced this diff.
- A commit **never** mixes two tasks. If a session handles several distinct tasks, make several successive commits.
- No empty commit, no "WIP" commit, no commit for an unfinished task. If the task is interrupted, leave the work uncommitted and say so.

### When is a task "finished"?

- The requested code is written **and** verified: the gate of Context is green, exactly what `ci.yml` runs. A bug fix comes with a test that fails without it when the logic is pure. A change to a screen is **looked at**, on a television or an Android TV emulator, with the remote's keys alone; a cloud session has neither: it says so in the pull request, and the owner tries it on his TV. A change to the showcase is looked at in a browser, both languages, at phone width.
- A plain question, an exploration or an explanation produces **no** commit (nothing to commit).

## Rule 2 — Project memory in `MEMORY.md` + `docs/memory/` (MANDATORY)

The repo carries its own long-term memory, read locally and in the cloud alike:

- **`MEMORY.md`** at the root — the **index**, imported below and therefore loaded every session: how to maintain the memory, how the maintainer works, direction and decisions at a glance, open items, and a table of topic files.
- **`docs/memory/<topic>.md`** — one file per area, loaded **on demand**. Not imported here on purpose: the split keeps the per-session prompt small.

Obligations:

- **Read `MEMORY.md`, then the topic file(s) for the area you are about to touch, before acting** — to understand previous choices and not re-propose what was rejected. The table at the bottom of `MEMORY.md` maps areas to files.
- **Every task writes to memory by default.** At the end of each task (feature, fix, refactor, content, and any exploration that learned something), ask: "what should a future agent know that is neither in the code nor in `git log`?" — decisions and their reasons, rejected options, traps and remedies, working preferences. Write it in the matching topic file (update the existing entry first; delete what became false; add a short dated *decision → why → how to apply* entry otherwise), and update the index if a cross-cutting decision, an open item or a new topic file is involved. **If, exceptionally, there is nothing worth keeping, say so explicitly in the final message** ("no memory update: …") — silence is not an option.
- The memory update is part of the task: it is staged **in the same commit** (rule 1).
- Memory is written in **English**, dense and factual; no session narration, no duplication of what the code, `git log` or this file already say; each fact stated once, cross-referenced by file name elsewhere.
- The project command `/memorize` (`.claude/commands/memorize.md`) does this consolidation on demand over a whole conversation.

@MEMORY.md

## Rule 3 — Report the project's state (MANDATORY)

The register of what is open is the private `second-brain` repository: one
folder per project, filed by group and domain and found by its slug (`metube-tv`
here), whose `README.md` carries a typed front matter (`state`, `point`,
`repos`) and a `## To do` list of checkboxes. `PROJECTS.md` at its root is
GENERATED from those folders. That register is the source of truth — not this
conversation, not Claude's memory, not `git log`, which records what changed
and never what state the project is in.

A session that changes code here changes this project's state, and the state
reaches the register **through this repository: never touch `second-brain`**.
Do not attach it (`add_repo`), do not clone it, do not commit to it — locally
either, even though it sits beside this checkout. On every push to `main`,
`.github/workflows/registry.yml` reads the block below from the merged pull
request's description (or, when there is none, from the pushed commits'
messages) and sends it to `second-brain`, whose own workflow updates the fiche
and regenerates `PROJECTS.md`. Only what reaches `main` is reported.

Write the block in a cloud session in this repository's pull request
description, **inside an HTML comment** so the rendered pull request stays
clean and its French does not mix with an English description. The labels are
English, what follows them is French:

    <!-- Registry
    Project: metube-tv
    Last point: <the project as it now stands, in French>
    - [x] <an existing box this work closes, copied from the fiche>
    - [ ] <a new open action, in French>
    Log: <one line for the fiche's log, in French>
    -->

In a local session, write the same lines at the end of the task's commit body,
after a line `Registry:`.

Every line but the first is optional. `Last point:` REPLACES the fiche's
paragraph: write what someone back after three months needs about the whole
project, not a changelog — the commit body already carries the detail. A
`- [x]` ticks a box only when its text matches one; copy it from the fiche
when you can read it (locally `../second-brain`, or through GitHub when the
session already has it — never attach it just to read it), otherwise leave the
ticking to the maintainer. A new box is one gesture, not a plan. The date is
the merge's, and `state:` is never written by a block: it is the
maintainer's call.

**Hidden is not private.** The API hands a pull request's description and a
commit's message to anyone who can read the repository. In a **public**
repository the block carries only what is already public: the `Project:` line,
ticked boxes (`- [x]`) and one `Log:` line — never a `Last point:`, never an
open box, nothing else. The `check` job of `registry.yml` checks every pull
request before it is merged: it fails on a malformed block, on a block left
visible under a heading, and, in a public repository, on any other line; and
the report strips such a line if it is merged anyway.

A change a returning reader does not need — tooling, a typo, a refactor —
carries no block. A question, an exploration or an explanation changes no
state and writes no block.

## Rule 4 — Versions and releases (MANDATORY)

The project carries **one version**, `version` in the root `package.json`, in
[Semantic Versioning](https://semver.org/spec/v2.0.0.html): `MAJOR.MINOR.PATCH`.
`CHANGELOG.md` says what each release brings to the people who use the
project, newest first, in the [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
shape. **It is written in English, like the code, even when the project
speaks French.** Each release has a **codename**: here a word of the television set, in
French and in alphabetical order (0.3.1 Antenne; the next starts with B).

- **Every pull request that changes what users get** adds its lines under
  `## [Unreleased]` (`### Added`, `### Changed`, `### Fixed`, `### Removed`,
  `### Security`), written for a user, not a developer. Tooling, a refactor or
  a test adds nothing there. It does not touch the version.
- **A release is its own pull request**, made when the owner asks for one: it
  moves the `Unreleased` lines under `## [x.y.z] - YYYY-MM-DD — Codename` and
  sets `package.json` to the same version, nothing else. PATCH for fixes only;
  MINOR for anything new; MAJOR when something users relied on stops working
  (stored data that does not carry over, a link, a protocol, a removed
  feature). Before 1.0.0, MINOR covers both. A new MINOR or MAJOR takes a new
  codename, never reused; a PATCH keeps its minor's. When a milestone ends or
  `Unreleased` holds something worth announcing, say so in the final message:
  the owner decides when to release.
- **Never tag nor publish a release by hand.** On `main`,
  `.github/workflows/release.yml` gives every section that has none its tag
  `vX.Y.Z` and its GitHub Release; on every pull request its `check` job
  refuses a `CHANGELOG.md` that disagrees with `package.json` or breaks the
  shape. Run `node .github/release.mjs check` before pushing a release.
- **A backfilled release** — a version given after the fact to a past state —
  is a section placed at its rank in the file, with
  `<!-- commit: <full sha> -->` right under its heading; the workflow tags that
  commit. It never rewrites a section that already has its release. GitHub
  refuses the workflow's own token a tag on a commit whose workflows differ
  from `main`'s, so here a backfill is skipped with a warning and the rest
  still ships; `second-brain`'s "Backfill releases" workflow, which holds the
  owner's token, publishes it (`release.mjs backfill`).
- **A repo that serves a page shows its version**: the showcase's footer does.

Here, for an Android app: `package.json` is the one place the version is written.
`app/build.gradle.kts` reads `versionName` from it and derives `versionCode`
(`major × 10000 + minor × 100 + patch`), and `scripts/showcase.mjs` prints it, so
a release pull request touches `package.json` and `CHANGELOG.md` only.

## Verification — trust the disk, not the context

- A tool answering "success" is not proof. Before saying a change is done, prove it through the repo: `git status --porcelain`, `git diff`, `grep` for the expected value, `git show HEAD:<file>` compared to the file on disk.
- What you hold in context (an earlier `Read`, an old `ls`, a summarised conversation) can be **stale**: it has produced sessions where `Edit` reported success while nothing changed on disk, and where an agent described a tree that had not existed for weeks. Signature: `git status` clean right after an announced change. Re-read from disk before concluding.
- Never state an absence ("this feature is missing", "that file does not exist") without a `git`/`grep` check made in the current turn.

## Other rules

- Never rewrite history (`rebase -i`, `commit --amend`, `reset --hard`, `push --force`, `filter-repo`) without an explicit request.
- Do not modify `.git/config`, the hooks or branch settings.
- **Everything is reachable with a remote**: arrows, OK, Back, the media keys. A new control has a place in the focus order, and Back undoes one thing at a time (`backStep` in `PlayerLogic.kt`). **OK never deletes by accident**: Cancel or Keep has the focus.
- **What can be decided apart from Android is pure Kotlin with a unit test** (`History.kt`, `Library.kt`, `PlayerLogic.kt`); the activities and the Compose screens only adapt it.
- **Every request to MeTube carries its authentication and follows no redirect** (`authHeaders`, `MeTubeClient`): a 3xx is a sign-in page in the way, never an answer. The secrets go to the configured address and nowhere else.
- **One declared permission, `INTERNET`, and nothing in the background**: no service. A new permission is the owner's decision and changes the README and the showcase in the same commit.
- **Every text is in English and French**: `res/values` and `res/values-fr` for the app, both dictionaries of `showcase/strings.mjs` for the showcase. Code, comments, commits, memory and `CHANGELOG.md` are English.
- **The showcase says what the app does and what the page does**: a behaviour that changes is corrected there, in `showcase/llms.txt` and in the README; its legal notice says that nothing is counted, so a measurement changes the notice in the same commit.
- **The screens shown are drawn on a made-up library**: never a real video, thumbnail or channel.

## Related files

- `AGENTS.md`: a symlink to this file, for tools that do not read `CLAUDE.md`.
- `MEMORY.md` + `docs/memory/`: project long-term memory (rule 2).
- `CHANGELOG.md`: what each release brought (rule 4); `.github/release.mjs` + `.github/workflows/release.yml` tag and publish it.
- `metube-extension` (`lib/metube.js`, `lib/history.js`) and `metube-web` (`src/`): the two other readers of MeTube's API. A rule about MeTube's answers found in one is checked in the others.
