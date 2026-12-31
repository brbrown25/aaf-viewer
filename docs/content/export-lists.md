# Export lists

Choose **File > Export Lists…** (++ctrl+e++, or ++cmd+e++ on a Mac) to take the contents of a sequence out of the app. The lists are made from the sequence, clip or source that is open.

| List | What is in it |
| --- | --- |
| **Clips** | The track, name, start, end and length of every clip, where it came from, and its timecode there. |
| **Sources** | Every file and tape that the clips come from, and how many clips use it. |
| **Markers** | The timecode of each marker, who made it, and its comment. |

Each list is a CSV file, which any spreadsheet program opens. **All three, as a page to print** makes one web page instead. Open it in a browser to print it.

- Times are the ones on the timeline. A sequence without timecode gives hours, minutes and seconds.
- Clips inside effects and layers are listed too. **Inside** says where, such as "3 layers, Layer 2". An effect can hold a rendered result as well as the original clips, so the same material can appear twice.
- The source timecode is that of the tape or first recording if the file has it, and otherwise that of the nearest step before it.
- A source that is not in the file is listed as "Not in this file", with its identifier.

A name that starts with a character such as `=` gets an apostrophe in front in the CSV files. Without it, a spreadsheet would run the name as a formula.
