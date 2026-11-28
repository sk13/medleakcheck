"""The API container can serve the built Angular apps (web at /, Console at /console/)."""
import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from tests.conftest import login


@pytest.fixture()
def static_dir(tmp_path):
    (tmp_path / "web").mkdir()
    (tmp_path / "web" / "index.html").write_text("<html><ms-root>WEB</ms-root></html>")
    (tmp_path / "web" / "main-ABC123.js").write_text("console.log('web')")
    (tmp_path / "console").mkdir()
    (tmp_path / "console" / "index.html").write_text('<html><base href="/console/"><ms-root>CONSOLE</ms-root></html>')
    (tmp_path / "console" / "styles-XYZ.css").write_text("body{}")
    return tmp_path


def make(store, static_dir, **kw):
    return TestClient(create_app(static_dir=static_dir, **kw))


def test_web_app_served_at_root_with_spa_fallback(store, static_dir):
    c = make(store, static_dir)
    assert "WEB" in c.get("/").text
    r = c.get("/results")  # deep link of the single-page app
    assert r.status_code == 200 and "WEB" in r.text
    assert "WEB" in c.get("/incidents/INC-2024-02").text


def test_console_served_under_prefix(store, static_dir):
    c = make(store, static_dir)
    assert "CONSOLE" in c.get("/console/").text
    assert "CONSOLE" in c.get("/console").text                       # redirected to /console/
    deep = c.get("/console/people/P-1001")
    assert deep.status_code == 200 and "CONSOLE" in deep.text         # fallback inside the console, not the web app
    assert c.get("/console/styles-XYZ.css").status_code == 200


def test_api_wins_over_static_and_unknown_api_paths_stay_404(store, static_dir):
    c = make(store, static_dir)
    assert c.get("/api/health").json()["status"] == "ok"
    assert c.get("/docs").status_code == 200 and c.get("/openapi.json").status_code == 200
    r = c.get("/api/does-not-exist")
    assert r.status_code == 404 and "WEB" not in r.text and r.json()["detail"]
    assert login(c, "P-1001")                                           # the API still works next to the static apps
    assert c.get("/api/me/exposure", headers=login(c, "P-1001")).status_code == 200


def test_missing_files_are_404_not_index(store, static_dir):
    c = make(store, static_dir)
    assert c.get("/missing.js").status_code == 404
    assert c.get("/console/missing.css").status_code == 404


def test_cache_headers(store, static_dir):
    c = make(store, static_dir)
    assert c.get("/main-ABC123.js").headers["cache-control"] == "public, max-age=604800"
    assert c.get("/").headers["cache-control"] == "no-cache"
    assert c.get("/results").headers["cache-control"] == "no-cache"          # fallback index must be revalidated too
    assert c.get("/console/styles-XYZ.css").headers["cache-control"] == "public, max-age=604800"


def test_admin_off_removes_staff_api_and_console(store, static_dir):
    c = make(store, static_dir, admin=False)
    assert c.get("/api/admin/overview").status_code == 404
    assert c.post("/api/admin/reset").status_code in (404, 405)
    assert c.get("/api/incidents").status_code == 200                         # public + person API untouched
    assert c.get("/api/me/exposure", headers=login(c, "P-1001")).status_code == 200
    assert "CONSOLE" not in c.get("/console/").text                           # console UI is not served any more
    assert "WEB" in c.get("/").text


def test_without_static_dir_api_only(store, tmp_path):
    c = TestClient(create_app(static_dir=tmp_path / "does-not-exist"))
    assert c.get("/api/health").status_code == 200
    assert c.get("/").status_code == 404
