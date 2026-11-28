import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiClient, Overview, RiskChipComponent, errorMessage, fmtDateTime, fmtMonth, fmtNum } from '@ms/shared';
import { ColumnsComponent, HBarsComponent, SegBarComponent } from '../charts';

@Component({
  selector: 'ms-overview',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, HBarsComponent, ColumnsComponent, SegBarComponent, RiskChipComponent],
  template: `
    <div class="page-head"><div><h1 class="h1" style="font-size: 2rem">Overview</h1>
      <p>All known leaks of synthetic medical data, who is affected, and what happened recently. Mark data as leaked under <a routerLink="/incidents">Incidents</a> or <a routerLink="/people">People</a>: the Check web app and the Record Android app update immediately.</p></div>
      <button class="btn" (click)="load()">↻ Refresh</button></div>

    @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
    @if (o(); as o) {
      <div class="grid cols-4 kpis" style="--gap: 14px">
        <div class="card tight kpi"><b>{{ o.patients }}</b><span>people in the demo</span></div>
        <div class="card tight kpi"><b>{{ o.incidents }}</b><span>incidents · {{ o.identified_incidents }} named, {{ o.pseudonymised_incidents }} pseudonymised</span></div>
        <div class="card tight kpi lv-high"><b>{{ o.exposed_patients }}<small class="muted" style="font-size: 1rem">/{{ o.patients }}</small></b><span>people affected</span></div>
        <div class="card tight kpi"><b>{{ num(o.exposed_records) }}<small class="muted" style="font-size: 1rem">/{{ num(o.records_total) }}</small></b><span>records exposed</span></div>
      </div>

      <div class="grid cols-2" style="margin-top: 16px; --gap: 16px">
        <section class="card"><div class="card-head"><h2 class="h3">People by exposure level</h2></div><ms-segbar [counts]="o.by_level" /></section>
        <section class="card"><div class="card-head"><h2 class="h3">Leaks per month</h2><span class="muted small">discovery date</span></div><ms-columns [items]="months()" label="Leaks per month" /></section>
        <section class="card"><div class="card-head"><h2 class="h3">Exposed records by custodian</h2></div><ms-hbars [items]="bySource()" /></section>
        <section class="card"><div class="card-head"><h2 class="h3">Exposed records by data category</h2></div><ms-hbars [items]="byCategory()" /></section>
      </div>

      <div class="grid cols-2" style="margin-top: 16px; --gap: 16px">
        <section class="card">
          <div class="card-head"><h2 class="h3">Most exposed people</h2><a routerLink="/people" class="small">All people →</a></div>
          <div class="table-wrap"><table class="table"><thead><tr><th>Person</th><th class="num">Leaks</th><th class="num">Records</th><th>Exposure</th></tr></thead><tbody>
            @for (p of o.top_patients; track p.id) {
              <tr class="clickable" [routerLink]="['/people', p.id]"><td><strong>{{ p.name }}</strong><br /><span class="xs muted">{{ p.id }}</span></td><td class="num">{{ p.incidents }}</td><td class="num">{{ p.records_leaked }}/{{ p.records_total }}</td>
                <td>@if (p.level) { <ms-risk-chip [level]="p.level" [score]="p.exposure_index" /> }</td></tr>
            }</tbody></table></div>
        </section>
        <section class="card">
          <div class="card-head"><h2 class="h3">Recent activity</h2><a routerLink="/settings" class="small">Audit log →</a></div>
          <ul class="feed">@for (a of o.recent_activity; track a.ts) { <li><span class="xs muted nowrap-text">{{ dt(a.ts) }}</span><span><strong>{{ a.action }}</strong> <span class="muted">{{ a.details }}</span></span></li> }</ul>
        </section>
      </div>
    } @else if (!error()) { <div class="skeleton" style="height: 300px" aria-busy="true"></div> }
  `,
  styles: `.feed { list-style: none; margin: 0; padding: 0; display: grid; gap: 10px; } .feed li { display: grid; grid-template-columns: 96px 1fr; gap: 10px; font-size: 0.9rem; }`,
})
export class OverviewPage implements OnInit {
  private readonly api = inject(ApiClient);
  protected readonly o = signal<Overview | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly num = fmtNum;
  protected readonly dt = fmtDateTime;
  protected readonly months = computed(() => (this.o()?.by_month ?? []).map((m) => ({ label: fmtMonth(m.month), value: m.incidents })));
  protected readonly bySource = computed(() => (this.o()?.by_source ?? []).filter((s) => s.exposed_records).sort((a, b) => b.exposed_records - a.exposed_records)
    .map((s) => ({ label: s.name, value: s.exposed_records })));
  protected readonly byCategory = computed(() => (this.o()?.by_category ?? []).slice(0, 8).map((c) => ({ label: c.label, value: c.exposed_records })));
  ngOnInit() { this.load(); }
  protected async load() {
    this.error.set(null);
    try { this.o.set(await this.api.overview()); } catch (e) { this.error.set(errorMessage(e)); }
  }
}
