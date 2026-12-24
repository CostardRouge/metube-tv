# MeTube TV

An Android TV app for a self-hosted [MeTube](https://github.com/alexta69/metube): see what MeTube is
downloading, play what is ready, and delete it once watched. The TV-side companion of
[MeTube Sender](https://github.com/CostardRouge/metube-extension), which sends the videos.

**[See it, and try its remote](https://costardrouge.github.io/metube-tv/)** ([en français](https://costardrouge.github.io/metube-tv/fr/)).

![The library, with a video playing on in a small window](showcase/screens/readme.webp)

Young, tried on one TV only (a Philips Google TV), and there is no APK to download.
Kotlin, Compose for TV, Media3 ExoPlayer. `minSdk` 26 (Android 8).

## What it does

- **Home**: two sections, *Downloading* (progress, speed, time left, refreshed every 2 s while
  something downloads, 10 s otherwise) and *Ready to watch*, newest first. YouTube thumbnails
  come from `i.ytimg.com`.
- **OK** on a ready video plays it: resume where you left off, subtitles `<file>.<lang>.vtt` when
  MeTube wrote them (see the extension's README, `YTDL_OPTIONS`).
- **The player's controls**: seek, play, favourite, repeat this video, speed (kept for the next
  videos), subtitles, small window. They hide after 5 s while the video plays and stay while it is
  paused. **Back** closes them first: a paused picture can be looked at bare.
- **Small window**: Back on a video that plays keeps it going in a corner of Home while you look for
  another one. Back again goes to the window: OK for full screen, Back to close it. *Settings* turns
  this off; the button in the controls still works. The window is the app's own: leaving the app
  stops the video.
- **Favourites**: a row and a filter on Home. They are kept on the TV, apart from MeTube Web's.
- **When a video ends**: *Delete from MeTube*, *Watch again* or *Keep and close* (Keep has the focus).
- **Hold OK** on a ready or failed video: delete it, after a confirmation (Cancel has the focus).
- **Module card** for the [cleanyourtv](https://github.com/Gathin23/cleanyourtv) launcher: the
  launcher asks once whether to show it.

Sending a video is not on the TV (the YouTube app there has no share): use the extension, or a
share-sheet shortcut on the phone that `POST`s to `/add`.

## MeTube API used

`GET /version` (Test connection), `GET /history`, `POST /delete` with
`{"ids": [url], "where": "done", "delete_files": true}`, and the files under `/download/` or
`/audio_download/`. Every request, the video and the subtitles included, carries `Authorization:
Basic …` when a username is set, and the Cloudflare Access service token (`CF-Access-Client-Id`,
`CF-Access-Client-Secret`) when one is set. Redirects are never followed: a 3xx means a sign-in
page is in the way.

MeTube only erases the file on delete with `DELETE_FILE_ON_TRASHCAN=ask` (or `true`); otherwise
the app says the server kept it.

## Build

JDK 17, Android SDK platform 34, build-tools 34.0.0, and `local.properties` with `sdk.dir=…`.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew assembleRelease` gives a smaller and much smoother app. It is signed with your own debug
key, so build it on the same computer each time, or the TV refuses the update.

The version is written in `package.json` alone: the app and the showcase both read it.
[CHANGELOG.md](CHANGELOG.md) says what each one brought.

## Settings

On the TV: **Settings** (top right of Home). Typing a secret with a remote is slow, so they can
also be set from a computer over ADB. Keep the secret out of your shell history, e.g. read it
from a file:

```sh
adb shell am start -n com.costardrouge.metubetv/.ProvisionActivity \
  --es url https://metube.example.com \
  --es access_id "$(cat ~/.metube/cf-id)" \
  --es access_secret "$(cat ~/.metube/cf-secret)"
```

Extras: `url`, `access_id`, `access_secret`, `username`, `password`, `subtitle_langs`. That
activity is guarded by `WRITE_SECURE_SETTINGS`: ADB's shell holds it, other apps on the TV
don't, so none of them can point the app, and its token, at another server.

Settings live in the app's private storage, with backups and device transfer turned off.

## Formats

The TV must decode what yt-dlp fetched. MP4 (H.264/AAC) plays everywhere; "Best" quality is
often VP9 or AV1 in WebM, which depends on the TV's decoders. Check yours with
`adb shell "cat /vendor/etc/media_codecs*.xml" | grep -i -o -E 'name="[^"]*(vp9|av1)[^"]*"'`,
or set MeTube's default format to MP4.

## Permissions

`INTERNET`, to reach MeTube, and YouTube for the thumbnails (`i.ytimg.com`) and the channel names
(`youtube.com/oembed`, by video id). Nothing else, no background service.

## The showcase

`showcase/` is the page on GitHub Pages, in English and French. `node scripts/showcase.mjs --serve`
puts it together and serves it on `http://localhost:4340/metube-tv/`; a push to `main` publishes it.
`node --test` checks what it wrote (Node 22 or later, nothing to install).
Its screens were drawn by the app's own code, off the TV, on a made-up library.

## The family

[MeTube Sender](https://github.com/CostardRouge/metube-extension) sends videos from the browser,
[MeTube Web](https://github.com/CostardRouge/metube-web) plays the library there, and
[Orbe](https://github.com/CostardRouge/orbe) is an Android TV home screen.

## Licence

[MIT](LICENSE). The showcase's font, Familjen Grotesk, is under the
[SIL Open Font License](showcase/fonts/OFL.txt). Not affiliated with MeTube, YouTube or Google.
