/** TypeScript mirror of backend/app/schemas.py (see docs/openapi.json). */

export type RiskLevel = 'low' | 'moderate' | 'high' | 'critical';
export type Severity = 'info' | 'low' | 'medium' | 'high';
export type Identifiability = 'identified' | 'pseudonymised';

// ------------------------------------------------------------------ catalogue
export interface LevelOut { id: string; label: string; bits: number; sens_factor: number }
export interface CategoryOut {
  id: string; label: string; group: string; group_label: string; description: string;
  sensitivity: number; permanent: boolean; time_series: boolean; levels: LevelOut[];
}
export interface CategoryRef { id: string; label: string; group: string; sensitivity: number }
export interface SourceOut { id: string; name: string; kind: string; kind_label: string; city: string; description: string }
export interface RiskThreshold { level: RiskLevel; label: string; min_score: number; max_score: number; description: string }
export interface Meta {
  app: string; version: string; population: number; bits_needed: number; categories: CategoryOut[];
  sources: SourceOut[]; incident_types: Record<string, string>; thresholds: RiskThreshold[];
  demo_otp: string; disclaimer: string;
}

// ------------------------------------------------------------------ incidents
export interface IdentifierOut { category: string; label: string; level: string; level_label: string }
export interface IncidentPublic {
  id: string; title: string; source: SourceOut; type: string; type_label: string; status: string;
  breach_date: string; discovered_date: string; published_on: string | null; description: string;
  identifiability: Identifiability; identifiers: IdentifierOut[]; categories_exposed: CategoryRef[];
  reported_total: number; demo_affected: number;
}
export interface PublicStats {
  incidents: number; reported_people_total: number; sources: number;
  latest_incident: IncidentPublic | null; categories_most_leaked: CategoryRef[];
}

// -------------------------------------------------------------------- person
export interface PatientOut {
  id: string; insurance_id: string; first_name: string; last_name: string; name: string; sex: string;
  birth_date: string; age: number; street: string; postal_code: string; city: string; state: string;
  email: string; phone: string; insurer: string;
}
export interface PersonaOut { id: string; name: string; insurance_id: string; age: number; city: string; blurb: string; tags: string[] }
export interface RequestCodeOut { challenge_id: string; masked_name: string; delivery: string; hint: string }
export interface TokenOut { token: string; patient: PatientOut }
export interface IncidentRef { id: string; title: string; date: string }
export interface RecordOut {
  id: string; source_id: string; source_name: string; category: string; category_label: string; group: string;
  title: string; value: string | null; detail: string | null; date: string; meta: Record<string, string>;
  leaked: boolean; leaked_in: IncidentRef[];
}

// -------------------------------------------------------------------- studies
export interface StudyItemOut {
  category: string; label: string; group: string; sensitivity: number; required: boolean;
  default_level: string; allowed_levels: LevelOut[]; reason: string;
}
export interface StudyOut {
  id: string; title: string; short_title: string; institution: string; principal_investigator: string;
  summary: string; purpose: string; duration_months: number; retention_years: number; participants_target: number;
  pseudonymisation: string; safeguards: string[]; third_party_sharing: string | null; legal_basis: string;
  ethics_approval: string; exposure_likelihood: string; requested: StudyItemOut[]; tags: string[];
}
export interface Selection { category: string; level: string }
export interface RiskScores {
  bits: number; crowd_size: number; reid_probability: number; reid_score: number; harm_score: number;
  overall: number; level: RiskLevel;
}
export interface RiskItem {
  category: string; label: string; group: string; level: string; level_label: string; required: boolean;
  bits: number; sensitivity: number; has_data: boolean; leaked: boolean; leak_coverage: number;
  leaked_in: IncidentRef[]; linked_bits: number; record_count: number; preview: string;
}
export interface Driver { id: string; title: string; text: string; severity: Severity; points: number; categories: string[]; incidents: IncidentRef[] }
export interface Suggestion {
  kind: 'drop' | 'coarsen'; category: string; label: string; from_level: string | null; to_level: string | null;
  new_overall: number; new_level: RiskLevel; reduction: number;
}
export interface RiskEvaluation {
  study_id: string; patient_id: string; selections: Selection[]; population: number; bits_needed: number;
  baseline: RiskScores; current: RiskScores; delta: number; summary: string; items: RiskItem[];
  drivers: Driver[]; suggestions: Suggestion[]; exposure_likelihood: string; leak_incident_count: number;
}

// ------------------------------------------------------------------- exposure
export interface ExposureCategory {
  category: string; label: string; group: string; sensitivity: number; records_leaked: number;
  records_total: number; incident_ids: string[]; identified: boolean;
}
export interface ExposureIncident {
  incident: IncidentPublic; role: Identifiability; impact: number; records_leaked: number;
  categories: ExposureCategory[]; identifiers: IdentifierOut[]; added_at: string; meaning: string;
}
export interface TimelinePoint {
  date: string; incident_id: string; title: string; exposure_after: number; level_after: RiskLevel; new_categories: string[];
}
export interface Linkage {
  incident_id: string; title: string; status: 'linkable' | 'possible' | 'unlikely'; crowd_size: number; bits: number;
  shared_categories: string[]; linked_with: IncidentRef[]; text: string;
}
export interface Insight { id: string; title: string; text: string; severity: Severity; incidents: IncidentRef[]; categories: string[] }
export interface ActionItem { id: string; title: string; text: string; priority: 1 | 2 | 3 }
export interface ExposureTotals {
  incidents: number; identified_incidents: number; pseudonymised_incidents: number; categories: number;
  records_leaked: number; records_total: number; first_leak: string | null; latest_leak: string | null;
}
export interface ExposureReport {
  patient: PatientOut; generated_at: string; exposure_index: number; level: RiskLevel; headline: string;
  totals: ExposureTotals; incidents: ExposureIncident[]; categories: ExposureCategory[]; timeline: TimelinePoint[];
  linkage: Linkage[]; insights: Insight[]; actions: ActionItem[];
}

// -------------------------------------------------------------------- admin
export interface AdminPatientRow {
  id: string; name: string; age: number; sex: string; city: string; insurance_id: string; tags: string[];
  incidents: number; records_total: number; records_leaked: number; exposure_index: number; level: RiskLevel | null;
}
export interface AdminPatientDetail { patient: PatientOut; blurb: string; records: RecordOut[]; exposure: ExposureReport }
export interface AffectedRow { patient_id: string; name: string; record_count: number; categories: CategoryRef[]; added_at: string }
export interface AdminIncident { incident: IncidentPublic; affected_patients: number; affected_records: number; affected: AffectedRow[] }
export interface IncidentCreate {
  title: string; source_id: string; type: string; status: 'confirmed' | 'suspected'; breach_date: string;
  discovered_date?: string | null; published_on?: string | null; description: string; identifiers: Selection[]; reported_total: number;
}
export interface MarkResult { incident_id: string; patients_added: number; records_marked: number; alerts_created: number; consent_alerts: number }
export interface UnmarkResult { incident_id: string; patients_removed: number; records_unmarked: number; consent_alerts: number }
export interface BulkMark {
  patient_ids?: string[] | null; categories?: string[] | null; only_before_breach: boolean; fraction: number; seed: number;
}
export interface AuditOut { ts: string; actor: string; action: string; details: string }
export interface Overview {
  patients: number; incidents: number; records_total: number; exposed_patients: number; exposed_records: number;
  identified_incidents: number; pseudonymised_incidents: number; active_consents: number;
  by_source: { source_id: string; name: string; incidents: number; exposed_patients: number; exposed_records: number }[];
  by_category: { category: string; label: string; group: string; exposed_records: number; exposed_patients: number }[];
  by_level: Record<string, number>;
  by_month: { month: string; incidents: number; exposed_records: number }[];
  top_patients: AdminPatientRow[]; recent_activity: AuditOut[];
}

// ------------------------------------------------------------ Android app download
export interface AndroidAppInfo {
  available: boolean; filename: string | null; download_url: string | null; size_bytes: number | null; sha256: string | null;
  package: string | null; version_name: string | null; version_code: number | null; min_sdk: number | null; built_at: string | null;
}
