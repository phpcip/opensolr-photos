# Sync and Re-Sync

A sync compares the folders you chose with your index. New photos, clips and PDFs are added, edited ones are read again,
and what you deleted from the phone leaves the index. When nothing changed, it ends at once.

## When syncs run

- After the first setup, and after you change the folders.
- By themselves, shortly after photos change in your folders, and when you come back to the app.
- Every day, week or month, as chosen under *Automatic Re-Sync* (every week by default).
- When you tap **Re-Sync** or pull the photo grid down.

A sync uses Wi-Fi only, unless *Use mobile data* is on, in *Me > Backup Configuration*. It pauses under 10% battery and
goes on by itself. One notification says what the app is doing, how far it is, and why it waits or stopped. A sync that is
interrupted continues where it stopped.

## The Sync screen

| Button | What it does |
|---|---|
| **Re-Sync** | Looks for new, changed and deleted photos now |
| **Stop** | Stops every sync and face search until you press a button again. Photos waiting to be read again are dropped; new photos and edits go with the next sync |
| **Re-read** | Reads every photo, clip and PDF on this phone again, and gives photos indexed long ago the longer descriptions of today. Your tags, names and wording are kept. It counts on your plan like new photos |
| **Documents** | Reads again the text of every photo and PDF page that has printed text in it |
| **Reset** | Empties the index and fills it back from this phone. No photo is sent again |

You can press a button while a sync runs: it stops first, then does what you asked.

The sections under the buttons:

- **Last sync**: when it finished, its result, and the items in your folders and in your index. A PDF is one item.
- **Folders being indexed**, and *Change folders*. What is in a folder you take out stays in the index and in your backup,
  hidden on this phone alone. Put the folder back and it is there again.
- **Videos and PDFs**: a switch for each, and how many pages of a PDF are indexed at most (100 by default).
- **Automatic Re-Sync**: every day, every week or every month.
- **Faces**: *Find faces in all photos* reads, once, the faces of photos indexed before faces existed.
- **What each button does**.

To read only some photos again, tick them in the grid and tap **Re-sync**. This works on the phone that has their full
files.

## PDF files

Every page of a PDF is searchable, scanned pages too. Where the pages are read is chosen in *Me > Settings > Data
Enrichment Processing*, together with the text printed in photos, for all the phones of the account:

- **Server-Side**, the default: each PDF is sent once, whole, to Opensolr, which reads it and deletes the file right
  after.
- **On This Phone**: the phone reads the pages and sends only a small picture and the text of each page.

PDFs are always read on the phone on a plan without AI, and when the file is larger than your plan's file size limit. The
choice applies to what is read from then on.

Android shows an app only its own PDFs. For the ones other apps saved, in Download or WhatsApp, allow *All files access*
when the app asks, or with the button at the top of the Sync screen. The Google Play version cannot ask for it: there the
app sees only its own PDFs and those Android shares with it.

## Moved and edited photos

- A photo you **move or rename** is a new photo to the app and is read again.
- A photo you **edit and overwrite** is read again, and keeps your tags, names and wording.
- An edit **saved as a copy** is a new photo, without the tags of the original.

## One index for all your phones

The first phone creates the index in your Opensolr account, with a name that starts with `photos_`. Every other phone
signed in to the account uses the same one, and so does the app after a reinstall. Right after an install the app reads the
index once, and the grid fills when that is done.

## Keep the index: what deleting it means

The Opensolr Index is your library, so do not delete it. Phones may come and go: sign in on a new phone and the library
comes back from the index, with the photos from your backup.

When the index is deleted from the control panel:

- **Everything in it goes:** descriptions, printed text, people, tags, your own wording and places. Backups of
  the index made in the control panel go with it.
- **The backup settings go too.** Every phone forgets its backup.
- **The files stay**, on the phones and in your bucket or folder. The app does not bring back by itself the ones in your
  backup.

What can still be done:

- **A phone or tablet still has the app signed in, with the whole library in it.** Do not uninstall the app or sign out
  there. At its next sync the index is made again and filled from that phone, with descriptions, people, tags and places,
  and no photo is sent again. Set up the backup again by hand, with the same bucket or folder. If you still have the phone
  that made the first index, open the app on it first: the backup then finds the files already there. From another phone,
  or the same one after a factory reset, the backup starts in a new, empty folder, what is on the phones goes up again, and
  the older files stay in the old folder, outside the app.
- **No device has the library any more.** Take the files from your bucket or folder by hand, from
  `photos_…__dense/o/`, and put them on a phone in the same folders, for example `DCIM/Camera`. The app makes a new index
  and reads them as new photos, which uses [AI requests of your plan](plan-limits.md). The names of people, your tags and
  albums, your own wording and the places you set on the map do not come back.

## When a sync stops

| What happened | What to do |
|---|---|
| AI requests of the month used up | Nothing: new photos are indexed without their words and get them after the reset |
| Disk space or bandwidth of the plan used up | Upgrade, or wait for the monthly bandwidth reset |
| More than half of the indexed photos are missing from the phone | Nothing is removed. If you did delete them, tap *Remove the N missing photos from the index* |
| A photo could not be read | It is skipped and listed under the red icon on the photos screen. Pick it for **Re-sync** to try again |
| The key was refused | Sign in again |
| No connection | Pull the list down to sync when you are back online |

More in [plan limits](plan-limits.md) and [troubleshooting](troubleshooting.md).
