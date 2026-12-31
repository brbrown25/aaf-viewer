# Contributing to aaf-viewer

## Before you start

- **Found a bug?** Open a [bug report](https://github.com/brbrown25/aaf-viewer/issues/new?template=bug_report.yml).
- **Want a feature?** Open a [feature request](https://github.com/brbrown25/aaf-viewer/issues/new?template=feature_request.yml) and describe the problem before the solution.
- **Found a vulnerability?** Do not open an issue. Follow [SECURITY.md](SECURITY.md).
- **Planning a change?** Every change is linked to an issue. If there is none, open one first, and wait for a response on anything non-trivial.

AI tools are welcome; unreviewed AI output is not. The rules are in [AI_POLICY.md](AI_POLICY.md).

## Building and testing

```bash
make check    # tests, Checkstyle, SpotBugs, Spotless and the coverage gate
make format   # fix formatting
make run      # open the app
make package  # build the app with its own Java inside
```

- Cover behaviour changes with tests. A bug fix starts with a test that fails without the fix.
- `make check` requires at least 80% line coverage of `core`.
- Tests read the real files in [`samples`](samples/README.md), which also explains how to add one.
- Tests of the window draw it in memory, and save screenshots in `app/build/screenshots`. Run `make screenshots` before every pull request that changes the app, and commit the images that changed.
- Do not copy code from the AAF SDK or its viewer. They have other licenses.

## Documentation

If a change alters what people see, update `docs/content` in the same pull request.

```bash
make docs-serve   # live preview at http://127.0.0.1:8000
make docs         # strict build, the same check CI runs
```

## Commits and pull requests

- Commits follow [Conventional Commits](https://www.conventionalcommits.org/) with a scope, and reference the issue: `feat(core): read weak references. #12`.
- Use the body to say why. The diff already shows what changed.
- Pull requests are rebase-merged, so each commit lands on `main` as written.
- A pull request needs a passing `ci-ok` check and one approving review.

By contributing, you agree that your contributions are licensed under the [Apache License 2.0](LICENSE).

## Releases (maintainers)

- **Alpha:** on the [Alpha release](https://github.com/brbrown25/aaf-viewer/actions/workflows/alpha.yml) page, click **Run workflow**, or run `gh workflow run alpha.yml`. It tags what is on `main` as the next alpha, builds every installer and publishes a pre-release. If a build fails, use **Re-run failed jobs** on that run.
- **Full release:** merge the release pull request that release-please keeps open.
