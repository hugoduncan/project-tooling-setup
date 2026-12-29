# Release a Clojure library to Clojars and GitHub

Use this for a source-only library with one `deps.edn`, `src/` and `LICENSE`
at the repository root. It combines the release processes from `closed-record`
and `value-type`. The project owns its CI checks and metadata. The shared
[build tool](src/hugoduncan/release/build.clj) prepares the release and builds
one JAR and POM. The [reusable workflow](../.github/workflows/clojars.yml)
publishes those same files. No project `build.clj` or release namespace is needed.

## Set up a project

1. Copy [release.edn](examples/release.edn) to the project root. Set the
   qualified library symbol, exact GitHub `owner/repo`, description, license
   name and URL, and default branch. `:branch` defaults to `"master"` and
   `:series` to `"0.1"`. The version is `major.minor.N`, where `N` is
   `git rev-list --count HEAD`, including merges. Use full Git history for
   every build and never rewrite published history.
2. Merge the two aliases from [deps.edn](examples/deps.edn) into the project's
   `:aliases`. Keep them out of runtime `:deps`. Ignore `/.cpcache/` and
   `/target/` in Git. Builds delete `target/`.
3. Make the project's `.github/workflows/ci.yml` callable by adding
   `workflow_call:` under `on:`. CI must check the caller's SHA, run all
   required gates with `contents: read` and no deployment secrets, and use
   `fetch-depth: 0` for jobs that compute versions. Keep project-specific
   runners, JVM provisioning, tests and artifact checks here.
4. Copy [release.yml](examples/release.yml) to `.github/workflows/release.yml`.
   Keep the branch guard, CI dependency and serialization in the caller.
   The examples assume the tooling is hosted at `hugoduncan/project-tooling-setup`.
   Adjust both references to the actual host and replace `REPLACE_WITH_FULL_SHA`
   in **both** files with the same reviewed 40-character tooling commit. GitHub
   Actions must be allowed to use that repository's workflows and the CLI must
   be able to fetch its Git dependency.

To try it **before hosting**, replace the entire `{:git/sha ... :deps/root ...}`
map with `{:local/root "/absolute/path/to/this/checkout/release"}`. This works
for local commands only. Alternatively, vendor `release/` in the consumer,
use `{:local/root "release"}`, copy `clojars.yml` into `.github/workflows/`
and set the release job's `uses:` to `./.github/workflows/clojars.yml`.

### Optional README coordinates

Omit `:readme` for changelog-only preparation (`closed-record`). For
`value-type` add `:readme {:jvm-opts ["--enable-preview"]}` to `release.edn`;
use `:readme {}` for coordinates without JVM options. Include both pairs
exactly once in `README.md`:

```markdown
<!-- release-status:start -->
No release yet.
<!-- release-status:end -->

<!-- release-install:start -->
No coordinates yet.
<!-- release-install:end -->
```

Preparation replaces only the region bodies. It describes prepared coordinates,
not a successful publication. Validate the generated text before pushing.

When migrating either original project, keep `:branch "master"` and
`:series "0.1"`. Retain project-specific JAR consumer tests and replace
references to the old release CLI and tests of its private helpers. In
`value-type`, move the release-only JVM matrix and other checks into the
callable CI workflow **before** switching the release job; its ordinary CI
alone is not equivalent.

## Prepare and inspect

Use Java 21, the Clojure CLI and Git from the project root. Commit the code
and nonempty notes under the first level-two heading in `CHANGELOG.md`:

```markdown
# Changelog

## [Unreleased]

- Describe the change here.
```

Use LF line endings. Other level-two headings must be unique dated releases
like `## [0.1.42] - 2026-01-31`, with a real date, positive count, no leading
zeros and nonempty bodies. Earlier series are allowed. Validation covers the
whole document, including heading-like lines inside code fences.

Start on the clean default branch. Do not edit concurrently.

```sh
clojure -T:build prepare
git show HEAD
git rev-list --count HEAD
git status --short
```

Preparation stamps the notes with the UTC date and next count, leaves an empty
Unreleased section, and makes one local `Release vVERSION` commit. It checks
the resulting history, changed paths, document contents and clean status.
It never tags, pushes or publishes. If it fails, inspect the worktree, index
and HEAD; changes are not rolled back.

To inspect locally without making a commit, including before preparation:

```sh
d=$(mktemp -d)
clojure -T:build notes :preview true :notes-file "\"$d/notes.md\"" :github-output "\"$d/outputs\""
cat "$d/outputs" "$d/notes.md"
clojure -T:build jar
```

Notes come from **committed HEAD**, not local edits. Only preview may use
nonempty Unreleased notes when the current version has no dated section.
A local build is not a substitute for CI.

## Preview and publish

Push the inspected commit separately when authorized. Do not add commits or
squash the preparation commit: that can change the version. With an authenticated
GitHub CLI, substitute the project's default branch for `main`:

```sh
git push origin main
gh workflow run release.yml --ref main -f dry-run=true
gh run list --workflow release.yml --limit 5
```

Preview is the default. It runs CI and builds without Clojars credentials or
publication writes. Inspect the run summary: SHA, version, tag, notes source
and `Preparation required: false`. Check the default branch still points at
that SHA. Each dispatch selects its own SHA; if it changed, prepare and
preview again.

For publication, configure repository Actions secrets `CLOJARS_USERNAME` and
`CLOJARS_PASSWORD` (a deploy token for the coordinate). Allow the release job's
GitHub token to push tags and create Releases. Only an authorized maintainer
should run the following **write** command:

```sh
gh workflow run release.yml --ref main -f dry-run=false
```

Publication repeats CI, requires matching dated notes, checks credentials,
pushes `vVERSION` without force, runs `clojure -T:build:deploy deploy` and
creates a GitHub Release with the verified tag, notes and exact deployed JAR
and POM. Do not invoke `deploy` directly: it writes to Clojars without the
workflow gates. Inspect the tag SHA, Clojars files and GitHub assets afterwards.

Publication is not atomic. If any step fails, preserve the run URL and logs,
inspect both services and reconcile any partial writes before retrying. There
is no automatic rollback or resume. Never force a tag or overwrite assets.

## Maintaining the tool

Run `bb test-release` from the tooling repository. Tests use temporary Git
repositories, real hooks, the example aliases and the Clojure CLI. Deployment
uses a local `file:` repository and dummy credentials, not Clojars.

The code, tests and workflow adapt EPL-2.0 sources from `closed-record`
(`226c09e5`) and `value-type` (`6c167e78`); see [LICENSE](LICENSE).
