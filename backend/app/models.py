"""Persisted domain state (stored as JSON). All data in here is synthetic."""
from __future__ import annotations

from datetime import date, datetime
from typing import Literal, Optional

from pydantic import BaseModel, Field


class Patient(BaseModel):
    id: str
    insurance_id: str
    first_name: str
    last_name: str
    sex: Literal["female", "male", "diverse"]
    birth_date: date
    street: str
    postal_code: str
    city: str
    state: str
    email: str
    phone: str
    insurer: str
    blurb: str = ""
    tags: list[str] = Field(default_factory=list)
    rare_bits: float = 0.0  # extra identifying bits caused by a rare diagnosis
    wearable: bool = False

    @property
    def name(self) -> str:
        return f"{self.first_name} {self.last_name}"


class Record(BaseModel):
    id: str
    patient_id: str
    source_id: str
    category: str
    title: str
    value: Optional[str] = None
    detail: Optional[str] = None
    date: date
    meta: dict[str, str] = Field(default_factory=dict)
    copies_at: list[str] = Field(default_factory=list)  # other custodians holding a copy


class Identifier(BaseModel):
    """An identity category that is part of a leaked file, with its granularity."""
    category: str
    level: str = "full"


class Affected(BaseModel):
    record_ids: list[str] = Field(default_factory=list)
    added_at: datetime


class Incident(BaseModel):
    id: str
    title: str
    source_id: str
    type: str
    status: Literal["confirmed", "suspected"] = "confirmed"
    breach_date: date
    discovered_date: date
    published_on: Optional[str] = None
    description: str = ""
    identifiers: list[Identifier] = Field(default_factory=list)
    reported_total: int = 0  # people affected overall (the demo only models a handful)
    affected: dict[str, Affected] = Field(default_factory=dict)  # patient_id -> exposure
    created_at: datetime


class StudyItem(BaseModel):
    category: str
    required: bool = True
    default_level: str
    allowed_levels: list[str]
    reason: str = ""


class Study(BaseModel):
    id: str
    title: str
    short_title: str
    institution: str
    principal_investigator: str
    summary: str
    purpose: str
    duration_months: int
    retention_years: int
    participants_target: int
    pseudonymisation: str
    safeguards: list[str]
    third_party_sharing: Optional[str] = None
    legal_basis: str = "Explicit consent (GDPR Art. 9(2)(a))"
    ethics_approval: str = ""
    exposure_likelihood: Literal["low", "medium", "high"] = "medium"
    requested: list[StudyItem]
    tags: list[str] = Field(default_factory=list)


class Selection(BaseModel):
    category: str
    level: str


class Consent(BaseModel):
    id: str
    patient_id: str
    study_id: str
    status: Literal["active", "withdrawn"] = "active"
    granted_at: datetime
    withdrawn_at: Optional[datetime] = None
    selections: list[Selection]
    risk_at_consent: dict = Field(default_factory=dict)
    last_level: str = "low"


class Alert(BaseModel):
    id: str
    patient_id: str
    kind: Literal["new_leak", "leak_update", "consent_risk"]
    title: str
    body: str
    created_at: datetime
    read: bool = False
    incident_id: Optional[str] = None
    consent_id: Optional[str] = None


class AuditEntry(BaseModel):
    ts: datetime
    actor: str
    action: str
    details: str


class State(BaseModel):
    version: int = 1
    seeded_at: datetime
    patients: list[Patient] = Field(default_factory=list)
    records: list[Record] = Field(default_factory=list)
    incidents: list[Incident] = Field(default_factory=list)
    studies: list[Study] = Field(default_factory=list)
    consents: list[Consent] = Field(default_factory=list)
    alerts: list[Alert] = Field(default_factory=list)
    audit: list[AuditEntry] = Field(default_factory=list)
