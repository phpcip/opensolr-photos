# Project structure

This page is for a developer who has just cloned the repository and wants to know what everything is, how the pieces talk to each other, and where to go to change something. It stays high level: after reading it you should be able to open the right file for any change.

## The big picture in one minute

Opensolr Photos is a single Android app written in **Kotlin**, with its screens built in **Jetpack Compose**. There is no server of its own: everything it needs on the server side is an Opensolr service it calls over HTTPS (see [every call it makes](https://opensolr.com/opensolr-photos-docs/api-calls)). Inside the app there are five paths, and almost every file belongs to one of them:

- **Sign-in**: Open the browser, come back with a code, swap it for this phone's own key. Lives in `auth/`, finishes in `ui/AppViewModel.kt`.

- **Sync**: Find photos, clips and PDFs, compare them with the phone's own copy of the index, send the new ones to be read and written. Lives in `sync/`, using `media/`, `net/`, `index/`, `search/` and `data/`.

- **Browse**: Draw the grid from the phone's own copy of the index, without a request. Lives in `ui/AppViewModel.kt` and `data/PhotoCache.kt`.

- **Search**: Turn a typed query or a filter into one Solr request and draw the results. Lives in `search/` and `ui/screens/SearchScreen.kt`.

- **Tagging**: Save tags, names and wording on the phone, and let the next sync carry them up. Lives in `search/EditRepository.kt`, `ui/screens/EditSheet.kt` and `ui/screens/BulkTagSheet.kt`.

From 2.5 the app is offline-first. The phone keeps a copy of every document its index holds, so a plain browse makes **zero requests** and a sync with nothing to do only asks a few short questions. The network is only touched for a typed search or a filter, for a photo or a PDF that has to be read, for a write, for the map's tiles, for the backup to the owner's own storage, and for the one-off read of the index after an install or a reinstall.

## The repository, top to bottom

| Path | What it is |
|---|---|
| `app/` | The Android application module: all code, resources and the manifest. |
| `app/build.gradle.kts` | How the app is built: package name, minimum and target Android versions, version number, dependencies, release signing, and the task that zips the Solr configuration into the APK. |
| `app/src/main/AndroidManifest.xml` | Permissions, the activities (the app, the sign-in callback with its App Link, and the one that opens files from other apps), and the foreground service type for sync. |
| `app/src/main/java/com/opensolr/photos/` | All Kotlin code, one folder per responsibility (section 03). |
| `app/src/main/res/` | Resources: strings, colours, launcher and notification icons, the bundled Space Grotesk font, and two XML files that switch off cleartext traffic and backups. |
| `solr/conf/` | The configuration uploaded to every phone's index: `schema.xml`, `solrconfig.xml`, stop words, synonyms, protected words, the accent mapping. |
| `docs/` | The Markdown documentation shown on GitHub, and `docs/images/` with every diagram as an SVG file. |
| `gradle/libs.versions.toml` | The one place every library and plugin version is written. |
| `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew` | The Gradle project around the app module, and the wrapper that downloads the right Gradle version. |
| `third_party/` | Licences of bundled third-party material: the font, and the small models the phone runs itself for faces, printed text and the eraser. |
| `README.md`, `SECURITY.md`, `LICENSE` | The front page, how to report a vulnerability, and the MIT licence. |
| `signing.properties`, `local.properties` | Not in the repository, on purpose: your signing key settings and your Android SDK path. Both are git-ignored. |

## The phone's copy of the index

Since 2.5 the phone holds its own copy of every document its index holds: everything except the search vector and the duplicate keys — the id, the path, the file name, the size, the dates, the camera and EXIF, the place, the words the photo was read into, the printed text, the people and their faces, the owner's tags and wording, and the md5 of the file.

- It is read from the index **once**: at install and at reinstall, ten thousand documents at a time. From then on it is kept in step by every write, and the index is never walked again.
- It is the source of truth. *Reset* and a new configuration empty only the index and fill it back from the copy (`SyncEngine.restoreFromClone`, 50 documents per request, carrying on where it stopped); a document the index lost is rewritten from it. The app never writes to a photo file: the copy and the index are the only places the owner's words live.
- Two files own it. `data/PhotoCache.kt` is the store (the SQLite `docs` table and the queue of writes still to go up). `search/EditRepository.kt` fills it and pushes from it: `cloneMissing()`, `readIndexIntoCache()`, `storeDoc()` and the `CLONE_FIELDS` list of what a copy holds.
- What makes it safe is one invariant: **this app is the only writer of that index**, on this phone or on another of the same account. What another phone wrote is read into the copy at the start of every sync (`search/IndexChanges.kt`), so the copies do not drift.
- `AppPrefs.cloneComplete` says the copy is whole, and `KEY_CLONE_FORMAT` says which shape it has. Changing the shape forces the copy to be read again.

Because of that copy, the sync diff, the browse grid, the tag and name suggestions and the counts under the tagging sheet are all answered on the phone.

## The Kotlin packages

Everything below lives under `app/src/main/java/com/opensolr/photos/`. The packages are listed from the bottom of the stack (things that know nothing about screens) to the top (the screens).

### `data/` — what the app remembers

- `Models.kt` — the plain data classes the rest of the app passes around: the signed-in `Session`, the `IndexConnection` (address and password of the index), `AccountLimits` (with the photos-per-month arithmetic), `SyncSchedule` and `SyncReport`.
- `AppPrefs.kt` — every setting and saved value, in one private preferences file. If you need to remember something new between runs, add a property here. The state 2.5 added lives here too: `cloneComplete` and `KEY_CLONE_FORMAT` (the phone's copy of the index and its shape), `facetsJson` (the filter lists, kept until a sync writes something or another device changed something), `collapsedHeadings`, `openFilterSections` and `foldedAlbumSections`.
- `SecureStore.kt` — encrypts and decrypts the two secrets with a Keystore key. `AppPrefs` calls it; nothing else should store a secret any other way.
- `PhotoCache.kt` — the biggest file in the package, and the app's local database: the phone's copy of the index plus the queue of writes still to go up. The `docs` table (`putDoc`, `doc`, `docSizes`, `docFileHash`, `takenTimes`, `docsBetween`, `docCount`, `docsWithoutWords`, `docsWithText`, `docsIndexedBefore`, `updateDocSize`, `removeDocs`, `clearDocs`); the word counts the suggestions are built from (`wordCounts`, `wordCountsOf`, a `GROUP BY` over the `doc_words` table, one row per tag, name and word of a photo); the queue (`queueAction`, `queueActions`, `actionOf`, `actions`, `clearActions`, with the kinds `ACTION_INDEX`, `ACTION_WORDS` and `ACTION_DELETE`, and what changed on the photo: `TAGS`, `PERSONS`, `MEANING`, `FACES`); and the owner's edits, the skipped photos, the word-retry stamps and the places. It also still holds the vectors already paid for, so a photo is never read twice. There is one handle on it for the whole app, `PhotoCache.of(context)`; the constructor is private. Since 2.5.2 (database version 13) the questions a sync and the grid ask all the time — photos in a stretch of time, photos without words, size and date per photo, the file's md5 — are answered from columns and indexes of their own (`taken_ms`, `embed_model`, `file_hash`), never by reading the stored documents; the upgrade fills them once, in pages, from what the phone already holds. Since 3.5 (database version 19) `libraryStats()` answers the Stats screen with six grouped queries: the words each photo was read into are `label` rows of `doc_words`, the camera model has a column of its own (`camera_model`), and `docs_camera` and `docs_place` index the camera and the place; `LibraryStats.kt` holds the result.
- `Words.kt` — `Words.fold()`, `Words.tidy()` and `List<String>.distinctWords()`: the one place two spellings of a tag or a name are decided to be the same word. Everything that saves tags or people goes through it.
- `FaceStore.kt` — the faces of every photo read: frames, fingerprints, the names the owner gave and the names the owner said a face is not; they travel to the index as `faces_json`.
- `SearchCache.kt` — one handle for the whole app, `SearchCache.of(context)`: a SQLite table of answers the index already gave, keyed by the request itself and reused for as many seconds as the owner chose (`AppPrefs.cacheSeconds`). Only the reads in `SearchRepository` go through it; writes, the schema checks and the one-off read of the index into the phone's copy never do. See [the search cache](https://opensolr.com/opensolr-photos-docs/search-cache).

### `net/` — talking to Opensolr

- `Http.kt` — the one shared HTTP client, with its timeouts and no redirects.
- `OpensolrApi.kt` — one function per Opensolr call: token exchange, index list, create, config upload, connection details, account summary, `photos_ingest` (`photosIngest()`, the call a sync sends photos with), `photos_pdfs` (`photosPdfs()`, up to ten whole PDFs in one request, read from the disk straight into it), `photos_words` (`photosWords()`, words only, fifty photos per call and no pictures), `photos_restore`, the settings, storage, deletions and album links of the account, `photos_select` (`photosSelect()`, a search by meaning run on Opensolr's side). It also turns the platform's refusals into typed errors.
- `SolrClient.kt` — talks straight to the phone's index: search, add, delete, empty, commit, check the schema and its configuration version, autocomplete, duplicate groups. The method that matters since 2.5 is `forEachDoc(fields, ...)`, the one-off read of the whole index into the phone's copy of it. `allIds()` is no longer part of a sync.
- `UpdateCheck.kt` and `SelfUpdate.kt` — in a copy installed from GitHub, compare the app with the latest release there (once a day in the background, and on demand from the account screen), download the APK and hand it to the system installer; a copy installed by Google Play or AppGallery (`installingPackageName`) is left to that store. `check()` returns a `Result`, so a failed check is never reported as "up to date".
- `Errors.kt` — the exceptions, named after what the app has to do about them (sign in again, quota used up, plan limit, rate limited, photo rejected...).

### `media/` — photos, clips and PDFs on the phone

- `MediaScanner.kt` — lists folders, scans the chosen ones for photos, clips and PDFs (one entry per page), and holds `photoId()`, the one place a photo's id is computed: the md5 of the path inside the storage volume.
- `PhotoReader.kt` — reads EXIF metadata, makes the upright 1024 px copy sent to be read, the pixel hash, and reads what other apps wrote into the file (names, keywords, face regions). It never writes to the file.
- `MediaKinds.kt` — a clip's frame, length, date and place; a PDF's pages: how many, one drawn as a picture, the text a page carries.
- `TextReader.kt` — the text printed in a photo, read on the phone when *Data Enrichment Processing* is set so, or on a plan without AI.
- `FaceEngine.kt` — finds the faces in a photo and fingerprints them, on the phone.
- `PhotoEditor.kt`, `MagicEraser.kt`, `DocumentScan.kt` — the photo editor, its eraser, and the page scanner.

### `index/` — the phone's index

- `IndexManager.kt` — the index name, finding the account's index whichever phone made it, creating it in the region the platform flags as nearest, uploading the configuration, and re-reading its password. The rule “only create when certainly missing” lives here.

### `auth/` — signing in

- `AuthFlow.kt` — builds the PKCE request and opens the browser.
- `AuthCallbackActivity.kt` — a tiny invisible screen Android opens at the end of the sign-in; it only forwards the address to the main screen.

### `sync/` — keeping the index in step

- `SyncEngine.kt` — the sync algorithm itself, from “is the index there” to the final commit, including every stop condition. This is the heart of the app. In 2.5 the comparison is entirely local: `MediaScanner.scan()` against `PhotoCache.docSizes()`, with `EditRepository.readIndexIntoCache()` run once when `cloneMissing()` is true. A file that looks touched is weighed by its md5 before anything is sent, so a file that did not really change is not read again. PDFs that go whole (`goesWhole()`) are gathered and sent by `sendWholePdfs()`; a page Opensolr could not read comes back to the phone's own reading. Every document the server answers with goes straight into the phone's copy through `EditRepository.storeDoc()`, and after the commit the engine calls `EditRepository.sendWords()` to carry queued word changes up. On a plan without vector search Opensolr reads nothing in the copies it gets but their EXIF, and the phone reads the printed text and the PDFs.
- `SyncWorker.kt` — runs the engine as a background job with a progress notification, and makes sure only one runs at a time.
- `Resyncing.kt` — the photos asked to be read again and not answered yet: the saved set (`AppPrefs.resyncIds`) and the same set as a flow the grid draws its sync marks from. `ask()` adds, `done()` takes out what was answered, batch by batch, and `forget()` empties it on *Stop*, but for the photos whose wording was reset. *Re-sync*, a wording reset and a photo written over in the editor all ask through it.
- `FaceWorker.kt` — names the newest faces from the people known so far after each sync, and, on request, reads the faces of every photo once (`SCAN_ALL`), in short runs, pausing under 10% battery.
- `SyncScheduler.kt` — starts a sync now, sets the daily, weekly or monthly schedule, and exposes the live status the screens show.
- `Notifier.kt`, `RunBoard.kt`, `RunNotice.kt` — every notification the app posts. All the work the app does by itself is on one: the step, the file in hand, and why it waits or stopped.
- `AllDone.kt` — what a sync the owner asked for and the backup after it did, said once, when nothing of it is left.
- `PlanWatch.kt` — the warnings at 90% and at a plan limit, each posted once.

### `search/` — finding photos

- `SearchRepository.kt` — builds the Solr request from the text and the filters (words, meaning, facets) and parses the answer into results; also the albums facet and the duplicate groups. It is only reached by a typed query or a filter. Tag, name and wording suggestions no longer come from here: they are counted on the phone, in `AppViewModel.localWords()` / `cachedWordCounts()` over `PhotoCache.wordCounts()` and `wordCountsOf(ids)`. `browseFacets()` is asked once and kept in `AppPrefs.facetsJson` until a sync writes something or another device changed something. Every read it makes passes through `SearchCache` first, and anything the app writes empties that cache.
- `EditRepository.kt` — two jobs, despite the name. It saves the owner's words without touching the index: `saveLocal()` for one photo and `queueForAll()` for many write the edits, `renamePerson()` and `removePerson()` change one person's name on many photos and their faces; they all bring the phone's copy of the document in step and queue `ACTION_WORDS`; `sendWords()`, called by the sync, drains that queue through `photos_words`, fifty photos per call and no pictures, sending of each photo only what was changed on this phone. It is also the owner of the phone's copy of the index: `cloneMissing()`, `readIndexIntoCache()`, `storeDoc()` and `CLONE_FIELDS`. Nothing here reads a document back from the index and nothing here computes a vector.
- `IndexChanges.kt` — what any other phone changed in a shared index, read into this phone's copy, also what they wrote while the copy was first being read. What was changed here and is still to go up stays as it is.
- `SearchOperators.kt` — `+word`, `-word` and `"a phrase"`.
- `Excerpt.kt` — the piece of a page's text where the searched words stand, and where in it they are.
- `FaceMatcher.kt` — the people learned from the faces the owner named: a person's references, the sure matches named on their own, the candidates offered under *Is this X?*, and the *Same faces* stop of similar photos. Everything is compared on the phone.

### `storage/` — the backup to the owner's own storage

- `StorageEngine.kt` — one run against the S3 bucket or WebDAV folder: what other phones sent, the originals or the 720 px copies brought down, the files this phone has and the backup lacks sent up. A file goes up under its own folder and name (`backendPath()`); when a different file is already there, the start of its id is added to its name (`markedName()`). `S3Backend.kt` and `WebDavBackend.kt` speak the two protocols.
- `Deletions.kt` — what was deleted on one phone goes from the others.
- `SpaceSaver.kt` — photos the backup holds at full size leave only a 720 px copy on the phone, when the owner asks.

### `ui/` — the screens

- `AppViewModel.kt` — the brain of the interface: one `UiState` value holding everything the screens draw, and one function per thing the user can do (sign in, save folders, search, force a re-sync, sign out...).
- `AppRoot.kt` — picks which screen to draw from `UiState.screen`.
- `screens/` — the screens: sign-in, welcome, permissions, folders and setup in `OnboardingScreens.kt`; `SearchScreen.kt` with the header, the filter and details sheets, the duplicates view and the selection bar; `EditSheet.kt` for one photo; `BulkTagSheet.kt` for many at once (My tags with its Add or Replace switch, a place, and the people and tags the ticked photos already carry underneath, where a name can be replaced or taken off); `FaceViews.kt` (the faces of a photo in the viewer, naming them, and the *Is this X?* review); `ViewerSharpLayer.kt` (the full-resolution layer of a magnified photo); `AlbumsScreen.kt` (no longer on the header); `StatsScreen.kt` (the charts, drawn with Compose's own Canvas, and their tables); `MapScreen.kt`; `SyncScreen.kt`; `AccountScreen.kt`.
- `map/PhotoClusterOverlay.kt` — groups the map's photos into thumbnail markers.
- `GridPictures.kt`, `Images.kt` — the pictures of the list, read at the size of its cells from the small pictures kept on the phone (`Thumbs`).
- `GridZoom.kt` — two fingers on the list: the three sizes of its pictures.
- `SteadyGrid.kt` — the rows of the list built ahead, a few cells after each drawn frame.
- `RenamePerson.kt` — one person's name replaced by another: the new name, typed or picked, then the number of photos.
- `Components.kt` — the shared building blocks: buttons, notices, labelled rows, usage bars, headers.
- `Bars.kt` — `clearOfNavBar()` and `clearOfStatusBar()`, the room kept for the system's bars, never less than a fixed height, since some phones tell a dialog's window there are none; `WholeScreenWindow()`, which puts a dialog's window on the whole screen, behind the camera cut-out too.
- `Haptics.kt`, `Motor.kt` — the short tick a touch is answered with, and the motor run by hand where it cannot play it.
- `OutsideTap.kt` — one rule for every field with a suggestion list: a tap outside the field closes the list.
- `Actions.kt` — things handed to other apps (open a photo, a map, a web page) and the date and number formats.
- `theme/Theme.kt` — colours, typography and shapes, light and dark.

### At the top

- `MainActivity.kt` — the one real screen of the app: it hosts the Compose UI and passes sign-in callbacks and notification taps to the view model.
- `PhotosApp.kt` — runs once when the app starts and creates the notification channels.

## How the five paths move through the code

### Sign-in

- `SignInScreen` button → `AppViewModel.beginSignIn()` → `AuthFlow.start()` saves the verifier and state in `AppPrefs` and opens the browser.
- Android opens `AuthCallbackActivity`, which forwards the address to `MainActivity`.
- `AppViewModel.completeSignIn()` checks the state and calls `OpensolrApi.exchangeCode()`.
- The session and plan limits go into `AppPrefs`; the welcome screen shows the limits.

### Sync

- `SyncScheduler.runNow()` (or the schedule) starts `SyncWorker`, which runs `SyncEngine.run()`.
- `IndexManager.ensure()` makes sure the index exists, using `OpensolrApi`.
- On a fresh install or a reinstall, `EditRepository.cloneMissing()` is true, so `readIndexIntoCache()` walks the index once through `SolrClient.forEachDoc(CLONE_FIELDS)`.
- `MediaScanner.scan()` lists the photos; `PhotoCache.docSizes()` is the phone's copy of what the index holds. The two are compared on the phone — no request. A photo that looks changed is checked against `PhotoCache.docFileHash()` and `PhotoReader.fileMd5()` first.
- Ids gone from the phone go to `SolrClient.delete()`; ids to be indexed are queued as `PhotoCache.ACTION_INDEX`.
- Queued photos and clips go ten at a time: `PhotoReader.readForIngest()` → `OpensolrApi.photosIngest()`, where Opensolr reads the small copy, builds the document and writes it → `EditRepository.storeDoc()` puts that document into the phone's copy. PDFs go whole, up to ten files in a request: `OpensolrApi.photosPdfs()`, answered as the pages are done. With *Data Enrichment Processing* set to *On This Phone*, on a plan without AI, or over the plan's file size limit, each page is drawn and read here and goes like a photo, with its text.
- `SolrClient.commit()`, then `EditRepository.sendWords()` drains the `ACTION_WORDS` queue through `photos_words`.
- The `SyncReport` is saved; `SyncScheduler.status()` lets the screens redraw.
- A sync with nothing to do sends no photo and reads no document.

### Browse

- Nothing typed, no filter, no duplicates, and the phone's copy is whole → `AppViewModel.browsingLocally()` is true.
- `AppViewModel.browseLocally()` → `PhotoCache.takenTimes()` → `buildSkeleton()` builds the Year > Month > Day headings and their counts.
- Opening a group calls `loadGroupPhotos()`, which reads that stretch of time from `PhotoCache.docsBetween()`.
- `SearchScreen` draws it. Not one request; the filter lists come from `AppPrefs.facetsJson` and are only asked for again once a sync has written something or another device has changed something.

### Search

- Typing and pressing search, or turning a filter on → `AppViewModel.search()`.
- `SearchRepository.search()` sends a search by meaning through `OpensolrApi.photosSelect()` and everything else through `SolrClient.select()`. On a plan without vector search the query stays lexical.
- The results and facets go into `UiState`; `SearchScreen` draws them; a tap opens `PhotoViewer` on the result.

### Tagging

- `EditSheet` (one photo) or `BulkTagSheet` (the ticked ones) → `AppViewModel.saveEdits()` / `tagPhotos()`.
- `EditRepository.saveLocal()` or `queueForAll()` writes the edits, brings the phone's copy of each document in step and queues `PhotoCache.ACTION_WORDS`. The save is finished there, on the phone.
- A sync starts straight after and `EditRepository.sendWords()` carries the change up through `photos_words`.
- Nothing is written into the photo files. People go on a photo only by naming a face in the viewer (`FaceViews.kt`, `FaceMatcher`); a name already on the ticked photos is replaced or taken off from here (`RenamePerson.kt` → `AppViewModel.renamePerson()`, `removePerson()`).
- Suggestions and the "already on these photos" counts under the form come from `AppViewModel.localWords()` over `PhotoCache.wordCounts()`.

## Where to go to change something

| You want to | Touch |
|---|---|
| Store a new piece of photo information | `solr/conf/schema.xml` (the field) and the Opensolr side of `photos_ingest`, which builds the document; usually `PhotoReader` (read it off the phone). The phone's copy needs it too: add it to `EditRepository.CLONE_FIELDS` and to `PhotoCache.Doc` with its column, and raise the clone format so every phone reads its copy again. Document it in `docs/`. Existing indexes pick up the new schema only if `IndexManager` detects it is missing, so change its schema check too. |
| Change what the phone's copy of the index holds | `EditRepository.CLONE_FIELDS`, `PhotoCache.Doc` and the `docs` table, and the clone format version in `AppPrefs` — raising it forces the copy to be read from the index again. A new column is a new `PhotoCache.VERSION` step in `onUpgrade` that fills it from the stored documents with `forEachPage` (never all at once, never inside a transaction of its own). |
| Add a kind of queued write | A new `PhotoCache.ACTION_*` value, the merge rule in `queueAction()`, and the place it is drained: `EditRepository.sendWords()` or the `ACTION_INDEX` branch of `SyncEngine.run()`. |
| Change what browsing draws without the network | `AppViewModel.buildSkeleton()` for the headings, `PhotoCache.takenTimes()` and `docsBetween()` for what feeds them. |
| Change a suggestion list | `AppViewModel.localWords()` / `cachedWordCounts()` and `PhotoCache.wordCounts()` — not `SearchRepository`. |
| Add a filter | `SearchFilters` and `SearchRepository` (the `fq` and the facet), then the filter sheet in `SearchScreen.kt`. |
| Add an album section | `SearchRepository.albums()` (one more facet in the JSON facet request), then `AlbumsScreen.kt`. |
| Change where something is read | `AppPrefs.readOnPhone`, one choice for photos and PDFs, its control in `AccountScreen.kt`, and `SyncEngine.kt` where they are obeyed. The privacy texts say exactly what is sent: change them with it, in every language. |
| Add a duplicates stop | The key on Opensolr's side, a `*_hash` field name in `SearchRepository`'s duplicate fields, and the slider in `SearchScreen.kt`. |
| Change how search ranks | `QF`, `MM_LEVELS` and the `{!hybrid}` line in `SearchRepository.queryParams()`. |
| Add a screen | A new value in `Screen`, a composable in `ui/screens/`, a branch in `AppRoot.kt`, and the actions in `AppViewModel`. |
| Remember a new setting | A property in `AppPrefs`, its default in `UiState`, and the control on the screen. |
| Call a new Opensolr endpoint | A function in `OpensolrApi`, any new refusal in `Errors.kt`, and a row in `docs/how-it-works.md`. |
| Change how a sync reacts to an error | The `catch` blocks at the end of `SyncEngine.run()`, and the status wording in `SyncScreen.kt`. |
| Add a notification | A function in `Notifier.kt`. |
| Change colours or fonts | `ui/theme/Theme.kt`. |
| Upgrade a library | `gradle/libs.versions.toml`, then build. |
| Release a new version | `versionCode` and `versionName` in `app/build.gradle.kts`, a signed release build, and a GitHub release with the APK. See [building](https://opensolr.com/opensolr-photos-docs/building). |

## Before you start

- Read [building from source](https://opensolr.com/opensolr-photos-docs/building) to get a debug build running on your phone.
- Read [contributing](https://opensolr.com/opensolr-photos-docs/contributing) for the conventions and the security rules every change keeps.
- Ask for contributor access at [support@opensolr.com](mailto:support@opensolr.com?subject=Contributor%20request%3A%20Opensolr%20Photos).

---

Want to work on it with us? Write to [support@opensolr.com](mailto:support@opensolr.com?subject=Contributor%20request%3A%20Opensolr%20Photos) to become a contributor to Opensolr Photos or any other Opensolr open source project.
