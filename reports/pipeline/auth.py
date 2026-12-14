"""DRF authentication with Firebase ID tokens, the same tokens the web app sends
to the Spring API. `dev` mode accepts "dev:<uid>" for local work and tests."""

from dataclasses import dataclass
from functools import lru_cache

from django.conf import settings
from rest_framework import authentication, exceptions


@dataclass(frozen=True)
class FirebaseUser:
    uid: str
    is_authenticated: bool = True


@lru_cache
def _firebase_app():
    import firebase_admin

    return firebase_admin.initialize_app()  # uses GOOGLE_APPLICATION_CREDENTIALS


def verify(token: str) -> str | None:
    if settings.REPORTS_AUTH_MODE == "dev":
        return token[4:] if token.startswith("dev:") and len(token) > 4 else None
    from firebase_admin import auth

    try:
        return auth.verify_id_token(token, app=_firebase_app(), check_revoked=True)["uid"]
    except Exception:
        return None


class FirebaseAuthentication(authentication.BaseAuthentication):
    def authenticate(self, request):
        header = authentication.get_authorization_header(request).decode()
        if not header.lower().startswith("bearer "):
            return None  # -> 401 via IsAuthenticated
        uid = verify(header[7:].strip())
        if not uid:
            raise exceptions.AuthenticationFailed("Invalid or expired token")
        return FirebaseUser(uid), None

    def authenticate_header(self, request):
        return "Bearer"
