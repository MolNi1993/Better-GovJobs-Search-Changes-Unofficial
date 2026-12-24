<p align="center">
  <img src="docs/icon.png" width="112" alt="Better GovJobs: Search &amp; Changes (Unofficial) app icon">
</p>

<h1 align="center">Better GovJobs: Search &amp; Changes (Unofficial)</h1>

<p align="center">
  <b>See at a glance which public job offers in Luxembourg are new, changed or gone.</b><br>
  Change detection · Favorites · Local search & filters · TXT/PDF export · 11 languages
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 6.0" src="https://img.shields.io/badge/Version-6.0-success"></a>
  <img alt="Internet: govjobs.public.lu only" src="https://img.shields.io/badge/Internet-govjobs.public.lu%20only-lightgrey">
</p>

<p align="center">
  <b>English</b> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

An independent Android app for **govjobs.public.lu**, Luxembourg's portal for public-sector jobs. It reads all offers, keeps them on your phone and compares every scan with the last complete one – so you only look at what is new, changed, reappeared or removed. In the app it is called **GovJobs (Unofficial)**.

**Download:** the APK is on the [Releases page](../../releases/latest). Requires Android 8.0 or later.

## Screenshots

<p align="center">
  <img src="docs/screenshots/en/1-home.png" width="200" alt="Home screen">
  <img src="docs/screenshots/en/2-jobs.png" width="200" alt="List of new jobs">
  <img src="docs/screenshots/en/3-favorites.png" width="200" alt="Favorites">
  <img src="docs/screenshots/en/4-detail.png" width="200" alt="Job details">
</p>

<p align="center"><sub>Screenshots with invented sample data.</sub></p>

## Features

- **Reliable comparison** – offers are recognised by their GovJobs reference numbers and a content hash. A failed or incomplete scan never changes your data, and a changed website layout is reported instead of showing every job as removed.
- **Tabs** New · Changed · Reappeared · Removed · All current, plus a local search that ignores accents.
- **Favorites** – tap the star on a job to collect it in a list of its own, with its own search, filters, sort order and export. Favorites stay there even after the offer has disappeared from GovJobs.
- **Filters** that stay until you change them: career/salary group, full or part time, level of education, **field of study of the diploma** (derived from the detail page), ministry, administration or municipality, category, status, contract type, nationality, region.
- **Job details** with all fields and sections of the detail page, a "seen" marker and a button to open the offer on GovJobs.
- **Export** of the current list as TXT or PDF, compact or with full details.
- **Progress bar** with percentage, elapsed and remaining time; a scan can be cancelled at any time.
- **Works in the background**: a scan keeps running when you leave the app, and an optional daily scan notifies you about new offers (within Android's 6-hour limit).
- **11 languages**: English, German, Mandarin Chinese, Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian, Urdu – chosen on first start.
- **Debug log** as a .txt file (menu ⋮), **Reset inputs** and **Exit** buttons in the top bar.

## How it works

The app loads the result pages of govjobs.public.lu directly over HTTPS, one after the other with a polite pause, and checks that the number of offers matches what GovJobs reports. Detail pages are only loaded for new, reappeared and changed offers. "Discovered" is the moment this app first saw an offer – not the official publication date. GovJobs field names such as *Ministère* or *Niveau d'études* stay in French, as on the website.

## Privacy

No account, no tracking, no ads, no cloud. The app only talks to govjobs.public.lu; all jobs, history, logs and settings stay on your device.

## Permissions

Internet and network state (loading GovJobs), notifications (progress and new offers), foreground service and wake lock (scan in the background).

## Building from source

Requires JDK 17+ and the Android SDK (platform 36, build tools 36.0.0). Signing is optional: put a keystore and `github-signing.properties` (keys `storeFile`, `storePassword`, `keyAlias`, `keyPassword`) into a folder `signing/`; without it the release APK is unsigned.

```
./gradlew assembleGithubRelease      # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest
```

## License

[Apache License 2.0](LICENSE).

## Disclaimer

This is an unofficial project. It is not affiliated with GovJobs, the Centre de gestion du personnel et de l'organisation de l'État or the State of Luxembourg, and it uses no GovJobs logos or official design elements. Always check the official offer on govjobs.public.lu before applying.
