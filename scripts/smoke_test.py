#!/usr/bin/env python3
"""End-to-end smoke test of the running MedLeakCheck stack (stdlib only).

    python3 scripts/smoke_test.py                       # API on :8000, web on :8080, console on :8081
    python3 scripts/smoke_test.py --api http://host:8000

It walks through the demo scenario: the Console marks a clean person's lab results as leaked -> the web app's exposure report,
the Android app's research-risk evaluation, consents and alerts all change -> the exposure is retracted -> everything returns.
WARNING: it resets the demo data at the start and at the end.
"""
import argparse
import json
import sys
import urllib.error
import urllib.request

ok = True


def call(base, method, path, body=None, token=None):
    req = urllib.request.Request(base + path, method=method, data=json.dumps(body).encode() if body is not None else None)
    req.add_header("content-type", "application/json")
    if token:
        req.add_header("authorization", f"Bearer {token}")
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            raw = r.read()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        raise SystemExit(f"{method} {path} -> HTTP {e.code}: {e.read().decode()[:300]}")


def check(cond, msg):
    global ok
    print(("  ✔ " if cond else "  ✘ ") + msg)
    ok &= bool(cond)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--api", default="http://localhost:8000")
    ap.add_argument("--web", default="http://localhost:8080")
    ap.add_argument("--console", default="http://localhost:8081")
    a = ap.parse_args()
    api = a.api + "/api"

    print("1. services")
    check(call(api, "GET", "/health")["status"] == "ok", "API healthy")
    for name, url in (("MedLeakCheck", a.web), ("MedLeakCheck Console", a.console)):
        try:
            html = urllib.request.urlopen(url + "/", timeout=10).read().decode()
            check("ms-root" in html, f"{name} serves the Angular app ({url})")
            check(call(url, "GET", "/api/health")["status"] == "ok", f"{name} proxies /api to the backend")
        except Exception as e:  # noqa: BLE001
            check(False, f"{name} not reachable at {url}: {e}")

    print("2. reset demo data")
    call(api, "POST", "/admin/reset")
    jonas = call(api, "POST", "/auth/demo-login", {"patient_id": "P-1004"})["token"]
    lena = call(api, "POST", "/auth/demo-login", {"patient_id": "P-1001"})["token"]

    print("3. Lena (three leaks, one pseudonymised leak traceable to her) - web app view")
    exp = call(api, "GET", "/me/exposure", token=lena)
    check(exp["totals"]["incidents"] == 3 and exp["level"] == "critical", f"exposure index {exp['exposure_index']} ({exp['level']}), 3 leaks")
    check(any(l["status"] == "linkable" for l in exp["linkage"]), "pseudonymised registry leak is traceable via the named leaks")
    ev = call(api, "POST", "/me/studies/STUDY-DIAB/evaluate", {}, token=lena)
    check(ev["baseline"]["overall"] < 50 <= ev["current"]["overall"], f"DIAB-NET risk {ev['baseline']['overall']} (no leaks) -> {ev['current']['overall']} (with her leaks)")
    best = ev["suggestions"][0] if ev["suggestions"] else None
    check(best is not None and best["new_overall"] < ev["current"]["overall"], f"mitigation suggestion lowers risk: '{best['label'] if best else '-'}' -> {best['new_overall'] if best else '-'}")

    print("4. Jonas: clean person, then the Console marks his lab results as leaked")
    e0 = call(api, "GET", "/me/exposure", token=jonas)
    r0 = call(api, "POST", "/me/studies/STUDY-DIAB/evaluate", {}, token=jonas)
    check(e0["totals"]["incidents"] == 0, "no leaks known")
    con = call(api, "POST", "/me/consents", {"study_id": "STUDY-DIAB", "selections": r0["selections"]}, token=jonas)
    check(con["status"] == "active", f"Jonas gave consent to DIAB-NET at risk {con['risk_at_consent']['overall']} ({con['risk_at_consent']['level']})")
    inc = call(api, "POST", "/admin/incidents", {
        "title": "Smoke-test lab breach", "source_id": "SRC-LAB", "type": "hacking", "breach_date": "2026-11-01",
        "identifiers": [{"category": c, "level": l} for c, l in (("name", "full"), ("contact", "full"), ("birth_date", "exact"), ("sex", "full"))]})
    iid = inc["incident"]["id"]
    detail = call(api, "GET", "/admin/patients/P-1004")
    labs = [r["id"] for r in detail["records"] if r["category"] == "lab_results"]
    res = call(api, "POST", f"/admin/incidents/{iid}/exposures", {"patient_id": "P-1004", "record_ids": labs})
    check(res["records_marked"] == len(labs) and res["alerts_created"] == 1, f"Console marked {res['records_marked']} records ({res['alerts_created']} alert, {res['consent_alerts']} consent warning)")
    e1 = call(api, "GET", "/me/exposure", token=jonas)
    r1 = call(api, "POST", "/me/studies/STUDY-DIAB/evaluate", {}, token=jonas)
    c1 = call(api, "GET", "/me/consents", token=jonas)[0]
    al = [x for x in call(api, "GET", "/me/alerts", token=jonas) if not x["read"]]
    check(e1["totals"]["incidents"] == 1 and e1["exposure_index"] > 0, f"web app: exposure {e0['exposure_index']} -> {e1['exposure_index']}")
    check(r1["current"]["overall"] >= r0["current"]["overall"] + 20, f"Android: DIAB-NET risk {r0['current']['overall']} ({r0['current']['level']}) -> {r1['current']['overall']} ({r1['current']['level']})")
    check(c1["risk_change"] == "up" and iid in [i["id"] for i in c1["new_leaks_since"]], "Android: active consent shows increased risk and the new leak")
    check({"new_leak", "consent_risk"} <= {x["kind"] for x in al}, f"Android: unread alerts {[x['kind'] for x in al]}")

    print("5. retract the exposure (false positive) -> everything returns")
    call(api, "POST", f"/admin/incidents/{iid}/exposures/remove", {"patient_id": "P-1004"})
    e2 = call(api, "GET", "/me/exposure", token=jonas)
    r2 = call(api, "POST", "/me/studies/STUDY-DIAB/evaluate", {}, token=jonas)
    check(e2["totals"]["incidents"] == 0 and r2["current"]["overall"] == r0["current"]["overall"], "exposure and risk are back to the baseline")

    print("6. reset")
    call(api, "POST", "/admin/reset")
    check(len(call(api, "GET", "/incidents")) == 6, "demo data restored (6 incidents)")
    print("\nALL CHECKS PASSED" if ok else "\nSOME CHECKS FAILED")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
