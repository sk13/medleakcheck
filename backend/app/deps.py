from __future__ import annotations

from typing import Optional

from fastapi import Depends, Header, HTTPException

from .models import Patient
from .state import Store, check_token, get_store


def store_dep() -> Store:
    return get_store()


def current_patient(authorization: Optional[str] = Header(default=None), store: Store = Depends(store_dep)) -> Patient:
    """Bearer token issued by /api/auth/verify or /api/auth/demo-login (HMAC-signed, stateless)."""
    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(401, "Missing bearer token", headers={"WWW-Authenticate": "Bearer"})
    pid = check_token(authorization[7:].strip())
    if pid is None:
        raise HTTPException(401, "Invalid token", headers={"WWW-Authenticate": "Bearer"})
    try:
        return store.patient(pid)
    except KeyError:
        raise HTTPException(401, "Unknown user")
