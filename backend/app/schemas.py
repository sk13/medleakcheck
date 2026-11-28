"""API request / response schemas (the contract the three clients code against)."""
from __future__ import annotations

from datetime import date, datetime
from typing import Literal, Optional

from pydantic import BaseModel, Field

RiskLevel = Literal["low", "moderate", "high", "critical"]
Severity = Literal["info", "low", "medium", "high"]


# ----------------------------------------------------------------- catalogue --
class LevelOut(BaseModel):
    id: str
    label: str
    bits: float
    sens_factor: float


class CategoryOut(BaseModel):
    id: str
    label: str
    group: str
    group_label: str
    description: str
    sensitivity: int
    permanent: bool
    time_series: bool
    levels: list[LevelOut]


class CategoryRef(BaseModel):
    id: str
    label: str
    group: str
    sensitivity: int


class SourceOut(BaseModel):
    id: str
    name: str
    kind: str
    kind_label: str
    city: str
    description: str


class RiskThreshold(BaseModel):
    level: RiskLevel
    label: str
    min_score: int
    max_score: int
    description: str


class Meta(BaseModel):
    app: str
    version: str
    population: int
    bits_needed: float
    categories: list[CategoryOut]
    sources: list[SourceOut]
    incident_types: dict[str, str]
    thresholds: list[RiskThreshold]
    demo_otp: str
    disclaimer: str


# ----------------------------------------------------------------- incidents --
class IdentifierOut(BaseModel):
    category: str
    label: str
    level: str
    level_label: str


class IncidentPublic(BaseModel):
    id: str
    title: str
    source: SourceOut
    type: str
    type_label: str
    status: str
    breach_date: date
    discovered_date: date
    published_on: Optional[str]
    description: str
    identifiability: Literal["identified", "pseudonymised"]
    identifiers: list[IdentifierOut]
    categories_exposed: list[CategoryRef]
    reported_total: int
    demo_affected: int


class PublicStats(BaseModel):
    incidents: int
    reported_people_total: int
    sources: int
    latest_incident: Optional[IncidentPublic]
    categories_most_leaked: list[CategoryRef]


# ------------------------------------------------------------------- patient --
class PatientOut(BaseModel):
    id: str
    insurance_id: str
    first_name: str
    last_name: str
    name: str
    sex: str
    birth_date: date
    age: int
    street: str
    postal_code: str
    city: str
    state: str
    email: str
    phone: str
    insurer: str


class PersonaOut(BaseModel):
    id: str
    name: str
    insurance_id: str
    age: int
    city: str
    blurb: str
    tags: list[str]


class RequestCodeIn(BaseModel):
    insurance_id: str


class RequestCodeOut(BaseModel):
    challenge_id: str
    masked_name: str
    delivery: str
    hint: str


class VerifyIn(BaseModel):
    challenge_id: str
    code: str


class DemoLoginIn(BaseModel):
    patient_id: str


class TokenOut(BaseModel):
    token: str
    patient: PatientOut


class IncidentRef(BaseModel):
    id: str
    title: str
    date: date


class RecordOut(BaseModel):
    id: str
    source_id: str
    source_name: str
    category: str
    category_label: str
    group: str
    title: str
    value: Optional[str]
    detail: Optional[str]
    date: date
    meta: dict[str, str]
    leaked: bool
    leaked_in: list[IncidentRef]


# -------------------------------------------------------------------- studies --
class StudyItemOut(BaseModel):
    category: str
    label: str
    group: str
    sensitivity: int
    required: bool
    default_level: str
    allowed_levels: list[LevelOut]
    reason: str


class StudyOut(BaseModel):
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
    third_party_sharing: Optional[str]
    legal_basis: str
    ethics_approval: str
    exposure_likelihood: str
    requested: list[StudyItemOut]
    tags: list[str]


class SelectionIn(BaseModel):
    category: str
    level: str


class EvaluateIn(BaseModel):
    selections: Optional[list[SelectionIn]] = Field(
        default=None,
        description="Data the person is willing to share. Omit to evaluate the minimum request (required items only, default granularity).",
    )


class RiskScores(BaseModel):
    bits: float = Field(description="Identifying information (bits) an adversary can match")
    crowd_size: int = Field(description="How many people in the population would fit the released profile")
    reid_probability: float
    reid_score: int
    harm_score: int
    overall: int
    level: RiskLevel


class RiskItem(BaseModel):
    category: str
    label: str
    group: str
    level: str
    level_label: str
    required: bool
    bits: float
    sensitivity: int
    has_data: bool = Field(description="False if the person has no data in this category (nothing would be shared)")
    leaked: bool
    leak_coverage: float
    leaked_in: list[IncidentRef]
    linked_bits: float
    record_count: int
    preview: str


class Driver(BaseModel):
    id: str
    title: str
    text: str
    severity: Severity
    points: int
    categories: list[str]
    incidents: list[IncidentRef]


class Suggestion(BaseModel):
    kind: Literal["drop", "coarsen"]
    category: str
    label: str
    from_level: Optional[str]
    to_level: Optional[str]
    new_overall: int
    new_level: RiskLevel
    reduction: int


class RiskEvaluation(BaseModel):
    study_id: str
    patient_id: str
    selections: list[SelectionIn]
    population: int
    bits_needed: float
    baseline: RiskScores = Field(description="Risk if NO data of this person had been leaked")
    current: RiskScores = Field(description="Risk given the leaks known today")
    delta: int
    summary: str
    items: list[RiskItem]
    drivers: list[Driver]
    suggestions: list[Suggestion]
    exposure_likelihood: str
    leak_incident_count: int


# ------------------------------------------------------------------ consents --
class ConsentCreateIn(BaseModel):
    study_id: str
    selections: list[SelectionIn]


class ConsentOut(BaseModel):
    id: str
    study_id: str
    study_title: str
    institution: str
    status: Literal["active", "withdrawn"]
    granted_at: datetime
    withdrawn_at: Optional[datetime]
    selections: list[SelectionIn]
    risk_at_consent: RiskScores
    risk_now: RiskScores
    risk_change: Literal["same", "up", "down"]
    new_leaks_since: list[IncidentRef]


class AlertOut(BaseModel):
    id: str
    kind: str
    title: str
    body: str
    created_at: datetime
    read: bool
    incident_id: Optional[str]
    consent_id: Optional[str]


# ------------------------------------------------------------------ exposure --
class ExposureCategory(BaseModel):
    category: str
    label: str
    group: str
    sensitivity: int
    records_leaked: int
    records_total: int
    incident_ids: list[str]
    identified: bool


class ExposureIncident(BaseModel):
    incident: IncidentPublic
    role: Literal["identified", "pseudonymised"]
    impact: int
    records_leaked: int
    categories: list[ExposureCategory]
    identifiers: list[IdentifierOut]
    added_at: datetime
    meaning: str


class TimelinePoint(BaseModel):
    date: date
    incident_id: str
    title: str
    exposure_after: int
    level_after: RiskLevel
    new_categories: list[str]


class Linkage(BaseModel):
    incident_id: str
    title: str
    status: Literal["linkable", "possible", "unlikely"]
    crowd_size: int
    bits: float
    shared_categories: list[str]
    linked_with: list[IncidentRef]
    text: str


class Insight(BaseModel):
    id: str
    title: str
    text: str
    severity: Severity
    incidents: list[IncidentRef]
    categories: list[str]


class ActionItem(BaseModel):
    id: str
    title: str
    text: str
    priority: Literal[1, 2, 3]


class ExposureTotals(BaseModel):
    incidents: int
    identified_incidents: int
    pseudonymised_incidents: int
    categories: int
    records_leaked: int
    records_total: int
    first_leak: Optional[date]
    latest_leak: Optional[date]


class ExposureReport(BaseModel):
    patient: PatientOut
    generated_at: datetime
    exposure_index: int
    level: RiskLevel
    headline: str
    totals: ExposureTotals
    incidents: list[ExposureIncident]
    categories: list[ExposureCategory]
    timeline: list[TimelinePoint]
    linkage: list[Linkage]
    insights: list[Insight]
    actions: list[ActionItem]


# --------------------------------------------------------------------- admin --
class AdminPatientRow(BaseModel):
    id: str
    name: str
    age: int
    sex: str
    city: str
    insurance_id: str
    tags: list[str]
    incidents: int
    records_total: int
    records_leaked: int
    exposure_index: int
    level: Optional[RiskLevel]


class AdminPatientDetail(BaseModel):
    patient: PatientOut
    blurb: str
    records: list[RecordOut]
    exposure: ExposureReport


class IncidentCreateIn(BaseModel):
    title: str
    source_id: str
    type: str = "hacking"
    status: Literal["confirmed", "suspected"] = "confirmed"
    breach_date: date
    discovered_date: Optional[date] = None
    published_on: Optional[str] = None
    description: str = ""
    identifiers: list[SelectionIn] = Field(default_factory=list)
    reported_total: int = 0


class IncidentPatchIn(BaseModel):
    title: Optional[str] = None
    type: Optional[str] = None
    status: Optional[Literal["confirmed", "suspected"]] = None
    breach_date: Optional[date] = None
    discovered_date: Optional[date] = None
    published_on: Optional[str] = None
    description: Optional[str] = None
    identifiers: Optional[list[SelectionIn]] = None
    reported_total: Optional[int] = None


class AffectedRow(BaseModel):
    patient_id: str
    name: str
    record_count: int
    categories: list[CategoryRef]
    added_at: datetime


class AdminIncident(BaseModel):
    incident: IncidentPublic
    affected_patients: int
    affected_records: int
    affected: list[AffectedRow]


class MarkIn(BaseModel):
    patient_id: str
    record_ids: list[str] = Field(default_factory=list, description="Records to mark as leaked (may be empty: identity-only exposure)")


class UnmarkIn(BaseModel):
    patient_id: str
    record_ids: Optional[list[str]] = Field(default=None, description="Omit to remove the person from the incident entirely")


class BulkMarkIn(BaseModel):
    patient_ids: Optional[list[str]] = Field(default=None, description="Omit for all patients")
    categories: Optional[list[str]] = Field(default=None, description="Record categories to mark; omit for everything the custodian holds")
    only_before_breach: bool = True
    fraction: float = Field(default=1.0, ge=0.0, le=1.0, description="Share of the matching patients that is affected")
    seed: int = 1


class MarkResult(BaseModel):
    incident_id: str
    patients_added: int
    records_marked: int
    alerts_created: int
    consent_alerts: int


class UnmarkResult(BaseModel):
    incident_id: str
    patients_removed: int
    records_unmarked: int
    consent_alerts: int


class AuditOut(BaseModel):
    ts: datetime
    actor: str
    action: str
    details: str


class OverviewBySource(BaseModel):
    source_id: str
    name: str
    incidents: int
    exposed_patients: int
    exposed_records: int


class OverviewByCategory(BaseModel):
    category: str
    label: str
    group: str
    exposed_records: int
    exposed_patients: int


class OverviewMonth(BaseModel):
    month: str
    incidents: int
    exposed_records: int


class Overview(BaseModel):
    patients: int
    incidents: int
    records_total: int
    exposed_patients: int
    exposed_records: int
    identified_incidents: int
    pseudonymised_incidents: int
    active_consents: int
    by_source: list[OverviewBySource]
    by_category: list[OverviewByCategory]
    by_level: dict[str, int]
    by_month: list[OverviewMonth]
    top_patients: list[AdminPatientRow]
    recent_activity: list[AuditOut]


# ------------------------------------------------------------------- Android app download
class AndroidAppInfo(BaseModel):
    available: bool = Field(description="False if this deployment does not bundle the Android APK")
    filename: Optional[str] = None
    download_url: Optional[str] = Field(default=None, description="Relative URL of the APK (works behind reverse proxies)")
    size_bytes: Optional[int] = None
    sha256: Optional[str] = None
    package: Optional[str] = None
    version_name: Optional[str] = None
    version_code: Optional[int] = None
    min_sdk: Optional[int] = None
    built_at: Optional[datetime] = None
