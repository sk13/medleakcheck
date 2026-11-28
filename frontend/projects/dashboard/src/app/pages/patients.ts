import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { Router } from "@angular/router";
import { AdminPatientRow, ApiClient, RiskChipComponent, errorMessage, pct } from '@ms/shared';

@Component({
  selector: 'ms-patients',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RiskChipComponent],
  template: `
    <div class="page-head"><div><h1 class="h1" style="font-size: 2rem">People</h1>
      <p>Synthetic people with a health record. Open one to mark records as leaked. @if (incident()) { <strong>Incident {{ incident() }} is preselected</strong> – pick a person. }</p></div></div>
    <div class="card tight row" style="margin-bottom: 14px; --gap: 14px">
      <label class="field grow" style="min-width: 220px">Search<input type="search" placeholder="Name, ID, city, tag…" [value]="q()" (input)="q.set($any($event.target).value)" /></label>
      <label class="field">Exposure<select (change)="level.set($any($event.target).value)"><option value="">All</option><option value="none">No leaks</option><option value="low">Low</option><option value="moderate">Moderate</option><option value="high">High</option><option value="critical">Very high</option></select></label>
    </div>
    @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
    <div class="table-wrap"><table class="table">
      <thead><tr><th>Person</th><th>Details</th><th>Tags</th><th class="num">Leaks</th><th>Records leaked</th><th>Exposure</th></tr></thead>
      <tbody>
        @for (p of shown(); track p.id) {
          <tr class="clickable" (click)="open(p.id)" tabindex="0" (keydown.enter)="open(p.id)">
            <td><strong>{{ p.name }}</strong><br /><span class="xs muted mono">{{ p.id }} · {{ p.insurance_id }}</span></td>
            <td class="small">{{ p.age }} y, {{ p.sex }}<br />{{ p.city }}</td>
            <td><div class="chips">@for (t of p.tags.slice(0, 3); track t) { <span class="chip sm">{{ t }}</span> }</div></td>
            <td class="num">{{ p.incidents }}</td>
            <td style="min-width: 150px"><div class="bar" [class]="p.level ? 'lv-' + p.level : ''"><span [style.width.%]="share(p)"></span></div><span class="xs muted">{{ p.records_leaked }} of {{ p.records_total }}</span></td>
            <td>@if (p.level) { <ms-risk-chip [level]="p.level" [score]="p.exposure_index" /> } @else { <span class="chip lv lv-none">No leaks</span> }</td>
          </tr>
        } @empty { <tr><td colspan="6" class="empty">@if (loading()) { Loading… } @else { Nobody matches. }</td></tr> }
      </tbody></table></div>
  `,
})
export class PatientsPage implements OnInit {
  readonly incident = input<string>();
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  protected readonly rows = signal<AdminPatientRow[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly q = signal('');
  protected readonly level = signal('');
  protected readonly shown = computed(() => {
    const q = this.q().toLowerCase().trim();
    return this.rows().filter((p) => (!this.level() || (p.level ?? 'none') === this.level()) &&
      (!q || [p.name, p.id, p.city, p.insurance_id, ...p.tags].join(' ').toLowerCase().includes(q)));
  });
  protected share = (p: AdminPatientRow) => pct(p.records_leaked, p.records_total);
  async ngOnInit() { try { this.rows.set(await this.api.adminPatients()); } catch (e) { this.error.set(errorMessage(e)); } finally { this.loading.set(false); } }
  protected open(id: string) { this.router.navigate(['/people', id], { queryParams: this.incident() ? { incident: this.incident() } : {} }); }
}
