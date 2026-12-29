# A tour of the app

Click **Open the sample project** on the first screen. It is a short test sequence exported from Avid Media Composer, with three layers of video, markers and sound. It comes from the [OpenTimelineIO](https://github.com/OpenTimelineIO/otio-aaf-adapter) project. The app only reads files, so nothing you do can damage one.

## The timeline

![The sample project on the timeline](images/timeline.png)

The left side lists every [mob](inside-an-aaf.md#mobs) in the file, starting with the sequences. The middle shows the selected one in time. The right side explains whatever you click and lists its properties.

| Colour | Meaning |
| --- | --- |
| Blue | Picture clip |
| Green | Sound clip |
| Purple | Effect |
| Yellow | Transition |
| Teal | A source that a clip comes from |
| Grey | Timecode, layers, and "Layer below", where a layer lets the one under it show |

## Open a block

Click the arrow on a block, or double-click it, to see what it is made of. If the block is too narrow to read, the view zooms in.

![A clip opened to show where it came from](images/expanded-clip.png)

A **clip** opens into the chain of sources behind it. Here the clip leads to a master clip, then to the media file that Avid made, and at last to the file that was imported. Material from a tape ends at the tape and its timecode instead. That chain is how another application finds the same material again.

An **effect** opens into the pieces it works on. A **stack of layers** opens into its video tracks.

## Get around

| To do this | Mouse or trackpad | Keyboard |
| --- | --- | --- |
| Zoom | Pinch, or scroll with ++ctrl++ (++cmd++ on a Mac) | ++plus++ and ++minus++ |
| Show everything | **Fit** | ++ctrl+0++ (++cmd+0++) |
| Move between blocks | Click | Arrow keys |
| Open or close a block | Arrow or double-click | ++enter++ |
| Switch views | Tabs | ++ctrl+1++ and ++ctrl+2++ |

## The metadata

![The same file as a tree of objects](images/metadata.png)

The **Metadata** tab shows the file as it is stored: objects, their properties, and the objects inside those. It opens at whatever you selected on the timeline. Double-click a reference to go to the object it points at, and use the search box to find any name or value.
