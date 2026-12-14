from rest_framework.decorators import api_view
from rest_framework.exceptions import ValidationError
from rest_framework.response import Response

from pipeline import reports


@api_view(["GET"])
def summary(request):
    try:
        days = int(request.query_params.get("days", 90))
    except ValueError as e:
        raise ValidationError({"days": "must be an integer"}) from e
    if not 1 <= days <= 730:
        raise ValidationError({"days": "must be between 1 and 730"})
    return Response(
        {
            "funnel": reports.funnel(),
            "win_rate": reports.win_rate(days),
            "days_in_stage": reports.days_in_stage(),
            "leaderboard": reports.leaderboard(),
            "requested_by": request.user.uid,
        }
    )
