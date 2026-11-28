"""MedLeakCheck API - FastAPI application.

Run:  uvicorn app.main:app --reload     (docs at /docs)

Environment
  MEDLEAKCHECK_DATA_DIR     directory for the JSON snapshot (omit for a purely in-memory demo)
  MEDLEAKCHECK_SECRET       secret that signs the demo sign-in tokens (set your own in any shared deployment)
  MEDLEAKCHECK_STATIC_DIR   directory with the built Angular apps (web/ and console/); default: ./static next to the app
                            package. If it exists the container serves the web app at / and the Console at /console/;
                            <static>/downloads/medleakcheck-record.apk (+ android.json) is offered as the Android app download
  MEDLEAKCHECK_ADMIN        'off' removes the staff API (/api/admin/*) and the Console UI: a public "check only" instance
"""
from __future__ import annotations

import os
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Optional

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from starlette.middleware.gzip import GZipMiddleware

from .routers import admin as admin_router
from .routers import app_download, patient, public
from .state import get_store
from .static import mount_frontends

DESCRIPTION = """
Backend of the **MedLeakCheck** demo: a hypothetical service that tells people which of their medical data has leaked and what
that means for taking part in medical research.

* **Everything is synthetic.** No real person or incident is modelled.
* `/api/me/*` is used by the web app *MedLeakCheck* and the Android app *MedLeakCheck Record* (session token in the `X-Session-Token` header, or as a Bearer token).
* `/api/admin/*` is used by the *MedLeakCheck Console* dashboard to mark data as leaked.
* The risk model (`app/risk.py`) is an illustrative, explainable heuristic - not a validated assessment.
"""


@asynccontextmanager
async def lifespan(app: FastAPI):
    get_store()  # load or seed
    yield


class _GZip(GZipMiddleware):
    """gzip for the API and the static apps, but never for downloads (an APK is already compressed; compressing it would also drop
    the Content-Length, i.e. the browser's download progress)."""

    async def __call__(self, scope, receive, send):
        if scope["type"] == "http" and scope["path"].startswith("/downloads/"):
            await self.app(scope, receive, send)
        else:
            await super().__call__(scope, receive, send)


def create_app(*, admin: bool = True, static_dir: Optional[Path] = None) -> FastAPI:
    app = FastAPI(title="MedLeakCheck API", version="1.0.0", description=DESCRIPTION, lifespan=lifespan)
    app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_methods=["*"], allow_headers=["*"])
    app.add_middleware(_GZip, minimum_size=1024)
    app.state.downloads_dir = static_dir / "downloads" if static_dir is not None else None
    app.include_router(public.router)
    app.include_router(patient.router)
    app.include_router(app_download.router)
    if admin:
        app.include_router(admin_router.router)
    if static_dir is not None and static_dir.is_dir():
        mount_frontends(app, static_dir, console=admin)  # last: the web app at "/" catches everything that is not an API route
    return app


def _flag(name: str, default: bool = True) -> bool:
    value = os.environ.get(name)
    return default if value is None else value.strip().lower() not in ("0", "off", "false", "no")


app = create_app(
    admin=_flag("MEDLEAKCHECK_ADMIN"),
    static_dir=Path(os.environ.get("MEDLEAKCHECK_STATIC_DIR") or Path(__file__).resolve().parent.parent / "static"),
)
