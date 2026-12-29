# Install

!!! note "This is an alpha"
    The current version is a pre-release for trying out. Please [report anything that goes wrong](https://github.com/brbrown25/aaf-viewer/issues).

Download the file for your computer from the [releases page](https://github.com/brbrown25/aaf-viewer/releases). You do not need to install Java.

| Computer | Installer | Portable |
| --- | --- | --- |
| Mac with Apple silicon | `macos-arm64.dmg` | `macos-arm64.zip` |
| Mac with an Intel processor | `macos-x64.dmg` | `macos-x64.zip` |
| Windows | `windows-x64.msi` | `windows-x64.zip` |
| Linux | `linux-x64.deb` or `.rpm` | `linux-x64.tar.gz` |
| Linux on ARM | `linux-arm64.deb` or `.rpm` | `linux-arm64.tar.gz` |

The `.deb` needs Ubuntu 24.04 or Debian 13, or later. On older versions, use the portable file.

## Computer labs

Use the portable file where students cannot install software. Unpack it anywhere, such as a shared drive or a USB stick, and open **AAF Viewer** inside it. The Windows installer needs no administrator either: it installs for the current user only.

## The first time you open it

The app is not signed with a paid developer certificate yet, so the system warns you once.

- **macOS:** try to open the app and close the warning. Then go to **System Settings > Privacy & Security** and click **Open Anyway**.
- **Windows:** click **More info**, then **Run anyway**.

To check a download first, compare it with `checksums.txt` on the same page, or run `gh attestation verify <file> --repo brbrown25/aaf-viewer`.

## Run it from the source code

You need Git, and an internet connection for the first build. Gradle downloads Java 25 if you do not have it.

```bash
git clone https://github.com/brbrown25/aaf-viewer.git
cd aaf-viewer
./gradlew :app:run
```

On Windows, use `gradlew.bat` in place of `./gradlew`.
