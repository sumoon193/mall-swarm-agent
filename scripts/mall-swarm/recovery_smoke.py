"""Restart the Compose stack and verify bounded recovery convergence."""

from __future__ import annotations

import subprocess
import sys
from collections.abc import Callable, Sequence

COMPOSE = (
    "docker",
    "compose",
    "-f",
    "deploy/compose.integration.yml",
    "--profile",
    "apps",
)
Runner = Callable[..., subprocess.CompletedProcess[bytes]]


def _run(runner: Runner, command: Sequence[str]) -> int:
    return runner(list(command), check=False).returncode


def run_recovery(*, runner: Runner = subprocess.run) -> int:
    restart_code = _run(runner, (*COMPOSE, "restart"))
    if restart_code != 0:
        return restart_code

    convergence_code = 1
    for _ in range(2):
        convergence_code = _run(runner, (*COMPOSE, "up", "-d", "--wait"))
        if convergence_code == 0:
            break
    if convergence_code != 0:
        return convergence_code

    return _run(
        runner,
        (
            sys.executable,
            "scripts/mall-swarm/live_smoke.py",
            "--component",
            "full-stack",
        ),
    )


def main() -> int:
    return run_recovery()


if __name__ == "__main__":
    raise SystemExit(main())
