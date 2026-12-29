# Sample files

The tests read every file here, and compare the objects in all but one with the output of the AAF SDK's `InfoDumper`.

| Folder | What it holds | License |
| --- | --- | --- |
| `opentimelineio` | Sequences exported from Media Composer and Premiere Pro. They were made for testing by the contributors to [OpenTimelineIO's AAF adapter](https://github.com/OpenTimelineIO/otio-aaf-adapter) and are copied unchanged from its commit `47886982`. The app comes with `multitrack.aaf` as its sample project. | [Apache License 2.0](opentimelineio/LICENSE.txt) |
| `aaf-sdk/original` | Test files from the repository of [the AAF SDK](https://github.com/brbrown25/aaf). | [AAF SDK Public Source License](aaf-sdk/LEGAL/AAFSDKPSL.TXT) |
| `aaf-sdk/generated` | Files written by the SDK's example programs. | As above |

`generated/Incomplete.aaf` is broken on purpose. The program that was writing it failed part way, which makes it a good test of a damaged file.

## Samples that are not published

Git ignores `local`, `aaf-sdk/converted` and one file in `aaf-sdk/original`, because it is not clear that they may be shared. The tests use them if you have them, and skip what needs them if you do not. Put AAF files of your own in `local` to have the tests read those too.

## Adding a sample

1. Make sure you may publish the file, and that it has no names or paths in it that should stay private.
2. Put it in a folder that says where it came from, and add a line here with its source and license.
3. Save the output of the SDK's `InfoDumper` as `core/src/test/resources/infodumper/<name>.txt.gz`.
4. Run `make check`.
