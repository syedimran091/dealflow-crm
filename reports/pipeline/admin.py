from django.contrib import admin

from pipeline.models import Deal, DealEvent


class DealEventInline(admin.TabularInline):
    model = DealEvent
    extra = 0
    can_delete = False
    readonly_fields = ("from_stage", "to_stage", "actor_uid", "occurred_at")


@admin.register(Deal)
class DealAdmin(admin.ModelAdmin):
    """Read-only: the Spring API is the only writer, so the stage rules can't be bypassed here."""

    list_display = ("company", "title", "stage", "amount_inr", "owner_uid", "updated_at")
    list_filter = ("stage",)
    search_fields = ("company", "title", "owner_uid")
    inlines = [DealEventInline]

    def has_add_permission(self, request):
        return False

    def has_change_permission(self, request, obj=None):
        return False

    def has_delete_permission(self, request, obj=None):
        return False
