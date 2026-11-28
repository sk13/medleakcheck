import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  AdminIncident, AdminPatientDetail, AndroidAppInfo, AdminPatientRow, AuditOut, BulkMark, ExposureReport, IncidentCreate,
  IncidentPublic, MarkResult, Meta, Overview, PatientOut, PersonaOut, PublicStats, RecordOut, RequestCodeOut,
  RiskEvaluation, Selection, StudyOut, TokenOut, UnmarkResult,
} from './models';

/** Typed client for the MedLeakCheck API. All paths are relative (`/api`), proxied in dev and by nginx in Docker. */
@Injectable({ providedIn: 'root' })
export class ApiClient {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';

  private get<T>(path: string, params?: Record<string, string>) {
    return firstValueFrom(this.http.get<T>(this.base + path, { params }));
  }
  private post<T>(path: string, body: unknown = {}) {
    return firstValueFrom(this.http.post<T>(this.base + path, body));
  }

  // ---- public ----------------------------------------------------------------------------
  meta() { return this.get<Meta>('/meta'); }
  stats() { return this.get<PublicStats>('/stats'); }
  incidents() { return this.get<IncidentPublic[]>('/incidents'); }
  incident(id: string) { return this.get<IncidentPublic>(`/incidents/${id}`); }
  studies() { return this.get<StudyOut[]>('/studies'); }
  personas() { return this.get<PersonaOut[]>('/demo/personas'); }
  androidApp() { return this.get<AndroidAppInfo>('/app/android'); }

  // ---- auth ------------------------------------------------------------------------------
  requestCode(insuranceId: string) { return this.post<RequestCodeOut>('/auth/request-code', { insurance_id: insuranceId }); }
  verify(challengeId: string, code: string) { return this.post<TokenOut>('/auth/verify', { challenge_id: challengeId, code }); }

  // ---- signed-in person (token added by the interceptor) -----------------------------------
  me() { return this.get<PatientOut>('/me'); }
  exposure() { return this.get<ExposureReport>('/me/exposure'); }

  // ---- console ---------------------------------------------------------------------------
  overview() { return this.get<Overview>('/admin/overview'); }
  audit(limit = 50) { return this.get<AuditOut[]>('/admin/audit', { limit: String(limit) }); }
  reset() { return firstValueFrom(this.http.post<void>(this.base + '/admin/reset', {})); }
  adminPatients() { return this.get<AdminPatientRow[]>('/admin/patients'); }
  adminPatient(id: string) { return this.get<AdminPatientDetail>(`/admin/patients/${id}`); }
  previewRisk(patientId: string, studyId: string, selections?: Selection[]) {
    return this.post<RiskEvaluation>(`/admin/patients/${patientId}/studies/${studyId}/evaluate`, selections ? { selections } : {});
  }
  adminIncidents() { return this.get<AdminIncident[]>('/admin/incidents'); }
  adminIncident(id: string) { return this.get<AdminIncident>(`/admin/incidents/${id}`); }
  createIncident(body: IncidentCreate) { return this.post<AdminIncident>('/admin/incidents', body); }
  patchIncident(id: string, body: Partial<IncidentCreate>) {
    return firstValueFrom(this.http.patch<AdminIncident>(`${this.base}/admin/incidents/${id}`, body));
  }
  deleteIncident(id: string) { return firstValueFrom(this.http.delete<void>(`${this.base}/admin/incidents/${id}`)); }
  mark(incidentId: string, patientId: string, recordIds: string[]) {
    return this.post<MarkResult>(`/admin/incidents/${incidentId}/exposures`, { patient_id: patientId, record_ids: recordIds });
  }
  unmark(incidentId: string, patientId: string, recordIds: string[] | null) {
    return this.post<UnmarkResult>(`/admin/incidents/${incidentId}/exposures/remove`, { patient_id: patientId, record_ids: recordIds });
  }
  bulk(incidentId: string, body: BulkMark) { return this.post<MarkResult>(`/admin/incidents/${incidentId}/exposures/bulk`, body); }
}

/** Human-readable message from any error thrown by ApiClient. */
export function errorMessage(e: unknown): string {
  if (e instanceof HttpErrorResponse) {
    if (e.status === 0) return 'The MedLeakCheck API is not reachable. Is the backend running?';
    const d = (e.error as { detail?: unknown } | null)?.detail;
    if (typeof d === 'string') return d;
    if (Array.isArray(d)) return d.map((x: { msg?: string }) => x.msg ?? 'invalid').join('; ');
    return `${e.status} ${e.statusText}`;
  }
  return e instanceof Error ? e.message : String(e);
}
