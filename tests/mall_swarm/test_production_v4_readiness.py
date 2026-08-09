from __future__ import annotations

import importlib.util
import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "mall-swarm" / "production_readiness.py"
spec = importlib.util.spec_from_file_location("mall_swarm_production_readiness", SCRIPT)
module = importlib.util.module_from_spec(spec)
assert spec.loader is not None
sys.modules[spec.name] = module
spec.loader.exec_module(module)


CURRENT_COMMIT = "d224b15eb7b1cc1300af464addeb3cabaa0d73c3"


def _passed(gate: str, commit: str = CURRENT_COMMIT) -> dict[str, object]:
    return {
        "gate": gate,
        "status": "passed",
        "commit_sha": commit,
        "command": f"verify {gate}",
        "exit_code": 0,
        "timestamp": "2026-08-08T12:00:00+08:00",
        "dataset_version": "mall-production-v4-test",
        "raw_result": f"reports/production-v4/{gate}.json",
    }


def test_required_gates_cover_strict_production_verification() -> None:
    assert module.REQUIRED_GATES == (
        "source", "build", "offline-tests", "full-stack", "gateway",
        "middleware", "security", "business-e2e", "evaluation", "load",
        "fault-injection", "recovery", "rollback", "cold-start", "alipay",
        "public-deployment", "stability",
    )


def test_blocked_alipay_never_reaches_production_verified() -> None:
    evidence = [_passed(gate) for gate in module.REQUIRED_GATES]
    item = next(row for row in evidence if row["gate"] == "alipay")
    item["status"] = "blocked"
    item["exit_code"] = 2

    result = module.evaluate_evidence(evidence, CURRENT_COMMIT)

    assert result.status == "integration-verified"
    assert result.blocked_gates == ("alipay",)
    assert result.exit_code == 2


def test_mixed_commit_evidence_fails_closed() -> None:
    evidence = [_passed(gate) for gate in module.REQUIRED_GATES]
    evidence[-1]["commit_sha"] = "b" * 40

    with pytest.raises(module.EvidenceError, match="multiple commits"):
        module.evaluate_evidence(evidence, CURRENT_COMMIT)


def test_all_gates_pass_at_expected_commit() -> None:
    result = module.evaluate_evidence([_passed(gate) for gate in module.REQUIRED_GATES], CURRENT_COMMIT)

    assert result.status == "production-verified"
    assert result.exit_code == 0


def test_gate_commands_keep_live_sources_distinct() -> None:
    commands = module.gate_commands()

    assert set(commands) == set(module.REQUIRED_GATES)
    assert "--component full-stack" in commands["full-stack"]
    assert commands["fault-injection"] == (
        "python scripts/mall-swarm/fault_injection_smoke.py"
    )
    assert commands["recovery"] == "python scripts/mall-swarm/recovery_smoke.py"
    assert "--component middleware" in commands["middleware"]
    assert commands["alipay"].startswith("manual:")
    assert "Alipay" in commands["alipay"]
    assert "audit fix --force" not in " ".join(commands.values())
