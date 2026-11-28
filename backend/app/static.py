"""Serve the built Angular apps from the API container (no separate web server needed).

Layout of the static directory (created by deploy/Dockerfile):

    <static>/web/      MedLeakCheck web app  -> served at  /
    <static>/console/  MedLeakCheck Console  -> served at  /console/   (built with --base-href /console/)
"""
from __future__ import annotations

import re
from pathlib import Path
from typing import Any

from fastapi import FastAPI
from fastapi.responses import RedirectResponse
from starlette.exceptions import HTTPException
from starlette.staticfiles import StaticFiles

_ASSET = re.compile(r"\.(?:js|css|svg|ico|woff2?|png|jpe?g|webp|json|map)$")
# Paths that belong to the API / downloads: never answer them with index.html (an unknown /api/xyz must stay a 404)
_API_PREFIXES = ("api/", "docs", "redoc", "openapi.json", "downloads")


class SPAStaticFiles(StaticFiles):
    """StaticFiles for a single-page app: unknown 'route-like' paths (no file extension) get index.html so that deep links and
    reloads work; missing files (``/missing.js``) and API paths stay 404. Hashed assets are cached for a week, index.html never."""

    async def get_response(self, path: str, scope: Any):
        fallback = False
        try:
            response = await super().get_response(path, scope)
        except HTTPException as exc:
            if exc.status_code != 404:
                raise
            response = None
        if response is None or response.status_code == 404:
            last = path.rsplit("/", 1)[-1]
            if path.startswith(_API_PREFIXES) or "." in last:
                raise HTTPException(status_code=404)
            response = await super().get_response("index.html", scope)
            fallback = True
        if response.status_code == 200:
            is_index = fallback or path in ("", ".", "index.html") or path.endswith("/")
            if is_index:
                response.headers["Cache-Control"] = "no-cache"
            elif _ASSET.search(path):
                response.headers["Cache-Control"] = "public, max-age=604800"
        return response


def mount_frontends(app: FastAPI, static_dir: Path, *, console: bool = True) -> list[str]:
    """Mount the built apps found in ``static_dir``; returns the mounted URL prefixes. Must be called AFTER the API routes
    were registered because the web app is mounted at ``/`` and catches everything else."""
    mounted: list[str] = []
    web, con = static_dir / "web", static_dir / "console"
    if console and con.is_dir():
        # "/console" (no slash) would otherwise fall through to the web app; the relative Location also works behind a proxy
        app.add_api_route("/console", lambda: RedirectResponse("console/", status_code=307), include_in_schema=False)
        app.mount("/console", SPAStaticFiles(directory=con, html=True), name="console")  # before "/"
        mounted.append("/console/")
    if web.is_dir():
        app.mount("/", SPAStaticFiles(directory=web, html=True), name="web")
        mounted.append("/")
    return mounted
