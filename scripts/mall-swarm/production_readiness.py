"""Fail-closed production evidence validation for Mall-Swarm."""

from __future__ import annotations

import argparse
import json
import re
from collections.abc import Iterable, Mapping
from dataclasses import asdict, dataclass
from datetime import datetime
from pathlib import Path, PurePosixPath

OFFLINE_GATES = ("source", "build", "offline-tests")
INTEGRATION_GATES = ("full-stack", "gateway", "middleware", "security")
DEPLOYMENT_GATES = (
    "business-e2e", "evaluation", "load", "fault-injection", "recovery",
    "rollback", "cold-start", "alipay",
)
PRODUCTION_GATES = ("public-deployment", "stability")
REQUIRED_GATES = (*OFFLINE_GATES, *INTEGRATION_GATES, *DEPLOYMENT_GATES, *PRODUCTION_GATES)
EXPECTED_EXIT_CODES = {"passed": 0, "failed": 1, "blocked": 2}
REQUIRED_FIELDS = ("gate", "status", "commit_sha", "command", "exit_code", "timestamp", "dataset_version", "raw_result")


class EvidenceError(ValueError):
    """Raised when evidence is incomplete, inconsistent, or untraceable."""


@dataclass(frozen=True)
class ReadinessResult:
    status: str
    missing_gates: tuple[str, ...]
    failed_gates: tuple[str, ...]
    blocked_gates: tuple[str, ...]
    exit_code: int


def gate_commands() -> dict[str, str]:
    return {
        "source": "git diff --check",
        "build": "mvn -B -ntp -DskipTests package && npm run type-check && npm run tsc && npm run build-only && npm run build:h5",
        "offline-tests": "python -m pytest -q && node --test --test-isolation=none tests/frontend/*.test.mjs",
        "full-stack": "python scripts/mall-swarm/live_smoke.py --component full-stack",
        "gateway": "python scripts/mall-swarm/live_smoke.py --component gateway",
        "middleware": "python scripts/mall-swarm/live_smoke.py --component middleware",
        "security": "python scripts/mall-swarm/live_smoke.py --component security",
        "business-e2e": "python scripts/mall-swarm/live_smoke.py --component agent-e2e",
        "evaluation": "python -m pytest tests/mall_swarm -q",
        "load": "python scripts/mall-swarm/http_probe.py --env-var MALL_GATEWAY_BASE_URL --path /actuator/health --samples 100",
        "fault-injection": "docker compose -f deploy/compose.integration.yml --profile apps stop rabbitmq && docker compose -f deploy/compose.integration.yml --profile apps start rabbitmq && python scripts/mall-swarm/live_smoke.py --component middleware",
        "recovery": "docker compose -f deploy/compose.integration.yml --profile apps restart && python scripts/mall-swarm/live_smoke.py --component full-stack",
        "rollback": "manual: run the approved previous-image rollback drill and attach its raw result",
        "cold-start": "docker compose -f deploy/compose.integration.yml --profile apps down --remove-orphans && docker compose -f deploy/compose.integration.yml --profile apps up -d --wait && python scripts/mall-swarm/live_smoke.py --component full-stack",
        "alipay": "manual: run the authorized Alipay sandbox/merchant refund smoke and attach its raw result",
        "public-deployment": "python scripts/mall-swarm/http_probe.py --env-var MALL_PUBLIC_BASE_URL --path /actuator/health --samples 1",
        "stability": "python scripts/mall-swarm/http_probe.py --env-var MALL_PUBLIC_BASE_URL --path /actuator/health --samples 30",
    }


def _text(item: Mapping[str, object], field: str) -> str:
    value = item.get(field)
    if not isinstance(value, str) or not value.strip():
        raise EvidenceError(f"evidence field {field} must be non-empty")
    return value.strip()


def _validate_item(item: Mapping[str, object]) -> tuple[str, str, str]:
    for field in REQUIRED_FIELDS:
        if field not in item:
            raise EvidenceError(f"evidence missing field: {field}")
    gate = _text(item, "gate")
    if gate not in REQUIRED_GATES:
        raise EvidenceError(f"unsupported gate: {gate}")
    status = _text(item, "status")
    if status not in EXPECTED_EXIT_CODES:
        raise EvidenceError(f"unsupported evidence status: {status}")
    if item["exit_code"] != EXPECTED_EXIT_CODES[status]:
        raise EvidenceError(f"exit_code does not match status for gate {gate}")
    commit_sha = _text(item, "commit_sha")
    if re.fullmatch(r"[0-9a-f]{40}", commit_sha) is None:
        raise EvidenceError(f"invalid commit_sha for gate {gate}")
    _text(item, "command")
    _text(item, "dataset_version")
    timestamp = _text(item, "timestamp")
    try:
        parsed = datetime.fromisoformat(timestamp)
    except ValueError as exc:
        raise EvidenceError(f"invalid timestamp for gate {gate}") from exc
    if parsed.tzinfo is None:
        raise EvidenceError(f"timestamp must include timezone for gate {gate}")
    raw_result = _text(item, "raw_result").replace("\\", "/")
    result_path = PurePosixPath(raw_result)
    if result_path.is_absolute() or ".." in result_path.parts:
        raise EvidenceError(f"raw_result must be repository-relative for gate {gate}")
    return gate, status, commit_sha


def evaluate_evidence(evidence: Iterable[Mapping[str, object]], expected_commit: str) -> ReadinessResult:
    if re.fullmatch(r"[0-9a-f]{40}", expected_commit) is None:
        raise EvidenceError("expected commit must be a 40-character lowercase SHA")
    statuses: dict[str, str] = {}
    commits: set[str] = set()
    for item in evidence:
        gate, status, commit_sha = _validate_item(item)
        if gate in statuses:
            raise EvidenceError(f"duplicate evidence gate: {gate}")
        statuses[gate] = status
        commits.add(commit_sha)
    if len(commits) > 1:
        raise EvidenceError("evidence contains multiple commits")
    if commits and commits != {expected_commit}:
        raise EvidenceError("evidence does not match expected commit")
    missing = tuple(gate for gate in REQUIRED_GATES if gate not in statuses)
    failed = tuple(gate for gate in REQUIRED_GATES if statuses.get(gate) == "failed")
    blocked = tuple(gate for gate in REQUIRED_GATES if statuses.get(gate) == "blocked")
    status = "prototype"
    for candidate, required in (("offline-verified", OFFLINE_GATES), ("integration-verified", INTEGRATION_GATES), ("deployment-ready", DEPLOYMENT_GATES), ("production-verified", PRODUCTION_GATES)):
        if not all(statuses.get(gate) == "passed" for gate in required):
            break
        status = candidate
    exit_code = 1 if failed else 2 if missing or blocked else 0
    return ReadinessResult(status, missing, failed, blocked, exit_code)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--describe", action="store_true")
    parser.add_argument("--evidence", type=Path)
    parser.add_argument("--expected-commit")
    args = parser.parse_args(argv)
    if args.describe:
        print(json.dumps(gate_commands(), indent=2, ensure_ascii=False))
        return 0
    if args.evidence is None or args.expected_commit is None:
        parser.error("--evidence and --expected-commit are required unless --describe is used")
    try:
        payload = json.loads(args.evidence.read_text(encoding="utf-8"))
        if not isinstance(payload, list):
            raise EvidenceError("evidence document must be a JSON array")
        result = evaluate_evidence(payload, args.expected_commit)
    except (OSError, json.JSONDecodeError, EvidenceError) as exc:
        parser.exit(2, f"blocked: {exc}\n")
    print(json.dumps(asdict(result), indent=2, ensure_ascii=False))
    return result.exit_code


if __name__ == "__main__":
    raise SystemExit(main())
