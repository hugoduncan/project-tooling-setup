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

## Writing Projects

Use `vale`.  Copy the selected vale rules into the project, as vale
updates the rules with new releases and can thus cause regressions on
vale updates.

Add a `style-lint` task that uses the `vale` command line tool to check
prose.  Use the vale task from hugoduncan/bb-task-lib on github,
registered as `style-lint`.  `bb style-lint [path ...]`.

Add a `style-lint` gate for commits.
