# Sync and Re-Sync

<p align="center">
  <img src="images/sync-flow.svg" alt="The steps of every sync" width="100%">
</p>

There is one algorithm. A **first Sync** and a **Re-Sync** only differ in what the phone's own copy of the
index already holds ([below](#the-phones-copy-of-the-index)): the comparison is between your folders and
that copy, on the phone, and a first sync compares against an empty copy, so everything is added.

## The steps

1. **Make sure the index is there** ([below](#the-index)). At install and at reinstall this also reads the
   index once into the phone's copy of it, ten thousand documents at a time. That is the only time the index
   is walked. An index found empty while the copy holds photos is filled back from the copy, 50 documents
   per request, carrying on where it stopped and trying a batch again before giving up; no photo is sent
   again. What another phone of the account changed or deleted in a shared index is taken over first.
2. **Scan the chosen folders** through MediaStore: photos, clips and PDFs, unless *Videos* or *PDF files* is
   switched off under *Videos and PDFs* on the Sync screen. MediaStore already leaves out files still being
   written and files in the trash. PDFs saved by other apps are visible only with Android's *All files access*
   ([below](#pdf-files)).
3. **Compare, on the phone.** The ids and file sizes found in the folders are held against the phone's copy
   of the index (`PhotoCache.docSizes()`). No request is made, nothing is paged, nothing is downloaded:
   both sides of the comparison are already on the phone. A sync with nothing to do therefore sends no photo
   and reads no document; it only asks a few short questions (what changed on another phone, how many documents
   the index holds, the plan). Before 2.5, a library of 10,000 photos cost about 21 requests and about 1.8 MB on
   every single sync, only to find that nothing had changed.
4. **Delete** every id that is in the phone's copy but not on the phone's storage, 500 per request; the
   copy loses them with the index. Only files this phone once had, and not what your backup holds: that stays in the
   index and comes back from there. When more than half of the indexed photos are missing at once, that is a
   phone that cannot see them, not an owner who deleted them: nothing is removed, the Sync screen says
   *N indexed photos are not on this phone any more. Nothing was removed from the index.* and offers
   *Remove the N missing photos from the index*. Photos of a folder taken out of the choice stay in the index,
   hidden on this phone alone, and come back as they were when the folder is chosen again.
5. **Hand to Opensolr** every photo that the copy does not hold, every photo whose file size or
   modification time differs from the copy's, every photo chosen for *Re-sync selected*, and every photo
   indexed without words while the plan had no AI or while Opensolr's AI could not answer. A photo that
   looks touched is weighed exactly before it is read again (once: the md5 worked out here travels with the
   photo if it is sent): the md5 of the file is compared with the md5
   the copy holds, and an equal md5 means the file did not really change, so nothing is read and the copy
   simply takes the file as it now stands; a different md5 is compared by picture before the photo is read
   again. A photo that comes back without
   words again is left out for a pause that grows each time (1 hour, 4 hours, 16 hours, then once a day;
   kept in the `word_retries` table of `PhotoCache`, cleared by *Re-sync selected*), so it can never keep
   the sync busy. A missing place never sends a photo again: the place is looked up once, when the photo is
   handed over, and a photo whose position has no known place is simply indexed without one. Photos and clips
   go ten per call, up to three calls on the way at once:
   - make the 1024 px copy carrying the original's EXIF (for a clip, of one frame), and add the md5 of the
     original file, the faces found on the phone, the printed text when it is set to be read on the phone, and
     your tags, your wording and the people you named on that photo from the phone's edits when there are any;
   - one `photos_ingest` call: Opensolr reads the EXIF, describes what the photo shows, reads the printed text
     unless the phone did, finds the place, makes the vector, keeps the tags and words already in the index for
     photos the phone did not speak for, builds the complete document and writes it into your index. The copy is
     deleted right after it is read. A photo the allowance cannot cover is indexed
     without words and read again at a later sync; the printed text and the words it was read into earlier
     are kept, not blanked, as long as it is the same file — the md5 says so.

   PDFs go whole, up to ten files per request, as described [below](#pdf-files).

   On a plan without vector search Opensolr reads nothing in the pictures. The small copy is still sent, for the
   date, the camera and the position it carries, and deleted like any other; the printed text is read on the
   phone. Those photos are indexed by date, camera, place, file name, the printed text and your own words, and
   search is lexical.
6. **Carry up the words** you changed since the last sync — tags, people, wording — through `photos_words`,
   50 photos per call, with no pictures attached, because only the words changed. Of each photo only what was
   changed on this phone is sent, so a place set here does not undo the tags or the names changed on another
   phone. A sync may consist of nothing else, and a change made while it is ending starts another one right
   after it. Opensolr reads each document, puts the words in, makes the vector again when the words or
   the place are different, and writes it back; a photo the index does not hold yet goes back in the queue to be
   indexed whole, picture and all.
   A known photo found under another phone's id or path takes this phone's MediaStore id and path, as data,
   in the same batch.

Opensolr also writes each photo's duplicate keys ([duplicates](duplicates.md)). Both kinds of write are
posted with `commitWithin=10000`, so photos become searchable within about 10 seconds while the sync goes
on, and the phone brings its own copy of the index in step with every write it makes.

A hard commit follows the photos that were read, the words go up after it with a commit of their
own, so they are searchable at once, and the plan usage is refreshed at the end. A sync that actually wrote something — photos added or
photos deleted — is also what throws away the held search answers and the cached filter lists
([search](search.md)); a sync that wrote nothing leaves them alone. The filter lists are also counted again after
words were sent, and when another device of the account changed something.

<p align="center">
  <img src="images/resync-diff.svg" alt="Re-Sync compares the photos in your folders with the phone's copy of the index" width="100%">
</p>

## PDF files

Every page of a PDF is a document of its own in the index, and a search shows the file once
([search](search.md#pdfs-in-the-results)). Where the pages are read is set in *Me > Settings > Data Enrichment
Processing*, one choice for PDFs and for the text printed in photos, the same on all the phones of the account:

- **Server-Side**, the default: each PDF is sent once, whole, up to ten files in a request (`photos_pdfs`), small
  ones together and a heavy one by itself. Opensolr reads the pages and deletes the file right after. A page that
  carries text is read from the file itself, a scanned page is read from its picture, and a page with no text
  gets a description of what it shows. The pages come back as they are done; what a cut connection left out is
  asked for again, a few times, and then read on the phone.
- **On This Phone**: the phone draws each page, reads its text, and sends a 1024 px picture and the text of each
  page through `photos_ingest`, ten pages per call. The file itself is not sent.

The reading is done on the phone whatever the setting on a plan without AI, for a file larger than the plan's file
size limit, and for a file Opensolr could not read. The choice applies to what is read from then on: pages already
indexed stay as they are until they are read again. At most 100 pages per file are indexed by default, changed on
the Sync screen, under *Videos and PDFs*.

Android shows an app only its own PDFs. The ones other apps saved, in Download or WhatsApp, need *All files access*.
In the GitHub build the app asks for it once, the Sync screen says it at the top while it is missing, and a sync
starts as soon as it is given. The Google Play build cannot ask for it: there the app sees only its own PDFs and
those Android shares with it.

## Photo ids

A photo's id is the lower-case hex **md5 of its path inside the storage volume**, for example
`md5("DCIM/Camera/PXL_20260801_101500.jpg")` for `/storage/emulated/0/DCIM/Camera/PXL_20260801_101500.jpg`.
It is computed in exactly one place, `MediaScanner.photoId()`, and used for indexing, for Re-Sync and for the
scheduled runs, so the ids on the phone and in the index are always built the same way. Because the volume
is left out, the same folders on another phone keep every identity. (Before 3.16 the id was the md5 of the
absolute path; the phone's copy and an emptied index move to the new ids once, by themselves.)

Consequences worth knowing:

- a photo **moved or renamed** is a new id: the old document is deleted and the photo is added again;
- a photo **edited in place** keeps its id; the sync notices that its size or modification time differs
  from what the phone's copy of the index holds, checks the file's md5 against the copy's, and reads the
  photo again only when the md5 differs too.

## The index

<p align="center">
  <img src="images/index-lifecycle.svg" alt="Reuse, create or recreate the index" width="100%">
</p>

- **Found** in the account: its address and password are read and the configuration version the index
  reports (`GET /opensolr-photos-config`, `config_version` in `solrconfig.xml`) is compared with
  `IndexManager.CONFIG_VERSION`. Equal: Re-Sync. Older: the sync stops with `rebuild_required` and the app
  asks the owner first (*Your index will be reset*: emptied and filled again from the copy on this phone,
  Reset and re-sync / Later). Once approved (`AppPrefs.rebuildApproved`), the next sync, in this order: reads
  the index into the phone's copy if the copy is missing, empties the index (`delete *:*`), uploads the new
  configuration, and fills the index back **from the phone's copy** (`restoreFromClone`): no photo is sent
  again and nothing is read from the pictures. Newer: `update_app`, the index is left alone. Raise both version numbers whenever anything in
  `solr/conf` changes.
  The index of the account is taken whichever phone made it (`IndexManager.ensure()`, the name kept in
  `AppPrefs.chosenIndexName`): every phone of the account uses the same one, and nothing is asked.
- **Not found, and this phone never had one:** first setup, silent. `vector_regions` is called with
  `nearest=1&min_solr=9.6`: the platform flags the region nearest to the address the phone connects from,
  among those running Solr 9.6 or newer, and the platform's default region when the place cannot be told.
  The app takes the flagged one (or, from a platform that does not flag one, the first region on 9.6 or
  newer), creates the index and uploads the configuration. No region name is in the app.
- **Not found, but this phone had one** (deleted from the control panel, removed as unused, anything):
  created again the same way and filled from the phone's copy; the Sync screen says *Index recreated*. The
  settings of the backup do not come back with it: see
  [what deleting the index means](#keep-the-index-what-deleting-it-means).

An index is only ever created after the account's index list was **read successfully** and did not contain
it. A network error, a server error or a refused key never lead to a create; they end the run, and the next
sync simply tries again.

### Keep the index: what deleting it means

The Opensolr Index is the library, so do not delete it. Phones may come and go: sell one, uninstall the app
everywhere, sign in on a new phone, and the library comes back from the index, with the small copies and the
originals from your backup. All of that hangs on the index.

When the index is deleted from the control panel:

- **Everything in it goes:** descriptions, printed text, people, tags, your own wording and places. Backups of
  the index made in the control panel go with it.
- **The backup settings go too.** The bucket or folder and its access details are kept in the account together
  with the index. At its next backup run every phone forgets its backup.
- **The files stay.** Photos on the phones are not touched, and neither are the files in your backup: they stay
  in your bucket or folder, inside a folder named after the index. The app does not know them any more and does
  not bring them back by itself, because it reads from the index what to bring down.

What can still be done:

- **A phone or tablet still has the app signed in, with the whole library in it.** Keep the app installed and
  signed in there: its copy goes when you uninstall or sign out. At its next sync the index is made again and
  filled from that copy, with descriptions, people, tags and places, and no photo is sent again. The backup has
  to be set up again by hand, with the same bucket or folder. The new index takes the name of the device that
  makes it. The device that made the first index gives it the same name, so the backup has the same folder and
  the files already there are found again; if you still have that device, open the app on it first. Another
  device, or the same one after a factory reset, gives it another name, so the backup starts in a new, empty folder: what is on the phones goes up
  again, and the older files stay in the old folder, outside the app.
- **No device has the library any more.** Nothing comes back by itself. Take the files from your bucket or
  folder by hand, from `photos_…__dense/o/`, where they keep the folders of the phone, and put them on a phone in
  the same folders, for example `DCIM/Camera`. The app makes a new index and reads them as new photos.
  Descriptions, printed text, dates and the places saved in the files are made again, which uses
  [AI requests of your plan](plan-limits.md). The names of people, your tags and albums, your own wording and the
  places you set on the map do not come back.

## The phone's copy of the index

The phone keeps a copy of every document its index holds, in SQLite, `photo_cache.db`: the id, the path,
the file name, the size, the dates, the camera, the EXIF, the place, the words the photo was read into, the
printed text read out of it (OCR), the people, your own tags, and the md5 of the file. It does not hold the
search vector and it does not hold the duplicate keys ([duplicates](duplicates.md)). The fields are listed
in `EditRepository.CLONE_FIELDS`.

It is read from the index **once** — at install or at reinstall, when `EditRepository.cloneMissing()` says
there is no copy, ten thousand documents at a time — and only a read that reached the end counts, so an
interrupted one is done again. It is the source of truth: *Reset* and a new configuration empty only the
index and fill it back from the copy, and a document the index lost is rewritten from it. From then on the copy is kept in step by every write the app makes: each
`photos_ingest`, `photos_pdfs` and `photos_words` answer goes straight into it. A reinstall therefore costs one full
read of the index; after that the index is never walked again.

What it is for, on this page: the diff is local, deletions and re-reads are decided locally, and the md5 it
holds is what lets a later pass keep the printed text and the words of a photo it cannot read. Browsing,
suggestions and the filter lists are answered from the same copy ([search](search.md)).

Beside it the phone keeps your **edits that have not gone up yet** (tags, people and wording per photo,
written the moment you save them) with the queue of what still has to reach the index, the `word_retries`
pauses, the `skipped` photos the phone could not read, the `faces` table
(fingerprints, frames, names) and the names refused for a face (`face_rejects`).

Editing is local-first and asynchronous. A save is written to the phone — to your edits, to the phone's
copy of the document, and to the queue — and it is finished there; the sync that starts straight after
carries it up through `photos_words`. Nothing is ever written into the photo files themselves.

## When syncs run

| Trigger | Details |
|---|---|
| First setup | Right after the index is created or found |
| Changing folders | Saving a new folder choice starts a sync |
| *All files access* given | In the GitHub build, the PDFs that can now be seen are read at once |
| **Re-Sync** | The *Re-Sync* button on the Sync screen |
| **Stop** | Halts every sync and face job and holds them until the owner presses a button again (*Sync stopped. Nothing runs until you press Sync, Reset or another action.*). `SyncWorker.stopRequested` is checked between batches, because WorkManager cancellation cannot interrupt a batch already uploading. Sync, Reset, Re-read, Documents, Re-sync and the rebuild all stop everything first, do their work, then start the machinery again: none of them is ever refused as busy. What waited only to be read again (Re-read, Documents, Re-sync) is dropped (`AppViewModel.dropRereads`, `Resyncing.forget`, `PhotoCache.dropRereads`); new photos, edits not sent yet and photos whose wording was reset stay in the queue. The backup that follows a sync does not start after Stop |
| **Re-read** | Button on the Sync screen, with a confirmation that says what it does. Sets `AppPrefs.rereadAllSince` (now minus 10 minutes); every photo, clip and PDF whose `indexed_at` is older goes to Opensolr again as if picked for Re-sync. Nothing is emptied and no file is touched. Only what is on this phone is read; the rest keeps its words. Words, place, people and vector are made again, and the owner's tags, names and wording are kept (from the phone or the index). It is also how photos indexed earlier get the longer descriptions of today. Which photos those are, and how many, the phone works out from its own copy of the index (`PhotoCache.docsIndexedBefore`); a run cut short by the battery or the network carries on where it was, since photos already rewritten are newer than the mark. Cleared when a run finishes, and by *Stop*: what was read again keeps its new words, the rest keeps the ones it has |
| **Documents** | The *Documents* button on the Sync screen, with a confirmation. The phone picks out of its own copy of the index every photo and PDF page that has printed text in it (`PhotoCache.docsWithText`: what was really read, not a word in the description), queues them and starts a sync, which reads the text afresh. Nothing is removed from the index meanwhile |
| **Photos changed** | While the app is alive, a `ContentObserver` on MediaStore images (`AppViewModel.mediaObserver`): 1.5 s after the changes settle, a sync starts if one of them is in your folders. When the app is not running, `SyncScheduler.watchMedia`: a WorkManager content-URI trigger, 60 s after the first change and at most 5 min later; one-shot by design, re-armed after every run and at every app start. A change that cannot be placed in a folder (a deleted photo) is checked against `MediaScanner.folderStamp`: the count of photos in your folders and the latest MediaStore write among them, one query, compared with the stamp of the last finished sync |
| **Back to the app** | `MainActivity.onResume` compares the same folder stamp; a sync starts only if it differs, so an edit made while Android had closed the app is still picked up |
| **Re-sync selected** | Only the chosen photos whose full file is on this phone (`LocalFiles.has`) are asked for; when none is, the app says *The full photo is not on this phone: re-sync it on the phone that has it.* and starts nothing. Their ids go to `AppPrefs.resyncIds`, through `Resyncing`, and a sync starts; those photos are read and written again whatever the phone's copy of the index says about them, and their word pauses and *could not be read* marks are cleared. Each one carries the sync mark in the grid until its own answer comes, also after the app was closed, and shows its new words at once, from the phone's copy. A photo that has left the phone meanwhile is not waited for: the end of the run takes it out |
| **Pull the photo grid down** | Reloads the grid and starts a sync as well; a sync that is running is stopped first and started again |
| **Kind to the battery** | The watch only starts a sync when a changed file is in one of your folders; a screenshot or a chat picture elsewhere is ignored without a single request. Two watch-started syncs stay at least 15 minutes apart (the change waits, it is not lost). The app paces its calls under your account's API rate limits, and if Opensolr still asks it to slow down, the run stops and is started again a little later instead of waiting with the phone awake. |
| **Scheduled** | Every day, week or month, your choice on the Sync screen (every week by default); the safety net for what the watcher cannot see (words after the allowance resets or a pause ends, an index changed on the server). On Wi-Fi only, unless *Use mobile data* is on, in *Me > Backup Configuration*; any sync pauses under 10% battery and goes on by itself |

**Only one sync runs at a time.** Both kinds are unique WorkManager jobs, and the worker also refuses to
start while another sync runs in the same process. Pressing a button while a sync runs stops that sync
first and then does what was asked.

While a sync runs it is a foreground data-sync job with a progress notification. Everything the app does by itself,
a sync, the faces, the backup, shares that one notification: the step at work, the file in hand, how far it is, why
it waits or stopped. It keeps its place and its height while the counts and the bar change. A sync you started
yourself says what it did when it is done, also when there was nothing to do. When the backup has work to do after it,
this is said once, when the backup is done too, for both (*1 synced · 1 backed up*, `AllDone`). The top bar of the photo grid shows a turning sync icon; tapping it opens the Sync screen with the phase and the
count.

## When a run stops early

| Situation | What the app does |
|---|---|
| The phone cannot open a photo | Skips it, remembers it with its file size (`PhotoCache.skipped`) and does not try it again until the file changes or it is picked for *Re-sync*; the Photos screen lists it under the red *could not be read* icon. A picture that opens but cannot be decoded is indexed by its facts only |
| The server refuses a photo | Skips that photo, counts it as skipped, continues; tried again at the next sync |
| Rate limit (per minute or per hour) | Stops what it has not sent yet and starts again by itself a little later |
| Monthly AI requests used up | Carries on: from the first refused request, photos are written without a description and without vectors (`quotaHit`) and so without `clip_model`; the phone finds them again in its own copy of the index (`PhotoCache.docsWithoutWords`) and puts them into the first sync after the allowance is back. A photo that had already been read keeps its printed text and its words, matched to the file by md5. The report says how many, with a notification |
| Index over its disk space or bandwidth (HTTP 403) | Stops, with a notification that opens your Opensolr account |
| No vector search on the plan | Opensolr reads nothing in the pictures: the small copy only carries the date, the camera and the position, and is deleted. The printed text and the pages of PDFs are read on the phone. Photos are indexed by date, camera, place, file name, that text and your own words, and search is lexical. A photo read on an earlier plan keeps its printed text and its words, matched to the file by md5 |
| Index password changed | Reads the new one from the account, retries once |
| API key refused | Stops, asks you to sign in again |
| The phone cannot read its folders (permission, storage not mounted) | Changes nothing: no photo is removed from the index on the strength of a failed read |
| The connection fails, or anything else goes wrong | Commits what was written and stops. The notification says why and when the next try is. The sync tries again by itself after 1, 2, 4, 8 and 16 minutes, then waits for you, for new photos or for its schedule; each try continues from where the last one got to |

A run never has to start over: the next Re-Sync compares ids again, against the phone's copy of the index,
and only adds what is still missing. Words saved but not yet carried up stay in the queue and go with the
next sync.

## The Sync screen

On top, always in sight:

- **Status**: running with phase and progress, waiting for Wi-Fi, or the outcome of the last run. What the run did
  (*3 synced · 1 removed*) stands there for a few seconds after it finishes.
- When more than half of the indexed photos are missing: the note and the *Remove the N missing photos from
  the index* button, which asks you to type the number.
- **Allow access to PDFs**, in the GitHub build, while PDFs are on and *All files access* is not given.
- **Re-Sync**, **Stop**, **Re-read**, **Documents** (reads printed text again) and **Reset** (empties the index and
  fills it back from the phone's copy), in one row.

Under them, sections that fold and stay the way you left them:

- **Last sync**: the finish time (mm/dd/yyyy hh:mm:ss), the result, the items in your folders and the items in your
  index as they are now. An item is one photo, one clip or one PDF, however many pages it has, and is counted the
  same way on every screen.
- **Folders being indexed**, with their full paths (a tap opens the folder in the files app), and *Change
  folders*. What is in a folder taken out stays in the index and in your backup, and is hidden on this phone alone
  (*Kept from removed folders* counts it); put the folder back and it is there again, with nothing read twice.
- **Videos and PDFs**: a switch for each, and how many pages of a PDF are indexed at most. Where PDFs are read is in
  *Me > Settings > Data Enrichment Processing*.
- **Automatic Re-Sync**: every day, every week or every month.
- **Faces**: *Find faces in all photos* reads, once, the faces of photos indexed before faces existed, pausing under
  10% battery, stoppable. Faces already read are kept in the index and never read again.
- **What each button does**: the five buttons, each with its icon and a short list of what it does.
