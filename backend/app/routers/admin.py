"""Endpoints for the MedLeakCheck Console (dashboard). Deliberately unauthenticated in this demo -
a real deployment would put this behind staff SSO and four-eyes approval."""
from __future__ import annotations

import random
from collections import defaultdict
from datetime import datetime
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException

from .. import risk, services
from .. import schemas as S
from ..catalog import CATEGORIES, IDENTITY_CATEGORIES, INCIDENT_TYPES, SOURCES
from ..deps import store_dep
from ..models import Affected, Identifier, Incident
from ..state import Store

router = APIRouter(prefix="/api/admin", tags=["admin"])


def _incident_admin(store: Store, inc: Incident) -> S.AdminIncident:
    idx = store.record_index()
    pub = risk.public_incident_with_categories(inc, idx)
    rows, total_records = [], 0
    for pid, aff in inc.affected.items():
        cats: dict[str, None] = {}
        for rid in aff.record_ids:
            if rid in idx:
                cats[idx[rid].category] = None
        total_records += len(aff.record_ids)
        rows.append(S.AffectedRow(
            patient_id=pid, name=store.patient(pid).name, record_count=len(aff.record_ids), added_at=aff.added_at,
            categories=[S.CategoryRef(id=c, label=CATEGORIES[c].label, group=CATEGORIES[c].group, sensitivity=CATEGORIES[c].sensitivity)
                        for c in sorted(cats, key=lambda c: -CATEGORIES[c].sensitivity)]))
    rows.sort(key=lambda r: r.name)
    return S.AdminIncident(incident=pub, affected_patients=len(rows), affected_records=total_records, affected=rows)


def _get_incident(store: Store, iid: str) -> Incident:
    try:
        return store.incident(iid)
    except KeyError:
        raise HTTPException(404, "Unknown incident")


def _get_patient(store: Store, pid: str):
    try:
        return store.patient(pid)
    except KeyError:
        raise HTTPException(404, "Unknown patient")


def _validate_identifiers(idfs: list[S.SelectionIn]) -> list[Identifier]:
    out = []
    for i in idfs:
        cat = CATEGORIES.get(i.category)
        if cat is None or i.category not in IDENTITY_CATEGORIES:
            raise HTTPException(422, f"{i.category!r} is not an identity category")
        if not cat.has_level(i.level):
            raise HTTPException(422, f"Level {i.level!r} invalid for {i.category!r}")
        out.append(Identifier(category=i.category, level=i.level))
    return out


# ------------------------------------------------------------------------------------ overview
@router.get("/overview", response_model=S.Overview)
def overview(store: Store = Depends(store_dep)):
    idx = store.record_index()
    st = store.state
    rows = [services.admin_row(store, p) for p in st.patients]
    by_src, by_cat_rec, by_cat_pat, by_month = {}, defaultdict(int), defaultdict(set), defaultdict(lambda: [0, 0])
    exposed_records: set[str] = set()
    for sid, src in SOURCES.items():
        by_src[sid] = [0, set(), 0]
    for inc in st.incidents:
        b = by_src[inc.source_id]
        b[0] += 1
        month = by_month[inc.discovered_date.strftime("%Y-%m")]
        month[0] += 1
        for pid, aff in inc.affected.items():
            b[1].add(pid)
            b[2] += len(aff.record_ids)
            month[1] += len(aff.record_ids)
            for rid in aff.record_ids:
                exposed_records.add(rid)
                if rid in idx:
                    by_cat_rec[idx[rid].category] += 1
                    by_cat_pat[idx[rid].category].add(pid)
    levels = {"none": 0, "low": 0, "moderate": 0, "high": 0, "critical": 0}
    for r in rows:
        levels[r.level or "none"] += 1
    n_ident = sum(1 for i in st.incidents if risk.is_identified(i))
    top = sorted((r for r in rows if r.incidents), key=lambda r: -r.exposure_index)[:5]
    return S.Overview(
        patients=len(st.patients), incidents=len(st.incidents), records_total=len(st.records),
        exposed_patients=sum(1 for r in rows if r.incidents), exposed_records=len(exposed_records), identified_incidents=n_ident,
        pseudonymised_incidents=len(st.incidents) - n_ident, active_consents=sum(1 for c in st.consents if c.status == "active"),
        by_source=[S.OverviewBySource(source_id=sid, name=SOURCES[sid].name, incidents=v[0], exposed_patients=len(v[1]), exposed_records=v[2])
                   for sid, v in by_src.items()],
        by_category=sorted((S.OverviewByCategory(category=c, label=CATEGORIES[c].label, group=CATEGORIES[c].group, exposed_records=n,
                                                  exposed_patients=len(by_cat_pat[c])) for c, n in by_cat_rec.items()),
                           key=lambda x: -x.exposed_records),
        by_level=levels, by_month=[S.OverviewMonth(month=m, incidents=v[0], exposed_records=v[1]) for m, v in sorted(by_month.items())],
        top_patients=top, recent_activity=[S.AuditOut(**a.model_dump()) for a in reversed(st.audit[-12:])])


@router.get("/audit", response_model=list[S.AuditOut])
def audit(limit: int = 50, store: Store = Depends(store_dep)):
    return [S.AuditOut(**a.model_dump()) for a in reversed(store.state.audit[-limit:])]


@router.post("/reset", status_code=204)
def reset(store: Store = Depends(store_dep)):
    """Throw away all changes and re-generate the synthetic data set."""
    store.reset()


# ------------------------------------------------------------------------------------ patients
@router.get("/patients", response_model=list[S.AdminPatientRow])
def patients(store: Store = Depends(store_dep)):
    return [services.admin_row(store, p) for p in store.state.patients]


@router.get("/patients/{patient_id}", response_model=S.AdminPatientDetail)
def patient_detail(patient_id: str, store: Store = Depends(store_dep)):
    p = _get_patient(store, patient_id)
    return S.AdminPatientDetail(patient=risk.patient_out(p), blurb=p.blurb, records=services.records_out(store, p.id), exposure=services.exposure(store, p))


@router.post("/patients/{patient_id}/studies/{study_id}/evaluate", response_model=S.RiskEvaluation)
def preview_risk(patient_id: str, study_id: str, body: S.EvaluateIn, store: Store = Depends(store_dep)):
    """What would the Android app show this person for this study right now?"""
    p = _get_patient(store, patient_id)
    try:
        study = store.study(study_id)
        return services.evaluate(store, p, study, body.selections)
    except KeyError:
        raise HTTPException(404, "Unknown study")
    except ValueError as e:
        raise HTTPException(422, str(e))


# ----------------------------------------------------------------------------------- incidents
@router.get("/incidents", response_model=list[S.AdminIncident])
def incidents(store: Store = Depends(store_dep)):
    items = [_incident_admin(store, i) for i in store.state.incidents]
    return sorted(items, key=lambda x: x.incident.discovered_date, reverse=True)


@router.get("/incidents/{incident_id}", response_model=S.AdminIncident)
def incident(incident_id: str, store: Store = Depends(store_dep)):
    return _incident_admin(store, _get_incident(store, incident_id))


@router.post("/incidents", response_model=S.AdminIncident, status_code=201)
def create_incident(body: S.IncidentCreateIn, store: Store = Depends(store_dep)):
    if body.source_id not in SOURCES:
        raise HTTPException(422, f"Unknown source {body.source_id!r}")
    if body.type not in INCIDENT_TYPES:
        raise HTTPException(422, f"Unknown incident type {body.type!r}")
    identifiers = _validate_identifiers(body.identifiers)
    with store.lock:
        disc = body.discovered_date or body.breach_date
        nums = [int(i.id.rsplit("-", 1)[1]) for i in store.state.incidents if i.id.startswith("INC-") and i.id.rsplit("-", 1)[1].isdigit()]
        inc = Incident(id=f"INC-{disc.year}-{(max(nums) if nums else 0) + 1:02d}", title=body.title.strip(), source_id=body.source_id, type=body.type,
                       status=body.status, breach_date=body.breach_date, discovered_date=disc, published_on=body.published_on,
                       description=body.description, identifiers=identifiers, reported_total=body.reported_total, created_at=datetime.now())
        store.state.incidents.append(inc)
        store.audit("admin", "incident.create", f"{inc.id} {inc.title}")
        store.save()
        return _incident_admin(store, inc)


@router.patch("/incidents/{incident_id}", response_model=S.AdminIncident)
def patch_incident(incident_id: str, body: S.IncidentPatchIn, store: Store = Depends(store_dep)):
    with store.lock:
        inc = _get_incident(store, incident_id)
        data = body.model_dump(exclude_unset=True)
        if "type" in data and data["type"] not in INCIDENT_TYPES:
            raise HTTPException(422, "Unknown incident type")
        if data.pop("identifiers", None) is not None:
            inc.identifiers = _validate_identifiers(body.identifiers or [])
        for k, v in data.items():
            if v is not None or k == "published_on":  # an explicit null only makes sense for the optional 'published_on'
                setattr(inc, k, v)
        services.reevaluate_consents(store, list(inc.affected))
        store.audit("admin", "incident.update", f"{inc.id} ({', '.join(body.model_dump(exclude_unset=True))})")
        store.save()
        return _incident_admin(store, inc)


@router.delete("/incidents/{incident_id}", status_code=204)
def delete_incident(incident_id: str, store: Store = Depends(store_dep)):
    with store.lock:
        inc = _get_incident(store, incident_id)
        pids = list(inc.affected)
        store.state.incidents.remove(inc)
        services.reevaluate_consents(store, pids)
        store.audit("admin", "incident.delete", f"{inc.id} {inc.title}")
        store.save()


# --------------------------------------------------------------------------- mark / unmark leaks
def _apply_mark(store: Store, inc: Incident, pid: str, record_ids: list[str], now: datetime) -> tuple[bool, int, int]:
    """returns (patient newly added, records newly marked, alerts created)"""
    aff = inc.affected.get(pid)
    new_patient = aff is None
    if aff is None:
        aff = inc.affected[pid] = Affected(record_ids=[], added_at=now)
    fresh = [r for r in dict.fromkeys(record_ids) if r not in aff.record_ids]
    aff.record_ids.extend(fresh)
    alerts = services.notify_exposure(store, inc, pid, new_patient, len(fresh), now) if (new_patient or fresh) else 0
    return new_patient, len(fresh), alerts


@router.post("/incidents/{incident_id}/exposures", response_model=S.MarkResult)
def mark_leaked(incident_id: str, body: S.MarkIn, store: Store = Depends(store_dep)):
    """Mark records of one person as leaked in an incident (an empty list = identity-only exposure)."""
    with store.lock:
        inc = _get_incident(store, incident_id)
        p = _get_patient(store, body.patient_id)
        valid = {r.id for r in store.records_of(p.id)}
        bad = [r for r in body.record_ids if r not in valid]
        if bad:
            raise HTTPException(422, f"Records do not belong to {p.id}: {', '.join(bad[:5])}")
        now = datetime.now()
        new_p, n, alerts = _apply_mark(store, inc, p.id, body.record_ids, now)
        c_alerts = services.reevaluate_consents(store, [p.id], now)
        store.audit("admin", "leak.mark", f"{inc.id}: {n} record(s) of {p.id} ({p.name}) marked as leaked")
        store.save()
        return S.MarkResult(incident_id=inc.id, patients_added=int(new_p), records_marked=n, alerts_created=alerts, consent_alerts=c_alerts)


@router.post("/incidents/{incident_id}/exposures/remove", response_model=S.UnmarkResult)
def unmark_leaked(incident_id: str, body: S.UnmarkIn, store: Store = Depends(store_dep)):
    """Retract records (or the whole person) from an incident, e.g. after a false positive."""
    with store.lock:
        inc = _get_incident(store, incident_id)
        aff = inc.affected.get(body.patient_id)
        if aff is None:
            raise HTTPException(404, "This person is not part of the incident")
        removed_patients = removed_records = 0
        if body.record_ids is None:
            removed_records = len(aff.record_ids)
            del inc.affected[body.patient_id]
            removed_patients = 1
        else:
            drop = set(body.record_ids)
            removed_records = sum(1 for r in aff.record_ids if r in drop)
            aff.record_ids = [r for r in aff.record_ids if r not in drop]
        c_alerts = services.reevaluate_consents(store, [body.patient_id])
        store.audit("admin", "leak.unmark", f"{inc.id}: {removed_records} record(s) of {body.patient_id} retracted"
                    + (" (person removed)" if removed_patients else ""))
        store.save()
        return S.UnmarkResult(incident_id=inc.id, patients_removed=removed_patients, records_unmarked=removed_records, consent_alerts=c_alerts)


@router.post("/incidents/{incident_id}/exposures/bulk", response_model=S.MarkResult)
def bulk_mark(incident_id: str, body: S.BulkMarkIn, store: Store = Depends(store_dep)):
    """Simulate a breach: mark everything the custodian holds (optionally filtered) for many people at once."""
    with store.lock:
        inc = _get_incident(store, incident_id)
        wanted = set(body.patient_ids) if body.patient_ids else {p.id for p in store.state.patients}
        cats = set(body.categories) if body.categories else None
        per_patient: dict[str, list[str]] = {}
        for pid in sorted(wanted):
            _get_patient(store, pid)
            ids = [r.id for r in store.records_of(pid)
                   if (r.source_id == inc.source_id or inc.source_id in r.copies_at)
                   and (cats is None or r.category in cats) and (not body.only_before_breach or r.date <= inc.breach_date)]
            if ids:
                per_patient[pid] = ids
        chosen = sorted(per_patient)
        k = round(len(chosen) * body.fraction)
        chosen = sorted(random.Random(body.seed).sample(chosen, k)) if k < len(chosen) else chosen
        now = datetime.now()
        total = MarkTotals()
        for pid in chosen:
            new_p, n, a = _apply_mark(store, inc, pid, per_patient[pid], now)
            total.patients += int(new_p)
            total.records += n
            total.alerts += a
        total.consent_alerts = services.reevaluate_consents(store, chosen, now)
        store.audit("admin", "leak.bulk", f"{inc.id}: simulated breach - {total.records} record(s) of {len(chosen)} person(s) marked")
        store.save()
        return S.MarkResult(incident_id=inc.id, patients_added=total.patients, records_marked=total.records, alerts_created=total.alerts,
                            consent_alerts=total.consent_alerts)


class MarkTotals:
    def __init__(self):
        self.patients = self.records = self.alerts = self.consent_alerts = 0
