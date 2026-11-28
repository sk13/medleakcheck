import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.state import Store, set_store


@pytest.fixture()
def store():
    s = Store(None)  # in-memory, freshly seeded for every test
    set_store(s)
    yield s
    set_store(None)


@pytest.fixture()
def client(store):
    return TestClient(app)


def login(client, pid):
    r = client.post("/api/auth/demo-login", json={"patient_id": pid})
    assert r.status_code == 200, r.text
    return {"Authorization": f"Bearer {r.json()['token']}"}
