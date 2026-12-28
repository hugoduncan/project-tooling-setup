---
name: act
description: Run GitHub Actions workflows or jobs locally with nektos/act.
---

# act

With Docker running, use [act](https://github.com/nektos/act) from the
repository root. Choose an event from the workflow’s `on` triggers.

```sh
act push -l                           # List jobs for push
act push -W .github/workflows/ci.yml  # Run one workflow
```

Append `-j <job-id>` to run only that job and its dependencies.
