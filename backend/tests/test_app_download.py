"""Android app download: info endpoint + APK route (the APK is built into the single-container image)."""
import hashlib
import json

import pytest
from fastapi.testclient import TestClient

from app.main import create_app

APK = b"PK\x03\x04" + bytes(range(256)) * 400  # fake APK content (a zip header + ~100 KB)


@pytest.fixture()
def static_with_apk(tmp_path):
    (tmp_path / "web").mkdir()
    (tmp_path / "web" / "index.html").write_text("<html><ms-root>WEB</ms-root></html>")
    d = tmp_path / "downloads"
    d.mkdir()
    (d / "medleakcheck-record.apk").write_bytes(APK)
    (d / "android.json").write_text(json.dumps({"package": "org.medleakcheck.record", "version_name": "1.0.0", "version_code": 1,
                                                  "min_sdk": 26, "built_at": "2026-11-28T18:00:00Z"}))
    return tmp_path


def test_info_for_bundled_apk(store, static_with_apk):
    c = TestClient(create_app(static_dir=static_with_apk))
    info = c.get("/api/app/android").json()
    assert info["available"] is True
    assert info["filename"] == "medleakcheck-record.apk" and info["download_url"] == "/downloads/medleakcheck-record.apk"
    assert info["size_bytes"] == len(APK) and info["sha256"] == hashlib.sha256(APK).hexdigest()
    assert (info["package"], info["version_name"], info["version_code"], info["min_sdk"]) == ("org.medleakcheck.record", "1.0.0", 1, 26)
    assert info["built_at"].startswith("2026-11-28T18:00:00")


def test_download_is_an_uncompressed_attachment(store, static_with_apk):
    c = TestClient(create_app(static_dir=static_with_apk))
    r = c.get("/downloads/medleakcheck-record.apk", headers={"Accept-Encoding": "gzip"})
    assert r.status_code == 200 and r.content == APK
    assert r.headers["content-type"] == "application/vnd.android.package-archive"
    assert "attachment" in r.headers["content-disposition"] and "medleakcheck-record.apk" in r.headers["content-disposition"]
    assert "content-encoding" not in r.headers and int(r.headers["content-length"]) == len(APK)
    assert r.headers["cache-control"] == "no-cache"


def test_head_request_returns_headers_only(store, static_with_apk):
    c = TestClient(create_app(static_dir=static_with_apk))
    r = c.head("/downloads/medleakcheck-record.apk")
    assert r.status_code == 200 and r.content == b""
    assert int(r.headers["content-length"]) == len(APK) and r.headers["content-type"] == "application/vnd.android.package-archive"


def test_download_supports_range_requests(store, static_with_apk):
    c = TestClient(create_app(static_dir=static_with_apk))
    r = c.get("/downloads/medleakcheck-record.apk", headers={"Range": "bytes=0-9"})
    assert r.status_code == 206 and r.content == APK[:10]


def test_info_still_works_without_android_json(store, static_with_apk):
    (static_with_apk / "downloads" / "android.json").unlink()
    info = TestClient(create_app(static_dir=static_with_apk)).get("/api/app/android").json()
    assert info["available"] is True and info["version_name"] is None and info["sha256"]


@pytest.mark.parametrize("static", ["no-dir", "no-apk", "api-only"])
def test_not_bundled(store, tmp_path, static):
    if static == "no-apk":
        (tmp_path / "web").mkdir()
        (tmp_path / "web" / "index.html").write_text("<html>WEB</html>")
        (tmp_path / "downloads").mkdir()
        app = create_app(static_dir=tmp_path)
    elif static == "no-dir":
        app = create_app(static_dir=tmp_path / "missing")
    else:
        app = create_app()
    c = TestClient(app)
    assert c.get("/api/app/android").json() == {"available": False, "filename": None, "download_url": None, "size_bytes": None, "sha256": None,
                                                 "package": None, "version_name": None, "version_code": None, "min_sdk": None, "built_at": None}
    assert c.get("/downloads/medleakcheck-record.apk").status_code == 404


def test_other_download_paths_are_404_not_index(store, static_with_apk):
    c = TestClient(create_app(static_dir=static_with_apk))
    assert c.get("/downloads/other").status_code == 404           # no SPA fallback for /downloads
    assert c.get("/downloads/android.json").status_code == 404    # only the APK is published, not the metadata file
    assert "WEB" in c.get("/").text
