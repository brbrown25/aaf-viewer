# aaf-viewer

[![CI](https://github.com/brbrown25/aaf-viewer/actions/workflows/ci.yml/badge.svg)](https://github.com/brbrown25/aaf-viewer/actions/workflows/ci.yml)
[![Docs](https://img.shields.io/badge/docs-GitHub%20Pages-blue)](https://brbrown25.github.io/aaf-viewer/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

See what is inside an AAF file, without the editing application that made it.

AAF (Advanced Authoring Format) carries a project from one application to another, such as a cut from Media Composer to a mix in Pro Tools. This project is for teaching film and sound students what the format holds and why it matters.

**Status: early development.** The part that reads AAF files works. The app itself is next, so there is nothing to install yet.

| Part | State |
| --- | --- |
| Reading AAF files | Done |
| Timeline and metadata views, installers | Next |
| Connection and class model diagrams | Planned |
| Teaching material | Planned |

## Try the reader

You need Git, and an internet connection for the first build. Gradle downloads Java 25 if you do not have it.

```bash
git clone https://github.com/brbrown25/aaf-viewer.git
cd aaf-viewer
./gradlew -q :core:dump --args="samples/opentimelineio/multitrack.aaf"
```

This prints everything in a real project: its timelines, clips, effects and sources.

## How it works

The reader is written in Java and does not use the AAF SDK. Every AAF file describes its own classes and data types, and the reader decodes the file from that description, so it also understands properties that vendors add. The tests compare it with the SDK's own `InfoDumper` on every file in [`samples`](samples/README.md).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). AAF files from current applications are especially welcome.

## License

[Apache License 2.0](LICENSE). The files in `samples/aaf-sdk` have their own license; see [NOTICE](NOTICE).
