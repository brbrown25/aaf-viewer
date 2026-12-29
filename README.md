# aaf-viewer

[![CI](https://github.com/brbrown25/aaf-viewer/actions/workflows/ci.yml/badge.svg)](https://github.com/brbrown25/aaf-viewer/actions/workflows/ci.yml)
[![Docs](https://img.shields.io/badge/docs-GitHub%20Pages-blue)](https://brbrown25.github.io/aaf-viewer/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)

See what is inside an AAF file, without the editing application that made it.

AAF (Advanced Authoring Format) carries a project from one application to another, such as a cut from Media Composer to a mix in Pro Tools. This project is for teaching film and sound students what the format holds and why it matters.

![The timeline view](docs/content/images/expanded-clip.png)

- **Timeline:** see a sequence as tracks of blocks, and open any block to see its effects, layers and sources, back to the tape.
- **Connections:** follow the references from a sequence, through its clips, to the files and tapes.
- **Metadata:** browse and search every object and property in the file.
- **Class model:** see which kinds of object the format has, and how they fit together.
- **Explanations:** click anything to read what it is for.

**Status: alpha.** You can [download it](https://github.com/brbrown25/aaf-viewer/releases) and try it. Teaching material comes next.

## Try it

You need Git, and an internet connection for the first build. Gradle downloads Java 25 if you do not have it.

```bash
git clone https://github.com/brbrown25/aaf-viewer.git
cd aaf-viewer
./gradlew :app:run
```

Then click **Open the sample project**. The [tour](https://brbrown25.github.io/aaf-viewer/tour/) shows what to look at.

## How it works

The app is written in Java with JavaFX. Its reader does not use the AAF SDK. Every AAF file describes its own classes and data types, and the reader decodes the file from that description, so it also understands properties that vendors add. The tests compare it with the SDK's own `InfoDumper` on every file in [`samples`](samples/README.md).

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). AAF files from current applications are especially welcome.

## License

[Apache License 2.0](LICENSE). The files in `samples/aaf-sdk` have their own license; see [NOTICE](NOTICE).
