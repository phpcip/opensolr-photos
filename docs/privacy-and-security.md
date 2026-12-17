# Privacy and security

## What leaves the phone

| Data | Goes to | Kept there? |
|---|---|---|
| A 1024 px copy of each new or changed photo, and of one frame of each clip, with its date, camera details and position, the file's name, folder and size, the faces found on the phone (frames, names and fingerprints, no picture), the names another app wrote into the file, and your tags and words for it | api.opensolr.com | No: the copy is deleted right after it is read. The words and facts read from it go into your index |
| By default, each new or changed PDF, whole, with its name, folder and size, and your tags and words for its pages | api.opensolr.com | No: the file is deleted right after its pages are read. The words and facts go into your index |
| For a PDF read on the phone: a small picture and the text of each page, never the file | api.opensolr.com | No: as for a photo |
| The tags, names, wording and places you save, as text, with the faces of those photos | api.opensolr.com | No: they go into your index |
| Your typed searches | Opensolr, which searches your index | Not by the app |
| What the photos show, the text printed in them, the people, their faces (frames, names and fingerprints, no picture), your tags and wording, the place, the camera details, folder, file name and size | Your Opensolr Index | Yes, until the photo leaves the phone or you empty the index. No picture and no PDF file is in it |
| The app's settings, and which items you deleted | opensolr.com | Yes, in your account, so all your phones agree |
| Only if you set a backup: your photos, clips and PDFs | Your own S3 bucket or WebDAV folder, straight from the phone | That is your storage. Opensolr never receives these files for it; it keeps the credentials, sealed, so a new phone finds the backup. Deleting the index deletes them too, and leaves the files in your storage: [what deleting the index means](sync.md#keep-the-index-what-deleting-it-means) |
| Only if you make an album link: its name, how long it lasts, and the items, or the words and filters, it shows | opensolr.com | Yes, until you remove the link. Whoever has the link sees those items, read from your backup |
| The name of a place you type in the place picker | opensolr.com | No |
| Account email and key | opensolr.com and api.opensolr.com | It is your account |
| The phone's name, the identifier Android gives this app on it, and the app's version | opensolr.com | Yes, in the list of devices of your account |

**To keep the reading on the phone**, choose *On This Phone* in *Me > Settings > Data Enrichment Processing*, for PDFs and
for the text printed in photos together. PDFs are then never sent whole: only a small picture and the text of each page
are. The choice applies to what is read from then on, on all the phones of the account.

**What is remembered:** the words read out of a picture or a page, and what is needed to repeat a typed search, so the same
photo or search is not counted twice. The picture and the PDF file are not kept.

**On a plan without vector search** Opensolr reads nothing in your pictures. The small copy is still sent, because the date,
the camera and the position travel in it, and is deleted the same way. PDFs are never sent whole.

**Never sent to Opensolr:** your original photos and videos, and anything about how you use the app. The app has no
analytics, no advertising and no crash reporting. Faces are compared on the phone only.

Besides Opensolr, and your own storage when you set one, the app contacts `tile.openstreetmap.org` while a map is on
screen, and, in a copy installed from GitHub, GitHub for updates. These requests carry nothing about you; the map request
says which part of the map is on screen.

## What stays on the phone

- A copy of your index, which makes browsing fast: names of files and folders, dates, places, printed text, people's names
  and your tags. It is in the app's private storage and is not encrypted by the app.
- The key of your account, the password of the index and the credentials of your storage, all encrypted.
- Your chosen folders, and the answers of recent searches.

None of it goes into phone backups or device-to-device transfers: a new phone signs in again.

## What clears what

- **Clear cache**, in *Me > Settings > Search cache*, removes only the kept search answers.
- **Reset**, on the Sync screen, empties the index and fills it back from the phone. No photo is sent again.
- **Signing out** forgets the account, the index connection and your storage. The copy of the index and your own words stay
  on the phone, so signing back in is quick.
- **Uninstalling** removes everything the app kept on the phone.
- **Deleting the index** in the Opensolr control panel removes everything in it and the settings of your backup:
  [what deleting the index means](sync.md#keep-the-index-what-deleting-it-means).

## Permissions

| Permission | Why | Required |
|---|---|---|
| Photos (storage on Android 12 and older) | To find and read the photos in your folders | Yes |
| Videos | To find the clips in the same folders and read one frame of each | No, clips are then left out |
| All files access, GitHub build only | To see the PDFs other apps saved (Download, WhatsApp), put files from your backup in their own folders, and remove here what you deleted on another phone without asking for each | No |
| Photo locations | Android removes the position from photos without it | No, photos are then indexed without a place |
| Location | Asked only if you turn on *Locate new photos*, in *Me > Settings > Locate Photos*, so a new photo without a position takes the phone's when it is synced while the app is open | No |
| Camera | Only for *Scan* | No |
| Notifications | Sync progress and plan alerts | No |
| Install packages, GitHub build only | So the app can update itself when you ask | No |
| Internet | Opensolr, the map and, if you set one, your own storage | Yes |

## Your photo files

Your tags, the people you name, the places you set and your wording are never written into a photo file. A file is written
only when you edit the photo in the app's editor and choose to overwrite the original.

The app deletes a photo only when you select it and press *Delete*, when you deleted it on another phone of the account, or
when you move photos your backup already holds at full size to the cloud, which leaves a 720 px copy on the phone.

## Keep secret

- Your unlocked phone: whoever holds it can use the app like you.
- Your Opensolr password. It is only ever typed into the browser, and the app cannot read it.
- An album link: whoever has it sees the album.

The key of a phone can be taken back under *Devices & sessions* in your Opensolr account.

Report security issues as described in [SECURITY.md](../SECURITY.md).
