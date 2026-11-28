"""A few pre-existing consents so the Android app has history on first start."""
from __future__ import annotations

from datetime import datetime, time, date

from . import risk
from . import schemas as S
from .models import Alert, Consent, Selection

SEED = [
    ("P-1001", "STUDY-DIAB", date(2023, 9, 5)),  # consented BEFORE any leak -> risk grew since
    ("P-1002", "STUDY-VAX", date(2025, 10, 2)),
    ("P-1004", "STUDY-SLEEP", date(2026, 3, 18)),
]


def add_seed_consents(store) -> None:
    for pid, sid, d in SEED:
        patient, study = store.patient(pid), store.study(sid)
        ev = risk.evaluate_release(patient, store.records_of(pid), store.state.incidents, study, None, as_of=d)
        granted = datetime.combine(d, time(11, 0))
        c = Consent(id=f"CON-{pid[2:]}-{sid[6:9]}", patient_id=pid, study_id=sid, granted_at=granted,
                    selections=[Selection(category=s.category, level=s.level) for s in ev.selections],
                    risk_at_consent=ev.current.model_dump(), last_level=ev.current.level)
        store.state.consents.append(c)
        now = risk.evaluate_release(patient, store.records_of(pid), store.state.incidents, study, None).current
        c.last_level = now.level  # the alert below (if any) already tells the user about the change
        if now.level != ev.current.level and now.overall > ev.current.overall:
            newest = max((i for i in risk.affecting(pid, store.state.incidents) if i.discovered_date > d), key=lambda i: i.discovered_date)
            store.state.alerts.append(Alert(
                id=f"AL-{pid[2:]}-C1", patient_id=pid, kind="consent_risk", consent_id=c.id,
                created_at=datetime.combine(newest.discovered_date, time(9, 0)),
                title=f"Risk of your participation in {study.short_title} increased",
                body=f"After '{newest.title}' the risk rose from {risk.LEVEL_LABEL[ev.current.level].lower()} to {risk.LEVEL_LABEL[now.level].lower()} "
                     f"({now.overall}/100). You may want to review or withdraw your consent."))
