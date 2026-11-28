from __future__ import annotations

from typing import Optional

from fastapi import Depends, Header, HTTPException

from .models import Patient
from .state import Store, check_token, get_store


def store_dep() -> Store:
    return get_store()


def current_patient(
    authorization: Optional[str] = Header(default=None),
    x_session_token: Optional[str] = Header(default=None),
    store: Store = Depends(store_dep),
) -> Patient:
    """Session token issued by /api/auth/verify or /api/auth/demo-login (HMAC-signed, stateless).

    Sent as ``X-Session-Token: <token>`` (the apps do this) or as ``Authorization: Bearer <token>``. The first form exists because a
    reverse proxy may protect the whole site with HTTP Basic auth, which owns the ``Authorization`` header; a Basic ``Authorization``
    header that reaches this code is simply ignored."""
    token = (x_session_token or "").strip()
    if not token and authorization and authorization.lower().startswith("bearer "):
        token = authorization[7:].strip()
    if not token:
        raise HTTPException(401, "Missing session token", headers={"WWW-Authenticate": "Bearer"})
    pid = check_token(token)
    if pid is None:
        raise HTTPException(401, "Invalid token", headers={"WWW-Authenticate": "Bearer"})
    try:
        return store.patient(pid)
    except KeyError:
        raise HTTPException(401, "Unknown user")
