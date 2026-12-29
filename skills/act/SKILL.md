---
name: act
description: Run GitHub Actions workflows or jobs locally with nektos/act.
---

# act

From the repository root, prefer `bb act` when the repository provides the
bb-task-lib task. Install [act](https://github.com/nektos/act) separately.
Choose an event from the workflow’s `on` triggers:

```sh
bb act push -l                           # List jobs without a container runtime
bb act push -W .github/workflows/ci.yml  # Run one workflow
```

For workflow execution, use a regular Git clone rather than a linked
worktree. The task can discover a running Docker or Podman endpoint when
`DOCKER_HOST` is unset.

## Running act directly

If the repository does not provide the task, use `act` directly with Docker
or Podman (unofficial). For Podman, start the service if needed and set
`DOCKER_HOST`:

```sh
# macOS
podman machine start
export DOCKER_HOST="unix://$(podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}')"
```

```sh
# Linux (rootless, systemd)
systemctl --user start podman.socket
export DOCKER_HOST="unix://$XDG_RUNTIME_DIR/podman/podman.sock"
```

Run [act](https://github.com/nektos/act) from the repository root.
Choose an event from the workflow’s `on` triggers.

```sh
act push -l                           # List jobs for push
act push -W .github/workflows/ci.yml  # Run one workflow
```

With either command, append `-j <job-id>` to run only that job and its dependencies.
