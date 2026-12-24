# Project Tooling Setup

Instructions and knowledge for project tooling.

## General

Use babashka for project automation.

`psi` is a coding agent.  Config is in `.psi`.  git ignore
`.psi/metrics.edn` and `.psi/project.local.edn`.

Use the `.pre-commit` framework for commit hooks.

## Clojure Projects

Prefer a `polylith` project layout,

And a `lint` task that uses the `clj-kondo` command line tool to lint the project.
Run clj-kondo's import to get linting rules for dependencies.  git commit `.clj-kondo/imports`.
git ignore `.clj-kondo/.cache`

Add a `code-format` task that uses the `cljfmt` command line tool to
format clojure source and edn files.
`bb code-format [check|fix]`.

Install the `outdated` task from hugoduncan/bb-task-lib on github, to report
or upgrade outdated dependencies.  `bb outdated [--upgrade]`.

Add `lint` and `code-format` gates for commits.

Most clojure projects are published on [clojars](https://clojars.org/).

## Writing Projects

Use `vale`.  Copy the selected vale rules into the project, as vale
updates the rules with new releases and can thus cause regressions on
vale updates.  Use the vale task from hugoduncan/bb-task-lib on github.

Add a `vale` gate for commits.
