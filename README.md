<p align="center">
  <img src="docs/images/banner.svg" alt="Opensolr Photos: your photos never go to Google, and you still find them in a second" width="100%">
</p>

# Opensolr Photos

**Your photos never go to Google. And you still find them in a second.**

Opensolr Photos is a free, open source Android app that turns the photo folders on your phone into a
search engine. Twenty thousand photos and scanned documents become searchable in plain words, receipts
are found by the number printed on them, your people, places and tags are kept in **an index of your
own**, and the duplicates you have been carrying for years finally go.

The search engine behind it is **your own Opensolr Index**, created by the app in your Opensolr account,
one for all your phones — and the free Opensolr account, which costs nothing and never expires, already runs it.

**[Download the APK](https://github.com/phpcip/opensolr-photos/releases/latest/download/opensolr-photos.apk)** ·
[Website](https://opensolr.com/opensolr-photos) ·
[Documentation](https://opensolr.com/opensolr-photos-docs) ·
[Releases](https://github.com/phpcip/opensolr-photos/releases)

---

## Why it exists

Six problems, in the order they mattered. Everything in the feature table below serves one of them.

1. **The pictures were going to Google.** Family, holidays, documents, everything, into someone else's
   cloud to be read by someone else's models. Here your library stays in your folders: no Google account,
   no ads, no analytics, and no backup unless you set one, to storage of your own. To read a photo the app
   sends a 1024 px copy that is described and deleted. A PDF is sent whole, once, read and deleted right
   after, unless you choose to have PDFs read on the phone. Your original photos and videos are never sent
   to Opensolr.
2. **Twenty thousand photos, and no way to find one.** Type what you remember — *dog on the beach*,
   *my passport*, a friend's name — and the photo is on screen. A real search engine, not a grid you
   scroll until your thumb hurts.
3. **"I need the gas receipt from September 3."** The words printed inside every receipt, invoice
   and contract are read and indexed. Search the shop, the total or the receipt number, find it, share
   it from the app. Your accountant gets it in about fifteen seconds.
4. **Your metadata is yours.** Google keeps your people, places and labels in its own database and hands
   you a JSON file on the way out. Here every name, tag, word and corrected position is kept in the
   Opensolr Index on your own account, with a copy on the phone: plain Apache Solr, which you can query,
   export, back up and run anywhere. A reinstall or a new phone reads it all back from your index. Nothing
   of it is written into the photo files.
5. **The same picture, thirty times.** One slider walks from photos with the same faces, or that merely
   show the same thing, to the same file byte for byte. *Select 1 of each group* ticks one photo per group and
   leaves the first alone, so a group can never be emptied by accident.
6. **Nothing you have to take on trust.** Every line is here, MIT licensed. Read exactly what leaves
   the phone in [docs/privacy-and-security.md](docs/privacy-and-security.md), or build the APK yourself.

---

## What it does

| | |
|---|---|
| **The index, on the phone** | The phone keeps its own copy of every document its index holds: id, path, file name, size, dates, camera, EXIF, place, the words the photo was read into, the printed text, the people and their faces, your tags and the file's md5. Only the search vector and the duplicate keys stay behind. It is read from the index once, at install or reinstall, ten thousand documents at a time, and every write keeps it in step. It is also the source the index is filled back from when it has to be emptied. |
| **Search by meaning** | On a plan with vector search, every photo is described in one or two detailed sentences (who or what is in it, the colours, the clothes, what happens, the place, the light), and your query is matched on meaning too, so *puppy* finds the photos read as *dog*. When the photo itself carries its date, the month and the year are part of what it is found by. Photos indexed earlier get the new words when they are read again (*Re-read* in Sync, or *Re-sync* on the ones you pick). |
| **Search the text in your photos** | Receipts, invoices, shelf labels, screenshots, business cards: the words printed in a photo are read and become searchable. A gas receipt is found by the station, the total or its number. By default, on a plan with vector search, they are read by Opensolr, at no extra cost; *On This Phone*, in *Me > Settings > Data Enrichment Processing*, moves the reading to the phone, which is also where it happens on a plan without AI. |
| **Filters** | A screen of their own, closed with *Done* or Back; the title and the buttons stay in place while the groups scroll. Year, taken between two days, type (photos, videos, PDFs), clip length, people, your own tags, meaning, camera model, city, country, folder, orientation, a radius around a point, and switches for photos with printed text, tagged, with people and with a location. The filter values come from your own photos, every value listed (meaning stops at 500), alphabetically. Every group carries the same heading as the grid, folds away (all folded to start with), is remembered between visits, and shows a badge with how many of its own filters are on. From the People filter a name can be replaced by another, or taken off, on every photo that carries it. Choosing years narrows the *Taken between* calendar to those years and opens it there; choosing days puts the years aside. |
| **Best matches first** | A typed search splits its results into *Best matches* and *Also similar*. Browsing without a query has three levels, Year, then Month, then Day, with Today, Yesterday and the last few days above the years. Every month is spelled out by its days, even a month with a single day, and group headings fold and are remembered. |
| **Selecting photos** | A long press starts a selection and it ends by itself when the last tick goes, or at once with a tap on the ✓ count above the grid. A tick on a group heading takes the whole group, a year, a month or a day, not only the photos loaded on screen. In a typed search, *Best matches* and *Also similar* have no group tick: their boundary moves as more results arrive. |
| **Three sizes of pictures** | Two fingers apart on the grid make the pictures larger, together smaller: three side by side on a phone held upright, two, or one. The photo under the fingers stays there, it works in search results and while selecting too, and each device keeps its own size. |
| **People, by their faces** | Faces are found and told apart on the phone (no picture goes to Opensolr's AI for this). Name a face in the viewer and the app finds that person in the rest of the library: sure matches get the name, the others are offered under *Is this Anna?*. People go on a photo only by naming faces, and the names are kept in your index, never written into the files. A name can be replaced by another, or taken off, on the photos you ticked or on every photo that carries it: you type how many photos change, and the names on the faces follow on all your phones. A name you took off a face is not put back by recognition on any phone, also one set up later; you can always give it again yourself. Faces already read are kept in your index; photos indexed before faces existed are read once on request, pausing under 10% battery. |
| **Your own tags and words** | Tag the selected photos with *My tags (Albums)*, with an Add / Replace switch. Add puts your words on top of what each photo carries; Replace makes them the whole of that field on every ticked photo, and says so. Under the form, the people and tags the ticked photos already carry, with counts; a tap on a name replaces it on these photos or takes it off them. Saving is finished on the phone; the sync that starts straight after carries the change up to your index. Your words always win over what Opensolr saw. Nothing is written into the photo files. |
| **Autocomplete and spelling** | As you type in the search box, your tags, the words your photos were read into, the cameras and the places are offered by the index, and the same prefix typed again is answered from the phone; a misspelt search gets a *Did you mean*. In the tagging sheet, the tags and the names offered come from the phone's own copy, without a request. |
| **Stats** | Your library in numbers, counted on the phone with no request: photos, size, tagged, with people, with a place, with text; then per year, month, weekday and hour, and the people, tags, things, countries, cities and cameras, each a chart with its full table. Tap a line and its photos open; Back returns to the same spot. |
| **Videos** | The clips in your folders are indexed by a picture of one frame and their facts (date, place, length), so a clip is found by what it shows. The clip itself never goes to Opensolr. It plays in the viewer, with its length on the thumbnail. |
| **PDF files, page by page** | Every page of a PDF in your folders is read and searchable: by its own text, by the text read from it when it is a scan, or by a description of what it shows when there is no text on it. So a line on page 7 of a contract is found like a receipt. A search shows a PDF **once**, at the place of its best page, marked with the pages found: *p. 2, 5, 7 / 8*, or *p. 51 +24* when there are more than three. Opened, *Found on* lists those pages, a tap goes to each, and the piece of text where your words stand is shown with the words highlighted. *Open PDF* opens the file. By default each PDF is sent once, whole, to Opensolr, which reads it and deletes the file right after; *On This Phone*, in *Me > Settings > Data Enrichment Processing*, keeps the reading on the phone, for PDFs and for the text printed in photos together. Up to 100 pages per file by default. PDFs saved by other apps (Download, WhatsApp) need *All files access* in the GitHub build: the app asks once, and the Sync screen says so at the top while it is missing. The Google Play build cannot ask for it, and sees only its own PDFs and those Android shares with it. |
| **Backup to your own storage** | Optional: your photos, videos and PDFs copied straight from the phone to **your** S3 bucket (AWS, Backblaze B2, Cloudflare R2, Wasabi, MinIO) or WebDAV folder, as originals or 1080p. Opensolr never holds a file; it keeps only the sealed credentials, so a new phone finds the backup by itself. Two different photos with one folder and name, from two phones, keep a file each: the second gets the first 8 characters of its id added to its name. |
| **A new phone gets your library back** | With a backup set: sign in, and every photo comes back as a 720 px copy with a cloud mark, videos and PDFs as their files. *Download* brings the full file of a photo into its folder, with its name and date, and *Download all originals* brings them all. The people, tags, text and places are already there, and nothing is read again. |
| **Marks on the thumbnails** | A sync mark on a photo still on its way, new or asked to be read again, until its answer comes. A pin on photos with a place, a person mark on photos with people named on them, a tag mark on photos you tagged, a cloud on photos only in your backup, the length of a clip, the number of pages of a PDF or, in a search, the pages found. |
| **Similar photos** | A slider groups alike photos: *Same faces* (around one photo, compared on the phone), *Same first 2 words, same camera*, *Same first 3 words, same camera*, *Same description, same camera*, *Same photo (EXIF)* and *Same file (exact copy)*. Around one photo the comparison is about that photo alone: typed words and filters are left aside. *Select 1 of each group* ticks one photo per group, leaving the first alone, for review, sharing or deleting. The keys come from the picture and its EXIF only, never from your tags. |
| **Delete** | Delete selected photos, or the one open full screen, from the phone, the index and your backup at once, after the app's own warning (and Android's, on Android 11 and newer). For more than one item the app asks you to type how many are going. |
| **A map** | Every photo and clip with a GPS position, grouped on fixed places into thumbnail markers on OpenStreetMap, with the exact count of each group and one request to the index per move. Tap a group and every photo in it opens straight away, loaded as you scroll, in a sheet that drags up to the whole screen and says where *here* is, in city and country; or *Search this area*. The night map is dimmed rather than colour-inverted, so the sea stays blue. The place is written into the index in words (city, region, country). |
| **A viewer that follows your search** | Tap a result: it opens full screen inside the app, and a swipe walks your results in their own order. Pinch or double tap to zoom, at full resolution. Its actions: faces, tags, edit, wallpaper, similar photos, share (originals or 1024 px copies), map, photos nearby, delete. Swipe up for the details: where the file is, the place, the people, *My tags (Albums)*, what the photo shows and the text printed in it. |
| **Keeps itself in step** | A sync runs on its own a minute after photos change in the folders you chose (a screenshot elsewhere costs nothing); a daily, weekly or monthly Re-Sync stands behind it, and Re-Sync is one tap away. Pulling the grid down reloads it and starts a sync too. The sync never walks the index: it compares your folders with the phone's copy, on the phone, so a sync with nothing to do sends no photo, reads no document and asks only a few short questions. New photos are added, edited photos are read again, deleted photos leave the index, and you can pick photos to have them read again, on the phone that has their files: each shows its new words as soon as its answer comes. When more than half of the indexed photos are suddenly missing, nothing is removed until you say so on the Sync screen. Everything the app does by itself is on one notification, step by step, and a sync you start by hand always says what it did. **Stop** halts every sync and face job until you press a button again, and drops the photos waiting to be read again; new photos and edits not sent yet go with the next sync. The printed text and the words already read out of a photo are kept when a later pass cannot read it, as long as it is the same file, checked by its md5. |
| **Updates itself** | Installed from GitHub: once a day the app looks at the latest release there, and **Check for updates** in Me asks on the spot. A newer version shows what is new and an **Update to X** button: the app downloads the APK itself, with a progress bar, checks that it is signed with the same key and is really newer, and hands it to Android's installer. Android asks once to allow installs from Opensolr Photos, then confirms the update. A copy installed from Google Play or AppGallery is updated by that store instead. Every build has the same package name, `com.opensolr.photos.main`. |
| **One index for all your phones** | `photos_<ANDROID_ID>__dense` in your Opensolr account, named after the first phone and created in the region nearest to you. A reinstall finds it again, and every other phone of the account uses the same one. Every photo keeps its identity, because a photo's id is its path inside the phone's storage. This index is your library, and the settings of your backup are kept with it, so do not delete it from the control panel: [what deleting it means](docs/sync.md#keep-the-index-what-deleting-it-means). |
| **Plan limits, in plain numbers** | Right after sign-in, and in *Me > Account*, under *Usage*: photos per month, disk, search bandwidth and AI requests. *Manage Index*, in the same place, opens the index in the Opensolr control panel; *Manage this index in your Opensolr account*, under *Me > Advanced*, opens it in the Opensolr app, or on opensolr.com without it. |
| **Spends less of your bandwidth** | All plain browsing (the years, the months, the days, their counts and the photos in them), the tag and name suggestions and the *already on these photos* list in the tagging sheet are answered from the phone's copy and cost nothing, and a sync with nothing to do reads nothing from the index but its count. The filter lists are asked for once and kept until a sync actually writes something. What is left, a typed search and a filtered view, is kept on the phone and reused for as long as you choose (at least a minute), so asking the same thing twice does not spend your plan's search bandwidth twice. Swiping down reloads the grid and starts a sync. |

## How it works

<p align="center">
  <img src="docs/images/how-it-works.svg" alt="How a photo becomes searchable" width="100%">
</p>

1. **Sign in** with your Opensolr account, in the phone's browser ([sign-in](docs/sign-in.md)).
2. **Pick folders.** DCIM, where the camera saves, is proposed.
3. **The app sets up your account's index**: creates it if it does not exist and uploads the
   [schema](docs/index-schema.md) that ships in [`solr/conf`](solr/conf).
4. **The app reads the index into the phone, once.** At install, and again after a reinstall, every
   document the index holds is read down into the phone's own copy, everything but the search vector
   and the duplicate keys. From then on the copy is kept in step by every write, and the index is not
   read whole again.
5. **Sync.** The app compares the folders you chose with its own copy, on the phone, without asking the
   index for its list. For every photo the copy does not have, it makes a 1024 px copy carrying the original's
   EXIF and hands it, ten at a time, to Opensolr's `photos_ingest` endpoint, together with the names of
   any people other apps already wrote into the file, the faces found on the phone, and your tags and words
   for it when this phone has them. A clip is sent the same way, as a picture of one frame. A PDF is sent
   whole, up to ten files in a request, to `photos_pdfs`, unless PDFs are set to be read on the phone.
   Opensolr does the rest: reads the EXIF, describes in one or two sentences what the photo shows, reads the
   text printed in it when there is any, makes a search vector of what was read, turns the GPS position into
   a place, keeps the tags and words already in the index, and writes the complete document into your index.
   The copies and the PDF files are deleted right after they are read. The phone's part ends with the upload
   ([sync](docs/sync.md)).
6. **Words you changed go up on their own.** Tags, names and wording are saved on the phone and finished
   there; the same sync carries them to the `photos_words` endpoint, 50 photos per call, with no pictures
   attached, because only the words changed.
7. **Search.** A typed query or a filtered view goes to the index through Opensolr's `{!hybrid}` parser:
   words and meaning blended, filters, spelling, the map and duplicates ([search](docs/search.md),
   [map](docs/map.md), [duplicates](docs/duplicates.md)). Plain browsing, [Stats](docs/stats.md), and the
   tags and names offered while tagging, never leave the phone.

## Requirements

- Android 8.0 (API 26) or newer.
- An [Opensolr](https://opensolr.com) account. [Create one](https://opensolr.com/register).
- For search by meaning: a plan that includes vector search. Without it Opensolr reads nothing in your
  pictures: photos are indexed by date, camera, place, file name, your own words and the printed text, which
  the phone reads itself, and search is lexical over those.
- Ten new photos, clips or PDF pages use one AI request of your plan. Photos already indexed never cost anything again;
  changing tags, names or wording goes up 50 photos per call with one embedding for the whole batch, so the
  photos themselves cost nothing. Details: [plan limits](docs/plan-limits.md).

## Install

1. On your phone, download
   [opensolr-photos.apk](https://github.com/phpcip/opensolr-photos/releases/latest/download/opensolr-photos.apk).
2. Allow your browser to install it when Android asks.
3. Open **Opensolr Photos**, sign in, pick your folders. The first sync starts on its own.
4. **Xiaomi, Redmi, POCO, Huawei, OnePlus, Oppo, Vivo:** these phones stop background apps to save
   battery, which stops a sync halfway. Open the phone's settings for the app, set battery to
   **No restrictions** (Xiaomi: *Battery saver* → *No restrictions*, and turn on *Autostart*). The sync
   resumes where it stopped, so nothing is lost, but without this it only advances while the app is open.

The APK is signed with the Opensolr Photos release key. SHA-256 of the signing certificate:

```
1A:54:DA:CE:0D:5D:7E:80:DF:76:D7:A2:87:AB:3F:DB:C4:B9:CE:7C:EF:9C:17:2E:32:91:59:37:3A:19:41:51
```

## Your data

<p align="center">
  <img src="docs/images/data-boundaries.svg" alt="Where each piece of data lives" width="100%">
</p>

- **Original photos and videos never go to Opensolr.** Only a 1024 px re-encoded copy is sent to be indexed
  (for a clip, one frame of it), carrying the original's EXIF (time, camera, position) and the names of any
  people other apps already wrote into the file; the copy is deleted right after it is read. Faces are found
  and compared on the phone only. The position, rounded, is turned into a place name by Opensolr.
- **PDF files are sent whole, once, by default.** Opensolr reads the pages (the text in the file, and the text
  of scanned pages) and deletes the file right after; only the words, the facts and a search vector stay, in
  your index. *On This Phone*, in *Me > Settings > Data Enrichment Processing*, keeps the reading on the phone:
  then only a small picture and the text of each page are sent. PDFs are read on the phone whatever you chose on a plan without
  AI, and when the file is larger than your plan's file size limit.
- **The text printed in photos** is read by Opensolr from that same 1024 px copy, or on the phone, as set in
  the same place, one choice for photos and PDFs; on a plan without AI, always on the phone.
- **The map** draws OpenStreetMap tiles, requested only while the map screen is open.
- **Your backup, if you set one,** goes from the phone straight to your own S3 bucket or WebDAV
  folder. Opensolr keeps only the credentials, sealed, so a new phone can reach it.
- **Mobile data** is used only if you allow it (one switch for sync, backup and restore); nothing waits for
  the charger, and work pauses under 10% battery.
- **The index is yours**: labels, a search vector, date, camera, place, path, file name, size, the dates,
  the EXIF, the text printed in the photo, the people and their faces, your own tags and wording, and the
  file's md5. It lives in your Opensolr account: plain Apache Solr, which you can query and export with any
  Solr client, back up or empty from the Opensolr control panel, and run anywhere.
- **Nothing you add is written into your photo files.** Tags, names, places and wording live in the index and in
  the phone's copy; names other apps left in a file are only read. A file changes only when you edit the photo
  in the app's editor and choose to overwrite the original.
- **A copy of it sits on the phone.** Every document of your index, field for field, except the search
  vector and the duplicate keys, which the phone has no use for. It is what makes browsing and suggestions
  free of requests, and an idle sync next to free. It goes when the app does.
- **Your password is only ever typed into the browser.** The app stores the account API key encrypted with
  an Android Keystore key, and excludes its data from phone backups.

Full account: [privacy and security](docs/privacy-and-security.md).

## Documentation

| Page | What is in it |
|---|---|
| [How it works](docs/how-it-works.md) | The whole picture, component by component |
| [Sign-in](docs/sign-in.md) | OAuth 2.0 with PKCE, step by step, and what is checked where |
| [Sync and Re-Sync](docs/sync.md) | The algorithm, PDF files and where they are read, the ids, the schedule, index recreation, limits |
| [Search](docs/search.md) | The header, how a query is built, PDFs in the results, grouping, filters, autocomplete, spelling, deleting, editing tags |
| [Map](docs/map.md) | Markers, groups, Search this area, what the map sends |
| [Stats](docs/stats.md) | Your library in numbers, counted on the phone, and how every line opens its photos |
| [Duplicates](docs/duplicates.md) | The slider stops, the keys behind them, Select 1 of each duplicate |
| [Index schema](docs/index-schema.md) | Every field, the analyzers, the vector field, the duplicate keys, the configset |
| [Plan limits](docs/plan-limits.md) | What counts against your plan and what the app does at a limit |
| [Privacy and security](docs/privacy-and-security.md) | Data flows, storage, network, threat model |
| [Project structure](docs/project-structure.md) | A developer tour: every folder, every package, where to change what |
| [Building from source](docs/building.md) | Toolchain, signing, debug builds |
| [Contributing](CONTRIBUTING.md) | How changes get in, conventions, and how to become a contributor |
| [Troubleshooting](docs/troubleshooting.md) | Common situations and what to do |
| [Backup and restore](https://opensolr.com/opensolr-photos-docs/backup) | Your own storage, step by step for AWS S3, other S3 services and WebDAV, and a new phone |
| [Videos](https://opensolr.com/opensolr-photos-docs/videos) and [PDF files](https://opensolr.com/opensolr-photos-docs/pdf-files) | What is sent, what goes to the index, how they show and play, the switches |

## Build from source

```bash
git clone https://github.com/phpcip/opensolr-photos.git
cd opensolr-photos
./gradlew assembleDebug
```

JDK 17 or newer and the Android SDK (platform 36) are needed. Release builds and signing:
[building](docs/building.md).

## Project layout

```
app/src/main/java/com/opensolr/photos/
  auth/     browser sign-in (PKCE) and the callback activity
  data/     preferences, Keystore encryption, the phone's copy of the index, models
  index/    finding, creating and setting up the phone's index
  media/    MediaStore scanning, EXIF, the 1024 px copy, faces (FaceEngine)
  net/      Opensolr REST API and direct Solr client
  search/   query building, duplicates, face matching, tag edits and result parsing
  storage/  the backup to your own S3 bucket or WebDAV folder, and bringing it back
  sync/     the sync engine, WorkManager worker, schedule, notifications
  ui/       Jetpack Compose screens and theme
solr/conf/  schema.xml, solrconfig.xml and analyzer files uploaded to the index
docs/       documentation and diagrams
```

## License

[MIT](LICENSE) © Opensolr SRL. Space Grotesk font: SIL Open Font License, see
[third_party/space-grotesk/OFL.txt](third_party/space-grotesk/OFL.txt).

Security issues: see [SECURITY.md](SECURITY.md).
