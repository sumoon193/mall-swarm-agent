"""Restart RabbitMQ and verify middleware recovery after it is healthy."""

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


def run_fault_injection(*, runner: Runner = subprocess.run) -> int:
    for action in ("stop", "start"):
        return_code = _run(runner, (*COMPOSE, action, "rabbitmq"))
        if return_code != 0:
            return return_code

    wait_code = _run(
        runner,
        (*COMPOSE, "up", "-d", "--wait", "--wait-timeout", "120", "rabbitmq"),
    )
    if wait_code != 0:
        return wait_code

    return _run(
        runner,
        (
            sys.executable,
            "scripts/mall-swarm/live_smoke.py",
            "--component",
            "middleware",
        ),
    )


def main() -> int:
    return run_fault_injection()


if __name__ == "__main__":
    raise SystemExit(main())
