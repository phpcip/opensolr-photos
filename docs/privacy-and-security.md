# Privacy and security

<p align="center">
  <img src="images/data-boundaries.svg" alt="Where each piece of data lives" width="100%">
</p>

## What leaves the phone

| Data | Goes to | Kept there? |
|---|---|---|
| A 1024 px JPEG copy of each new or changed photo, and of one frame of each clip, re-encoded from pixels and carrying the original's EXIF (date, camera, lens, exposure, position), with the file's name, folder and size, the names of any people another app already wrote into the file, the faces found on the phone (frames, names, fingerprints, no picture), and your tags and words for it when this phone has them, ten per call. From it Opensolr takes the date, the camera and the place, describes what the photo shows and, unless the phone already did, reads the text printed in it; on a plan without vector search only the date, the camera and the place | api.opensolr.com `photos_ingest` | No: the copy is deleted right after it is read. The words, the facts and the vector it produces go into your index |
| By default, each new or changed PDF, whole, as the file is, with its name, folder and size, and your tags and words for its pages, up to ten files in a request. Opensolr reads the pages: the text in the file, the text of scanned pages, and a description of a page that has no text. Not sent this way when you keep the reading on the phone, on a plan without AI, or when the file is larger than your plan's file size limit | api.opensolr.com `photos_pdfs` | No: the file is deleted right after its pages are read and is never kept. The words, the facts and the vector of each page go into your index |
| For a PDF read on the phone (your choice, a plan without AI, or a file over the size limit): a 1024 px picture and the text of each page, never the file | api.opensolr.com `photos_ingest` | No: as for a photo |
| The words you saved on up to 50 photos at a time: their id, tags, people, wording, the place you set, the faces and the file's md5, as text, with no picture attached | api.opensolr.com `photos_words` | No: Opensolr reads each document, puts the words in, makes the vector again when the words or the place are different, and writes it back to your index |
| Your typed searches | api.opensolr.com `photos_select` (vector search plans), which searches your index; otherwise your index `/select` | Not by the app; the query goes to your own index like any search on it |
| The faces found in a photo: frames, the names you gave them, the names you said they are not and a 128-number fingerprint of each, as text, with no picture attached | Your Opensolr Index (`faces_json`) | Yes, until the photo leaves the phone or you empty the index. Found and measured on the phone; nothing but your phone compares them |
| Labels, vector, the text printed in the photo or written on the page of a PDF, the people, your own tags and wording, the place, EXIF fields, path, folder, file name, size, the file's md5, duplicate keys | Your Opensolr Index | Yes, until the photo leaves the phone or you empty the index. No picture and no PDF file is in it |
| The app's settings, and the ids of items you delete | opensolr.com | Yes, in your account: one set of settings for all your phones, and so that an item deleted on one phone goes from the others |
| Only if you set a backup: your photos, clips and PDFs | Your own S3 bucket or WebDAV folder, straight from the phone | That is your storage. Opensolr never receives these files for it; it keeps the credentials, sealed and together with your index, so a new phone finds the backup. Deleting the index deletes them too, and leaves the files in your storage: [what deleting the index means](sync.md#keep-the-index-what-deleting-it-means) |
| Only if you make an album link: its name, how long it lasts, and the items, or the words and filters, it shows | opensolr.com | Yes, until you remove the link. Whoever has the link sees those items, read from your backup |
| The name of a place you type in the place picker | opensolr.com `place_search` | No |
| Account email and API key | opensolr.com and api.opensolr.com, with each API call | It is your account |
| The phone's name, the identifier Android gives this app on it, and the app's version | opensolr.com, when you sign in and when the index is created; the identifier also with a change of settings and a deletion | Yes, in your account: in its list of devices, and beside the index of that phone |

**Where the reading is chosen:** *Me > Settings > Data Enrichment Processing*, one choice for PDFs and for the text
printed in photos: *Server-Side* (the default) or *On This Phone*. It applies to what is read from then on, and
is one for all the phones of the account. With *On This Phone*, the phone draws and reads the pages of a PDF itself
and only a small picture and the text of each page are sent; the words printed in a photo are read from the photo
itself before its small copy is sent, and Opensolr reads no text in it.

**What is remembered:** what was read out of a picture or a page, as words, so the same picture or page sent again
is not read or counted twice; and the search vector of a typed search, so its next pages cost nothing more. The
picture and the PDF file are not kept.

On a plan without vector search Opensolr reads nothing in your pictures. The small copy is still sent, because the
date, the camera and the position travel in it, and is deleted the same way; the printed text is read on the
phone, and PDFs are never sent whole. Search is then lexical, over the date, camera, place, file name, the
printed text and your own words.

A saved tag, name or wording is written on the phone first and is finished there. The sync that starts
straight after carries it up through `photos_words`. So your own words do reach Opensolr, even though on
those calls no picture does. The md5 travels with them (`file_hash`) so Opensolr can tell it is still the
same file and keep the text it already read out of it — the printed text and the labels survive an edit, and
survive a later pass that cannot read the photo again.

**Sends nothing at all:** plain browsing with no words typed and no filters on, Stats, tag and name suggestions,
and the list of what the ticked photos already carry in the tagging sheet. All of those are answered from the
phone's own copy of the index.

**A sync with nothing to do** sends no photo, no PDF and no words. It asks whether the settings, the deleted items
or the index changed on another phone, how many documents the index holds and what your plan allows. Before 2.5 a
single sync of a 10,000 photo
library walked the index in about 21 requests and some 1.8 MB, every time, whether anything had changed or
not.

**Not sent to Opensolr:** your original photos and videos, their EXIF blocks as such, thumbnails, and anything
about how you use the app. The app has no analytics, no advertising, no crash reporting
and no third-party SDKs that talk to the network.

Besides Opensolr, and your own storage when you set one, the app contacts `tile.openstreetmap.org` for the map,
only while a map is on screen, and `api.github.com` for the latest release of the app, only in a
copy installed from GitHub: once a day, and whenever you tap **Check for updates** in *Me > App updates*; the
update you ask for is downloaded from github.com.
The requests to GitHub are unauthenticated and carry nothing about you or your photos; a tile request says only
which part of the map is on screen. A copy installed from Google
Play or AppGallery leaves updates to that store.

## What stays on the phone

- Every comparison between faces, and the list of the photos whose faces were read. The faces themselves, with the
  names you gave them and the names you said they are not, are kept here and in your own index.

- **The phone's own copy of the index.** It holds every field of every document the index has, except the
  search vector and the duplicate keys: id, path, folder, file name, size, the dates, the camera, the EXIF
  fields, the place, the words the photo was read into, the printed text, the people, your own tags and
  wording, and the file's md5. It is read from the index once, at install or reinstall, and from then on
  every write keeps it in step. It goes nowhere but back into your own index, when that was emptied or lost
  documents. It is a plain SQLite database in the app's private storage, not encrypted under the Keystore.
- The API key, the index password and, when you set a backup, the credentials of your storage, each encrypted with
  AES-256-GCM under a key generated inside the Android Keystore. The key material never leaves the Keystore.
  These, and the sign-in verifier while a sign-in is under way, are the only encrypted items.
- The search cache: answers the index gave to typed searches, filtered searches and duplicate grouping,
  reused for as long as the owner set in *Me > Settings > Search cache*. The filter lists are not governed by that
  setting: they are asked for once and held until a sync actually writes something. Tag and name
  suggestions are no longer cached answers at all — they are worked out from the copy of the index.
  See [the search cache](search.md#search-cache).
- Settings: chosen folders, schedule, last sync report. The settings themselves, not the folders, are also kept in
  your account, so every phone of it has the same ones.

What clears what:

- **Clear cache**, in *Me > Settings > Search cache*, empties the search cache only. The copy of the index survives it.
- **Reset** empties the index only, and fills it back from the copy on the phone: no photo is sent again.
- **Signing out** forgets the account, the index connection and your storage — the API key, the index password
  and the storage credentials go with them — and empties the photo cache, the places already looked up and the lists of skipped
  photos. It deliberately leaves two things behind: the copy of the index and the words you gave
  your photos, so signing back in on the same phone does not have to read either back.
- **Uninstalling** removes everything, the copy of the index and the credentials included.

`allowBackup` is off and the data-extraction rules exclude every domain from cloud backup and from
device-to-device transfer. That now matters for more than credentials: the excluded data includes the copy
of the index, so paths, dates, cameras, places, printed text, people's names and your tags never reach a
backup either. A restored or new phone signs in again and reads the copy back from the index once.

## Network

- HTTPS only. Cleartext traffic is disabled for the whole app in the network security configuration, and
  only the system's certificate authorities are trusted.
- Redirects are not followed for API calls, so credentials are never re-sent to a host the app did not name.
- Credentials travel in request bodies, never in URLs.
- The index is reached with its own HTTP Basic credentials over HTTPS.

## Sign-in

Browser-based OAuth 2.0 with PKCE; the password is only typed into the browser. See [sign-in](sign-in.md)
for every check made on both sides.

## Queries

What you type is only ever sent to Solr as a bound parameter (`v=$uq`), and every filter value through
`{!term}` with a bound value. No input is spliced into query syntax. See [search](search.md).

## Permissions

| Permission | Why | Required |
|---|---|---|
| Photos (`READ_MEDIA_IMAGES`, or storage on Android 12 and older) | To find and read the photos in your folders | Yes |
| Videos (`READ_MEDIA_VIDEO`) | To find the clips in the same folders and read one frame of each | No, clips are then left out |
| All files access (`MANAGE_EXTERNAL_STORAGE`), GitHub build only | Android shows an app only its own PDFs: with it the app sees the PDFs other apps saved (Download, WhatsApp) in the folders you sync. The app asks once, and the Sync screen says so at the top while it is missing. With it, files brought back from your backup go into their own folders, and items you deleted on another phone are removed here without a question for each. The Google Play build does not have it and cannot ask for it: there the app sees only its own PDFs and those Android shares with it | No |
| Photo locations (`ACCESS_MEDIA_LOCATION`) | Android removes GPS from photos without it | No, photos are then indexed without a place |
| Location (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`) | Asked only if you turn on *Locate new photos*, in *Me > Settings > Locate Photos*, so a new photo without a position takes the phone's when it is synced while the app is open | No |
| Camera | Only for *Scan*, which photographs a page | No |
| Notifications | Sync progress and plan alerts | No |
| Install packages (`REQUEST_INSTALL_PACKAGES`), GitHub build only | So the app can update itself when you ask for it | No |
| Internet, network state | Opensolr, the map and, if you set one, your own storage | Yes |
| Foreground service (data sync) | So Android does not stop a long sync half way | Yes |

Your tags, the people you name, the places you set and your wording are kept on the phone and in your own index,
never written into a photo file. The app no longer writes the names of people into the files: it only reads what an older version or another app left there (the names in `PersonInImage`, the keywords in
`dc:subject`, offered in the editor). A photo file is written only when you edit the photo in the app's editor and
choose to overwrite the original.

The app deletes a photo only when you select it and press *Delete*, after its own warning, which for more than one
item asks you to type how many are going; when you deleted it on another phone that shares the index; or when you
move photos your backup already holds at full size to the cloud, which leaves a 720 px copy here. On Android 11
and newer Android asks for confirmation again, except for files the app may remove by itself: its own and, with
*All files access*, PDFs and the items deleted on another phone.

## Threat model, briefly

| If someone has… | They can | They cannot |
|---|---|---|
| A sign-in code seen in a URL | Nothing: it needs the verifier, which never leaves the app, and dies after 60 seconds or one use | Get the API key |
| Another app on the phone with the same URL scheme | Receive a code on the fallback path | Redeem it without the verifier |
| A copy of the app's private files | Read the copy of the index: paths, file names, dates, camera, place, printed text, people's names and your tags, all in clear | Decrypt the API key, the index password or the credentials of your storage, which are Keystore blobs and do not open off the phone |
| Your unlocked phone | Use the app like you | Read your Opensolr password |

What protects the copy of the index is that it sits in app-private storage and that backup and
device-to-device transfer are off, not encryption. Getting at it needs root, or a debuggable build, or the
files off an unlocked phone.

Report security issues as described in [SECURITY.md](../SECURITY.md).
