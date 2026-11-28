"""In-memory store with JSON snapshot persistence, plus stateless demo authentication."""
from __future__ import annotations

import hashlib
import hmac
import json
import os
import threading
from datetime import date, datetime, time
from pathlib import Path
from typing import Optional

from .models import AuditEntry, Consent, Incident, Patient, Record, State, Study
from .synthetic import build_state

DEMO_OTP = "123456"
SECRET = os.environ.get("MEDLEAKCHECK_SECRET", "medleakcheck-demo-secret").encode()


def _sig(*parts: str) -> str:
    return hmac.new(SECRET, "|".join(parts).encode(), hashlib.sha256).hexdigest()[:24]


def make_token(patient_id: str) -> str:
    return f"{patient_id}.{_sig('token', patient_id)}"


def check_token(token: str) -> Optional[str]:
    pid, _, sig = token.partition(".")
    return pid if sig and hmac.compare_digest(sig, _sig("token", pid)) else None


def make_challenge(patient_id: str) -> str:
    return f"{patient_id}.{_sig('challenge', patient_id)}"


def check_challenge(challenge: str) -> Optional[str]:
    pid, _, sig = challenge.partition(".")
    return pid if sig and hmac.compare_digest(sig, _sig("challenge", pid)) else None


class Store:
    def __init__(self, path: Optional[Path]):
        self.path = path
        self.lock = threading.RLock()
        self.state: State = None  # type: ignore[assignment]
        self._patients: dict[str, Patient] = {}
        self._records: dict[str, list[Record]] = {}
        self.load()

    # ---------------------------------------------------------------------------- lifecycle
    def load(self) -> None:
        with self.lock:
            if self.path and self.path.exists():
                try:
                    self.state = State.model_validate_json(self.path.read_text())
                    self._reindex()
                    return
                except Exception as exc:  # corrupt or outdated snapshot -> reseed
                    print(f"[store] could not load {self.path}: {exc}; reseeding")
            self.reset(save=True)

    def reset(self, save: bool = True) -> None:
        from .seed_consents import add_seed_consents  # local import avoids a cycle

        with self.lock:
            self.state = build_state()
            self._reindex()
            add_seed_consents(self)
            self.audit("system", "reset", "Demo data re-generated from seed")
            if save:
                self.save()

    def save(self) -> None:
        if not self.path:
            return
        with self.lock:
            self.path.parent.mkdir(parents=True, exist_ok=True)
            tmp = self.path.with_suffix(".tmp")
            tmp.write_text(self.state.model_dump_json(indent=None))
            tmp.replace(self.path)

    def _reindex(self) -> None:
        self._patients = {p.id: p for p in self.state.patients}
        self._records = {}
        for r in self.state.records:
            self._records.setdefault(r.patient_id, []).append(r)

    # ------------------------------------------------------------------------------ lookups
    def patient(self, pid: str) -> Patient:
        try:
            return self._patients[pid]
        except KeyError:
            raise KeyError(f"Unknown patient {pid}")

    def find_patient_by_insurance(self, insurance_id: str) -> Optional[Patient]:
        wanted = insurance_id.strip().upper()
        return next((p for p in self.state.patients if p.insurance_id.upper() == wanted), None)

    def records_of(self, pid: str) -> list[Record]:
        return self._records.get(pid, [])

    def incident(self, iid: str) -> Incident:
        for i in self.state.incidents:
            if i.id == iid:
                return i
        raise KeyError(f"Unknown incident {iid}")

    def study(self, sid: str) -> Study:
        for s in self.state.studies:
            if s.id == sid:
                return s
        raise KeyError(f"Unknown study {sid}")

    def consent(self, cid: str) -> Consent:
        for c in self.state.consents:
            if c.id == cid:
                return c
        raise KeyError(f"Unknown consent {cid}")

    def record_index(self) -> dict[str, Record]:
        return {r.id: r for r in self.state.records}

    # ------------------------------------------------------------------------------- audit
    def audit(self, actor: str, action: str, details: str) -> None:
        self.state.audit.append(AuditEntry(ts=datetime.now(), actor=actor, action=action, details=details))
        del self.state.audit[:-500]


_store: Optional[Store] = None


def get_store() -> Store:
    global _store
    if _store is None:
        data_dir = os.environ.get("MEDLEAKCHECK_DATA_DIR")
        _store = Store(Path(data_dir) / "state.json" if data_dir else None)
    return _store


def set_store(store: Optional[Store]) -> None:
    global _store
    _store = store
