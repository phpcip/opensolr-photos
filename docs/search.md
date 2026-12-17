# Search

## The photos screen

| Button | What it does |
|---|---|
| **Me** | Updates, your account and its usage, album links, backup, and every setting |
| **Sync** | The [Sync screen](sync.md) |
| **Scan** | Photographs a page and saves it in a folder you sync |
| **Stats** | Your [library in numbers](stats.md) |
| **Map** | The [map](map.md) of the current search |
| **Search** | Opens the search line. Tap it again to close it and clear the search |

The buttons above the grid: the AI switch, the grouping, Filters, Similar photos, a red *!* when some photos could not be
read, Reload, the album link of what is shown (with a backup set, after a search or a filter), and expand or collapse all.

Marks on a photo: a pin when it has a place, a person when someone is named on it, a tag when you tagged it, a cloud when
its file is only in your backup, a sync mark while it waits to be read, the length of a clip, and the pages of a PDF.

## Browsing

With nothing typed you see every photo, newest first, by year, month and day, with today, yesterday and the last few
days on top. Tap a heading to fold or open it: a folded heading stays folded until you open it again. Drag the handle at
the right edge to move fast through the years.

Two fingers apart on the grid make the pictures larger, together smaller. Pull the grid down to reload it and start a
sync.

## Typed search

Type what you remember and press Enter: what the photo shows, a name, a place, a shop, a camera, a file name, a tag, a word
printed in the photo.

- The results are split into **Best matches** and **Also similar**.
- Suggestions appear from the second letter. *Did you mean* offers a spelling when a word looks wrong.
- A button on the search line offers the search operators.

**The AI switch**, next to the count, adds meaning to the words, so *puppy* finds a dog. Turn it off for an exact code, a
receipt number or a product reference. It is greyed out on a plan without vector search, and when the AI requests of the
month are used up: search then matches words only.

*Me > Settings > Search tuning* has the **Semantic ↔ Lexical Balance** (more meaning or more words) and *Lexical matching*
(how many of your words have to match: flexible, balanced or strict).

## The text printed in a photo

Receipts, invoices, shelf labels, screenshots and business cards are found by the words printed on them: *chevron*,
*invoice 4417*, *oak door*. It costs nothing extra.

Where the text is read is chosen in *Me > Settings > Data Enrichment Processing*:

- **Server-Side**, the default: from the small copy of the photo. Lighter for the phone, but small print reads less well.
- **On This Phone**: from the photo itself. Small print reads best, and syncing takes a little longer on slower phones.

On a plan without vector search the text is always read on the phone.

## PDFs in the results

A PDF is one result, shown by its best page, with the pages found: *p. 2, 5, 7 / 8*, or *p. 51 +24* when there are more
than three. Open it and *Found on* lists those pages; a tap goes to each, with your words highlighted in the text. *Open
PDF* opens the file.

## Grouping

The grouping button lays the grid out by **Best match**, **Date**, **Place**, **People**, **My tags**, **Folder** or
**Camera**. The choice is kept from one search to the next.

## Filters

Tap **Filters**, choose, then *Done*. Values of the same group widen the search, values of different groups narrow it.

| Filter | What it keeps |
|---|---|
| Year | Photos of the chosen years |
| Taken between | Photos between two days, both included |
| Type | Photos, videos or PDFs |
| Clip length | Clips from under 10 seconds to over 15 minutes |
| People | Photos with the chosen people |
| My tags | Photos with your tags |
| Meaning | Photos showing the chosen things |
| Camera model | Photos from the chosen cameras |
| City, Country | Where they were taken |
| Folder | A folder you sync, with what is below it |
| Orientation | Landscape, portrait or square |
| Distance | Around a point, 0.5 to 100 km. Set it from the [map](map.md) or with *Photos nearby* under a photo |
| Switches | Only photos with printed text, tagged, with people, or with a location |

The groups start folded, and a badge shows how many filters are on in each. Active filters also show above the grid: tap
one to remove it, or use **Clear all**.

## Selecting photos

Press and hold a photo, then tap others, or keep the finger down and drag over them. A tick on a year, month or day takes
the whole group. Tap the ✓ count to clear every tick.

The bar at the bottom works on the ticked photos: **Tag**, **Share**, **PDF**, **Move** (to the cloud, when your backup
holds them all), **Delete**, and **Re-sync** to have them read again.

## The viewer

Tap a photo to open it full screen. Swipe left or right through your results, up for the details, down to go back. Pinch
or double tap to zoom.

A tap shows its actions: *Faces*, *Tags, people and words*, *Edit*, *Wallpaper*, *Similar photos*, *Share* (originals or
1024 px copies), *Show on map*, *Photos nearby* and *Delete*.

## The people in a photo

Open a photo, tap *Faces*, tap a face and give it a name. The app then finds that person in your other photos: clear matches
get the name, and the others wait under *Is this Anna?* for you to confirm. Press and drag to tick many at once. A face you
leave unticked is not offered for that person again.

People go on a photo only by naming a face. For photos indexed before faces existed, use *Find faces in all photos* on the
Sync screen. Names that other apps wrote into your files are used too.

To replace a name or take it off:

- on **every photo that carries it**: *Filters > People*, the pencil or the X beside the name;
- on **some photos**: tick them, tap **Tag**, then the name under *Already on these photos*.

You type the number of photos to confirm. A name you take off a face is not put back by recognition on any of your phones.
You can always give it again yourself.

## Your tags and wording

*Tags, people and words* under a photo opens the editor:

- **People**: the names on the photo. Tap one to remove it.
- **My tags**: separate tags with commas. Tap one to remove it. Suggestions appear as you type.
- **What the photo shows**: change the description to your own words. *Reset* drops yours, and Opensolr reads the photo
  again.

To tag many photos, tick them and tap **Tag**:

- **Add** puts your tags on top of what each photo already has.
- **Replace** makes them the only tags on every ticked photo.

Under the form you see what the ticked photos already carry. You can set their place here too.

Edits are saved on the phone at once, also without a signal, and go to your index with the next sync. Your words always win
over what Opensolr saw. Nothing is written into the photo files.

## Deleting photos

*Delete* removes the photo from every phone of the account, from your index and from your backup. This cannot be undone. The
app warns you first, and for more than one item it asks you to type how many are going. On Android 11 and newer the system
asks again.

## Search cache

Answers to typed and filtered searches are kept on the phone, so the same search does not spend your plan's search
bandwidth twice. *Me > Settings > Search cache* sets for how long, from 60 seconds (the default) to a day. **Clear cache**
empties it. Reload, or pull the grid down, to ask again at once.
