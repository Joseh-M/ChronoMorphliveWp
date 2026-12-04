# ChronoMorphliveWp

A no-ads live wallpaper for Android. Turn images, GIFs and videos into one living wallpaper with
transitions, effects, collages, animated text, keyframes, audio and live Matrix-style themes.

* Package: `com.chronomorph.livewp` · min Android 8.0 (API 26) · target/compile API 36 (Google Play requirement for new apps since 31 Aug 2026)
* No internet permission, no ads, no analytics. Files are read through Android's file picker (no storage permission).
* Kotlin + OpenGL ES 2.0. Only three libraries: core-ktx, appcompat, recyclerview.

## Build without a Gradle wrapper (GitHub Actions only)

You do not need `gradlew` or `gradle-wrapper.jar`. `.github/workflows/build.yml` uses
`gradle/actions/setup-gradle` to install Gradle 8.13 on the runner and calls plain `gradle`.

```bash
# from Termux, inside the project folder
git init && git add . && git commit -m "ChronoMorphliveWp 1.0.0"
git branch -M main
git remote add origin https://github.com/Joseh-M/ChronoMorphliveWp.git
git push -u origin main
```

Open the repo's **Actions** tab. When the run finishes, download the `ChronoMorphliveWp-apk` artifact
(debug APK, release APK and release AAB).

**Publish on GitHub Releases:** `git tag v1.0.0 && git push origin v1.0.0`. The workflow attaches the release APK and AAB.

### Signing (optional but needed for Google Play)

Without secrets the release APK is signed with the debug key (installable, but not for Play).
Create a keystore once (keep it safe, you cannot replace it later):

```bash
keytool -genkeypair -v -keystore release.jks -alias chrono -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks     # paste into the secret below
```

Repo → Settings → Secrets → Actions: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Never commit the `.jks` file (it is in `.gitignore`).

### Play Store checklist
* Upload the **.aab**; enrol in Play App Signing. Icon: `store/icon-512.png`.
* Privacy policy URL is still required. State: no data collected, no network access.
* Content rating questionnaire, Data safety form ("no data collected"), and screenshots (phone).
* Personal developer accounts must complete Google's closed-testing requirement before production. Check the current rules in Play Console.
* If review is slow, ship the release APK on GitHub meanwhile.

## Using the app
Full-screen live preview with a row of small round icons at the bottom (transparency adjustable in Settings).
Tapping one slides up a 70 %-opaque panel with collapsible sections; tap the preview to close it, tap again to hide all controls.

| Icon | What it does |
|---|---|
| 🖼 Media | Add files / whole folders (sub-folders included), drag ≡ to reorder, A–Z / reverse / shuffle, ✨ enhance per file or all |
| ⏱ Timing | Switch every 1 s … weeks (any number, units sec/min/hrs/days/weeks), shuffle, 30 transitions incl. Glitch, duration slider, test button, random mode |
| 🎨 Look | Resize (fill/fit/stretch, zoom, pan, parallax, Ken Burns), colour (hue, saturation, …), 8 live effects incl. glitch, quality enhance. Every ◆ opens keyframes |
| ▦ Collage | 30 presets + free-form, per-cell move/resize/fit/media, gap, rounded corners, borders, background |
| Aa Text | Multiple layers, 30 effects with live previews, 49 animations, own timing, fonts, keyframes for colour/size/position/words |
| ◆ Keyframes | Timeline with draggable keys, scrubbing with live preview, easing; hue, saturation, brightness, contrast, blur, zoom, glitch, mask and text properties |
| ♪ Audio | Background track, volume, optional video sound |
| ✨ Themes | Matrix rain (green/blue/red), binary rain, starfield, synthwave, aurora, bokeh, fireflies, snowfall |
| ◐ Mask | Customisable linear/radial gradient mask with alpha, keyframable |
| ⚙ Settings | Menu transparency, light/dark/system, fps, battery saver, double-tap skip, backup/restore |

Press **Set wallpaper** once; later edits update the live wallpaper immediately.

## Performance design
* One GL renderer drives both the preview and the wallpaper; decoding happens on background threads.
* Images are decoded to exactly the size the target cell needs (never below it, never above the GPU limit).
* Max 4 simultaneous video decoders; extra videos in big collages show a poster frame. Unused media are released every frame.
* Frame-rate cap and battery saver; rendering and players pause when the wallpaper is hidden.

## Known limits (v1.0.0)
* Animated GIFs need Android 9+ (API 28); on Android 8 they show the first frame.
* Folders are scanned when added; re-add a folder to pick up new files.
* Keyframe timeline edits one property track at a time.
