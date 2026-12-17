# Troubleshooting

## Sign-in and setup

**The browser shows "Return to Opensolr Photos" instead of going back to the app.**
Tap **Open Opensolr Photos**. This can happen right after installing.

**"This sign-in was not started here or it took too long."**
Tap **Sign in with Opensolr** again, and finish within 15 minutes on the same phone.

**"Your Opensolr sign-in stopped working."**
Sign in again. Your index is untouched.

**"Your Opensolr plan cannot hold another index."**
Remove an index you no longer use in the Opensolr control panel, or pick a larger plan on
[opensolr.com/pricing](https://opensolr.com/pricing), then tap **Try again**.

**"An index named photos_…__dense already exists in another Opensolr account."**
This phone's index belongs to a different Opensolr account. Sign in with that account. Delete that index from
it only if you do not need the library it holds:
[what deleting the index means](sync.md#keep-the-index-what-deleting-it-means).

## Updates

**"Version X is available" in Me, App updates.**
Tap **Update to X**. The app downloads it and Android installs it over the current one: the index, the sign-in and your
edits stay. A copy from Google Play or AppGallery is updated by that store.

## Sync

**Photos are missing from search.**
A folded year or month can look empty: tap its heading. Then open the Sync screen. If no sync is running, check that the
photo's folder is under **Folders being indexed**, then tap **Re-Sync**.

**PDFs saved by other apps (Download, WhatsApp) are missing.**
Allow *All files access*, with the button at the top of the Sync screen. The Google Play version cannot ask for it: there
the app sees only its own PDFs and those Android shares with it. Also check that *PDF files* is on, under **Videos and
PDFs** on the Sync screen, and that the folder is one you sync.

**I want my PDFs read on the phone.**
Open **Me**, **Settings**, **Data Enrichment Processing**, and choose **On This Phone**. From then on only a small picture
and the text of each page are sent. The same choice holds for the text printed in photos.

**A PDF shows fewer pages than it has.**
At most 100 pages per file are indexed. Change it on the Sync screen, under **Videos and PDFs**.

**A PDF is missing.**
A PDF locked with a password cannot be opened and is left out.

**The grid is empty after installing or reinstalling.**
The app reads your index once, then the grid fills. It happens only that once.

**The sync finished at once.**
Nothing had changed.

**Something changed on another phone does not show here.**
Tap **Re-Sync**. Do not use *Reset* for it: a change this phone has not read yet would be lost.

**The sync stops when I leave the app (Xiaomi, Redmi, POCO, Huawei, OnePlus, Oppo, Vivo).**
These phones stop background apps to save battery. In the phone settings for the app, set battery to **No restrictions**
(Xiaomi: *Battery saver* → *No restrictions*, and *Autostart* on). Details per brand: https://dontkillmyapp.com

**"N indexed photos are not on this phone any more. Nothing was removed from the index."**
More than half of the indexed photos went missing at once, usually because a storage card is not mounted or a permission
was taken away. Put it back and tap **Re-Sync**. If you did delete them, tap **Remove the N missing photos from the index**
on the Sync screen.

**AI requests used up.**
Wait for next month's allowance, or upgrade. Everything already indexed stays searchable, and new photos are still indexed
by date, camera, place, file name and your own words.

**Sync paused: disk space or bandwidth.**
The index is over a limit of your plan. [Upgrade](https://opensolr.com/pricing), or wait for the monthly bandwidth reset.

**"Index recreated."**
The index had been deleted from the account. The app made it again and fills it from this phone. If you had a backup, set
it up again: your files are still in your storage. See
[what deleting the index means](sync.md#keep-the-index-what-deleting-it-means).

**"Your index will be reset."**
A new version of the app needs it. Tap **Reset and re-sync**: the index is filled again from this phone, no photo is sent
again, and your tags, people and words are kept. It counts toward your plan's AI requests. **Later** leaves the index as it
is, but syncing waits until you agree.

**Some photos are counted as skipped.**
They could not be opened on the phone (damaged files, unusual formats). The red icon on the photos screen lists them, with
the reason. Pick them for **Re-sync** to try again.

**"The full photo is not on this phone: re-sync it on the phone that has it."**
The photos you ticked came from another phone, or are kept here only as small copies. Open the app on the phone that has
them and tap **Re-sync** there.

## Search

**Search matches words only.**
Check that the **AI** switch above the grid is on. If it is greyed out, your plan does not include vector search, or this
month's AI requests are used up: **Me** says which.

**A search shows a PDF only once, although several pages match.**
One PDF is one result. Open it: **Found on** lists the pages, and a tap goes to each.

**Photos indexed long ago have shorter descriptions than new ones.**
Tick them and tap **Re-sync**, or use **Re-read** on the Sync screen for all of them, on the phone that has their files.
Your tags, names and wording are kept. It counts as new photos on your plan.

**A filter group looks missing.**
The groups are folded when you first open the Filters screen: tap a heading to open it. A long group has a search field
above its list.

**A photo I edited no longer shows up in the same search.**
The edit may show something else now: search for what it shows, or tag it. An edit saved as a copy is a new photo, without
the tags, people or wording of the original.

**There is no *Show on map* and no *Photos nearby* under a photo.**
The photo has no position, or the app was not allowed to read it. Allow photo locations in Android settings → Apps →
Opensolr Photos → Permissions. Photos indexed from then on carry their place. For photos already indexed, set the place
with **Tag**.

**"These photos are no longer on your phone."**
They were deleted or moved. The next Re-Sync removes them from the index.

**New photos do not show up in a typed search yet, or the results look out of date.**
Pull the grid down, or tap the reload icon. **Clear cache**, in **Me**, **Settings**, **Search cache**, removes every kept
answer.

**"No similar photos of this kind in your index."**
Move the slider to a looser stop, such as *Same first 2 words, same camera*. See [similar photos](duplicates.md).

## Selecting, tags and people

**I cannot find a Select button.**
Press and hold a photo to start selecting, then tap the others. Selecting ends when you take the last tick off.

**Ticking a heading selected more photos than I can see.**
A tick on a year, a month or a day takes the whole group, not only the photos on screen.

**I saved tags and they are not on my other phone.**
Tags are saved on this phone first and go up with the next sync. Tap **Re-Sync** here, then on the other phone.

**I cannot type a person's name in the tag sheet.**
People go on a photo only by naming a face: open the photo, tap *Faces*, tap a face and give it a name.

**The same person has two names, or a wrong one, on many photos.**
Open **Filters**, **People**, and tap the pencil beside the name: the new one goes on every photo that carries it. The X
takes a name off every photo. For some photos only, tick them, tap **Tag**, then the name under *Already on these photos*.

**My tags and the names of people are not in the photo file.**
The app never writes them there. They are kept in your own Opensolr Index, where a new phone or a reinstall reads them back.

**Deleting asks me to type a number.**
For more than one item, type how many are going, so a large selection is never deleted by a tap.

**Replace wiped tags I wanted to keep.**
Use **Add** to put tags on top of what each photo has. **Replace** makes them the only tags on every ticked photo. Check
the list of what the photos already carry, under the form, before you save.
