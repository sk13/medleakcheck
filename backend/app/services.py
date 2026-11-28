"""Glue between the store, the risk engine and the API schemas."""
from __future__ import annotations

import uuid
from datetime import date, datetime
from typing import Optional

from . import risk
from . import schemas as S
from .catalog import CATEGORIES, GROUPS, SOURCES
from .models import Alert, Consent, Incident, Patient, Record, Study
from .state import Store

LEVEL_RANK = {"low": 0, "moderate": 1, "high": 2, "critical": 3}


def study_out(study: Study) -> S.StudyOut:
    items = []
    for it in study.requested:
        cat = CATEGORIES[it.category]
        items.append(S.StudyItemOut(
            category=cat.id, label=cat.label, group=cat.group, sensitivity=cat.sensitivity, required=it.required, default_level=it.default_level,
            allowed_levels=[S.LevelOut(**lv.__dict__) for lv in cat.levels if lv.id in it.allowed_levels], reason=it.reason))
    d = study.model_dump(exclude={"requested"})
    return S.StudyOut(**d, requested=items)


def category_out(cid: str) -> S.CategoryOut:
    c = CATEGORIES[cid]
    return S.CategoryOut(id=c.id, label=c.label, group=c.group, group_label=GROUPS[c.group], description=c.description, sensitivity=c.sensitivity,
                         permanent=c.permanent, time_series=c.time_series, levels=[S.LevelOut(**lv.__dict__) for lv in c.levels])


def leaked_map(store: Store, patient_id: str) -> dict[str, list[S.IncidentRef]]:
    out: dict[str, list[S.IncidentRef]] = {}
    for inc in risk.affecting(patient_id, store.state.incidents):
        ref = S.IncidentRef(id=inc.id, title=inc.title, date=inc.discovered_date)
        for rid in inc.affected[patient_id].record_ids:
            out.setdefault(rid, []).append(ref)
    return out


def record_out(rec: Record, leaks: dict[str, list[S.IncidentRef]]) -> S.RecordOut:
    cat = CATEGORIES[rec.category]
    return S.RecordOut(id=rec.id, source_id=rec.source_id, source_name=SOURCES[rec.source_id].name, category=rec.category,
                       category_label=cat.label, group=cat.group, title=rec.title, value=rec.value, detail=rec.detail, date=rec.date,
                       meta=rec.meta, leaked=rec.id in leaks, leaked_in=leaks.get(rec.id, []))


def records_out(store: Store, patient_id: str) -> list[S.RecordOut]:
    leaks = leaked_map(store, patient_id)
    recs = sorted(store.records_of(patient_id), key=lambda r: r.date, reverse=True)
    return [record_out(r, leaks) for r in recs]


def evaluate(store: Store, patient: Patient, study: Study, selections: Optional[list[S.SelectionIn]], as_of: Optional[date] = None) -> S.RiskEvaluation:
    return risk.evaluate_release(patient, store.records_of(patient.id), store.state.incidents, study, selections, as_of)


def exposure(store: Store, patient: Patient) -> S.ExposureReport:
    return risk.build_exposure(patient, store.records_of(patient.id), store.state.incidents)


# ------------------------------------------------------------------------------------ consents
def consent_now(store: Store, c: Consent) -> S.RiskEvaluation:
    p, st = store.patient(c.patient_id), store.study(c.study_id)
    return evaluate(store, p, st, [S.SelectionIn(**s.model_dump()) for s in c.selections])


def consent_out(store: Store, c: Consent) -> S.ConsentOut:
    st = store.study(c.study_id)
    now = consent_now(store, c).current
    at = S.RiskScores(**c.risk_at_consent)
    diff = now.overall - at.overall
    change = "up" if diff >= 5 else "down" if diff <= -5 else "same"
    new = [S.IncidentRef(id=i.id, title=i.title, date=i.discovered_date) for i in risk.affecting(c.patient_id, store.state.incidents)
           if i.affected[c.patient_id].added_at > c.granted_at]
    return S.ConsentOut(id=c.id, study_id=c.study_id, study_title=st.title, institution=st.institution, status=c.status, granted_at=c.granted_at,
                        withdrawn_at=c.withdrawn_at, selections=[S.SelectionIn(**s.model_dump()) for s in c.selections], risk_at_consent=at,
                        risk_now=now, risk_change=change, new_leaks_since=new)  # type: ignore[arg-type]


def consent_levels(store: Store, patient_ids: list[str]) -> dict[str, str]:
    """Current risk level of all active consents of the given patients (before a mutation)."""
    out = {}
    for c in store.state.consents:
        if c.status == "active" and c.patient_id in patient_ids:
            out[c.id] = consent_now(store, c).current.level
    return out


def reevaluate_consents(store: Store, patient_ids: list[str], now: Optional[datetime] = None) -> int:
    """After leaks changed: alert patients whose active consents became riskier. Returns alerts created."""
    now = now or datetime.now()
    created = 0
    for c in store.state.consents:
        if c.status != "active" or c.patient_id not in patient_ids:
            continue
        ev = consent_now(store, c).current
        if LEVEL_RANK[ev.level] > LEVEL_RANK.get(c.last_level, 0):
            st = store.study(c.study_id)
            store.state.alerts.append(Alert(
                id=f"AL-{uuid.uuid4().hex[:8]}", patient_id=c.patient_id, kind="consent_risk", consent_id=c.id, created_at=now,
                title=f"Risk of your participation in {st.short_title} increased",
                body=f"New leak information raised the risk from {risk.LEVEL_LABEL[c.last_level].lower()} to {risk.LEVEL_LABEL[ev.level].lower()} "
                     f"({ev.overall}/100). You may want to review or withdraw your consent."))
            created += 1
        c.last_level = ev.level
    return created


def notify_exposure(store: Store, inc: Incident, patient_id: str, new_patient: bool, new_records: int, now: Optional[datetime] = None) -> int:
    now = now or datetime.now()
    existing = next((a for a in store.state.alerts if a.patient_id == patient_id and a.incident_id == inc.id and a.kind in ("new_leak", "leak_update")), None)
    if new_patient or existing is None:
        store.state.alerts.append(Alert(
            id=f"AL-{uuid.uuid4().hex[:8]}", patient_id=patient_id, kind="new_leak", incident_id=inc.id, created_at=now,
            title=f"Your data was found in a leak: {inc.title}",
            body="Open the leak report to see which of your data was exposed and what you can do."))
        return 1
    if new_records > 0:
        store.state.alerts.append(Alert(
            id=f"AL-{uuid.uuid4().hex[:8]}", patient_id=patient_id, kind="leak_update", incident_id=inc.id, created_at=now,
            title=f"More of your data was found in: {inc.title}", body=f"{new_records} additional record(s) were confirmed as leaked."))
        return 1
    return 0


def admin_row(store: Store, p: Patient) -> S.AdminPatientRow:
    exp = exposure(store, p)
    return S.AdminPatientRow(id=p.id, name=p.name, age=risk.patient_out(p).age, sex=p.sex, city=p.city, insurance_id=p.insurance_id, tags=p.tags,
                             incidents=exp.totals.incidents, records_total=exp.totals.records_total, records_leaked=exp.totals.records_leaked,
                             exposure_index=exp.exposure_index, level=exp.level if exp.totals.incidents else None)
