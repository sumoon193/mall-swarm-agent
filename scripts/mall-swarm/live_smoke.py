from __future__ import annotations

import argparse
import json
import os
import subprocess
import tempfile
import time
import uuid
from collections.abc import Callable
from pathlib import Path
from urllib import error, parse, request

PASSED = 0
FAILED = 1
BLOCKED = 2

FULL_STACK_SERVICES: dict[str, tuple[str, str]] = {
    "mall-admin": ("MALL_ADMIN_BASE_URL", "http://127.0.0.1:18080"),
    "mall-search": ("MALL_SEARCH_BASE_URL", "http://127.0.0.1:18081"),
    "mall-demo": ("MALL_DEMO_BASE_URL", "http://127.0.0.1:18082"),
    "mall-portal": ("MALL_PORTAL_BASE_URL", "http://127.0.0.1:18085"),
    "mall-agent": ("MALL_AGENT_BASE_URL", "http://127.0.0.1:18088"),
    "mall-monitor": ("MALL_MONITOR_BASE_URL", "http://127.0.0.1:18101"),
    "mall-gateway": ("MALL_GATEWAY_BASE_URL", "http://127.0.0.1:18201"),
    "mall-auth": ("MALL_AUTH_BASE_URL", "http://127.0.0.1:18401"),
}


class BlockedError(RuntimeError):
    pass


class SmokeFailure(RuntimeError):
    pass


def required_env(*names: str) -> list[str]:
    values = [os.environ.get(name, "").strip() for name in names]
    missing = [name for name, value in zip(names, values) if not value]
    if missing:
        raise BlockedError("set " + ", ".join(missing))
    return values


def http_status(
    url: str,
    *,
    method: str = "GET",
    body: dict | None = None,
    headers: dict[str, str] | None = None,
    timeout: float = 15,
) -> int:
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = request.Request(url, data=data, headers=headers or {}, method=method)
    if body is not None:
        req.add_header("Content-Type", "application/json; charset=utf-8")
    try:
        with request.urlopen(req, timeout=timeout) as response:
            response.read()
            return response.status
    except error.HTTPError as exc:
        exc.read()
        return exc.code
    except (error.URLError, TimeoutError, OSError) as exc:
        raise BlockedError(f"service unavailable ({exc.__class__.__name__})") from exc


def http_json(
    url: str,
    *,
    method: str = "GET",
    body: dict | None = None,
    headers: dict[str, str] | None = None,
    timeout: float = 15,
) -> dict:
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = request.Request(url, data=data, headers=headers or {}, method=method)
    if body is not None:
        req.add_header("Content-Type", "application/json; charset=utf-8")
    try:
        with request.urlopen(req, timeout=timeout) as response:
            payload = response.read()
            if response.status < 200 or response.status >= 300:
                raise SmokeFailure(f"HTTP {response.status}")
            return json.loads(payload.decode("utf-8")) if payload else {}
    except error.HTTPError as exc:
        exc.read()
        raise SmokeFailure(f"HTTP {exc.code}") from exc
    except (error.URLError, TimeoutError, OSError) as exc:
        raise BlockedError(f"service unavailable ({exc.__class__.__name__})") from exc


def docker(args: list[str], *, timeout: float = 60) -> str:
    try:
        completed = subprocess.run(
            ["docker", *args],
            check=False,
            capture_output=True,
            text=True,
            timeout=timeout,
        )
    except FileNotFoundError as exc:
        raise BlockedError("Docker CLI is unavailable") from exc
    except subprocess.TimeoutExpired as exc:
        raise SmokeFailure("Docker command timed out") from exc
    if completed.returncode != 0:
        detail = (completed.stderr or completed.stdout).strip().splitlines()
        message = detail[-1] if detail else "Docker command failed"
        raise SmokeFailure(message)
    return completed.stdout.strip()


def mysql_query(sql: str) -> str:
    container = os.environ.get(
        "MALL_MYSQL_CONTAINER", "mall-agent-integration-mysql-1"
    )
    username = os.environ.get("MALL_DEV_MYSQL_USERNAME", "mall")
    password = os.environ.get("MALL_DEV_MYSQL_PASSWORD", "mall_local_only")
    return docker(
        [
            "exec",
            container,
            "mysql",
            f"-u{username}",
            f"-p{password}",
            "-N",
            "-B",
            "-e",
            sql,
        ]
    )


def sql_quote(value: str) -> str:
    if "\x00" in value:
        raise SmokeFailure("invalid SQL fixture value")
    return "'" + value.replace("'", "''") + "'"


def parse_order_row(row: str) -> tuple[int, str, str]:
    parts = row.split("\t")
    if len(parts) != 3:
        raise SmokeFailure("unexpected MySQL order fixture row")
    return int(parts[0]), parts[1], parts[2]


def login() -> tuple[dict[str, str], int]:
    username, password = required_env("MALL_TEST_USERNAME", "MALL_TEST_PASSWORD")
    portal, _ = required_env("MALL_PORTAL_BASE_URL", "MALL_AGENT_BASE_URL")
    query = parse.urlencode({"username": username, "password": password})
    payload = http_json(f"{portal.rstrip('/')}/sso/login?{query}", method="POST")
    data = payload.get("data") or {}
    token = str(data.get("token") or "")
    token_head = str(data.get("tokenHead") or "")
    if not token:
        raise SmokeFailure("test member login failed")
    headers = {"Authorization": token_head + token}
    member = http_json(f"{portal.rstrip('/')}/sso/info", headers=headers)
    member_id = int((member.get("data") or {}).get("id") or 0)
    if member_id <= 0:
        raise SmokeFailure("test member identity is unavailable")
    return headers, member_id


def health_smoke() -> str:
    portal, agent = required_env("MALL_PORTAL_BASE_URL", "MALL_AGENT_BASE_URL")
    for name, base in (("portal", portal), ("agent", agent)):
        status = http_status(f"{base.rstrip('/')}/actuator/health")
        if status != 200:
            raise SmokeFailure(f"{name} health returned HTTP {status}")
    return "Portal and Agent health"


def full_stack_smoke() -> str:
    for service, (env_name, default_url) in FULL_STACK_SERVICES.items():
        base = os.environ.get(env_name, default_url).strip()
        status = http_status(f"{base.rstrip('/')}/actuator/health")
        if status != 200:
            raise SmokeFailure(f"{service} health returned HTTP {status}")

    nacos = os.environ.get("MALL_NACOS_URL", "http://127.0.0.1:8850")
    query = parse.urlencode({"pageNo": 1, "pageSize": 100})
    payload = http_json(f"{nacos.rstrip('/')}/nacos/v1/ns/service/list?{query}")
    registered = {
        str(name).split("@@")[-1]
        for name in payload.get("doms", [])
        if str(name).strip()
    }
    registered.update(
        str(service.get("name", "")).split("@@")[-1]
        for service in payload.get("serviceList", [])
        if isinstance(service, dict) and service.get("name")
    )
    missing = sorted(set(FULL_STACK_SERVICES) - registered)
    if missing:
        raise SmokeFailure("Nacos registrations missing: " + ", ".join(missing))
    return "8 Spring services healthy and registered in Nacos"


def gateway_smoke() -> str:
    username, password = required_env("MALL_TEST_USERNAME", "MALL_TEST_PASSWORD")
    gateway = os.environ.get(
        "MALL_GATEWAY_BASE_URL", "http://127.0.0.1:18201"
    ).rstrip("/")
    query = parse.urlencode({"username": username, "password": password})
    login_payload = http_json(
        f"{gateway}/mall-portal/sso/login?{query}", method="POST"
    )
    login_data = login_payload.get("data") or {}
    token = str(login_data.get("token") or "")
    token_head = str(login_data.get("tokenHead") or "")
    if not token:
        raise SmokeFailure("gateway-routed member login failed")
    member = http_json(
        f"{gateway}/mall-portal/sso/info",
        headers={"Authorization": token_head + token},
    )
    if int((member.get("data") or {}).get("id") or 0) <= 0:
        raise SmokeFailure("gateway-routed member identity is unavailable")
    unauthenticated = http_status(
        f"{gateway}/mall-agent/api/after-sale/proposals",
        method="POST",
        body={
            "orderId": 1,
            "requestedRefundAmount": 0.01,
            "reason": "gateway authentication verification",
        },
    )
    if unauthenticated != 401:
        raise SmokeFailure(
            f"gateway agent authentication returned HTTP {unauthenticated}"
        )
    return "Portal login/info routed and Agent unauthenticated write rejected"


def elasticsearch_roundtrip() -> None:
    base = os.environ.get("MALL_ELASTICSEARCH_URL", "http://127.0.0.1:19200")
    analysis = http_json(
        f"{base.rstrip('/')}/_analyze",
        method="POST",
        body={"analyzer": "ik_max_word", "text": "售后退款订单"},
    )
    if not analysis.get("tokens"):
        raise SmokeFailure("Elasticsearch IK analyzer returned no tokens")
    index = "mall-smoke-" + uuid.uuid4().hex
    try:
        http_json(
            f"{base.rstrip('/')}/{index}",
            method="PUT",
            body={
                "mappings": {
                    "properties": {
                        "name": {"type": "text", "analyzer": "ik_max_word"}
                    }
                }
            },
        )
        http_json(
            f"{base.rstrip('/')}/{index}/_doc/1?refresh=true",
            method="PUT",
            body={"name": "售后退款订单"},
        )
        result = http_json(
            f"{base.rstrip('/')}/{index}/_search",
            method="POST",
            body={"query": {"match": {"name": "退款"}}},
        )
        if int(((result.get("hits") or {}).get("total") or {}).get("value") or 0) < 1:
            raise SmokeFailure("Elasticsearch write/query did not match")
    finally:
        http_status(f"{base.rstrip('/')}/{index}", method="DELETE")


def minio_roundtrip() -> None:
    base = os.environ.get("MALL_MINIO_URL", "http://127.0.0.1:19100")
    if http_status(f"{base.rstrip('/')}/minio/health/live") != 200:
        raise SmokeFailure("MinIO health failed")
    network = os.environ.get("MALL_DOCKER_NETWORK", "deploy_default")
    access_key = os.environ.get("MALL_DEV_MINIO_ACCESS_KEY", "mall_minio_local")
    secret_key = os.environ.get(
        "MALL_DEV_MINIO_SECRET_KEY", "mall_minio_local_only"
    )
    image = "minio/mc:RELEASE.2025-04-16T18-13-26Z"
    object_name = "smoke/" + uuid.uuid4().hex + ".txt"
    expected = "mall-minio-roundtrip"
    temp_path: Path | None = None
    try:
        with tempfile.NamedTemporaryFile(delete=False) as fixture:
            fixture.write(expected.encode("ascii"))
            temp_path = Path(fixture.name)
        mount = f"{temp_path.resolve()}:/fixture.txt:ro"
        host = f"MC_HOST_local=http://{access_key}:{secret_key}@minio:9000"
        docker(
            [
                "run",
                "--rm",
                "--network",
                network,
                "-e",
                host,
                "-v",
                mount,
                image,
                "cp",
                "/fixture.txt",
                f"local/mall/{object_name}",
            ],
            timeout=120,
        )
        actual = docker(
            [
                "run",
                "--rm",
                "--network",
                network,
                "-e",
                host,
                image,
                "cat",
                f"local/mall/{object_name}",
            ],
            timeout=120,
        )
        if actual != expected:
            raise SmokeFailure("MinIO read content mismatch")
        docker(
            [
                "run",
                "--rm",
                "--network",
                network,
                "-e",
                host,
                image,
                "rm",
                f"local/mall/{object_name}",
            ],
            timeout=120,
        )
    finally:
        if temp_path is not None:
            temp_path.unlink(missing_ok=True)


def middleware_smoke() -> str:
    mysql_query("SELECT 1;")
    redis = os.environ.get(
        "MALL_REDIS_CONTAINER", "mall-agent-integration-redis-1"
    )
    key = "mall:smoke:" + uuid.uuid4().hex
    docker(["exec", redis, "redis-cli", "SET", key, "verified"])
    if docker(["exec", redis, "redis-cli", "GET", key]) != "verified":
        raise SmokeFailure("Redis roundtrip failed")
    docker(["exec", redis, "redis-cli", "DEL", key])

    rabbit = os.environ.get(
        "MALL_RABBIT_CONTAINER", "mall-agent-integration-rabbitmq-1"
    )
    docker(["exec", rabbit, "rabbitmq-diagnostics", "-q", "ping"])

    mongo = os.environ.get(
        "MALL_MONGO_CONTAINER", "mall-agent-integration-mongodb-1"
    )
    smoke_id = "smoke-" + uuid.uuid4().hex
    mongo_script = (
        "db=db.getSiblingDB('mall_port');"
        f"db.integration_smoke.insertOne({{_id:'{smoke_id}',status:'verified'}});"
        f"if(db.integration_smoke.findOne({{_id:'{smoke_id}'}}).status!='verified')"
        "{quit(2)};"
        f"db.integration_smoke.deleteOne({{_id:'{smoke_id}'}});"
    )
    docker(["exec", mongo, "mongo", "--quiet", "--eval", mongo_script])

    nacos = os.environ.get("MALL_NACOS_URL", "http://127.0.0.1:8850")
    if http_status(f"{nacos.rstrip('/')}/nacos/v1/console/health/readiness") != 200:
        raise SmokeFailure("Nacos health failed")
    elasticsearch_roundtrip()
    minio_roundtrip()
    return "MySQL Redis MongoDB RabbitMQ Nacos Elasticsearch IK and MinIO"


def security_smoke() -> str:
    headers, member_id = login()
    _, agent = required_env("MALL_PORTAL_BASE_URL", "MALL_AGENT_BASE_URL")
    other_order = mysql_query(
        "SELECT id FROM mall.oms_order "
        f"WHERE member_id<>{member_id} AND delete_status=0 ORDER BY id LIMIT 1;"
    ).splitlines()
    if not other_order:
        raise BlockedError("another member order is required for BOLA verification")
    body = {
        "orderId": int(other_order[0]),
        "requestedRefundAmount": 0.01,
        "reason": "bola verification",
    }
    endpoint = f"{agent.rstrip('/')}/api/after-sale/proposals"
    unauthenticated = http_status(endpoint, method="POST", body=body)
    forbidden = http_status(endpoint, method="POST", body=body, headers=headers)
    if unauthenticated != 401 or forbidden != 403:
        raise SmokeFailure(
            f"security status mismatch: unauthenticated={unauthenticated}, bola={forbidden}"
        )
    return "unauthenticated=401 and BOLA=403"


def agent_e2e_smoke() -> str:
    if os.environ.get("MALL_ALLOW_REFUND_SIDE_EFFECT_TEST", "").lower() != "true":
        raise BlockedError("set MALL_ALLOW_REFUND_SIDE_EFFECT_TEST=true")
    headers, member_id = login()
    _, agent = required_env("MALL_PORTAL_BASE_URL", "MALL_AGENT_BASE_URL")
    row = mysql_query(
        "SELECT o.id,o.order_sn,o.pay_amount "
        "FROM mall.oms_order o LEFT JOIN mall.oms_order_payment p ON p.order_id=o.id "
        f"WHERE o.member_id={member_id} AND o.delete_status=0 AND o.status IN (0,1) "
        "AND p.id IS NULL AND o.pay_amount>=0.01 ORDER BY o.id LIMIT 1;"
    ).splitlines()
    if not row:
        raise BlockedError("an unpaid fixture order is required")
    order_id, order_sn, paid_amount = parse_order_row(row[0])
    trade_no = "integration-trade-" + uuid.uuid4().hex
    proposal_id = ""
    event_id = ""
    observed = ""
    try:
        mysql_query(
            "INSERT INTO mall.oms_order_payment("
            "order_id,merchant_order_no,provider,provider_trade_no,amount,status,paid_at) "
            f"VALUES ({order_id},{sql_quote(order_sn)},'ALIPAY',{sql_quote(trade_no)},"
            f"{paid_amount},'SUCCEEDED',NOW(3));"
        )
        created = http_json(
            f"{agent.rstrip('/')}/api/after-sale/proposals",
            method="POST",
            headers=headers,
            body={
                "orderId": order_id,
                "requestedRefundAmount": 0.01,
                "reason": "integration outbox verification",
            },
        )
        proposal = created.get("data") or {}
        proposal_id = str(proposal.get("proposalId") or "")
        if not proposal_id or proposal.get("status") != "DRAFT" or proposal.get("version") != 1:
            raise SmokeFailure("proposal create contract failed")
        confirmed = http_json(
            f"{agent.rstrip('/')}/api/after-sale/proposals/{proposal_id}/confirm",
            method="POST",
            headers=headers,
            body={"expectedVersion": 1},
        )
        confirmation = confirmed.get("data") or {}
        if confirmation.get("status") != "CONFIRMED" or confirmation.get("version") != 2:
            raise SmokeFailure("proposal confirmation contract failed")
        event_id = f"refund:{proposal_id}:v2"
        for _ in range(40):
            observed = mysql_query(
                "SELECT CONCAT("
                f"(SELECT status FROM mall.after_sale_proposal WHERE id={sql_quote(proposal_id)}),'|',"
                f"(SELECT status FROM mall.outbox_event WHERE id={sql_quote(event_id)}),'|',"
                f"COALESCE((SELECT status FROM mall.side_effect_ledger WHERE event_id={sql_quote(event_id)}),'MISSING'),'|',"
                f"COALESCE((SELECT status FROM mall.oms_refund_ledger WHERE idempotency_key={sql_quote(event_id)}),'MISSING'));"
            )
            parts = observed.split("|")
            terminal = {"UNKNOWN", "FAILED", "SUCCEEDED"}
            if len(parts) == 4 and parts[0] == "CONFIRMED" and parts[1] == "PUBLISHED" and parts[2] in terminal and parts[3] in terminal:
                break
            time.sleep(1)
        else:
            raise SmokeFailure(f"Outbox/refund ledgers did not converge: {observed}")
        return "proposal CONFIRMED, outbox PUBLISHED, dual refund ledgers converged"
    finally:
        if event_id:
            mysql_query(
                f"DELETE FROM mall.side_effect_ledger WHERE event_id={sql_quote(event_id)};"
                f"DELETE FROM mall.inbox_message WHERE event_id={sql_quote(event_id)};"
                f"DELETE FROM mall.oms_refund_ledger WHERE idempotency_key={sql_quote(event_id)};"
                f"DELETE FROM mall.outbox_event WHERE id={sql_quote(event_id)};"
            )
        if proposal_id:
            mysql_query(
                f"DELETE FROM mall.after_sale_proposal WHERE id={sql_quote(proposal_id)};"
            )
        mysql_query(
            "DELETE FROM mall.oms_order_payment "
            f"WHERE order_id={order_id} AND provider='ALIPAY' "
            f"AND provider_trade_no={sql_quote(trade_no)};"
        )


COMPONENTS: dict[str, Callable[[], str]] = {
    "health": health_smoke,
    "full-stack": full_stack_smoke,
    "gateway": gateway_smoke,
    "middleware": middleware_smoke,
    "security": security_smoke,
    "agent-e2e": agent_e2e_smoke,
}


def run_component(name: str) -> int:
    try:
        detail = COMPONENTS[name]()
    except BlockedError as exc:
        print(f"BLOCKED: {name}: {exc}")
        return BLOCKED
    except (SmokeFailure, ValueError, OSError, subprocess.SubprocessError) as exc:
        print(f"FAILED: {name}: {exc}")
        return FAILED
    print(f"PASSED: {name}: {detail}")
    return PASSED


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Mall-Swarm real service smoke tests")
    parser.add_argument(
        "--component",
        choices=[*COMPONENTS, "all"],
        required=True,
    )
    args = parser.parse_args(argv)
    if args.component != "all":
        return run_component(args.component)
    results = [run_component(name) for name in COMPONENTS]
    if FAILED in results:
        return FAILED
    if BLOCKED in results:
        return BLOCKED
    return PASSED


if __name__ == "__main__":
    raise SystemExit(main())
