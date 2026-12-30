# Project Tooling Setup

Instructions and knowledge for project tooling.

## General

Use babashka for project automation.

`psi` is a coding agent.  Config is in `.psi`.  git ignore
`.psi/metrics.edn` and `.psi/project.local.edn`.

Use the `.pre-commit` framework for commit hooks.

Add a `link-lint` task that uses the `lychee` command line tool to check
links in documents.  Use the lychee task from hugoduncan/bb-task-lib on
github, registered as `link-lint`.  `bb link-lint [path ...]`.  By default
it checks relative links and heading anchors, but not web links.

Add a `link-lint` gate for commits.

## Code Projects

### GitHub Actions

Use `bb act` to test GitHub Actions workflows locally as you develop them.
Install [act](https://github.com/nektos/act) separately.  In `bb.edn`, pin
`io.github.hugoduncan/bb-task-lib` to a revision that includes the
[act task](https://github.com/hugoduncan/bb-task-lib#local-github-actions).
Add this entry to the `:tasks` map:

```clojure
act
{:doc      "Run GitHub Actions locally"
 :requires ([hugoduncan.bb-task-lib.act :as act])
 :task     (act/run)}
```

Run `bb act push -l` to list jobs for the `push` event without a container
runtime.  With Docker or Podman running, use `bb act push -j <job-id>` to
run a job and its dependencies.  See the [act skill](skills/act/SKILL.md)
for runtime setup and how to run `act` directly in projects without the task.

## Clojure Projects

Prefer a `polylith` project layout,

Add a `code-lint` task that uses the `clj-kondo` command line tool to lint the project.
Run clj-kondo's import to get linting rules for dependencies.  git commit `.clj-kondo/imports`.
git ignore `.clj-kondo/.cache`

Add a `code-format` task that uses the `cljfmt` command line tool to
format clojure source and edn files.
`bb code-format [check|fix]`.

Install the `outdated` task from hugoduncan/bb-task-lib on github, to report
or upgrade outdated dependencies.  `bb outdated [--upgrade]`.

Add `code-lint` and `code-format` gates for commits.

Most clojure projects are published on [clojars](https://clojars.org/).

### Shared clj-kondo standards

Use `:config-paths` to keep shared rules separate from project rules.

1. Copy the directory `clj-kondo/clj-standards` from the `clj-coding-standard`
   repository to `.clj-kondo/clj-standards` in the project.  It contains the
   rules and the hooks that some rules need.
2. In `.clj-kondo/config.edn`, add `"clj-standards"` to the `:config-paths`
   vector.  Keep any existing paths and local rules.
3. Commit the directory and the file.

For example, this `.clj-kondo/config.edn` loads the shared rules and
changes missing docstrings from warnings to errors:

```clojure
{:config-paths ["clj-standards"]
 :linters {:missing-docstring {:level :error}}}
```

To use the shared rules without overrides, omit the `:linters` entry.

### Releases for Clojure libraries

Use the [shared Clojars release process](release/README.md) for source-only
libraries. Configure the project, keep its CI checks, and use
`clojure -T:build prepare` to make a local release commit. The manual
GitHub Actions workflow defaults to preview and publishes only on request.

### API documentation for Clojure libraries

In `bb.edn`, pin `io.github.hugoduncan/bb-task-lib` to a revision that
includes the [api-docs task](https://github.com/hugoduncan/bb-task-lib#markdown-api-reference).
Add this entry to the `:tasks` map:

```clojure
api-docs
{:requires ([hugoduncan.bb-task-lib.api-docs :as api-docs])
 :task     (api-docs/run)}
```

Run `bb api-docs` to generate `doc/API.md` from docstrings using Quickdoc
and the Clojure CLI.  Commit the generated file and link to it from the
library's README.

Run `bb api-docs --check` in CI to fail the build if the reference is
missing or out of date.  The check never writes to the file.

## Writing Projects

Use `vale`.  Copy the selected vale rules into the project, as vale
updates the rules with new releases and can thus cause regressions on
vale updates.

Add a `style-lint` task that uses the `vale` command line tool to check
prose.  Use the vale task from hugoduncan/bb-task-lib on github,
registered as `style-lint`.  `bb style-lint [path ...]`.

Add a `style-lint` gate for commits.
