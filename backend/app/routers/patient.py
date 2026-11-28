"""Endpoints for the signed-in person (web app 'MedLeakCheck' and Android app 'MedLeakCheck Record')."""
from __future__ import annotations

import uuid
from datetime import datetime
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException

from .. import risk, services
from .. import schemas as S
from ..deps import current_patient, store_dep
from ..models import Consent, Patient, Selection
from ..state import Store

router = APIRouter(prefix="/api/me", tags=["patient"])


@router.get("", response_model=S.PatientOut)
def me(p: Patient = Depends(current_patient)):
    return risk.patient_out(p)


@router.get("/exposure", response_model=S.ExposureReport)
def my_exposure(p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    """Everything known about leaks affecting the caller (the 'Have I Been Pwned' view)."""
    return services.exposure(store, p)


@router.get("/records", response_model=list[S.RecordOut])
def my_records(category: Optional[str] = None, p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    """The health record, each entry flagged if it is part of a known leak."""
    recs = services.records_out(store, p.id)
    return [r for r in recs if category is None or r.category == category]


@router.post("/studies/{study_id}/evaluate", response_model=S.RiskEvaluation)
def evaluate(study_id: str, body: S.EvaluateIn, p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    """Risk of sharing the chosen data with a study, given the leaks known about the caller."""
    try:
        study = store.study(study_id)
    except KeyError:
        raise HTTPException(404, "Unknown study")
    try:
        return services.evaluate(store, p, study, body.selections)
    except ValueError as e:
        raise HTTPException(422, str(e))


# --------------------------------------------------------------------------------- consents
@router.get("/consents", response_model=list[S.ConsentOut])
def consents(p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    mine = [c for c in store.state.consents if c.patient_id == p.id]
    mine.sort(key=lambda c: c.granted_at, reverse=True)
    return [services.consent_out(store, c) for c in mine]


@router.post("/consents", response_model=S.ConsentOut, status_code=201)
def give_consent(body: S.ConsentCreateIn, p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    try:
        study = store.study(body.study_id)
    except KeyError:
        raise HTTPException(404, "Unknown study")
    with store.lock:
        if any(c.patient_id == p.id and c.study_id == study.id and c.status == "active" for c in store.state.consents):
            raise HTTPException(409, "You already gave consent to this study. Withdraw it first to change the scope.")
        try:
            ev = services.evaluate(store, p, study, body.selections)
        except ValueError as e:
            raise HTTPException(422, str(e))
        c = Consent(id=f"CON-{uuid.uuid4().hex[:8]}", patient_id=p.id, study_id=study.id, granted_at=datetime.now(),
                    selections=[Selection(category=s.category, level=s.level) for s in ev.selections],
                    risk_at_consent=ev.current.model_dump(), last_level=ev.current.level)
        store.state.consents.append(c)
        store.audit(p.id, "consent.give", f"{study.id} risk={ev.current.overall}")
        store.save()
        return services.consent_out(store, c)


@router.post("/consents/{consent_id}/withdraw", response_model=S.ConsentOut)
def withdraw(consent_id: str, p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    with store.lock:
        try:
            c = store.consent(consent_id)
        except KeyError:
            raise HTTPException(404, "Unknown consent")
        if c.patient_id != p.id:
            raise HTTPException(404, "Unknown consent")
        if c.status == "active":
            c.status, c.withdrawn_at = "withdrawn", datetime.now()
            store.audit(p.id, "consent.withdraw", c.study_id)
            store.save()
        return services.consent_out(store, c)


# ----------------------------------------------------------------------------------- alerts
@router.get("/alerts", response_model=list[S.AlertOut])
def alerts(p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    mine = sorted((a for a in store.state.alerts if a.patient_id == p.id), key=lambda a: a.created_at, reverse=True)
    return [S.AlertOut(**a.model_dump()) for a in mine]


@router.post("/alerts/read-all", status_code=204)
def read_all(p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    with store.lock:
        for a in store.state.alerts:
            if a.patient_id == p.id:
                a.read = True
        store.save()


@router.post("/alerts/{alert_id}/read", response_model=S.AlertOut)
def read_alert(alert_id: str, p: Patient = Depends(current_patient), store: Store = Depends(store_dep)):
    with store.lock:
        a = next((x for x in store.state.alerts if x.id == alert_id and x.patient_id == p.id), None)
        if a is None:
            raise HTTPException(404, "Unknown alert")
        a.read = True
        store.save()
        return S.AlertOut(**a.model_dump())
