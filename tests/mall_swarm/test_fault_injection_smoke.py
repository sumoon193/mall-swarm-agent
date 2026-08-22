from __future__ import annotations

import importlib.util
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "mall-swarm" / "fault_injection_smoke.py"


def load_module():
    spec = importlib.util.spec_from_file_location(
        "mall_swarm_fault_injection_smoke", SCRIPT
    )
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    spec.loader.exec_module(module)
    return module


def completed(returncode: int) -> mock.Mock:
    result = mock.Mock()
    result.returncode = returncode
    return result


def test_fault_injection_waits_for_rabbitmq_before_smoke() -> None:
    fault = load_module()
    runner = mock.Mock(
        side_effect=[completed(0), completed(0), completed(0), completed(0)]
    )

    assert fault.run_fault_injection(runner=runner) == 0

    assert runner.call_args_list[0].args[0][-2:] == ["stop", "rabbitmq"]
    assert runner.call_args_list[1].args[0][-2:] == ["start", "rabbitmq"]
    assert runner.call_args_list[2].args[0][-5:] == [
        "-d",
        "--wait",
        "--wait-timeout",
        "120",
        "rabbitmq",
    ]
    assert runner.call_args_list[3].args[0][-2:] == ["--component", "middleware"]


def test_fault_injection_propagates_start_failure() -> None:
    fault = load_module()
    runner = mock.Mock(side_effect=[completed(0), completed(9)])

    assert fault.run_fault_injection(runner=runner) == 9
    assert runner.call_count == 2
