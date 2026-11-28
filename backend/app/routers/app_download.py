"""Download of the Android app (MedLeakCheck Record).

The APK is built into the single-container image (deploy/Dockerfile, stage ``android-apk``) and lands in
``<static dir>/downloads``: ``medleakcheck-record.apk`` plus ``android.json`` with version information.
Deployments without the APK (e.g. the default nginx stack) answer ``available: false``.
"""
from __future__ import annotations

import hashlib
import json
from datetime import datetime, timezone
from functools import lru_cache
from pathlib import Path
from typing import Optional

from fastapi import APIRouter, HTTPException, Request
from fastapi.responses import FileResponse

from .. import schemas as S

APK_NAME = "medleakcheck-record.apk"
APK_MEDIA_TYPE = "application/vnd.android.package-archive"

router = APIRouter(tags=["app"])


def _apk(request: Request) -> Optional[Path]:
    d: Optional[Path] = getattr(request.app.state, "downloads_dir", None)
    p = d / APK_NAME if d else None
    return p if p and p.is_file() else None


@lru_cache(maxsize=4)
def _sha256(path: str, mtime_ns: int, size: int) -> str:  # keyed by mtime/size: recomputed if the APK is replaced
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def _meta(apk: Path) -> dict:
    try:
        return json.loads((apk.parent / "android.json").read_text())
    except (OSError, ValueError):
        return {}


@router.get("/api/app/android", response_model=S.AndroidAppInfo)
def android_info(request: Request):
    """Is the Android app bundled here, and which version / size / checksum does it have?"""
    apk = _apk(request)
    if apk is None:
        return S.AndroidAppInfo(available=False)
    st = apk.stat()
    meta = _meta(apk)
    built = meta.get("built_at")
    try:
        built_at = datetime.fromisoformat(built.replace("Z", "+00:00")) if built else datetime.fromtimestamp(st.st_mtime, timezone.utc)
    except ValueError:
        built_at = None
    return S.AndroidAppInfo(
        available=True, filename=APK_NAME, download_url=f"/downloads/{APK_NAME}", size_bytes=st.st_size,
        sha256=_sha256(str(apk), st.st_mtime_ns, st.st_size), package=meta.get("package"), version_name=meta.get("version_name"),
        version_code=meta.get("version_code"), min_sdk=meta.get("min_sdk"), built_at=built_at)


@router.api_route(f"/downloads/{APK_NAME}", methods=["GET", "HEAD"], response_class=FileResponse,
                  responses={200: {"content": {APK_MEDIA_TYPE: {}}}, 404: {}})
def download_apk(request: Request):
    """The debug-signed APK. Sent as an attachment, never compressed, with Range support (resumable downloads)."""
    apk = _apk(request)
    if apk is None:
        raise HTTPException(404, "The Android app is not bundled in this deployment")
    return FileResponse(apk, media_type=APK_MEDIA_TYPE, filename=APK_NAME, headers={"Cache-Control": "no-cache"})
