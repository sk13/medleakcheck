"""API tests incl. the end-to-end 'dashboard marks leak -> patient apps change' loop."""
from tests.conftest import login


def test_health_meta_catalogue(client):
    assert client.get("/api/health").json()["status"] == "ok"
    meta = client.get("/api/meta").json()
    assert meta["demo_otp"] == "123456" and len(meta["categories"]) >= 20 and len(meta["thresholds"]) == 4
    assert {c["id"] for c in meta["categories"]} >= {"genetic", "lab_results", "birth_date"}
    inc = client.get("/api/incidents").json()
    assert len(inc) == 6 and inc[0]["discovered_date"] >= inc[-1]["discovered_date"]
    assert client.get("/api/incidents/INC-2025-04").json()["identifiability"] == "pseudonymised"
    assert client.get("/api/incidents/NOPE").status_code == 404
    assert len(client.get("/api/studies").json()) == 6
    assert client.get("/api/stats").json()["incidents"] == 6
    assert len(client.get("/api/demo/personas").json()) == 12


def test_auth_flow(client):
    persona = client.get("/api/demo/personas").json()[0]
    r = client.post("/api/auth/request-code", json={"insurance_id": persona["insurance_id"].lower()})
    assert r.status_code == 200 and "123456" in r.json()["hint"]
    ch = r.json()["challenge_id"]
    assert client.post("/api/auth/verify", json={"challenge_id": ch, "code": "000000"}).status_code == 403
    assert client.post("/api/auth/verify", json={"challenge_id": "x.y", "code": "123456"}).status_code == 400
    tok = client.post("/api/auth/verify", json={"challenge_id": ch, "code": "123456"}).json()["token"]
    me = client.get("/api/me", headers={"Authorization": f"Bearer {tok}"}).json()
    assert me["id"] == persona["id"]
    assert client.post("/api/auth/request-code", json={"insurance_id": "SYN-0"}).status_code == 404
    assert client.get("/api/me").status_code == 401
    assert client.get("/api/me", headers={"Authorization": "Bearer abc.def"}).status_code == 401


def test_session_token_header_next_to_basic_auth(client):
    """Behind a reverse proxy with HTTP Basic auth the Authorization header belongs to Basic: the apps send the token in X-Session-Token."""
    tok = login(client, "P-1001")["Authorization"].split(" ", 1)[1]
    basic = {"Authorization": "Basic dXNlcjpwYXNz"}  # user:pass, as forwarded by the proxy
    assert client.get("/api/me", headers={"X-Session-Token": tok}).status_code == 200
    r = client.get("/api/me", headers={**basic, "X-Session-Token": tok})
    assert r.status_code == 200 and r.json()["id"] == "P-1001"
    # X-Session-Token wins over a (stale) Bearer header; Bearer alone keeps working
    assert client.get("/api/me", headers={"Authorization": f"Bearer {tok}", "X-Session-Token": tok}).status_code == 200
    # a Basic header alone is not a session: 401 challenging for Bearer, so clients can tell it from the proxy's Basic challenge
    r = client.get("/api/me", headers=basic)
    assert r.status_code == 401 and r.headers["www-authenticate"] == "Bearer"
    assert client.get("/api/me", headers={**basic, "X-Session-Token": "abc.def"}).status_code == 401
    assert client.get("/api/me", headers={"X-Session-Token": "  "}).status_code == 401


def test_me_endpoints(client):
    h = login(client, "P-1001")
    exp = client.get("/api/me/exposure", headers=h).json()
    assert exp["totals"]["incidents"] == 3 and exp["level"] == "critical"
    recs = client.get("/api/me/records", headers=h).json()
    assert any(r["leaked"] and r["leaked_in"] for r in recs) and any(not r["leaked"] for r in recs)
    only_labs = client.get("/api/me/records", params={"category": "lab_results"}, headers=h).json()
    assert only_labs and {r["category"] for r in only_labs} == {"lab_results"}
    assert client.get("/api/me/alerts", headers=h).json()


def test_evaluate_and_consent_flow(client):
    h = login(client, "P-1002")  # Markus
    ev = client.post("/api/me/studies/STUDY-CARDIO/evaluate", json={}, headers=h).json()
    assert ev["current"]["overall"] > ev["baseline"]["overall"] and ev["drivers"]
    bad = client.post("/api/me/studies/STUDY-CARDIO/evaluate", json={"selections": [{"category": "region", "level": "bogus"}]}, headers=h)
    assert bad.status_code == 422
    assert client.post("/api/me/studies/NOPE/evaluate", json={}, headers=h).status_code == 404
    c = client.post("/api/me/consents", json={"study_id": "STUDY-CARDIO", "selections": ev["selections"]}, headers=h)
    assert c.status_code == 201 and c.json()["status"] == "active" and c.json()["risk_at_consent"]["overall"] == ev["current"]["overall"]
    assert client.post("/api/me/consents", json={"study_id": "STUDY-CARDIO", "selections": ev["selections"]}, headers=h).status_code == 409
    w = client.post(f"/api/me/consents/{c.json()['id']}/withdraw", headers=h).json()
    assert w["status"] == "withdrawn" and w["withdrawn_at"]
    other = login(client, "P-1004")
    assert client.post(f"/api/me/consents/{c.json()['id']}/withdraw", headers=other).status_code == 404


def test_dashboard_marks_leak_and_apps_react(client):
    jonas, lena = login(client, "P-1004"), login(client, "P-1001")
    assert client.get("/api/me/exposure", headers=jonas).json()["totals"]["incidents"] == 0
    # Jonas (type 1 diabetes, no leaks) joins DIAB-NET: low risk
    ev0 = client.post("/api/me/studies/STUDY-DIAB/evaluate", json={}, headers=jonas).json()
    assert ev0["current"] == ev0["baseline"] and ev0["current"]["level"] in ("low", "moderate")
    con = client.post("/api/me/consents", json={"study_id": "STUDY-DIAB", "selections": ev0["selections"]}, headers=jonas).json()
    assert con["risk_change"] == "same"

    # --- dashboard: new incident at the lab; mark Jonas's lab results as leaked ---
    created = client.post("/api/admin/incidents", json={
        "title": "LabNord second breach", "source_id": "SRC-LAB", "type": "hacking", "breach_date": "2026-10-20",
        "identifiers": [{"category": "name", "level": "full"}, {"category": "contact", "level": "full"}, {"category": "birth_date", "level": "exact"},
                        {"category": "sex", "level": "full"}]})
    assert created.status_code == 201
    iid = created.json()["incident"]["id"]
    assert iid == "INC-2026-07"
    detail = client.get("/api/admin/patients/P-1004").json()
    labs = [r["id"] for r in detail["records"] if r["category"] == "lab_results"]
    assert labs
    res = client.post(f"/api/admin/incidents/{iid}/exposures", json={"patient_id": "P-1004", "record_ids": labs}).json()
    assert res["patients_added"] == 1 and res["records_marked"] == len(labs) and res["alerts_created"] == 1 and res["consent_alerts"] == 1
    assert client.post(f"/api/admin/incidents/{iid}/exposures", json={"patient_id": "P-1004", "record_ids": labs}).json()["records_marked"] == 0  # idempotent

    # --- web app: sees the leak ---
    exp = client.get("/api/me/exposure", headers=jonas).json()
    assert exp["totals"]["incidents"] == 1 and exp["exposure_index"] > 0 and exp["incidents"][0]["incident"]["id"] == iid
    # --- android app: alerts, riskier evaluation, riskier consent, flagged records ---
    kinds = [a["kind"] for a in client.get("/api/me/alerts", headers=jonas).json() if not a["read"]]
    assert "new_leak" in kinds and "consent_risk" in kinds
    ev1 = client.post("/api/me/studies/STUDY-DIAB/evaluate", json={}, headers=jonas).json()
    assert ev1["current"]["overall"] >= ev0["current"]["overall"] + 20 and ev1["current"]["level"] in ("high", "critical")
    c1 = client.get("/api/me/consents", headers=jonas).json()[0]
    assert c1["study_id"] == "STUDY-DIAB" and c1["risk_change"] == "up" and [i["id"] for i in c1["new_leaks_since"]] == [iid]
    recs = client.get("/api/me/records", params={"category": "lab_results"}, headers=jonas).json()
    assert recs and all(r["leaked"] for r in recs)
    assert client.get("/api/me/exposure", headers=lena).json()["totals"]["incidents"] == 3   # others unaffected

    # --- retract (false positive) ---
    r = client.post(f"/api/admin/incidents/{iid}/exposures/remove", json={"patient_id": "P-1004"}).json()
    assert r["patients_removed"] == 1 and r["records_unmarked"] == len(labs)
    assert client.get("/api/me/exposure", headers=jonas).json()["totals"]["incidents"] == 0
    assert client.post("/api/admin/incidents/%s/exposures/remove" % iid, json={"patient_id": "P-1004"}).status_code == 404


def test_consent_risk_alert_when_new_leak_makes_consent_riskier(client):
    h = login(client, "P-1002")  # Markus: VaxWatch consent, low
    before = client.get("/api/me/alerts", headers=h).json()
    # a breach at his GP leaks vaccinations + identity
    iid = client.post("/api/admin/incidents", json={"title": "GP practice breach", "source_id": "SRC-GP", "type": "ransomware",
                                                    "breach_date": "2026-10-20", "identifiers": [{"category": "name", "level": "full"}, {"category": "birth_date", "level": "exact"},
                                                                                              {"category": "sex", "level": "full"}, {"category": "contact", "level": "full"}]}).json()["incident"]["id"]
    res = client.post(f"/api/admin/incidents/{iid}/exposures/bulk", json={"patient_ids": ["P-1002"], "categories": ["vaccinations"], "only_before_breach": False}).json()
    assert res["records_marked"] > 0 and res["patients_added"] == 1
    after = client.get("/api/me/alerts", headers=h).json()
    assert len(after) > len(before)
    con = client.get("/api/me/consents", headers=h).json()
    vax = next(c for c in con if c["study_id"] == "STUDY-VAX")
    assert vax["risk_now"]["overall"] > vax["risk_at_consent"]["overall"]


def test_admin_validation_and_overview(client):
    assert client.post("/api/admin/incidents", json={"title": "x", "source_id": "SRC-NOPE", "breach_date": "2026-01-01"}).status_code == 422
    assert client.post("/api/admin/incidents", json={"title": "x", "source_id": "SRC-GP", "breach_date": "2026-01-01",
                                                     "identifiers": [{"category": "genetic", "level": "panel"}]}).status_code == 422
    assert client.post("/api/admin/incidents/INC-2023-01/exposures", json={"patient_id": "P-1004", "record_ids": ["R-1001-001"]}).status_code == 422
    ov = client.get("/api/admin/overview").json()
    assert ov["patients"] == 12 and ov["incidents"] == 6 and ov["exposed_patients"] == 9 and sum(ov["by_level"].values()) == 12
    assert len(ov["by_source"]) == 7 and ov["by_category"] and ov["top_patients"]
    rows = client.get("/api/admin/patients").json()
    assert len(rows) == 12 and next(r for r in rows if r["id"] == "P-1004")["level"] is None
    prev = client.post("/api/admin/patients/P-1001/studies/STUDY-DIAB/evaluate", json={}).json()
    assert prev["current"]["level"] == "critical"
    assert client.get("/api/admin/audit").status_code == 200


def test_bulk_simulation_and_reset(client):
    inc = client.post("/api/admin/incidents", json={"title": "Pharmacy 2", "source_id": "SRC-PHARM", "breach_date": "2026-11-10"}).json()["incident"]["id"]
    r = client.post(f"/api/admin/incidents/{inc}/exposures/bulk", json={"fraction": 0.5, "seed": 3, "only_before_breach": True}).json()
    full = client.post(f"/api/admin/incidents/{inc}/exposures/bulk", json={"fraction": 1.0}).json()
    assert r["patients_added"] >= 1 and full["patients_added"] >= 0
    assert client.get(f"/api/admin/incidents/{inc}").json()["affected_patients"] >= r["patients_added"]
    assert client.post("/api/admin/reset").status_code == 204
    assert len(client.get("/api/incidents").json()) == 6


def test_patch_and_delete_incident(client):
    lena = login(client, "P-1001")
    before = client.get("/api/me/exposure", headers=lena).json()
    # turn the pseudonymised registry leak into a named one -> exposure must not fall, the file becomes 'identified'
    r = client.patch("/api/admin/incidents/INC-2025-04", json={"identifiers": [{"category": "name", "level": "full"}, {"category": "birth_date", "level": "year"}], "title": "Renamed"})
    assert r.status_code == 200 and r.json()["incident"]["identifiability"] == "identified" and r.json()["incident"]["title"] == "Renamed"
    after = client.get("/api/me/exposure", headers=lena).json()
    assert after["totals"]["identified_incidents"] == 3 and after["linkage"] == []
    # explicit null for identifiers is ignored, an invalid type is rejected
    assert client.patch("/api/admin/incidents/INC-2025-04", json={"identifiers": None, "description": "x"}).status_code == 200
    assert client.patch("/api/admin/incidents/INC-2025-04", json={"type": "nonsense"}).status_code == 422
    assert client.patch("/api/admin/incidents/NOPE", json={"title": "x"}).status_code == 404
    # deleting an incident removes its exposure everywhere
    assert client.delete("/api/admin/incidents/INC-2025-04").status_code == 204
    gone = client.get("/api/me/exposure", headers=lena).json()
    assert gone["totals"]["incidents"] == 2 and all(i["incident"]["id"] != "INC-2025-04" for i in gone["incidents"])
    assert before["totals"]["incidents"] == 3
