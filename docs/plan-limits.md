# Plan limits

The app shows your plan's numbers right after sign-in, and keeps showing them, with what is used, on the
account screen, *Me*, under *Account*. This page explains what each one means for your photos.

## What counts

| Limit | What uses it | Notes |
|---|---|---|
| **AI requests per month** | `photos_ingest` and `photos_pdfs`: 1 per 10 new photos, clips or PDF pages read (words, vector and the printed text together, a tenth of a request each). `photos_words`: a change of tags, names or wording, up to 50 photos in one call with no picture attached, a tenth of a request per photo whose vector was made again. `photos_select`: a tenth of a request per typed search by meaning. | A request is only counted when something was really read. The same picture, or the same query, asked again is free: Opensolr remembers what it read, not the picture. Photos already indexed are not sent again by themselves. Nothing is read by Opensolr on a plan without vector search. |
| **Vector search** | Search by meaning | Without it Opensolr reads nothing in your pictures: photos are indexed by date, camera, place, file name, your own tags and the printed text the phone reads, search is lexical over those, and indexing costs no AI requests. |
| **File size** | PDFs sent whole to be read | A PDF larger than your plan's file size limit is read on the phone instead, whatever is set under *Me > Settings > Data Enrichment Processing*. |
| **Disk space** | The documents in the index | Words, facts and vectors only, never pictures or PDF files. |
| **Search bandwidth per month** | The searches you type, the one read of the whole index into the phone's copy after an install or a reinstall, and the syncs that actually write something | Resets monthly. The phone keeps its own copy of every document in its index, so all plain browsing (years, months, days, their counts and the photos in them) makes no request at all, and a sync with nothing to do reads only the number of documents; tag and name suggestions and the *already on these photos* list in the tagging sheet are answered from that copy too. The filter lists are asked for once and kept until a sync writes something. Searches, duplicate groups and map photos are cached on the phone and reused for as long as you set in *Me > Settings > Search cache*, so a repeated question is not paid for twice. See [Search](search.md#search-cache). |
| **Indexes** | One per account, whatever the number of phones | Creating the index fails when the account has no room left. |
| **Faces** | Nothing on the plan | Faces are found, fingerprinted and compared on the phone; they use no AI requests. Their frames, names and fingerprints travel to your index as text inside the photo's document. |

**Photos / month** on the account screen is the monthly AI allowance times ten, because one request
covers ten photos; **Photos left** does the same with what is left of the allowance. A plan
with no monthly cap shows *No monthly cap*. On a plan without vector search indexing spends no AI
requests at all, so the figure does not apply to it. A clip counts as one photo, and each page of a PDF as one photo.

AI requests and search bandwidth have come apart. Browsing, filtering and tagging can run all month
against none of either: only the searches you type and the photos newly read spend anything. A reinstall
reads the whole index back into the phone's copy once, and that one read is all it costs.

## What the app does at a limit

The app warns at 90% of disk space, search bandwidth and AI requests, and again at the limit: one
notification per situation (`PlanWatch`, keys remembered in `AppPrefs.warnedKeys`, monthly ones keyed by
month) and the same text at the top of the *Account* group on the account screen. A plan without vector search is said there too,
as *Photos are not recognised on your plan*. That is the normal mode of such a plan, not a limit — it is
how the plan always works, as above: the printed text is then read on the phone, and so are PDFs.

| Limit reached | Effect | What you see |
|---|---|---|
| AI requests | Nothing stops: new photos are indexed with date, camera, place, file name and tags, without words or a vector, and read into words at the first sync after the reset. A PDF keeps the text it carries in the file, and scanned pages wait like photos. Search by meaning falls back to words. A photo already read keeps the words and the printed text read out of it earlier, as long as it is the same file, checked by its md5, so a pass that cannot read it takes nothing away. | A notification and a line on the Sync screen saying how many photos wait for their words |
| Disk space or bandwidth | Opensolr closes the index to requests until it is back under the limit. Sync stops. | A notification that opens your Opensolr account; the Sync screen says the index reached its disk space or bandwidth |
| Indexes | The phone's index cannot be created | The setup screen says so: remove an index you no longer use |

Nothing is lost. After an upgrade, or when the month rolls over, the next Re-Sync continues where the last
one stopped.

The app itself carries no upgrade or pricing links; the plans are on [opensolr.com/pricing](https://opensolr.com/pricing).
