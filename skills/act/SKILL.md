---
name: act
description: Run GitHub Actions workflows or jobs locally with nektos/act.
---

# act

Use Docker or Podman (unofficial). For Podman, start the service if needed
and set `DOCKER_HOST`:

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

Append `-j <job-id>` to run only that job and its dependencies.
