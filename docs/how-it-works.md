# How it works

<p align="center">
  <img src="images/how-it-works.svg" alt="How a photo becomes searchable" width="100%">
</p>

Opensolr Photos has four moving parts: the app on the phone, the phone's own copy of the index, the
Opensolr platform, and the phone's Opensolr Index. The app talks to each remote part over HTTPS.

## The parts

### The app

- Finds photos, clips and PDFs through Android's MediaStore, in the folders you chose (DCIM by default). PDFs
  saved by other apps are visible only with Android's *All files access*, which the GitHub build asks for and
  the Google Play build cannot.
- Makes a small upright JPEG copy (1024 px on the long edge) of each photo, and of one frame of each clip. The
  copy is re-encoded from pixels and then given the few EXIF values the index uses: date, camera, lens,
  exposure, position. Without vector search on the plan nothing is read in it but those.
- Sends each PDF whole, once, to be read by Opensolr, or draws and reads its pages on the phone and sends a small
  picture and the text of each page: *Me > Settings > Data Enrichment Processing*, *Server-Side* by default. A
  plan without AI, and a file larger than the plan's file size limit, are always read on the phone.
- Reads the text printed in a photo on the phone, with a reader bundled with the app, when the same
  choice is *On This Phone*, or when the plan has no AI.
- Reads the photo's own facts from the file: its EXIF, and the names of the people in it when another app
  has already written them there (`PersonInImage` in XMP). It never writes any of this into a photo file.
- Finds and fingerprints the faces in each photo on the phone (`FaceEngine`) and matches them to the people the
  owner named (`FaceMatcher`). No face goes to Opensolr's AI. The pages of a PDF are not searched for faces.
- Reads from the phone's own copy of the index first. Browsing, the counts, the suggestions and the
  document read back before an edit never reach the index. Writes still go to the index, and a typed search
  still goes straight to it.
- Saves your tags, names and wording on the phone and is done with them there; the sync that starts
  straight after carries them up to your index. Nothing is written into the photo files.
- Runs sync in the background with WorkManager, one sync at a time, and watches MediaStore so a sync runs
  on its own when photos change. Pulling the grid down also reloads and starts a sync. Every button that
  starts work (Sync, Reset, Re-read, Documents, Re-sync) stops whatever runs first, then starts; nothing is
  refused as busy. **Stop** halts every sync and face job and holds them until the owner presses a button; what
  waited only to be read again is dropped, what is new or not sent yet stays in the queue.
  Whatever runs by itself is written on one notification, and a run started by a button says what it did, once, when
  the backup that follows it is done too.
- Backs up to the owner's own S3 bucket or WebDAV folder, when one is set, straight from the phone.
- Draws the map with osmdroid on OpenStreetMap tiles. Besides Opensolr, those tiles, your own storage when you
  set one, and GitHub (the update check and the update itself, only in a copy installed from GitHub) are the
  only hosts it ever contacts.
- Keeps the answers the index did give and reuses them for as long as you set in *Me > Settings*, so a
  repeated question costs no bandwidth. Reads only. See [the search cache](search.md#search-cache).

### The phone's copy of the index

The phone holds a copy of every document its index holds, in SQLite (`photo_cache.db`, the `docs` table).
Everything is in it except the search vector and the [duplicate keys](duplicates.md): the id, the path, the
file name, the size, the dates, the camera, the EXIF, the place, the words the photo was read into, the
printed text (OCR), the people, the faces, your own tags and wording, and the md5 of the file. The exact
field list is `EditRepository.CLONE_FIELDS`. The faces themselves (fingerprints, frames, names) sit beside
it in the `faces` table.

It is read from the index **once** — at install or at reinstall, ten thousand documents at a time — and from
then on every write keeps it in step: each `photos_ingest` and each `photos_words` answer goes straight into
it. It is the source of truth: an index that has to be emptied (Reset, a new configuration) is filled back
from it, and no photo is sent again; a document the index lost is rewritten from it. What another phone of the
account changed in a shared index is read into it at the start of each sync, also what changed while the copy was
first being read.

What that takes off the wire:

- **Syncing no longer walks the index.** The comparison is between your folders and the copy, both already
  on the phone, so a sync with nothing to do sends no photo and reads no documents from the index. All a quiet
  run still asks are short questions: whether another phone of the account changed something, how many
  documents the index holds, what your plan allows today and, once a day, whether the index is still in your
  account and on the configuration this version expects. Before 2.5 a library of 10,000
  photos cost about 21 requests and about 1.8 MB on every single sync, only to find nothing had changed.
  See [sync](sync.md).
- **Plain browsing makes no request.** The years, the months, the days, their counts and the photos inside
  them all come from the copy.
- **Tag and name suggestions**, and the *already on these photos* list under the tagging sheet, are
  answered from the copy.
- **The filter lists** are asked for once and then kept until a sync actually writes something or another
  device changed something.

### opensolr.com

Account and index management:

- the sign-in pages (`/app/authorize`) and the code exchange (`/app/token`), see [sign-in](sign-in.md);
- creating the index, uploading its configuration, reading its address and password, plan limits;
- the names of places typed in the place picker;
- what the phones of one account share: the app's settings, the list of items deleted on any of them, the sealed
  credentials of your own storage, and the album links you made.

### api.opensolr.com

The AI endpoints:

- `photos_ingest` takes up to ten photos at once and indexes them completely: EXIF from the copy, what
  Opensolr's AI reads in the photo (one or two detailed sentences describing it, plus the objects it names),
  the search vector of that text, the place of the GPS position, your tags and words kept from the index, the
  [duplicate keys](duplicates.md) (from that reading and the EXIF, never from your tags or wording), and the
  write into your index with `commitWithin=10000`. A tenth of an AI request per photo that had to be read. The
  copies are deleted right after. A clip goes the same way, as a picture of one frame, and so does a page of
  a PDF read on the phone, with its text.
  What the index already held is kept rather than blanked when a later pass cannot produce it — the printed
  text and the words the photo was read into survive a pass made without vector search on the plan, or with
  the month's AI allowance spent, as long as it is the same file, which the md5 sent with it proves. The
  date is kept the same way, so a photo with no date of its own does not jump to today on a later write.
- `photos_pdfs` takes up to ten PDF files at once, each whole, and indexes them page by page, answering as the
  pages are done. A page is read by what it is: its own text when the file carries it, the text read from it
  when it is a scan, and a description of what it shows when there is no text on it. What was read is what the
  page is searched by, in words and in meaning. The file is deleted as soon as its pages are read; it is never
  kept. A page counts like a photo, a tenth of an AI request.
- What was read out of a picture or a page is remembered, as words, so the same picture or page sent again is not
  read or counted twice. The picture and the file are not.
- The **text printed in the photo** is read in the same pass, on every photo, unless the phone already read
  it, and the photo counts as carrying text only when the reading holds enough real words. It lands in the
  `ocr_t` field. It costs nothing extra: the photo is still a tenth of a request, whether the words, the
  vector or the printed text was the work.
- `photos_words` takes up to 50 photos already in the index, **with no picture attached**: your tags, the
  people in them, your own wording, the place you set, the faces, and of these only what was changed on this phone.
  Opensolr reads each document, puts them in, makes the vector again when the words or the place are different and writes
  the document back, and answers with the written document, which goes into the phone's copy. This
  is the path behind local-first editing: a save is finished on the phone, and the sync that starts straight
  after carries it up. A photo the index does not hold yet is answered with nothing, and the app sends it
  the ordinary way, picture and all.
- `photos_select` turns a typed query into a search vector and runs the search with it on your index; only
  the photos found come back, never the vector. The words of an edited photo are turned into a vector inside
  `photos_words`.

On a plan without vector search, or with the month's AI allowance spent, Opensolr reads nothing in the
pictures: the small copy is still sent, for the date, the camera and the position it carries, and is deleted
like any other, but no description and no vector are made, and `photos_select` is never called, so search is
lexical. Those photos are indexed by date, camera, place, file name, your own words and the printed text when
the phone reads it, which on a plan without vector search it always does.

### The phone's Opensolr Index

A regular Opensolr Index named `photos_<ANDROID_ID>__dense`, created in your account on the server that runs
vector search nearest to you (the platform picks it), with the configuration from [`solr/conf`](../solr/conf).
It is plain Apache Solr: you can query it and export it with any Solr client, back it up from the Opensolr
control panel, and run it anywhere. The app reads and writes it
directly with its HTTP Basic credentials: `/select` and `/update`. It is the only place a document lives in
full, vector included; the phone's copy of it answers everything that does not need the vector. No picture and
no PDF file is kept in it.

<p align="center">
  <img src="images/data-boundaries.svg" alt="Where each piece of data lives" width="100%">
</p>

## One index per account

The index is named after the phone that creates it: `ANDROID_ID` is the identifier Android gives this app on that
phone. Every phone signed in to the account uses that one index. So:

- **reinstall on the same phone:** sign in, the app finds the account's index, reads it once into
  the phone's copy of it, and runs a Re-Sync, which only adds and deletes the differences. That one full
  read is the only time the index is walked;
- **a new phone on the same account:** it takes the account's index, whichever phone made it, without asking. Only
  an account without one gets a new index. A photo's id is the md5 of its path **inside the storage volume**,
  so the same folders on another phone keep every identity, and a document follows its photo to the phone
  syncing now.

<p align="center">
  <img src="images/index-lifecycle.svg" alt="Reuse, create or recreate the index" width="100%">
</p>

## What the app calls

| Host | Call | When |
|---|---|---|
| opensolr.com | `GET /app/authorize` (in the browser) | Sign-in |
| opensolr.com | `POST /app/token` | Sign-in: code + verifier for email, API key, plan limits |
| opensolr.com | `POST /app/api/device_key` | Once, for a phone still on the account's own key: it gets a key of its own |
| opensolr.com | `POST /solr_manager/api/photos_sync_info` | Start of a sync, at most once a day when nothing is wrong: is the phone's index in the account, its address and credentials, the plan. `get_index_list` and `get_core_info` answer the same one by one |
| opensolr.com | `POST /solr_manager/api/vector_regions` | Creating the index: where vector search runs |
| opensolr.com | `POST /solr_manager/api/create_index` | Creating the index |
| opensolr.com | `POST /solr_manager/api/upload_zip_config_files` | New index, or an index without this schema |
| opensolr.com | `POST /solr_manager/api/get_account_summary` | Plan limits and usage |
| opensolr.com | `POST /solr_manager/api/place_search` | The name of a place typed in the place picker |
| opensolr.com | `POST /solr_manager/api/photos_settings_get`, `photos_settings_save` | The app's settings, one set for every phone of the account |
| opensolr.com | `POST /solr_manager/api/photos_deleted_add`, `photos_deleted_since` | The ids of items deleted on one phone, so the others remove them too |
| opensolr.com | `POST /solr_manager/api/photos_storage_get`, `photos_storage_save`, `photos_storage_quality`, `photos_storage_delete` | The credentials of your own storage, if you set a backup, kept sealed: looked for when a backup run starts, saved, changed, forgotten |
| opensolr.com | `POST /solr_manager/api/photos_share_add`, `photos_share_list`, `photos_share_delete` | The album links you make, list and remove |
| api.opensolr.com | `POST /solr_manager/api/photos_ingest` | Once per ten new or changed photos, clip frames or PDF pages read on the phone |
| api.opensolr.com | `POST /solr_manager/api/photos_pdfs` | New or changed PDFs, up to ten whole files in a request, when PDFs are read on Opensolr (the default) |
| api.opensolr.com | `POST /solr_manager/api/photos_words` | A sync that carries up words you edited: 50 photos per call, no pictures |
| api.opensolr.com | `POST /solr_manager/api/photos_restore` | Filling an emptied index back from the phone's copy: 50 documents per call, as text |
| api.opensolr.com | `POST /solr_manager/api/photos_select` | A typed search by meaning (vector search plans only) |
| your index | `POST /select` | Typed search (with spellcheck), the filter lists, map pins, duplicates (one facet per slider stop), what other phones changed, the count at the start of a sync, and the one full read at install or reinstall |
| your index | `GET /opensolr-photos-config` | With the daily check of a sync: the index's configuration version |
| your index | `POST /suggest` | Autocomplete |
| tile.openstreetmap.org | `GET` tiles | Only while the map is open |
| your own storage | S3 or WebDAV requests | Only if you set a backup: your photos, clips and PDFs, from the phone straight to it, and back |
| api.github.com | `GET /repos/phpcip/opensolr-photos/releases/latest` | Only in a copy installed from GitHub: is there a newer release, once a day, and on **Check for updates**. Unauthenticated, carries nothing about you. The new APK itself is downloaded from github.com when you ask for it. A copy from Google Play or AppGallery is updated by that store |
| your index | `POST /update` | Deleting, committing, saving an edit, emptying the index before a configuration reset |

Credentials always travel in the request body, never in a URL.

Where the boundary now runs:

- **Never leaves the phone:** your original photos and videos (except to your own storage, if you set one), the
  comparison of faces, browsing and its counts, the tag and name suggestions, the *already on these
  photos* list, the document read back before an edit is written, and the sync's comparison of your folders
  with the index. The last five are answered from the phone's copy of the index.
- **Goes out once and is deleted there:** the small copy of each photo or clip frame, and each PDF file, right
  after they are read.
- **Goes out once and is held:** the one full read of the index at install or reinstall, and the filter
  lists, which are fetched once and kept until a sync actually writes something.
- **Goes out every time:** a typed search by meaning (`photos_select`), `photos_ingest`, `photos_pdfs`,
  `photos_words`, the duplicate and map facets, `/suggest`, every `/update`, and the short questions of a sync.

Of the calls that do go out, the reads can still be answered from the phone's
[search cache](search.md#search-cache) instead of reaching the index. `/update`, the configuration check
and the install-time full read are never cached.

## Code map

| Package | Responsibility |
|---|---|
| `auth` | `AuthFlow` builds the PKCE request and opens the Custom Tab; `AuthCallbackActivity` receives the App Link |
| `data` | `AppPrefs` (settings, session, cache seconds, the held filter lists), `SecureStore` (Keystore AES-GCM), `PhotoCache` (SQLite: the phone's copy of the index in `docs`, your unsent edits, the queue of what still has to go up, the retry pauses, the skipped photos), `SearchCache` (the answers the index gave), `Words`, models |
| `index` | `IndexManager`: index name, find, create, upload config, refresh credentials |
| `media` | `MediaScanner` (folders, photos, clips, PDFs, the id function), `PhotoReader` (EXIF, the 1024 px copy, reading what other apps wrote in the file; it never writes), `MediaKinds` (the pages of a PDF, the frame of a clip), `TextReader` (printed text read on the phone), `FaceEngine` (faces found and fingerprinted on the phone), `PhotoEditor` and `DocumentScan` (the editor and the scanner) |
| `net` | `OpensolrApi` (REST API), `SolrClient` (direct Solr), typed errors |
| `search` | `SearchRepository`: query, filters, facets, suggest, spellcheck, map pins, duplicates, parsing; `FaceMatcher`: people learned from the faces the owner named; `EditRepository`: saving tags and words on the phone first, queueing them for the next sync, reading the index once into the phone's copy (`readIndexIntoCache`, `CLONE_FIELDS`) and keeping that copy in step (`storeDoc`); `IndexChanges`: what other phones changed in a shared index; `Excerpt`: the piece of a page where the searched words stand. Tag and name suggestions are worked out in `AppViewModel` from the phone's copy |
| `ui/map` | `PhotoClusterOverlay`: grouping and drawing the markers on the osmdroid map |
| `storage` | The backup to the owner's own S3 bucket or WebDAV folder, the restore, and what was deleted on any phone |
| `sync` | `SyncEngine` (the algorithm: your folders compared with the phone's copy of the index, then the photos to be read and the queued word changes carried up, and the refill of an emptied index from the copy), `SyncWorker`, `FaceWorker` (faces in the photos, naming after each sync), `SyncScheduler`, `PlanWatch`, `Notifier` and `RunBoard` (the one notification) |
| `ui` | Compose screens (photos, stats, map, sync, account, edit sheet), `AppViewModel`, theme |
