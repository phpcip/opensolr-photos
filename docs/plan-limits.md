# Plan limits

The app shows your plan's numbers, with what is used, right after sign-in and in **Me**, under **Account**. The plans are
on [opensolr.com/pricing](https://opensolr.com/pricing).

## What counts

| Limit | What uses it |
|---|---|
| **AI requests per month** | One request per 10 new photos, clips or PDF pages read, with their words, meaning and printed text together. A changed tag, name or wording counts a tenth of a request per photo when its meaning has to be worked out again. A typed search by meaning counts a tenth of a request. The same photo or the same search asked again is free, and photos already indexed are not sent again by themselves |
| **Vector search** | Search by meaning. Without it no AI requests are used: photos are found by date, camera, place, file name, your own tags and the text printed in them |
| **File size** | PDFs sent whole to be read. A larger one is read on the phone instead |
| **Disk space** | The words and facts in your index. No pictures or PDF files are kept in it |
| **Search bandwidth per month** | Typed searches, filters, the map and similar photos, the syncs that have something to write, and one full read of the index after an install or a reinstall. Browsing, Stats and tagging suggestions use none |
| **Indexes** | One per account, whatever the number of phones |

Faces use nothing of the plan: they are found and compared on the phone.

**Photos / month** on the account screen is your monthly AI requests times ten, and **Photos left** is what remains. A
clip counts as one photo, and so does each page of a PDF. A plan with no monthly cap shows *No monthly cap*.

To spend less bandwidth, keep search answers longer in *Me > Settings > Search cache*
([search cache](search.md#search-cache)).

## What happens at a limit

The app warns at 90% of disk space, search bandwidth and AI requests, and again at the limit.

| Limit reached | What happens |
|---|---|
| AI requests | New photos are still indexed by date, camera, place, file name and tags, and get their words after the monthly reset. Search by meaning falls back to words. Photos already read keep what was read. The Sync screen says how many photos wait |
| Disk space or bandwidth | Opensolr closes the index until it is back under the limit, and sync stops. A notification opens your Opensolr account |
| Indexes | The index cannot be created. Remove an index you no longer use, then try again |

Nothing is lost. After an upgrade, or when the month rolls over, the next Re-Sync continues where the last one stopped.
