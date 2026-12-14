"""Read-only views of the tables the Spring API owns (see crm-api V1__init.sql)."""

from django.conf import settings
from django.db import models

STAGES = [(s, s.title()) for s in ("LEAD", "QUALIFIED", "PROPOSAL", "WON", "LOST")]


class Deal(models.Model):
    title = models.CharField(max_length=200)
    company = models.CharField(max_length=200)
    amount_inr = models.DecimalField(max_digits=14, decimal_places=2)
    stage = models.CharField(max_length=16, choices=STAGES)
    owner_uid = models.CharField(max_length=128)
    updated_at = models.DateTimeField()
    version = models.BigIntegerField(default=0)

    class Meta:
        db_table = "deals"
        managed = settings.PIPELINE_TABLES_MANAGED
        ordering = ["-updated_at"]

    def __str__(self) -> str:
        return f"{self.company}: {self.title} ({self.stage})"


class DealEvent(models.Model):
    deal = models.ForeignKey(Deal, on_delete=models.DO_NOTHING, related_name="events", db_column="deal_id")
    # NULL for the creation event; the Spring schema stores NULL, not "", so mirror it
    from_stage = models.CharField(max_length=16, choices=STAGES, null=True)  # noqa: DJ001
    to_stage = models.CharField(max_length=16, choices=STAGES)
    actor_uid = models.CharField(max_length=128)
    occurred_at = models.DateTimeField()

    class Meta:
        db_table = "deal_events"
        managed = settings.PIPELINE_TABLES_MANAGED
        ordering = ["occurred_at"]

    def __str__(self) -> str:
        return f"{self.deal_id}: {self.from_stage or '-'} -> {self.to_stage}"
