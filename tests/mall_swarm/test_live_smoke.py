import importlib.util
import os
import unittest
from pathlib import Path
from unittest import mock

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "mall-swarm" / "live_smoke.py"


def load_smoke_module():
    spec = importlib.util.spec_from_file_location("mall_swarm_live_smoke", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    spec.loader.exec_module(module)
    return module


class LiveSmokeContractTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.smoke = load_smoke_module()

    def test_health_is_blocked_when_service_urls_are_missing(self):
        with mock.patch.dict(
            os.environ,
            {"MALL_PORTAL_BASE_URL": "", "MALL_AGENT_BASE_URL": ""},
            clear=False,
        ):
            self.assertEqual(2, self.smoke.main(["--component", "health"]))

    def test_security_is_blocked_without_test_account(self):
        with mock.patch.dict(
            os.environ,
            {"MALL_TEST_USERNAME": "", "MALL_TEST_PASSWORD": ""},
            clear=False,
        ):
            self.assertEqual(2, self.smoke.main(["--component", "security"]))

    def test_health_passes_only_after_both_real_http_probes_succeed(self):
        with mock.patch.dict(
            os.environ,
            {
                "MALL_PORTAL_BASE_URL": "http://portal.test",
                "MALL_AGENT_BASE_URL": "http://agent.test",
            },
            clear=False,
        ), mock.patch.object(
            self.smoke, "http_status", side_effect=[200, 200]
        ) as probe:
            self.assertEqual(0, self.smoke.main(["--component", "health"]))
            self.assertEqual(2, probe.call_count)

    def test_order_fixture_row_uses_mysql_batch_column_separator(self):
        self.assertEqual(
            (12, "MALL-ORDER-12", "1.00"),
            self.smoke.parse_order_row("12\tMALL-ORDER-12\t1.00"),
        )

    def test_full_stack_requires_health_and_nacos_registration_for_all_services(self):
        registrations = {"doms": list(self.smoke.FULL_STACK_SERVICES)}
        with mock.patch.object(
            self.smoke, "http_status", return_value=200
        ) as health, mock.patch.object(
            self.smoke, "http_json", return_value=registrations
        ):
            self.assertEqual(0, self.smoke.main(["--component", "full-stack"]))
            self.assertEqual(len(self.smoke.FULL_STACK_SERVICES), health.call_count)

    def test_full_stack_fails_when_nacos_registration_is_missing(self):
        registrations = {
            "doms": [
                name
                for name in self.smoke.FULL_STACK_SERVICES
                if name != "mall-gateway"
            ]
        }
        with mock.patch.object(
            self.smoke, "http_status", return_value=200
        ), mock.patch.object(self.smoke, "http_json", return_value=registrations):
            self.assertEqual(1, self.smoke.main(["--component", "full-stack"]))

    def test_gateway_routes_login_identity_and_agent_security(self):
        with mock.patch.dict(
            os.environ,
            {
                "MALL_GATEWAY_BASE_URL": "http://gateway.test",
                "MALL_TEST_USERNAME": "member",
                "MALL_TEST_PASSWORD": "password",
            },
            clear=False,
        ), mock.patch.object(
            self.smoke,
            "http_json",
            side_effect=[
                {"data": {"token": "token-value", "tokenHead": "Bearer "}},
                {"data": {"id": 12}},
            ],
        ) as routed_json, mock.patch.object(
            self.smoke, "http_status", return_value=401
        ) as routed_status:
            self.assertEqual(0, self.smoke.main(["--component", "gateway"]))
            self.assertTrue(
                routed_json.call_args_list[0].args[0].startswith(
                    "http://gateway.test/mall-portal/sso/login?"
                )
            )
            self.assertEqual(
                "http://gateway.test/mall-agent/api/after-sale/proposals",
                routed_status.call_args.args[0],
            )

    def test_minio_roundtrip_uses_current_compose_network_by_default(self):
        with mock.patch.dict(os.environ, {}, clear=True), mock.patch.object(
            self.smoke, "http_status", return_value=200
        ), mock.patch.object(
            self.smoke,
            "docker",
            side_effect=["", "mall-minio-roundtrip", ""],
        ) as docker:
            self.smoke.minio_roundtrip()

        self.assertEqual("deploy_default", docker.call_args_list[0].args[0][3])

    def test_mysql_query_uses_current_compose_container_by_default(self):
        with mock.patch.dict(os.environ, {}, clear=True), mock.patch.object(
            self.smoke, "docker", return_value="1"
        ) as docker:
            self.smoke.mysql_query("SELECT 1")

        self.assertEqual("deploy-mysql-1", docker.call_args.args[0][1])

    def test_middleware_uses_current_compose_containers_by_default(self):
        with mock.patch.dict(os.environ, {}, clear=True), mock.patch.object(
            self.smoke, "mysql_query", return_value="1"
        ), mock.patch.object(
            self.smoke, "http_status", return_value=200
        ), mock.patch.object(
            self.smoke, "elasticsearch_roundtrip"
        ), mock.patch.object(
            self.smoke, "minio_roundtrip"
        ), mock.patch.object(
            self.smoke,
            "docker",
            side_effect=["", "verified", "", "", ""],
        ) as docker:
            self.smoke.middleware_smoke()

        containers = [call.args[0][1] for call in docker.call_args_list]
        self.assertEqual(
            [
                "deploy-redis-1",
                "deploy-redis-1",
                "deploy-redis-1",
                "deploy-rabbitmq-1",
                "deploy-mongodb-1",
            ],
            containers,
        )


if __name__ == "__main__":
    unittest.main()
