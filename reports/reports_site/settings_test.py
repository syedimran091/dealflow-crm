"""Test settings: SQLite, Django creates the pipeline tables, dev tokens accepted."""

from reports_site.settings import *  # noqa: F403

DATABASES = {"default": {"ENGINE": "django.db.backends.sqlite3", "NAME": ":memory:"}}
PIPELINE_TABLES_MANAGED = True
REPORTS_AUTH_MODE = "dev"
