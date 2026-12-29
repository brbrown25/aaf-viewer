# What is inside an AAF file

An AAF file is a set of objects that refer to each other. Three ideas explain most of it.

## Mobs

A **mob** is anything with an identity of its own. There are three kinds:

| Kind | What it is | In an editing application |
| --- | --- | --- |
| Composition mob | An edited timeline | A sequence |
| Master mob | A piece of material, ready to be edited | A clip in a bin |
| Source mob | Where the material came from | A media file, a tape or a film roll |

Every mob has an identifier that is unique in the world, so two applications can agree that they mean the same clip.

## Slots and segments

A mob has **slots**, which are its tracks. Each slot holds a **segment**, and the segment says what plays:

- a **source clip** plays part of another mob
- a **filler** is a gap
- a **transition** joins its two neighbours, as in a dissolve
- an **operation group** is an effect, with the segments it works on inside it
- a **sequence** plays other segments one after another

Lengths and positions are counted in **edit units**. A slot's edit rate says how many there are in a second: 25 for PAL picture, 48000 for sound at 48 kHz.

## The chain back to the source

A source clip does not hold media. It names a mob, a slot in that mob, and a start position. Following those names leads from the timeline back to the original:

```text
Composition mob  →  Master mob  →  Source mob (file)  →  Source mob (tape)
the sequence        the clip       the media file        the original recording
```

This chain is why the format matters. A sound editor can start from a cut and find the original recording, with its full length and timecode, even though the picture editor used only two seconds of it.

## The dictionary

Every AAF file also describes its own classes and data types. An application can add properties that others have never heard of, and they can still be read. Avid uses this for details of its own, such as the colour of a marker.
