"""The numbers a sales lead actually asks for on Monday morning.

All computed in the database with the ORM (no Python loops over every deal), so
it stays fast as the tables grow.
"""

from datetime import timedelta
from decimal import Decimal

from django.db.models import Avg, Count, DurationField, ExpressionWrapper, F, OuterRef, Q, Subquery, Sum
from django.db.models.functions import Coalesce
from django.utils import timezone

from pipeline.models import Deal, DealEvent

FUNNEL = ["LEAD", "QUALIFIED", "PROPOSAL", "WON"]


def funnel() -> list[dict]:
    """How many deals ever reached each stage, and conversion from the stage before."""
    reached = dict(
        DealEvent.objects.filter(to_stage__in=FUNNEL)
        .values("to_stage")
        .annotate(n=Count("deal", distinct=True))
        .values_list("to_stage", "n")
    )
    out, prev = [], None
    for stage in FUNNEL:
        n = reached.get(stage, 0)
        out.append({"stage": stage, "deals": n, "conversion_from_previous": round(n / prev, 3) if prev else None})
        prev = n or None
    return out


def win_rate(days: int = 90) -> dict:
    since = timezone.now() - timedelta(days=days)
    closed = Deal.objects.filter(stage__in=["WON", "LOST"], updated_at__gte=since)
    agg = closed.aggregate(
        won=Count("id", filter=Q(stage="WON")),
        lost=Count("id", filter=Q(stage="LOST")),
        won_inr=Coalesce(Sum("amount_inr", filter=Q(stage="WON")), Decimal(0)),
    )
    total = agg["won"] + agg["lost"]
    return {**agg, "days": days, "win_rate": round(agg["won"] / total, 3) if total else None}


def days_in_stage() -> list[dict]:
    """Average time a deal sits in each stage before the next move."""
    next_move = DealEvent.objects.filter(deal=OuterRef("deal"), occurred_at__gt=OuterRef("occurred_at")).order_by(
        "occurred_at"
    )
    rows = (
        DealEvent.objects.annotate(left_at=Subquery(next_move.values("occurred_at")[:1]))
        .filter(left_at__isnull=False, to_stage__in=FUNNEL[:-1])
        .annotate(spent=ExpressionWrapper(F("left_at") - F("occurred_at"), output_field=DurationField()))
        .values("to_stage")
        .annotate(avg=Avg("spent"), n=Count("id"))
    )
    by_stage = {r["to_stage"]: r for r in rows}
    return [
        {
            "stage": s,
            "avg_days": round(by_stage[s]["avg"].total_seconds() / 86400, 2) if s in by_stage else None,
            "moves": by_stage.get(s, {}).get("n", 0),
        }
        for s in FUNNEL[:-1]
    ]


def leaderboard(limit: int = 10) -> list[dict]:
    rows = (
        Deal.objects.filter(stage="WON")
        .values("owner_uid")
        .annotate(won=Count("id"), won_inr=Sum("amount_inr"))
        .order_by("-won_inr")[:limit]
    )
    return list(rows)
