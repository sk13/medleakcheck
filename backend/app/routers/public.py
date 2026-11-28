"""Unauthenticated endpoints: catalogue, public breach list, studies, demo login."""
from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException

from .. import risk, services
from .. import schemas as S
from ..catalog import CATEGORIES, INCIDENT_TYPES, POPULATION, SOURCES
from ..deps import store_dep
from ..state import DEMO_OTP, Store, check_challenge, make_challenge, make_token

router = APIRouter(prefix="/api", tags=["public"])
APP_VERSION = "1.0.0"


@router.get("/health")
def health():
    return {"status": "ok", "version": APP_VERSION}


@router.get("/meta", response_model=S.Meta)
def meta():
    return S.Meta(
        app="MedLeakCheck", version=APP_VERSION, population=POPULATION, bits_needed=round(risk.BITS_NEEDED, 1),
        categories=[services.category_out(c) for c in CATEGORIES], sources=[S.SourceOut(**s.__dict__) for s in SOURCES.values()],
        incident_types=INCIDENT_TYPES, thresholds=risk.thresholds(), demo_otp=DEMO_OTP,
        disclaimer="All people, data and incidents in this demo are synthetic. The risk model is an illustrative heuristic, not a validated "
                   "assessment.")


@router.get("/incidents", response_model=list[S.IncidentPublic])
def incidents(store: Store = Depends(store_dep)):
    idx = store.record_index()
    items = [risk.public_incident_with_categories(i, idx) for i in store.state.incidents]
    return sorted(items, key=lambda i: i.discovered_date, reverse=True)


@router.get("/incidents/{incident_id}", response_model=S.IncidentPublic)
def incident(incident_id: str, store: Store = Depends(store_dep)):
    try:
        return risk.public_incident_with_categories(store.incident(incident_id), store.record_index())
    except KeyError:
        raise HTTPException(404, "Unknown incident")


@router.get("/stats", response_model=S.PublicStats)
def stats(store: Store = Depends(store_dep)):
    idx = store.record_index()
    pubs = sorted((risk.public_incident_with_categories(i, idx) for i in store.state.incidents), key=lambda i: i.discovered_date, reverse=True)
    counts: dict[str, int] = {}
    for p in pubs:
        for c in p.categories_exposed:
            counts[c.id] = counts.get(c.id, 0) + 1
    top = sorted(counts, key=lambda c: -counts[c])[:6]
    return S.PublicStats(
        incidents=len(pubs), reported_people_total=sum(p.reported_total for p in pubs), sources=len({p.source.id for p in pubs}),
        latest_incident=pubs[0] if pubs else None,
        categories_most_leaked=[S.CategoryRef(id=c, label=CATEGORIES[c].label, group=CATEGORIES[c].group, sensitivity=CATEGORIES[c].sensitivity) for c in top])


@router.get("/studies", response_model=list[S.StudyOut])
def studies(store: Store = Depends(store_dep)):
    return [services.study_out(s) for s in store.state.studies]


@router.get("/studies/{study_id}", response_model=S.StudyOut)
def study(study_id: str, store: Store = Depends(store_dep)):
    try:
        return services.study_out(store.study(study_id))
    except KeyError:
        raise HTTPException(404, "Unknown study")


# ------------------------------------------------------------------------------ demo / auth
@router.get("/demo/personas", response_model=list[S.PersonaOut], tags=["demo"])
def personas(store: Store = Depends(store_dep)):
    """Synthetic demo people (a real system would never list them)."""
    out = []
    for p in store.state.patients:
        po = risk.patient_out(p)
        out.append(S.PersonaOut(id=p.id, name=p.name, insurance_id=p.insurance_id, age=po.age, city=p.city, blurb=p.blurb, tags=p.tags))
    return out


@router.post("/auth/request-code", response_model=S.RequestCodeOut, tags=["auth"])
def request_code(body: S.RequestCodeIn, store: Store = Depends(store_dep)):
    """Step 1 of the simulated identity check (a real system would use eID / the insurance card + a device code)."""
    p = store.find_patient_by_insurance(body.insurance_id)
    if p is None:
        raise HTTPException(404, "No person with this insurance number. Demo hint: pick one of the personas.")
    masked = f"{p.first_name[0]}{'*' * (len(p.first_name) - 1)} {p.last_name[0]}{'*' * (len(p.last_name) - 1)}"
    return S.RequestCodeOut(challenge_id=make_challenge(p.id), masked_name=masked, delivery="simulated (no real message is sent)",
                            hint=f"Demo code: {DEMO_OTP}")


@router.post("/auth/verify", response_model=S.TokenOut, tags=["auth"])
def verify(body: S.VerifyIn, store: Store = Depends(store_dep)):
    pid = check_challenge(body.challenge_id)
    if pid is None:
        raise HTTPException(400, "Invalid or expired challenge")
    if body.code.strip() != DEMO_OTP:
        raise HTTPException(403, "Wrong code")
    p = store.patient(pid)
    return S.TokenOut(token=make_token(pid), patient=risk.patient_out(p))


@router.post("/auth/demo-login", response_model=S.TokenOut, tags=["auth"])
def demo_login(body: S.DemoLoginIn, store: Store = Depends(store_dep)):
    """Shortcut for demos: log in as a persona without the code step."""
    try:
        p = store.patient(body.patient_id)
    except KeyError:
        raise HTTPException(404, "Unknown persona")
    return S.TokenOut(token=make_token(p.id), patient=risk.patient_out(p))
