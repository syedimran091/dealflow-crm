from django.contrib import admin
from django.http import JsonResponse
from django.urls import path

from pipeline import views

urlpatterns = [
    path("admin/", admin.site.urls),
    path("api/reports/summary", views.summary),
    path("healthz", lambda r: JsonResponse({"ok": True})),
]
