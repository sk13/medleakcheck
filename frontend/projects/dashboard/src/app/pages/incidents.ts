import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { AdminIncident, ApiClient, IdentBadgeComponent, errorMessage, fmtDate, fmtNum, kindIcon } from '@ms/shared';
import { IncidentFormComponent } from '../incident-form';

@Component({
  selector: 'ms-incidents',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, IdentBadgeComponent, IncidentFormComponent],
  template: `
    <div class="page-head"><div><h1 class="h1" style="font-size: 2rem">Incidents</h1>
      <p>A leak starts as an incident at a custodian. Open one to see who is affected, retract false positives or simulate a larger breach.</p></div>
      <button class="btn btn-primary" (click)="form.open()">➕ New incident</button></div>
    @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
    <div class="table-wrap"><table class="table">
      <thead><tr><th>Incident</th><th>Custodian</th><th>Discovered</th><th>Type</th><th>File</th><th class="num">People</th><th class="num">Records</th></tr></thead>
      <tbody>
        @for (a of items(); track a.incident.id) {
          <tr class="clickable" [routerLink]="['/incidents', a.incident.id]">
            <td><strong>{{ a.incident.title }}</strong><br /><span class="xs muted mono">{{ a.incident.id }}</span></td>
            <td class="nowrap-text">{{ icon(a.incident.source.kind) }} {{ a.incident.source.name }}</td>
            <td class="nowrap-text">{{ date(a.incident.discovered_date) }}</td>
            <td>{{ a.incident.type_label }}</td>
            <td><ms-ident-badge [role]="a.incident.identifiability" /></td>
            <td class="num">{{ a.affected_patients }}</td><td class="num">{{ num(a.affected_records) }}</td>
          </tr>
        } @empty { <tr><td colspan="7" class="empty">@if (loading()) { Loading… } @else { No incidents yet. }</td></tr> }
      </tbody></table></div>
    <ms-incident-form #form (created)="created($event)" />
  `,
})
export class IncidentsPage implements OnInit {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  protected readonly items = signal<AdminIncident[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly icon = kindIcon;
  protected readonly date = fmtDate;
  protected readonly num = fmtNum;
  async ngOnInit() {
    try { this.items.set(await this.api.adminIncidents()); } catch (e) { this.error.set(errorMessage(e)); } finally { this.loading.set(false); }
  }
  protected created(i: AdminIncident) { this.router.navigate(['/incidents', i.incident.id]); }
}
