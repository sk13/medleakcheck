import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import {
  AdminIncident, ApiClient, CatChipComponent, CategoryOut, IdentBadgeComponent, ToastService, errorMessage, fmtDate, fmtDateTime, fmtNum, kindIcon,
} from '@ms/shared';

@Component({
  selector: 'ms-incident-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CatChipComponent, IdentBadgeComponent],
  template: `
    <a routerLink="/incidents" class="small">← All incidents</a>
    @if (error()) { <div class="callout lv-critical" role="alert" style="margin-top: 12px"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
    @if (d(); as d) {
      <div class="page-head" style="margin-top: 8px">
        <div><div class="row"><span class="chip mono">{{ d.incident.id }}</span><ms-ident-badge [role]="d.incident.identifiability" /><span class="chip">{{ d.incident.status }}</span></div>
          <h1 class="h1" style="font-size: 1.8rem; margin-top: 8px">{{ d.incident.title }}</h1>
          <p>{{ icon(d.incident.source.kind) }} {{ d.incident.source.name }} ({{ d.incident.source.kind_label }}) · {{ d.incident.type_label }} · breach {{ date(d.incident.breach_date) }}, discovered {{ date(d.incident.discovered_date) }}</p></div>
        <div class="row"><a class="btn btn-primary" [routerLink]="['/people']" [queryParams]="{ incident: d.incident.id }">Mark data of a person →</a></div>
      </div>

      <div class="grid cols-2" style="--gap: 16px">
        <section class="card stack">
          <h2 class="h3">About</h2>
          <p>{{ d.incident.description || 'No description.' }}</p>
          <p class="small muted">Surfaced: {{ d.incident.published_on || 'unknown' }} · reported {{ num(d.incident.reported_total) }} people affected overall (demo models {{ d.affected_patients }}).</p>
          <div><p class="eyebrow">Identity fields in the file</p><div class="chips" style="margin-top: 6px">@for (i of d.incident.identifiers; track i.category) { <span class="chip">{{ i.label }}@if (i.level_label !== i.label) { <small>{{ i.level_label }}</small> }</span> } @empty { <span class="muted small">none</span> }</div></div>
          <div><p class="eyebrow">Data categories exposed so far</p><div class="chips" style="margin-top: 6px">@for (c of d.incident.categories_exposed; track c.id) { <ms-cat-chip [label]="c.label" [sensitivity]="c.sensitivity" /> } @empty { <span class="muted small">No records marked yet.</span> }</div></div>
        </section>

        <section class="card stack">
          <h2 class="h3">Simulate a breach</h2>
          <p class="small muted">Marks the records the custodian holds for many people at once, to create demo exposure quickly. Leave all categories off to include everything the custodian holds.</p>
          <div class="chips">@for (c of cats(); track c.id) {
            <button type="button" class="chip pick" [class.on]="sim().includes(c.id)" (click)="toggleCat(c.id)" [attr.aria-pressed]="sim().includes(c.id)">{{ c.label }}</button> }</div>
          <label class="field">Share of people affected: <strong>{{ fraction() }}%</strong>
            <input type="range" min="10" max="100" step="10" [value]="fraction()" (input)="fraction.set(+$any($event.target).value)" /></label>
          <label class="check"><input type="checkbox" [checked]="onlyBefore()" (change)="onlyBefore.set($any($event.target).checked)" /> Only records dated before the breach</label>
          <button class="btn btn-primary" (click)="simulate()" [disabled]="busy()">@if (busy()) { <span class="spinner"></span> } Simulate breach</button>
        </section>
      </div>

      <section class="card" style="margin-top: 16px">
        <div class="card-head"><h2 class="h3">Affected people ({{ d.affected_patients }}) · {{ num(d.affected_records) }} records</h2></div>
        <div class="table-wrap"><table class="table">
          <thead><tr><th>Person</th><th>Data exposed</th><th class="num">Records</th><th>Added</th><th></th></tr></thead>
          <tbody>
            @for (a of d.affected; track a.patient_id) {
              <tr>
                <td><a [routerLink]="['/people', a.patient_id]"><strong>{{ a.name }}</strong></a><br /><span class="xs muted">{{ a.patient_id }}</span></td>
                <td><div class="chips">@for (c of a.categories; track c.id) { <ms-cat-chip [label]="c.label" [sensitivity]="c.sensitivity" [small]="true" /> } @empty { <span class="muted small">identity details only</span> }</div></td>
                <td class="num">{{ a.record_count }}</td><td class="nowrap-text small">{{ dt(a.added_at) }}</td>
                <td style="text-align: right" class="nowrap-text"><a class="btn btn-sm" [routerLink]="['/people', a.patient_id]" [queryParams]="{ incident: d.incident.id }">Edit</a>
                  <button class="btn btn-sm btn-danger" (click)="retract(a.patient_id, a.name)" [disabled]="busy()">Retract</button></td>
              </tr>
            } @empty { <tr><td colspan="5" class="empty">Nobody is affected yet. Use <em>Simulate breach</em> or mark a person's data.</td></tr> }
          </tbody></table></div>
      </section>

      <section class="card" style="margin-top: 16px; border-color: color-mix(in srgb, var(--critical) 35%, var(--line))">
        <div class="row spread"><div><h2 class="h3">Delete incident</h2><p class="small muted">Removes the incident and every exposure linked to it. Use only for entries created by mistake.</p></div>
          <button class="btn btn-danger" (click)="remove()" [disabled]="busy()">Delete incident</button></div>
      </section>
    }
  `,
  styles: `.chip.pick { cursor: pointer; background: var(--surface); } .chip.pick.on { background: var(--brand); color: var(--brand-ink); border-color: var(--brand); }`,
})
export class IncidentDetailPage implements OnInit {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  private readonly toast = inject(ToastService);
  private readonly router = inject(Router);

  protected readonly d = signal<AdminIncident | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly cats = signal<CategoryOut[]>([]);
  protected readonly sim = signal<string[]>([]);
  protected readonly fraction = signal(100);
  protected readonly onlyBefore = signal(true);
  protected readonly icon = kindIcon;
  protected readonly date = fmtDate;
  protected readonly dt = fmtDateTime;
  protected readonly num = fmtNum;
  protected readonly selectedCats = computed(() => this.sim());

  async ngOnInit() {
    try {
      const [d, meta] = await Promise.all([this.api.adminIncident(this.id()), this.api.meta()]);
      this.d.set(d);
      this.cats.set(meta.categories.filter((c) => ['clinical', 'sensitive', 'wearable', 'administrative'].includes(c.group)));
      this.sim.set(d.incident.categories_exposed.map((c) => c.id));
    } catch (e) { this.error.set(errorMessage(e)); }
  }
  protected toggleCat(id: string) { this.sim.update((l) => (l.includes(id) ? l.filter((x) => x !== id) : [...l, id])); }

  private async reload() { this.d.set(await this.api.adminIncident(this.id())); }

  protected async simulate() {
    this.busy.set(true);
    try {
      const r = await this.api.bulk(this.id(), { categories: this.sim().length ? this.sim() : null, fraction: this.fraction() / 100, only_before_breach: this.onlyBefore(), seed: Date.now() % 1000 });
      this.toast.show(`Marked ${r.records_marked} records · ${r.patients_added} new people · ${r.alerts_created} alerts · ${r.consent_alerts} consent warnings`);
      await this.reload();
    } catch (e) { this.toast.error(errorMessage(e)); } finally { this.busy.set(false); }
  }
  protected async retract(pid: string, name: string) {
    if (!confirm(`Retract ${name} from this incident? Their data will no longer count as leaked here.`)) return;
    this.busy.set(true);
    try {
      const r = await this.api.unmark(this.id(), pid, null);
      this.toast.show(`Retracted ${r.records_unmarked} records of ${name}`);
      await this.reload();
    } catch (e) { this.toast.error(errorMessage(e)); } finally { this.busy.set(false); }
  }
  protected async remove() {
    if (!confirm('Delete this incident and all its exposures? This cannot be undone (use Settings → Reset to restore the demo data).')) return;
    this.busy.set(true);
    try { await this.api.deleteIncident(this.id()); this.toast.show('Incident deleted'); await this.router.navigate(['/incidents']); }
    catch (e) { this.toast.error(errorMessage(e)); } finally { this.busy.set(false); }
  }
}
