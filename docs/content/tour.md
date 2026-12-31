# A tour of the app

Click **Open the sample project** on the first screen. It is a short test sequence exported from Avid Media Composer, with three layers of video, markers and sound. It comes from the [OpenTimelineIO](https://github.com/OpenTimelineIO/otio-aaf-adapter) project. The app only reads files, so nothing you do can damage one.

The app is light or dark, whichever your computer is set to.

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

## Fold the tracks

Tracks are grouped by what they carry: markers, picture, sound, timecode and everything else. Picture and sound start open. Click the arrow next to a track or a group to fold it into a thin strip, or to open it again. The strip keeps the colours, so you can still see where the clips are. Fold the sound to study the picture edit, or the other way round.

![Every track folded into a strip](images/collapsed-tracks.png)

**Collapse tracks** folds every track in the open groups, and **Expand tracks** opens them again. **Collapse all** closes the blocks instead. When you select something in another tab, its track opens by itself.

Click the name of a track to see what AAF stores about it.

## See volume, pan and fades

![Pan as a dashed line, and fades as slopes](images/levels.png)

Lines over the blocks show the levels that the file carries. Open an effect to see the fades inside it.

- **Volume** is a solid line. It goes up to +12 dB at the top, and down to silence at the bottom.
- **Pan** is a dashed line. The top is left, and the bottom is right.
- **Fades** are slopes on the transitions. Where one clip fades into the next, the slopes cross.

Hold the pointer over a block to read the values at that moment. Click a line or a point to see where the file stores it. **Levels** in the tool bar switches the lines off.

Applications store levels in different ways, and some leave them out. The app draws only what it knows the meaning of. When a file gives the length of a fade but a shape that the app does not know, the slope is straight and the hint says so.

## Hear the sound

![Waveforms on the clips, and a line that shows what is playing](images/waveforms.png)

An AAF file can include its sound, or only say where the sound is. When the sound is included, its clips show a **waveform**. Select a clip and click **Play**, or press ++p++, to hear just the part that the clip uses. **Waveforms** in the tool bar hides the shapes.

The panel on the right says which kind of sound a clip has:

- **Included sound** is inside the AAF file. The app plays uncompressed WAV, AIFF and plain samples. For other kinds it says why it cannot play them.
- **Linked sound** is in another file. The app says so, and never opens that file.

In many files a clip is inside an effect, such as a pan. Open the effect to see its waveform. The app plays the sound as it was recorded, without the volume, pan and fades of the sequence. It cannot read a single piece of media over 2 GB.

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
| Move around a diagram | Drag, or scroll | Arrow keys |
| Move between blocks | Click | Arrow keys |
| Open or close a block | Arrow or double-click | ++enter++ or ++space++ |
| Play or stop a clip | **Play** | ++p++ |
| Fold or open a track | Arrow next to its name | ++shift+left++ and ++shift+right++ |
| Move between tracks | Click the name | ++shift+up++ and ++shift+down++ |
| Switch views | Tabs | ++ctrl+1++ to ++ctrl+5++ |

The app lists all of its shortcuts under **Help > Keyboard Shortcuts**, or press ++ctrl+slash++ (++cmd+slash++ on a Mac).

To see what changed between two versions of a sequence, [compare them](compare.md).

## The connections

![The sample project as mobs that refer to each other](images/connections.png)

The **Connections** tab shows the same project as boxes and lines. Each box is a mob, and each line leads from something that is used to where it comes from. From left to right you see the sequence, its master clips, the media files, and what those were made from. A number such as ×5 says how often it is used.

- **Open a box** with its arrow, or double-click it, to see the objects inside. Inside, a line with a diamond means that one object owns the other. **Open all** opens everything in the selected box.
- **Whole file** adds the mobs that the selected one does not use.
- **Definitions** adds the data kinds, effects and codecs that the visible objects point at, with dashed lines.
- A box with a dashed edge is a source that was not saved in the file. An application that opens the AAF has to find it some other way.

The notes that applications add to almost every object (`TaggedValue` and `KLVData`) are left out here. The metadata shows them.

## The metadata

![The same file as a tree of objects](images/metadata.png)

The **Metadata** tab shows the file as it is stored: objects, their properties, and the objects inside those. It opens at whatever you selected on the timeline. Double-click a reference to go to the object it points at, and use the search box to find any name or value.

## The class model

![The classes that the sample project uses](images/classes.png)

AAF describes its data in classes, as an object-oriented programming language does, and every file carries that description with it. The **Class model** tab draws it. A hollow arrow points at the class that is extended: a `SourceClip` is a kind of `Segment`, which is a kind of `Component`.

Double-click a class to see only what it is linked to. This is `MobSlot`, the class for a track. A `Mob` owns many of them, each one owns a `Segment`, and there are two kinds:

![MobSlot and the classes around it](images/classes-around.png)

In a list of properties, `[0..1]` marks one that can be left out. The list at the top also offers every class that the file describes, including those it has no objects of. Those are grey.

## The check

The **Check** tab looks for mistakes in the file, and for things that often go wrong when it is handed over. [Check a file before handing it over](check.md) explains every check.
