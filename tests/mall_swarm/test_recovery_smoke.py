from __future__ import annotations

import importlib.util
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "mall-swarm" / "recovery_smoke.py"


def load_module():
    spec = importlib.util.spec_from_file_location("mall_swarm_recovery_smoke", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    spec.loader.exec_module(module)
    return module


def completed(returncode: int) -> mock.Mock:
    result = mock.Mock()
    result.returncode = returncode
    return result


def test_recovery_retries_compose_convergence_once() -> None:
    recovery = load_module()
    runner = mock.Mock(
        side_effect=[completed(0), completed(1), completed(0), completed(0)]
    )

    assert recovery.run_recovery(runner=runner) == 0

    assert runner.call_count == 4
    assert runner.call_args_list[1].args[0][-3:] == ["up", "-d", "--wait"]
    assert runner.call_args_list[2].args[0][-3:] == ["up", "-d", "--wait"]
    assert runner.call_args_list[3].args[0][-2:] == ["--component", "full-stack"]


def test_recovery_stops_when_both_compose_attempts_fail() -> None:
    recovery = load_module()
    runner = mock.Mock(
        side_effect=[completed(0), completed(1), completed(7)]
    )

    assert recovery.run_recovery(runner=runner) == 7
    assert runner.call_count == 3
