# Print a file as text

You can also print the contents of an AAF file as text, for example to compare two files. You need Git, and an internet connection for the first build. Gradle downloads Java 25 if you do not have it.

```bash
git clone https://github.com/brbrown25/aaf-viewer.git
cd aaf-viewer
./gradlew -q :core:dump --args="samples/opentimelineio/multitrack.aaf"
```

On Windows, use `gradlew.bat` in place of `./gradlew`.

Each object is shown with its properties, and the objects it owns are indented below it. The output is long, so you may want to send it to a file by adding `> project.txt`.

## Limits

- Only the usual binary form of AAF is read. AAF stored as XML or inside MXF is not.
- Media inside the file is listed with its size. The app [plays uncompressed sound](tour.md#hear-the-sound), but not pictures. A single piece of media larger than 2 GB cannot be read, though the rest of the file opens as normal.
- It has been tried with exports from Media Composer, Pro Tools, Premiere Pro and DaVinci Resolve, up to versions from 2023. If a file does not open, please [report it](https://github.com/brbrown25/aaf-viewer/issues).
