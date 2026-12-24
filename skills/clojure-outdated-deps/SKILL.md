---
name: clojure-outdated-deps
description: Report or upgrade all the outdated dependencies in a Clojure project. Use when asked which dependencies are out of date, or to upgrade a project's dependencies. Not for looking up the version of a single library.
---

# Outdated Clojure Dependencies

Run [antq](https://github.com/liquidz/antq) from the project root to report
outdated dependencies:

```sh
clojure -Sdeps '{:aliases {:antq {:replace-paths [] :replace-deps {com.github.liquidz/antq {:mvn/version "RELEASE"}}}}}' \
  -M:antq -m antq.core
```

Keep `:replace-deps`. It isolates antq from the project's own dependencies, so
one that cannot be resolved shows as `Failed to fetch` instead of stopping the
report.

It exits with 1 when anything is outdated, which is not an error. The report
links to changelogs.

`"RELEASE"` is fine for a one-off tool run like this. Do not use it in
committed files, as it makes builds unreproducible.

## Upgrading

Only upgrade when asked to. Add `--upgrade --force` to the command to upgrade
every outdated dependency in place, without prompting. Check the changelogs
for breaking changes, and run the tests afterwards.
