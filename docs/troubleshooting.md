# Troubleshooting

## Sign-in

**The browser shows "Return to Opensolr Photos" instead of going back to the app.**
Tap **Open Opensolr Photos**. This happens when Android has not verified the app link yet (right after
installing) or with a debug build.

**"This sign-in was not started here or it took too long."**
The sign-in has to finish within 15 minutes and on the phone that started it. Tap **Sign in with
Opensolr** again.

**"Your Opensolr sign-in stopped working."**
The account's API key changed or the account is not active. Sign in again; your index is untouched.

## Setup

**"Your Opensolr plan cannot hold another index."**
All your phones share one index, and the account has no room for it. Remove an index you no longer use in the Opensolr control panel (or pick a
larger plan on [opensolr.com/pricing](https://opensolr.com/pricing)), then tap **Try again**.

**"An index named photos_…__dense already exists in another Opensolr account."**
This phone's index belongs to a different Opensolr account. Sign in with that account. Delete that index from
it only if you do not need the library it holds:
[what deleting the index means](sync.md#keep-the-index-what-deleting-it-means).

## Updates

**"Version X is available" in Me, App updates.**
In a copy installed from GitHub, the app compares itself with the latest release there once a day, and when you tap
**Check for updates**. **Update to X** downloads the APK, checks that it is signed with the same key and hands it to
Android's installer, over the current one, so the index, the sign-in and your edits stay. A copy from Google Play or
AppGallery is updated by that store.

## Sync

**Photos are missing from search.**
First check the grid: group headings fold and stay folded between visits, so a year or a month can look
empty when it is only closed. Then open the Sync screen. If a sync is running, they are on their way.
Otherwise check that the photo's folder is ticked under **Folders being indexed**, then **Re-Sync**.
Syncing compares your folders with the phone's own copy of the index, so a photo can also be missing when
that copy and the index have drifted apart. See [sync](sync.md).

**PDFs saved by other apps (Download, WhatsApp) are missing.**
Android shows an app only its own PDFs. In the GitHub build, allow *All files access*: the app asks once, and while it
is missing the Sync screen says so at the top, with a button. The PDFs are read as soon as you come back. The Google
Play build cannot ask for that access: there the app sees only its own PDFs and those Android shares with it. Also check
that *PDF files* is on, under **Videos and PDFs** on the Sync screen, and that the folder is one you sync.

**Where are my PDFs read, and how do I keep them on the phone?**
By default each PDF is sent once, whole, to Opensolr, which reads its pages and deletes the file right after. To have
them read on the phone, open **Me**, **Settings**, **Data Enrichment Processing**, and choose **On This Phone**:
from then on only a small picture and the text of each page are sent. On a plan without AI, and for a PDF larger than
your plan's file size limit, the phone reads them whatever is chosen. The same choice holds for
the words printed in photos.

**A PDF shows fewer pages than it has.**
At most 100 pages per file are indexed. Change it on the Sync screen, under **Videos and PDFs**. A PDF locked with a
password cannot be opened and is left out.

**The first sync after installing or reinstalling is slow, and the grid is empty at first.**
Once, at install or reinstall, the phone reads a copy of every document in its index. Until that finishes
there is nothing on the phone to browse. It happens only that once; every later write keeps the copy in
step.

**The sync finished at once.**
That is normal. A sync with nothing to do sends no photo and reads no document, because the comparison happens on the
phone against its copy of the index. One you started yourself says so when it is done. Earlier versions spent about 21 requests and 1.8 MB on every sync of a
10,000 photo library, with nothing to show for it.

**Tags or photos changed in the index itself do not show on the phone.**
The app is the only thing meant to write to this index. What was changed in it since the last sync, by another phone
of the account or by another tool, is read into the phone's copy at the start of the next sync: tap **Re-Sync**. Do not
use *Reset* for it: it empties the index and writes it again from the phone, so a change the phone has not read yet
would be lost.

**The sync stops when I leave the app (Xiaomi, Redmi, POCO, Huawei, OnePlus, Oppo, Vivo).**
These phones kill background apps to save battery. The sync resumes where it stopped the next time it
runs, so nothing is lost, but it only advances while the app is open. Fix it once: phone settings for
the app, battery set to **No restrictions** (Xiaomi: *Battery saver* → *No restrictions*, and *Autostart*
on). Details per brand: https://dontkillmyapp.com

**I pressed a button while a sync was running.**
Only one sync runs at a time, and no button is refused as busy: Sync, Reset, Re-read, Documents and Re-sync
stop what is running first, do their work, then start again. **Stop** halts every sync and face job and
holds them until you press a button again; photos waiting to be read again are dropped.

**"N indexed photos are not on this phone any more. Nothing was removed from the index."**
More than half of the indexed photos went missing at once. That is almost always a phone that cannot see
them (a storage card not mounted, a permission taken away), not photos you deleted, so the app removes
nothing. If you did delete them, tap **Remove the N missing photos from the index** on the Sync screen.

**Sync paused: AI requests used up.**
New photos wait for next month's allowance or an upgrade. Everything already indexed stays searchable, and
new photos are still indexed by date, camera, place, file name and your own words, and by their printed text when
the phone reads it; only the reading done by Opensolr waits. Printed text and words already read out of a photo are kept when a later pass cannot read
it, as long as it is the same file, checked by its md5.

**Sync paused: disk space or bandwidth.**
The index is over a limit of the plan and Opensolr closes it until it is back under.
[Upgrade](https://opensolr.com/pricing), or wait for the monthly bandwidth reset.

**"Index recreated."**
The phone's index had disappeared from the account and was created again. It is refilled automatically from
the copy the phone holds of every document in the index. Photos read before do not use AI requests again:
the file is recognised by its md5 and the words and printed text already read out of it are put back as
they were. If you had a backup, set it up again: its settings went with the old index, while the files are still
in your storage. See [what deleting the index means](sync.md#keep-the-index-what-deleting-it-means).

**"Your index will be reset."**
This version of the app comes with a new index configuration. **Reset and re-sync** empties the index,
uploads the new configuration and fills the index again from the copy on this phone: no photo is sent again,
only the search vectors are made again, which counts toward your plan's AI requests, and your tags, people and words
are kept. **Later** leaves the index as it is, but
syncing waits until you agree.

**Some photos are counted as skipped.**
They could not be opened on the phone (damaged files, unusual formats). The red icon next to the
duplicates icon on the Photos screen lists them, with the file name and the reason. They are not tried again
until the file changes or you pick them for Re-sync.

**"The full photo is not on this phone: re-sync it on the phone that has it."**
A photo is read again from its full file, and none of the photos you ticked has its file on this phone: they came
from another phone or are kept here only as 720 px copies. Open the app on the phone that has them and tap **Re-sync**
there.

## Search

**Search matches words only.**
Your plan does not include vector search, or this month's AI requests are used up; **Me** says which, under *Account
stats*. The *AI* switch above the grid may also be off. Without vector search on the plan Opensolr reads nothing in your
pictures; photos are still indexed by date, camera, place, file name, your own tags and names and the printed text,
which the phone reads, and search matches those.

**A search shows a PDF only once, although several pages match.**
That is how it works: one PDF is one result, at the place of its best page. The mark on it says the pages found, such as
*p. 2, 5, 7 / 8*, or *p. 51 +24* when there are more than three. Open it: **Found on** lists the pages, and a tap goes to
each.

**Photos indexed long ago have shorter descriptions than new ones.**
New photos are described in one or two detailed sentences; those indexed earlier keep the words they have until they are
read again. Tick them and tap **Re-sync**, or use **Re-read** on the Sync screen for all of them, on the phone that has
their files. Your tags, names and wording are kept. Reading them again counts as new photos on your plan.

**A filter group looks missing.**
Every filter group is folded when you open the Filters screen, and each one remembers whether you left it
open. The badge on a heading counts how many filters are on inside that group. **Camera make** was removed
on purpose: the model already reads "Nikon Z6". A group with more than 500 values has a search field
above its list: type to find one.

**A photo I edited in the gallery no longer shows up in the same search.**
Expected. An edit saved as a copy is a new file, so a new photo to the app (its id is the md5 of its path),
read from scratch. It does not carry the tags, people or wording of the original either: those belong to the
original's document in your index. A filter or a crop can also change what the photo is
read as, so a kiss in the woods may still be found by "kiss" and no longer by "woods". Search for what the
edited photo shows, or tag it again. An edit that overwrites the original keeps your own words.

**There is no *Show on map* and no *Photos nearby* under a photo, or the location filter has nothing in it.**
The photo has no GPS data, or photo-location access was not allowed when it was indexed. Allow it in
Android settings → Apps → Opensolr Photos → Permissions. Photos indexed from then on carry their place;
photos already indexed keep the details they were read with.

**"These photos are no longer on your phone."**
They were deleted or moved. The next Re-Sync removes them from the index.

**Newly synced photos do not show up in a typed search yet.**
The index makes new photos searchable within about 10 seconds. Browsing does not wait for that, because it
is answered from the phone. Pull down on the grid to reload it and to start a sync at the same time.

**The results look out of date.**
It depends on what you are looking at. Plain browsing, with nothing typed and no filter on, is answered
from the phone's copy of the index: it is never stale and it changes the moment a sync writes something.
Text and filtered searches are asked of the index, and their answers are kept on the phone and reused for
as long as you set in **Me**, **Settings**, **Search cache** (at least a minute); pull down on the grid, or tap the reload
icon, to ask again. The lists of values on the Filters screen are asked for once and kept until a sync
actually writes. Your own edits, the photos you delete and every finished sync clear what is held straight
away, and **Clear cache**, in the same place, throws away everything. See
[the search cache](search.md#search-cache).

**"No similar photos of this kind in your index."**
No two photos share the key of this slider stop. Move the slider to a looser stop, such as *Same first 2
words, same camera*. See [duplicates](duplicates.md).

**Finding duplicates asks for an index reset.**
The duplicate keys come with the newest index configuration. Approve *Reset and re-sync* on the photos
screen.

## Browsing and selecting

**A year or a month looks empty.**
The grid goes Year, then Month, then Day, and every heading folds. A folded heading is remembered between
visits, so a group you closed once stays closed until you open it again. Every month is spelled out by its
days, even a month with a single day in it.

**I cannot find Select or Check all.**
Both buttons are gone. Press and hold a photo to start selecting, then tap the others. Selecting ends by
itself when you take the last tick off.

**Ticking a heading selected more photos than I can see.**
That is what it does. A tick on a year, a month or a day takes the whole group, not only the photos loaded
on screen. In a text search, **Best matches** and **Also similar** have no tick on the heading, because
where one ends and the other starts moves as more results arrive.

## Tags and people

**I saved tags and nothing reached the index.**
Tags, names and wording are saved on the phone first and the save is finished there. The sync that starts
straight after carries them up, 50 photos to a call and with no pictures attached. So tagging works with no
signal and while a sync is paused. If that sync cannot run, the words are on the phone and not yet in the
index; they go up with the next sync that does run.

**I cannot type a person's name in the tag sheet.**
People go on a photo only by naming a face: open the photo, tap *Faces*, tap a face and give it a name. The
app then finds that person in your other photos and offers the ones it is not sure about under *Is this
Anna?*. In the editor a name can only be taken off a photo. A name you took off a face, or a face you left
unticked, is not given to it again by recognition, on any phone.

**The same person has two names, or a wrong one, on many photos.**
Open **Filters**, **People**, and tap the pencil beside the name: type the new one, or pick it from the list, and it
changes on every photo that carries it, on the faces too. For some photos only, tick them, tap **Tag**, then the name
under *Already on these photos*: there it can be replaced or removed. The X in the People filter takes a name off every
photo.

**My tags and the names of people are not in the photo file.**
Expected. The app no longer writes them there: tags, people and wording live on the phone and in your
own Opensolr Index, where a new phone or a reinstall reads them back. Names an older version or another app left in a
file are still read.

**Deleting asks me to type a number.**
When more than one item is about to go, the app asks you to type how many, so a large selection is never deleted by a
tap. Deleted items leave every phone of the account, the index and your backup.

**Replace wiped tags I wanted to keep.**
In the sheet for several photos at once, **My tags (Albums)** has an **Add** or **Replace** switch. Add puts what you type on top of whatever each photo already carries. Replace makes what you type
the whole of that field on every ticked photo. Under the form the sheet lists what the ticked photos carry
already, with counts, so check that list before using Replace.

**A photo without a date of its own jumped to today after I tagged it.**
Fixed in 2.5. The index keeps the date the photo had. (The app no longer writes tags into photo files at all.)

**A tag I had just saved disappeared from the grid until the sync finished.**
Fixed in 2.5.2. A save now updates the whole document the grid draws from, not only the tag columns.

**The pull-to-refresh spinner stayed half way down.**
Fixed in 2.5.2. Browsing is answered by the phone, so the refresh finished before the spinner could see it
start; it now always sees the run begin and end.

**Tagging, sharing or deleting a large selection froze the screen.**
Fixed in 2.5.2. The files of the whole selection are found in one query, off the screen's thread, instead
of one lookup per photo.
