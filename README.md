<p align="center">
  <img src="docs/images/banner.svg" alt="Opensolr Photos: your photos never go to Google, and you still find them in a second" width="100%">
</p>

# Opensolr Photos

**Your photos never go to Google. And you still find them in a second.**

Opensolr Photos is a free, open source Android app that turns the photo folders on your phone into a
search engine. Photos, clips and PDF files are found in plain words, receipts by the number printed on them,
people by their names, and the same picture saved thirty times is found in one place.

What the app learns about your photos is kept in **your own Opensolr Index**, created by the app in your
Opensolr account, one for all your phones. The free Opensolr account, which costs nothing and never expires,
already runs it.

**[Download the APK](https://github.com/phpcip/opensolr-photos/releases/latest/download/opensolr-photos.apk)** ·
[Website](https://opensolr.com/opensolr-photos) ·
[Documentation](https://opensolr.com/opensolr-photos-docs) ·
[Releases](https://github.com/phpcip/opensolr-photos/releases)

## What it does

| | |
|---|---|
| **Search by meaning** | Type what you remember: *dog on the beach*, *my passport*, a friend's name. On a plan with vector search every photo is described in one or two sentences and your words are matched on meaning too, so *puppy* finds the photos of a dog. |
| **Search the text in your photos** | Receipts, invoices, labels, screenshots and business cards are found by the words printed on them. |
| **PDF files, page by page** | Every page is searchable, scanned ones too. A search shows a PDF once, marked with the pages found, and *Found on* takes you to each. |
| **Videos** | A clip is found by what it shows, its date, its place and its length, and plays in the viewer. |
| **Filters** | Year, dates, type, clip length, people, tags, meaning, camera, city, country, folder, orientation, distance from a point. |
| **People, by their faces** | Name a face and the app finds that person in the rest of your library. Faces are compared on the phone only. |
| **Your own tags** | Tag one photo or thousands at once. Your words always win over what Opensolr saw. |
| **Similar photos** | A slider goes from photos with the same faces to exact copies of the same file. *Select 1 of each group* ticks one photo per group and leaves the first alone. |
| **A map** | Every photo and clip with a position, grouped on OpenStreetMap. Tap a group to see its photos, or search the area on screen. |
| **Stats** | Your library in numbers: years, months, days, hours, people, tags, things, places, cameras. Tap a line to open its photos. |
| **Viewer and editor** | A swipe walks your search results in their own order. Zoom, edit, share a link, the originals or 1024 px copies with progress for every item, set as wallpaper, delete. |
| **Backup to your own storage** | Optional: your photos, videos and PDFs copied from the phone to your S3 bucket or WebDAV folder, as originals or 1080p. |
| **A new phone gets your library back** | With a backup set, sign in and every photo comes back as a small copy with a cloud mark. *Download* brings the full file. People, tags, text and places are already there. |
| **Delete everywhere** | Delete a photo from the phone, the index and your backup at once, after a warning. |
| **Keeps itself in step** | A sync runs by itself after photos change in your folders, and daily, weekly or monthly. One notification says what the app is doing. **Stop** halts it. |
| **Updates** | A copy installed from GitHub looks for a new release once a day and installs it when you ask. A copy from Google Play or AppGallery is updated by that store. |

## Requirements

- Android 8.0 or newer.
- An [Opensolr](https://opensolr.com) account. [Create one](https://opensolr.com/register).
- For search by meaning: a plan that includes vector search. Without it, photos are found by date, camera,
  place, file name, your own words and the text printed in them.

## What it costs

The app is free. Ten new photos, clips or PDF pages use one AI request of your Opensolr plan. Photos already
indexed are not counted again by themselves. Your usage is in **Me**, under **Account**. Details:
[plan limits](docs/plan-limits.md) and [opensolr.com/pricing](https://opensolr.com/pricing).

## Install

1. On your phone, download
   [opensolr-photos.apk](https://github.com/phpcip/opensolr-photos/releases/latest/download/opensolr-photos.apk).
2. Allow your browser to install it when Android asks.
3. Open **Opensolr Photos**, sign in, pick your folders. The first sync starts on its own.
4. **Xiaomi, Redmi, POCO, Huawei, OnePlus, Oppo, Vivo:** these phones stop background apps to save
   battery, which stops a sync halfway. Open the phone's settings for the app and set battery to
   **No restrictions** (Xiaomi: *Battery saver* → *No restrictions*, and turn on *Autostart*).

The APK is signed with the Opensolr Photos release key. SHA-256 of the signing certificate:

```
1A:54:DA:CE:0D:5D:7E:80:DF:76:D7:A2:87:AB:3F:DB:C4:B9:CE:7C:EF:9C:17:2E:32:91:59:37:3A:19:41:51
```

## Your data

- **Original photos and videos never go to Opensolr.** A 1024 px copy is sent to be read (for a clip, one frame
  of it), with its date, camera and position, and is deleted right after.
- **PDF files are sent whole, once, by default,** and deleted right after they are read. To keep the reading on
  the phone, for PDFs and for the text printed in photos, choose *On This Phone* in
  *Me > Settings > Data Enrichment Processing*: then only a small picture and the text of each page are sent.
- **The index is yours.** It holds words and facts about your photos, never pictures or PDF files, and lives in
  your Opensolr account, where you can back it up, export it or empty it. It is your library, so do not delete
  it from the control panel: [what deleting it means](docs/sync.md#keep-the-index-what-deleting-it-means).
- **Your backup, if you set one,** goes from the phone straight to your own storage. Opensolr keeps only the
  sealed credentials.
- **Nothing you add is written into your photo files.** A file changes only when you edit the photo in the app
  and choose to overwrite the original.
- **No ads, no analytics, no tracking.** Your password is only typed into the browser.

Full account: [privacy and security](docs/privacy-and-security.md).

## Documentation

How to use every part of the app is in [docs](docs/README.md) and on
[opensolr.com/opensolr-photos-docs](https://opensolr.com/opensolr-photos-docs), with
[backup and restore](https://opensolr.com/opensolr-photos-docs/backup) step by step. If something does not work, see
[troubleshooting](docs/troubleshooting.md).

## Build from source

```bash
git clone https://github.com/phpcip/opensolr-photos.git
cd opensolr-photos
./gradlew assembleDebug
```

JDK 17 or newer and the Android SDK (platform 36) are needed. Release builds and signing:
[building](docs/building.md). To send a change: [contributing](CONTRIBUTING.md).

## License

[MIT](LICENSE) © Opensolr SRL. Space Grotesk font: SIL Open Font License, see
[third_party/space-grotesk/OFL.txt](third_party/space-grotesk/OFL.txt).

Security issues: see [SECURITY.md](SECURITY.md).
