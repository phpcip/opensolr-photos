# Search

<p align="center">
  <img src="images/search-flow.svg" alt="How a search is built" width="100%">
</p>

There are two paths now. A typed search or a filter is one request: to `photos_select` when it is by meaning, to
the phone's index itself (`POST /select`) when it is by words or filters alone. Everything else — plain browsing, the suggestions, the lists on the tagging sheet — is
answered on the phone, from its own copy of the index, and reaches nothing.

## The phone's copy of the index

The phone holds a copy of every document its index holds. Everything is in it except the search vector and
the duplicate keys: the id, the path, the file name, the size, the dates, the camera, the EXIF, the place,
the words the photo was read into, the printed text, the people, the owner's tags and the md5 of the file.
It is read from the index **once**, at install or reinstall, and from then on every write keeps it in step.

What that changes on this page:

- **Plain browsing makes no request at all.** The years, the months, the days, their counts and the photos
  inside them all come from the phone.
- **Tag and name suggestions** are answered from the copy, and so is the *already on these photos* list under
  the tagging sheet.
- **The filter lists** are asked for once and then kept until a sync actually writes something.
- Syncing no longer walks the index either; it compares the phone's folders with the copy ([sync](sync.md)).

## The header

The top of the photos screen is one row of small bordered buttons, each an icon with a label, left to right:

| Button | What it does |
|---|---|
| **Me** | Updates, the account with its usage and its index, the album links, the backup configuration, and every setting: data enrichment processing, haptic feedback, language, locating photos, search tuning, the search cache |
| **Sync** | The Sync screen ([sync](sync.md)) |
| **Scan** | Photographs a page and saves it straight, in a folder you sync |
| **Stats** | Your library in numbers ([stats](stats.md)) |
| **Map** | The [map](map.md) of the current search |
| **Search** | Opens the search line |

Each thumbnail can carry small marks in its top-right corner: a pin when the photo has a location, a person when
someone is named on it, a tag when you tagged it, a cloud when the file is only in your backup, the length of a
clip, and for a PDF its number of pages or, in a search, the pages found.

The search box is not on screen until it is asked for: the magnifier opens one compact line with a
button for the search operators on it, and tapping the magnifier again puts it away and clears the query. A query that is in
force keeps the line on screen by itself (`searchOpen || state.query.isNotBlank()`), so coming back from
Stats, duplicates or similar photos shows the words the results answer to instead of only remembering them.

## Empty search box

Every photo, newest first, by `taken_at` and then by id — read from the phone's copy, so nothing is asked
of the index. The grid is grouped under date headings, on three levels: **Year > Month > Day**. *Today*,
*Yesterday* and the weekdays of the last six days still stand above the years: each of them is already a
day. Anything older sits under its year — *2025* — then its month — *September* — and inside the month
its days, *Saturday 5*, *Friday 4*. Every month is spelled out by its days, even a month with a single day
in it.

A bar down the right edge (`FastScroller`) drags the grid: one movement crosses years, with the year and,
under it, the month shown in a badge lifted clear of the thumb. Every day, month and year passed gives the
same short tick, at most one every 115 ms, so a quick drag does not buzz without stopping. A slow finger moves the
list less than the handle, to land on one day. The handle stays two seconds after the
grid stops, then fades; only the handle answers the finger, the rest of the edge belongs to the grid.

The bar is a map of the grid's **height**, not of its row count. The map is packed the
way the grid packs — photos fill a line of as many columns as the chosen [size](#results) gives on this screen, a heading takes a line of
its own and closes the one before it, and a group whose last line is half empty still costs a whole line.
The row heights are learned once, the first time each kind of row is drawn, and held still while a finger
is on the bar; the grid's own top and bottom padding counts towards the travel, so the bar reaches the last
line. Measuring the grid as it moved, or counting a photo as a third of a line, were the two ways this went
wrong: the first made the bar shiver, the second made the bar and the grid disagree about where anything
was as soon as photos were on screen. By row number every row
took the same width on the bar, so a folded group — one row — was as wide as a single photo: with one group
open and forty folded, the forty shared a sliver and a finger could not stop on any of them. Each row now
takes the bar in proportion to how tall it really is (a heading's height for a folded group, a cell's height
per row of photos, measured from what is on screen), the finger lands inside a row rather than on top of it,
and a heading within a few rows of where it points takes it, since what a thumb aims at is a group and not
the third photo inside one.

The grouping is done on the phone in `buildRows`, from `taken_at`, which every hit already carries; it costs
no request. Headings sit on a faint band of the app's accent (`headingBand`: 18% for a year, 11% for a
month, 6% for a day) with the theme's ink on it, so they read as something to tap on light and dark alike
without competing with the photos. A heading folds away with a tap and then says how many it hides, *September (1,480)*; the
expand all / collapse all button on the count line folds or opens every group of the view on screen at once.
What is folded is remembered, across all three levels, so a view comes back the way it was left.
While selecting, a tap on a heading ticks its whole group — a year, a month or a day — and it takes the
whole group, not only the photos loaded so far. The next page is filled in halfway through the last page
shown, so it is usually there before the grid reaches it.

## Typed search

What you type is trimmed to 300 characters and sent **only as the bound parameter `uq`**:

```
uq          = dog on the beach
lexicalRaw  = {!edismax qf="custom_tags_text^2 meaning^1 labels_t^1 ocr_t^4 persons_t^3 camera_text place_text^1 file_name_text^0.1" mm="2<90% 5<75% 8<60% 12<50%" v=$uq}
```

The same `qf` serves every search, with or without meaning, so results and filter counts agree. How many of the
words have to match (`mm`) is *Lexical matching* in *Me > Settings > Search tuning*: flexible, balanced (the
default, shown here) or strict.

On a plan with vector search, the app sends the query and the typed words to `photos_select`: there the words
become the query's vector, the vector goes in as `vectorQuery`, and both legs run in Opensolr's `{!hybrid}`
parser. Only Solr's answer comes back to the phone, never the vector:

```
vectorQuery = {!knn f=embeddings topK=500}[0.0132, -0.0481, …]
q           = {!hybrid lexical=$lexicalRaw vector=$vectorQuery mode=union alpha=0.8 topN=500}
```

Each leg is scored on its own, normalised per query (BM25 to its maximum, kNN min-max over the candidates)
and blended: `score = alpha * vector + (1 - alpha) * lexical`. `alpha` is `1 - AppPrefs.lexicalWeight`, the
**Semantic ↔ Lexical Balance** slider in *Me > Settings > Search tuning* (0 = meaning only, 1 = words only, default 0.2, so alpha 0.8).
The vector of a typed search is made once and remembered by Opensolr: the pages under the first one and
the groups of days you open search with the same words and cost nothing more.
The search runs words only, straight on your index, on a plan without vector search, once the month's AI
requests are used up, for a single character, or whenever `photos_select` cannot make a vector. Nothing about that is
shown on the photos screen; the reasons are in Me.

The photo's own vector is made of one text, built by Opensolr at indexing and after an edit, each part only when
the photo has it:

```
A together with B, C and D, <description without its closing period>, at <street>, <town>, <commune>, <province>, <county>, <country>, <month and year>, labeled this as: tag1, tag2
```

One person is just the name; two are `A together with B`; three `A together with B and C`. The description is the
one or two detailed sentences Opensolr's AI wrote about the photo (who or what is in it, colours, clothes, what
happens, the place, the light), or your own wording when you wrote one; a photo without either has its labels
there. The month and the year are in it only when the photo itself carries its date, so *a dog in 2022* finds it.

A page of a PDF that carries text, its own or read from a scan, is searched by that text: the vector is made of
the page's text, with your tags and wording ahead of it. A page with no text is searched by the description of
what it shows, like a photo.

Without vector search, or when the month's AI requests are used up, or when the vector service does not
answer, the same request runs with `q={!bool should=$lexicalRaw}`.
An index still on an older configuration (reset postponed) answers 400 to the newest fields; the app
then retries once without them.

Without vector search on the plan, Opensolr reads nothing in the pictures, so there is no description. The photo is
indexed by its date, its camera, its place, its file name, the owner's own words and the printed text, which the
phone reads, and search is lexical over those.

`meaning` holds the description of the photo, its labels joined when there is no description, or, for a page of text,
the words it opens with. The file name, the camera, the place and your tags are searched beside it, so *pixel* or a
town find what you would expect.

## PDFs in the results

Every page of a PDF is a document of its own in the index, so a line on page 7 is found as easily as one on page 1.
On screen a PDF is **one result**, at the place of its best page, whatever the number of pages found:

- its thumbnail is the best page, marked with the pages the search found: *p. 2, 5, 7 / 8* (pages 2, 5 and 7 of 8), or
  *p. 51 +24* when there are more than three, the page shown being the best one. With nothing searched, the mark is
  the number of pages;
- every page found of a PDF that has one among the best stays under *Best matches*;
- opened, **Found on** lists the pages found; a tap goes to each. On a page found by its words, the piece of text
  where they stand is shown, with the words highlighted (`search/Excerpt.kt`); a page found by its meaning alone
  shows none. *Open PDF* hands the file to a PDF reader;
- counts, ticks and deletes take a PDF as one item. Deleting one removes the file and every page of it.

https://photos.opensolr.com shows PDFs the same way. Where the pages are read, on Opensolr or on the phone, is set in
*Me > Settings > Data Enrichment Processing* ([sync](sync.md#pdf-files)).

## The people in a photo

People are put on a photo by naming a face. Open a photo, tap the face button under it, and every face
found in it is framed; tap one and give it a name (`ui/screens/FaceViews.kt`, drawn inside the viewer's window). From
then on the app looks for that person in the rest of the library: faces that clearly match (`FaceMatcher.AUTO`,
0.6) get the name on their own, marked as the matcher's guess and never used as a reference; the rest are
offered under *Is this Anna?* (`FaceMatcher.candidates`, from `SAME` 0.40, ticked in advance from `SURE`
0.50), with long press and drag to tick many at once. A face left unticked goes to `face_rejects` and is never
offered for that person again, nor given their name.

The faces are found and measured on the phone, with a fingerprint of 128 numbers per face, by two small models
bundled with the app (`media/FaceEngine.kt`; their licences are in [`third_party`](../third_party)).
No picture and no face goes to Opensolr's AI for this. The fingerprints, frames and names live in
the phone's `faces` table (`PhotoCache`), the names refused for a face in `face_rejects`, and both travel to the
owner's own index as `faces_json`
([index schema](index-schema.md)), so a reinstall or another phone gets them back without reading the
photos again. Nothing but the phone ever compares them: a person is the set of faces the owner named for
sure, cleaned of the ones that disagree with the rest (`FaceMatcher.references`), and a face counts as the
person when it is close to three of them, not to one.

New photos have their faces read as they are indexed (`SyncEngine`). Photos indexed before faces existed
are read once with **Find faces in all photos** in Sync (`FaceWorker` with `SCAN_ALL`): pausing under 10% battery,
in short runs, with progress, stoppable. After every sync `FaceWorker` names the newest faces from the people
known so far.

If something else has already recognised the faces — Google Photos, Lightroom, digiKam, Apple Photos — it
wrote the names on the files, in the XMP property `PersonInImage`; those names are read too and put on the
matching faces (`FaceMatcher.fromFile`), except for a person the owner took off the faces of that photo
(`PhotoCache.takenOff`). The app only reads them there: names given in the app are written in your
index, never into a file. The names land in `persons_t`, copied into `text`, and `persons_ss`,
so typing a name finds that person's photos. Accent folding applies as everywhere else.

People go on a photo **only by naming faces**: the tag dialogs take no typed names, and the app never
guesses a person from a photo's tags. In **Edit** a name can only be taken off a photo, and it leaves the photo's
faces too; a photo with one face
and one name binds them (`FaceMatcher.nameOnlyFace`, `bindTagged`). A person the owner already put on a photo
is put on the face that looks most like them, and the matcher only names a photo the owner put nobody on.

A name already on photos can be **replaced** by another, or **taken off**:

- on **every photo that carries it**, from the People filter: a pencil and an X beside each name;
- on **the ticked photos**, from *Tag*: a tap on the name under *Already on these photos*.

The number of photos is typed to confirm (`CountedDelete`). The people and the faces change together
(`EditRepository.renamePerson`, `removePerson`; `PhotoCache.renameFaces`, `unnameFaces`), everyone else stays, and
the change goes up with the usual sync: words and faces only, no photo is read or sent again.

A name taken off a face, off the ticked photos or off one photo, or given up for another name, is refused for those
faces (`face_rejects`): recognition does not put it back. What was refused travels inside `faces_json`, so it holds on
every phone of the account, also one set up later (`PhotoCache.importFaces`, `takeFaceNames`). The owner can always put
the name back by hand. A name taken off **every** photo is forgotten with everything refused for it, and starts anew if
it is given again; a name replaced on every photo takes what was refused along to the new one (`forgetRefusals`,
`moveRefusals`).

Two spellings of one name (case, diacritics, spaces: `Words.fold` on the phone, the same rule at Opensolr) are kept
once. The names go into `persons_t` and `persons_ss` in the index and into the phone's copy; nothing is written into the file.

Names another app wrote into a file are read on the phone rather than carried on the 1024 px copy:
`ExifInterface` converts the XMP packet to a `String` as ASCII, which turns a name with diacritics into
question marks, so the raw bytes are decoded as UTF-8 and the names travel to `photos_ingest` as JSON, in the
`persons` field of the photo.

## Your tags and wording

Saving tags (Edit, or Tag on a selection) keeps them on the phone and in the index (`custom_tags`), never in
the file. The editor does show the keywords other apps wrote into the file (`dc:subject`), to keep or
remove; they reach the index only when saved. Edit writes exactly the saved list.

### Tag on a selection

The sheet for many photos at once carries *My tags (Albums)* with an **Add / Replace** switch (and a place,
for photos with a wrong position or none):

- **Add** puts the words on top of what each photo already carries.
- **Replace** makes them the whole of that field on every ticked photo, and the sheet says so before you
  save.

Under the form is what the ticked photos already carry — the names and the tags, each with the number of
ticked photos it is on — so you can see what you are about to add to or replace. That list is read from the
phone's copy of the index and costs no request. A tap on a name replaces it on the ticked photos, or takes it off
them ([the people in a photo](#the-people-in-a-photo)); the sheet stays open, with the names as they are then.

The owner's own wording of what a photo shows is kept the same way, in `meaning`, capped at
`PhotoReader.MEANING_MAX_CHARS` (2,000, the same ceiling `photos_ingest` applies). Only a wording the owner
changed is kept as theirs; *Reset* in the editor drops it and the description made by Opensolr comes back. Tag on
a selection has no wording field. At indexing the phone's own copy wins, then the wording an older version of
the app wrote into the file (`opensolr:Meaning`, read only), then Opensolr's description.

## The AI switch

Next to the count above the grid, once something is typed. Greyed out and off where search by meaning
cannot run (no vector search on the plan, or no AI requests left this month). On, the search blends meaning
with words (the hybrid query above). Off, the vector leg is left out entirely and the search is purely lexical —
which is what you want for an exact code, a receipt number or a product reference, where the vector
only drags the answer away from the thing you asked for.

## The text printed in a photo

The search also looks in `ocr_t`: the words printed **in** the photo, when it carries any. This is what makes a phone full of paperwork searchable — a gas receipt by the station's
name, the total or its number, an invoice by the company on it, a shelf label by its product code, a
screenshot by what it says, a business card by the person's name. Nothing new to type and nothing to turn
on: *chevron*, *invoice 4417* or *oak door* answer straight away.

Where the text is read is set in *Me > Settings > Data Enrichment Processing*, one choice for photos and PDFs:

- **Server-Side**, the default: from the 1024 px copy the phone sends anyway, which is deleted right after. It is
  lighter for the phone, and small print reads less well. Every photo is looked at, and only a reading with enough
  real words in it is kept.
- **On This Phone**: from the photo itself, before its small copy is sent, by a reader bundled with the app. Small
  print reads best; syncing takes a little longer on slower phones. Opensolr then reads no text in that photo.

On a plan without vector search the text is always read on the phone, so receipts and documents are found by their
words on every plan.

It does not cost extra: a photo is a tenth of an AI request whether the work was the words, the
vector, the printed text or all three ([plan limits](plan-limits.md)). A photo already read is not read
again by itself, and what was read out of it is never lost: if a later pass cannot read the photo — a plan without
vector search, or the month's AI allowance used up — the printed text and the words already held are kept,
as long as the md5 says it is still the same file.

### How the grid is laid out

The button above the grid chooses the layout, and the choice is kept from one search to the next:
**Best match**, **Date**, **Place**, **People**, **My tags**, **Folder** and **Camera** (browsing with
nothing typed offers all but *Best match*). Folder and camera are one value per photo, so no photo is drawn
twice; photos with neither sit in a last group of their own, *No folder* / *No camera*.

Folders are laid out as the **tree they are**, three levels deep as the date grouping is: *Pictures*, then
*2019* under it, then *11*. A library kept as `2019/11`, `2019/07`, `2024/02` would otherwise come out as a
flat list of *11*, *07* and *02*, which names nothing. A folder holding nothing but one other folder is
written as one line (*Pictures / 2019*); anything deeper than the third level is held by the group at the
bottom; and photos lying directly in a folder that also holds folders get a line of their own under its name.
A camera is its make and model as one name, *Nikon Z6*, with the make left off when the model already begins
with it.

Grouping costs no extra request: a typed search asks for the values it groups by in the same request as the
results (`id,taken_at,city,province,region,country,persons_ss,custom_tags,folder,camera_make,camera_model`),
and browsing reads them from the phone's own copy of the index in one query on its columns — `folder` and
`camera` are columns of that copy, filled from the stored document once, on upgrade.

### When the grid regroups

The grid's grouping follows the **last search that ran**, not the text being typed: typing alone never
regroups the grid. A search runs on Enter, on a picked suggestion, on clearing the box, and on any filter.

After a typed search the results are split into **Best matches** and **Also similar**, at the biggest fall
in score among the results below 60% of the top score. The split is only made with at least 8 results, and
*Best matches* always holds at least 3. The count line shows only *N photos*. Neither of these two headings
carries a group tick while selecting: the line between them moves as more results arrive, so there is no
fixed group to tick.

Suggestion pills above the grid appear only after a typed search; they come from a separate facet request
that returns words only.

## Filters

Every filter is a set of chosen values per field, OR-ed within the field (`{!terms f=year tag=year
separator=| v=$f_year}` with `f_year=2025|2026`) and AND-ed across fields. Values travel as bound
parameters, so no value can change the query. Each field's facet excludes that field's own filter
(`facet.field={!ex=year key=year}year`), so a section keeps offering all its values.

The filters are a screen of their own, closed with *Done* or Back, never by a swipe. Every tap applies at
once. Every value is listed (`facet.limit=-1`), alphabetically (years newest first); only *Meaning* stops at
500. A field shows its first 10 values with *Show all (N)*; a field with more than 500 values, and *People*,
get a search box over the list, and *People* a pencil and an X beside each name, to replace it or take it off
every photo that carries it. Every
group carries the same heading the grid gives it, folds away with a tap, and shows a badge with how many of
its own filters are on. All groups are folded when the screen is first opened, and
what you unfold is remembered between visits. Small **Clear all** and **Done (N)** buttons, where N is the
number of photos shown with the current filters, sit both at the top and at the bottom of the screen; they and the
title stay in place while the groups scroll between them. The window takes the whole screen, and what is in it keeps
clear of the camera cut-out and of the system's bars on every phone, also where the phone reports none (`Bars.kt`).
Active filters show as removable pills on one horizontally scrolling row.

| Filter | Parameters |
|---|---|
| Year | `fq={!term f=year v=$f_year}` and `f_year=2024` |
| Type (photos, videos, PDFs) | `fq` on `kind_s`; a PDF is shown once, whatever the pages that match |
| Clip length | Bands of `duration_l`: under 10 s to over 15 min |
| Folder | The folders you sync, each with what is below it |
| OCR (switch) | `fq=ocr_t:*` when on |
| Tagged (switch) | `fq=custom_tags:[* TO *]` when on |
| Has people (switch) | `fq=persons_t:*` when on |
| People | `fq={!terms f=persons_ss tag=persons_ss separator=\| v=$f_persons_ss}`: the names, each whole, from the `persons_ss` string field (`persons_t` is analysed text and stays for search) |
| Taken between | `fq={!lucene v=$taken_q}` and `taken_q=taken_at:[2025-07-01T00:00:00Z TO 2025-07-08T23:59:59Z]`. Both days included; the clause travels as one bound parameter, and its two ends are formatted from a Long, so they can only ever be timestamps |
| Camera model | `fq={!term f=camera_model v=$f_camera}` and `f_camera=Pixel 8` |
| City / Country | `fq={!term f=city v=$f_city}` (likewise `country`) |
| My tags | `fq={!term f=custom_tags v=$f_tag}` |
| Meaning | `fq={!term f=labels v=$f_label}` |
| Orientation | `fq={!term f=orientation v=$f_orientation}` (landscape, portrait, square) |
| Has location (switch) | `fq=has_location:true` |
| Within N km | `fq={!geofilt sfield=location pt=$near_pt d=$near_d}` with `near_pt=lat,lon`, `near_d=km` |

*Year* and *Taken between* work together. Choosing years narrows the calendar to those years and opens it
there, instead of on the current month; and once days are chosen, the years are put aside, since the days
already say which years are meant.

The filter sheet is built from facets of the current results (`facet.field` on `year`, `camera_model`,
`city`, `country`, `labels`, `custom_tags`, `orientation` and `persons_ss`, the folders you sync and the clip
lengths; region and camera make are still indexed, but are no filters), so
every choice offered has photos behind it. The facets travel only with the first page of a search
(`facet.sort=index`); the pages after it do not ask for them again. The lists are asked for once and then held until a sync actually
writes something or another device of the account changed something, so opening and closing the
sheet costs nothing. The radius filter is set from the
[map](map.md) (*Search this area*) or from a photo's *Nearby* (5 km), and adjusted on the sheet (0.5 to
100 km).

## Autocomplete

From the second character, after a 200 ms pause in typing, the app POSTs `suggest.q` to the index's
`/suggest` handler and shows up to eight distinct entries under the search box. The suggester
(`AnalyzingInfixLookupFactory`, dictionary = the stored `suggest` field: your tags, the labels of the photos, camera
make and model, city, region, province, country) matches anywhere in a term and is rebuilt at every commit.
Tapping a suggestion searches for it.

## Did you mean

A typed search also sends `spellcheck=true` and `spellcheck.q=<text>`. The `/select` handler runs
`DirectSolrSpellChecker` over the `spell` field (tags, labels, file name, camera, places, unstemmed) and
returns a collation; when it differs from what was typed, *Did you mean …?* is shown above the results, one
tap away.

## Results

Pages of 60, loaded as you scroll. Thumbnails are small pictures kept on the phone, made from its photos or, for a
photo only the backup holds, from its 720 px copy as that comes down (`Thumbs`); nothing is downloaded to draw the
grid. `GridPictures` reads them at the size of the cells and keeps many screens of them in memory, and `SteadyGrid`
builds the next rows before they come in.

- **The buttons above the grid**, left to right: the AI switch (with a query), the grouping, Filters, Similar photos, the red
  *!* for photos the phone could not read (when there are some), Reload, the album link of what is shown (with a
  backup set, after a search or a filter), and Expand / Collapse all. The count
  beside them is compact (`Actions.formatCompact`: 842, 1.2K), and while selecting it reads ✓ and the number.
- **Tap** opens the photo full screen inside the app (`PhotoViewer`), at its own size rather than from the
  thumbnail. It is a `HorizontalPager` over the hits themselves, so a swipe left or right walks the result
  set in its own order — the whole reason it exists: the gallery knows nothing about your search, so
  swiping there walks the camera roll. Nearing the end of what is loaded asks for the next page, so the
  swipe runs as far as the results do. Inside it: a tap shows every action of the photo as a row of icons
  (*Faces*, *Tags, people and words*, *Edit*, *Wallpaper*, *Similar photos*, *Share* — originals or 1024 px copies —,
  *Show on map* and *Photos nearby* with a GPS position, *Delete*), a swipe up opens
  the details — what is known about the file, where it is kept, the place, the people and *My tags (Albums)* as
  chips, then what the photo shows and the text printed in it — a swipe down returns to the
  grid — drawn over it, so its scroll position is never disturbed.
  - **Zoom**: at full resolution once magnified (the sharp layer is decoded from the original), pinch with no
    ceiling, magnifying about the point between the fingers, double tap to magnify
    on the point touched and again to come back, one finger to move a magnified photo about (held inside
    its own edges). Zooming out stops at the whole
    picture — it is not a way to leave. The pager only scrolls while the photo is whole, so a finger on a
    magnified photo belongs to the photo. The pinch loop is written out rather than taken from
    `transformable` or `detectTransformGestures`: both answer a *one*-finger drag as a pan and consume it,
    and the swipe to the next photo dies with them.
  - **Tag** opens the tags over the photo; leaving them puts the photo's details back.
- **The size of the pictures**: two fingers apart make them larger, together smaller, in three sizes (`GridZoom`). The
  smallest fits as many as the screen holds, three side by side on a phone held upright; the next ones give two and one
  there, and more on a wider screen. The list follows the fingers and the photo under them stays under them. It works
  while selecting too. The size is kept on the device (`AppPrefs.gridLevel`) and is not shared with the others.
- **Selecting photos**: there is no *Select* button and no *Check all*. A long press on a photo starts
  selection, as every gallery does, and it ends by itself when the last tick goes, or at once with a tap on the ✓ count above the grid, which clears every tick.
  **Keep the finger down after the long press and drag**: every photo between the one it started on and the
  one under the finger is ticked as it travels, dragging back unticks what the drag itself ticked. A drag that
  starts on a photo already ticked works the other way round and unticks the run instead. Near
  the top or bottom edge the grid scrolls itself so the run can pass what is on screen. Headings are skipped
  — a group is taken whole by its own tick. The press is taken by the grid rather than by each photo (a
  photo's own long press ends the instant it fires), in the first pointer pass and consumed from the press
  onwards, so neither the grid's scrolling nor the photo underneath sees the drag; nothing is consumed
  before the press is recognised, so an ordinary tap and an ordinary scroll are untouched. The action is
  still declared in the photo's semantics, for the accessibility services. The bar at the bottom
  works on the ticked photos: **Tag**, **Share**, **PDF**, **Move** when the backup holds them all, **Delete**, and
  **Re-sync N** to have them read again by Opensolr. That is also how photos indexed earlier get the longer descriptions of today. Each photo asked for
  carries the sync mark in its corner, the one a new photo has, until its own answer comes, then shows its new words
  at once. Only photos whose full file is on this phone are read again here ([sync](sync.md)).
- **A tap you can feel** answers picking photos, crossing a day, a month or a year on the scroll bar, a filter going
  on or off, a button. It is the same short tick everywhere, played through the view (`performHapticFeedback`), which
  obeys the phone's own setting; on a motor that cannot play it, as in most tablets, `Motor` runs the motor for a
  moment instead. One switch in Me gates every call site.
- **Reload**: swipe down on the grid, tap the reload icon next to the count, or come back from another
  screen; the results are read again. The swipe and the icon are asked for by hand
  (`AppViewModel.forceRefresh`), so they empty the [search cache](#search-cache) first and always reach
  the index. The swipe down also starts a sync; a sync that is running is stopped first and started again.
- **Duplicates**: the duplicates icon on the count line switches the grid to groups of alike photos
  ([duplicates](duplicates.md)). Every step of its slider answers with a light tap.
- **Could not be read**: a red icon next to it, only when there are such photos, lists the photos the phone
  itself cannot open (they never reach Opensolr). Each has a red frame, a red *!* and its file name
  with the reason; it opens and selects like any other photo. They are kept in `PhotoCache.skipped` with
  their file size and tried again only when the file changes, or when picked for *Re-sync*.

## Deleting photos

*Delete* always shows the app's own warning first: *Delete N items? Removed from every device, from your index and
from your backup. This cannot be undone.* For more than one item it asks you to type their number before *Delete*
answers. On Android 11 and newer the system's own confirmation follows, and
Android does the deleting; on older versions the app deletes what it is allowed to. The deleted photos leave
the results at once and are deleted from the index with an immediate commit, so a refresh does not bring
them back. If that delete fails, the next sync removes them anyway.

## Editing tags and words

*Tags, people and words* under a photo, or a tap on a tag or a name in its details (`EditSheet.kt`,
`EditRepository.kt`), opens the editor at full height:

- **People**: the names on the photo, each removable with a tap; a name is added only by naming a face.
- **My tags**: one per entry (commas split), removed with a tap. Stored in `custom_tags`; `custom_tags_text`
  is its tokenised copy, in `qf` with boost 2.
- **Tag suggestions**: focusing the tag field lists suggestions under it. With nothing typed, the 5 most
  used of your tags and the 5 most used labels of your photos; while typing (after a 250 ms pause), up to 8 tags and 5
  words that contain the text anywhere, in any case. They are counted on the phone, from its copy of the
  index, so no request leaves and the list is there as fast as you type. Tags already on the
  photo are not offered, and a word already offered as a tag is not repeated. Tapping a suggestion adds it;
  tapping outside the field and its list closes the list, and tapping the field again reopens it.
- **What the photo shows**: `meaning` as free text; *Reset* empties it, and on *Save* the photo is read again
  (`meaning_reset` on `photos_ingest`): your wording is dropped and Opensolr's description comes back.
- **Save**: the save is local first and finishes on the phone. The edit goes into the cache's `edits` table
  (id → tags, people, wording) and into the phone's copy of the index, the grid shows it at once, and the sync that
  starts straight afterwards carries it up — only what was changed on this phone, 50 photos per
  call, with no pictures attached, to the `photos_words` endpoint. Opensolr builds the vector again on
  vector plans when the words are different, from the same text as at indexing. Nothing on screen waits for the network.

Nothing is written into the photo files.

The edits are put over what was read every time a photo is written again, so the owner's
words always win. After a reinstall the whole copy is pulled down once from the index, so the tags and names
the photos carried are back before anything is edited.

## Search cache

What still reaches the index — typed searches, filters and the facets behind them — is kept on the phone
(`data/SearchCache.kt`, its own SQLite file) and reused, so the same question does not spend the plan's
search bandwidth twice. Browsing is not in it at all: browsing never leaves the phone, so there is nothing
to cache. The owner sets the seconds in
*Me > Settings > Search cache*: at least 60, at most a day, 60 by default (`AppPrefs.cacheSeconds`), with a **Clear cache**
button that says how many answers are held. The cache is this phone's own; there is nothing to clear
anywhere else.

The key is the request itself: index name, handler and every parameter with its value, order-independent,
hashed. Two requests share an entry only when the index would answer them identically. At most 400 answers
are kept, the oldest dropped first, and an answer over 700,000 characters is served but not stored. The
answer is stored as the text the index sent, never written out again from the parsed result.

| Cached | Never cached |
|---|---|
| `/select` through `SearchRepository.select`: typed searches and their pages, the facets behind the filters, the documents of duplicate groups, map photos | Writing and deleting (`/update`), the words a sync carries up (`photos_words`), the one-time pull of the phone's copy after an install, and `IndexManager.configVersion`/`hasPhotoSchema` |
| `/suggest`: autocomplete, keyed on the lowercased prefix | |
| The duplicate-group facet, per slider stop (`cachedDuplicateGroups`); the last 4 stops are also held already parsed in memory, so moving the slider back and forth does not read them again | |

The uncached paths are uncached on purpose: a write must reach the index as it is, and the one-time pull of
the phone's copy has to be the index's own truth, not an answer held from before.

Everything the app writes clears the cache at once, whatever the seconds say: saving tags
(`saveEdits`), deleting photos, `resetIndex`, and every finished sync (`onSyncFinished`). The deliberate
gestures clear it too: `forceRefresh` (swipe down on the grid, the reload icon).

## Why the request is a POST

A query vector is 1024 numbers, too long for a URL. A POST body also keeps what you search for out of
server access logs.
