# Read a file

Until the app is ready, you can print the contents of an AAF file as text. You need Git, and an internet connection for the first build. Gradle downloads Java 25 if you do not have it.

```bash
git clone https://github.com/brbrown25/aaf-viewer.git
cd aaf-viewer
./gradlew -q :core:dump --args="samples/opentimelineio/multitrack.aaf"
```

On Windows, use `gradlew.bat` in place of `./gradlew`.

Each object is shown with its properties, and the objects it owns are indented below it. The output is long, so you may want to send it to a file by adding `> project.txt`.

## Limits

- Only the usual binary form of AAF is read. AAF stored as XML or inside MXF is not.
- Media inside the file is listed with its size, but is not played. A single piece of media larger than 2 GB cannot be read, though the rest of the file opens as normal.
- The samples used for testing are from 2002 to 2009, or were made with the AAF SDK. Files from current applications should work but are not tested yet. If one does not, please [report it](https://github.com/brbrown25/aaf-viewer/issues).
