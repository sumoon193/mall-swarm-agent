import importlib.util
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "mall-swarm" / "http_probe.py"


def load_module():
    spec = importlib.util.spec_from_file_location("mall_swarm_http_probe", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    assert spec.loader is not None
    spec.loader.exec_module(module)
    return module


def test_missing_url_is_blocked(monkeypatch) -> None:
    monkeypatch.delenv("MALL_PUBLIC_BASE_URL", raising=False)
    probe = load_module()
    assert probe.main(["--env-var", "MALL_PUBLIC_BASE_URL"]) == 2


def test_percentiles_are_nearest_rank() -> None:
    assert load_module().percentile([10.0, 20.0, 30.0, 40.0], 95) == 40.0
