from datetime import timedelta
from decimal import Decimal

import pytest
from django.utils import timezone
from rest_framework.test import APIClient

from pipeline.models import Deal, DealEvent

pytestmark = pytest.mark.django_db


def make_deal(path: list[str], owner="priya", amount=10000, days_per_stage=2):
    """Create a deal that walked through `path`, spending `days_per_stage` in each."""
    start = timezone.now() - timedelta(days=days_per_stage * len(path))
    d = Deal.objects.create(
        title="t", company="c", amount_inr=Decimal(amount), stage=path[-1], owner_uid=owner, updated_at=timezone.now()
    )
    prev = None
    for i, stage in enumerate(path):
        DealEvent.objects.create(
            deal=d,
            from_stage=prev,
            to_stage=stage,
            actor_uid=owner,
            occurred_at=start + timedelta(days=days_per_stage * i),
        )
        prev = stage
    return d


@pytest.fixture
def data():
    make_deal(["LEAD", "QUALIFIED", "PROPOSAL", "WON"], owner="priya", amount=50000, days_per_stage=3)
    make_deal(["LEAD", "QUALIFIED", "PROPOSAL", "WON"], owner="arjun", amount=20000, days_per_stage=1)
    make_deal(["LEAD", "QUALIFIED", "LOST"], owner="arjun", amount=8000)
    make_deal(["LEAD"], owner="priya", amount=5000)


def client(uid="lead"):
    c = APIClient()
    c.credentials(HTTP_AUTHORIZATION=f"Bearer dev:{uid}")
    return c


def test_requires_token():
    assert APIClient().get("/api/reports/summary").status_code == 401
    bad = APIClient()
    bad.credentials(HTTP_AUTHORIZATION="Bearer nope")
    assert bad.get("/api/reports/summary").status_code == 401


def test_funnel_and_conversion(data):
    body = client().get("/api/reports/summary").json()
    funnel = {r["stage"]: r for r in body["funnel"]}
    assert [funnel[s]["deals"] for s in ("LEAD", "QUALIFIED", "PROPOSAL", "WON")] == [4, 3, 2, 2]
    assert funnel["QUALIFIED"]["conversion_from_previous"] == 0.75
    assert funnel["WON"]["conversion_from_previous"] == 1.0
    assert body["requested_by"] == "lead"


def test_win_rate_and_leaderboard(data):
    body = client().get("/api/reports/summary?days=30").json()
    wr = body["win_rate"]
    assert (wr["won"], wr["lost"], wr["win_rate"]) == (2, 1, 0.667)
    assert Decimal(wr["won_inr"]) == Decimal("70000")
    assert [r["owner_uid"] for r in body["leaderboard"]] == ["priya", "arjun"]


def test_days_in_stage_is_averaged_across_deals(data):
    rows = {r["stage"]: r for r in client().get("/api/reports/summary").json()["days_in_stage"]}
    # PROPOSAL: priya 3 days, arjun 1 day -> 2.0
    assert rows["PROPOSAL"]["avg_days"] == pytest.approx(2.0, abs=0.01)
    assert rows["PROPOSAL"]["moves"] == 2


def test_days_param_validation():
    assert client().get("/api/reports/summary?days=abc").status_code == 400
    assert client().get("/api/reports/summary?days=9999").status_code == 400


def test_admin_is_read_only(admin_client, data):
    assert admin_client.get("/admin/pipeline/deal/").status_code == 200
    assert admin_client.get("/admin/pipeline/deal/add/").status_code == 403
