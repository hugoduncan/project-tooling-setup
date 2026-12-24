---
name: clojure-dep-versions
description: Find the latest version of a Clojure library. Use when adding or upgrading a library in deps.edn, bb.edn or project.clj, or whenever you are about to write a Clojure library version number.
---

# Clojure Dependency Versions

Look versions up. Do not write a version number from memory, as it is
likely to be out of date.

To get the latest stable version of a library, from Clojars, Maven Central
or git:

```sh
clojure -X:deps find-versions :lib org.clojure/clojure :n :all 2>/dev/null \
  | grep -viE 'alpha|beta|rc|snapshot|-m[0-9]' | tail -n 1
# {:mvn/version "1.12.8"}
```

Use the full `group/artifact` name, and pin the exact coordinates it prints.

If it prints nothing, rerun without the `grep`. Output then means that the
library only has pre-releases. Still no output means that the library was not
found, so check the name.
