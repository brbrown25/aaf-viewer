# Compare two versions

When the picture edit changes after sound work has started, someone has to find out what moved. Open one version, choose **File > Compare With…** and pick the other.

![Two sequences, one above the other, with the changes marked](images/compare.png)

The file that was open is **Before** and the other one is **After**. **Swap** turns that around. Each starts with the main sequence of its file, and the lists above the timelines offer the others. The two timelines zoom and scroll together.

| Sign | Change | Meaning |
| --- | --- | --- |
| + | Added | Only in the later version |
| − | Removed | Only in the earlier version |
| ↔ | Moved | The same material at another time, or on another track |
| \| | Trimmed | Another part of the same material |
| ≠ | Replaced | Other material in the same place |

Select a change in the list to see it in both versions, lined up. **Save list…** writes all changes to a CSV file for a spreadsheet.

## How it decides

- Clips are matched by the recording they come from and the part they use. When the identifiers in the two files differ, names are used instead.
- Inserting a clip moves everything after it. That is one change, and its details say by how much the rest moved. If the other tracks got a gap of the same length in the same place, that belongs to the same change.
- Clips that moved together by the same amount are one change.
- Clips inside effects and layers are compared too.

## What it does not compare

Only clips and transitions are compared. Changes to effects, volume, pan, markers and timecode are not listed. A clip that only got an effect does not show as changed.

!!! note

    This was tested with made-up edits and with sample files, but not yet with exports from before and after a real change. Check the result against the edit before you rely on it, and please [report](https://github.com/brbrown25/aaf-viewer/issues) what it gets wrong.
