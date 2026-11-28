import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import {
  AdminIncident, AdminPatientDetail, ApiClient, CatChipComponent, IdentBadgeComponent, RecordOut, RiskEvaluation, RiskGaugeComponent,
  StudyOut, ToastService, crowdText, errorMessage, fmtDate, kindIcon, sevLevel,
} from '@ms/shared';
import { IncidentFormComponent } from '../incident-form';

const NEW = '__new__';

@Component({
  selector: 'ms-patient-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CatChipComponent, IdentBadgeComponent, RiskGaugeComponent, IncidentFormComponent],
  styleUrl: './patient-detail.css',
  template: `
    <a routerLink="/people" class="small">← All people</a>
    @if (error()) { <div class="callout lv-critical" role="alert" style="margin-top: 12px"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
    @if (d(); as d) {
      <div class="page-head" style="margin-top: 8px">
        <div><h1 class="h1" style="font-size: 1.9rem">{{ d.patient.name }}</h1>
          <p>{{ d.patient.age }} years, {{ d.patient.sex }}, {{ d.patient.city }} · insured at {{ d.patient.insurer }}<br /><span class="muted">{{ d.blurb }}</span></p></div>
        <div class="card tight login small"><div class="eyebrow">Sign in as this person</div>
          <div>Check (web): <span class="mono">{{ d.patient.insurance_id }}</span>, code <span class="mono">123456</span></div><div>Record (Android): pick “{{ d.patient.first_name }}”, any 4-digit PIN</div></div>
      </div>

      <div class="layout">
        <!-- ============ record browser ============ -->
        <section class="card main">
          <div class="card-head"><h2 class="h3">Health record <span class="muted">({{ filtered().length }} of {{ d.records.length }})</span></h2>
            <span class="small muted">Tick records, choose an incident, then mark them as leaked.</span></div>
          <div class="filters">
            <label class="field">Custodian<select (change)="src.set($any($event.target).value)"><option value="">All</option>@for (s of sources(); track s) { <option [value]="s">{{ s }}</option> }</select></label>
            <label class="field">Category<select (change)="cat.set($any($event.target).value)"><option value="">All</option>@for (c of categories(); track c[0]) { <option [value]="c[0]">{{ c[1] }}</option> }</select></label>
            <label class="field">Status<select (change)="status.set($any($event.target).value)"><option value="all">All</option><option value="leaked">Leaked</option><option value="clean">Not leaked</option></select></label>
            <label class="field">Search<input type="search" placeholder="title, value…" (input)="q.set($any($event.target).value)" /></label>
          </div>

          <div class="groups">
            @for (g of groups(); track g.name) {
              <details open>
                <summary><label class="check" (click)="$event.stopPropagation()"><input type="checkbox" [checked]="groupAll(g.items)" [indeterminate]="groupSome(g.items)" (change)="toggleGroup(g.items, $any($event.target).checked)" [attr.aria-label]="'Select all of ' + g.name" /></label>
                  <span class="gname">{{ icon(g.kind) }} {{ g.name }}</span><span class="chip sm">{{ g.items.length }}</span>@if (g.leaked) { <span class="chip sm lv lv-high">{{ g.leaked }} leaked</span> }</summary>
                <table class="table rec">
                  <tbody>
                    @for (r of g.items; track r.id) {
                      <tr [class.sel]="selected().has(r.id)" [class.lk]="r.leaked" (click)="toggle(r.id)">
                        <td class="c0"><input type="checkbox" [checked]="selected().has(r.id)" (click)="$event.stopPropagation()" (change)="toggle(r.id)" [attr.aria-label]="'Select ' + r.title" /></td>
                        <td class="c1 xs muted nowrap-text">{{ date(r.date) }}</td>
                        <td class="c2"><ms-cat-chip [label]="r.category_label" [sensitivity]="sens(r.category)" [small]="true" /></td>
                        <td class="c3"><strong>{{ r.title }}</strong> @if (r.value) { <span class="muted">· {{ r.value }}</span> }@if (r.detail && r.detail !== r.value) { <br /><span class="xs muted">{{ r.detail }}</span> }</td>
                        <td class="c4">@for (i of r.leaked_in; track i.id) { <a class="chip sm lv lv-critical" [routerLink]="['/incidents', i.id]" (click)="$event.stopPropagation()" [title]="i.title">🔓 {{ i.id }}</a> }</td>
                      </tr>
                    }
                  </tbody>
                </table>
              </details>
            } @empty { <div class="empty">No record matches the filters.</div> }
          </div>
        </section>

        <!-- ============ side panels ============ -->
        <aside class="side">
          <section class="card stack" style="--gap: 10px">
            <div class="card-head" style="margin: 0"><h2 class="h3">What this person sees</h2><span class="xs muted">MedLeakCheck</span></div>
            <ms-risk-gauge [value]="d.exposure.exposure_index" [level]="d.exposure.level" [width]="200" [caption]="d.exposure.totals.incidents ? '' : 'No known leaks'" />
            <p class="small" style="text-align: center">{{ d.exposure.headline }}</p>
            @for (e of d.exposure.incidents; track e.incident.id) {
              <a class="mini" [routerLink]="['/incidents', e.incident.id]"><span class="grow"><strong class="small">{{ e.incident.title }}</strong><br /><span class="xs muted">{{ e.records_leaked }} records</span></span><ms-ident-badge [role]="e.role" /></a>
            }
            @if (d.exposure.linkage.length && d.exposure.linkage[0].status === 'linkable') { <div class="callout lv-critical small"><span class="ico">🔗</span><div>Pseudonymised leak is <strong>traceable</strong> to this person.</div></div> }
          </section>

          <section class="card stack" style="--gap: 10px">
            <div class="card-head" style="margin: 0"><h2 class="h3">Research risk preview</h2><span class="xs muted">MedLeakCheck Record</span></div>
            <label class="field">Study<select (change)="setStudy($any($event.target).value)">@for (s of studies(); track s.id) { <option [value]="s.id" [selected]="s.id === studyId()">{{ s.short_title }}: {{ s.title.split(': ')[1] ?? s.title }}</option> }</select></label>
            @if (preview(); as p) {
              <div class="two">
                <div><div class="xs muted" style="text-align: center">If nothing had leaked</div><ms-risk-gauge [value]="p.baseline.overall" [level]="p.baseline.level" [width]="125" /></div>
                <div><div class="xs muted" style="text-align: center"><strong>With real leaks</strong></div><ms-risk-gauge [value]="p.current.overall" [level]="p.current.level" [width]="125" /></div>
              </div>
              <p class="small">{{ p.summary }}</p>
              @for (dr of p.drivers.slice(0, 3); track dr.id) { <div class="drv" [class]="'lv-' + sev(dr.severity)"><strong class="small">{{ dr.title }}</strong></div> }
              <p class="xs muted">Minimum request (required items, default granularity). Crowd with leaks: {{ crowd(p.current.crowd_size) }}.</p>
            } @else { <div class="skeleton" style="height: 120px"></div> }
          </section>
        </aside>
      </div>

      <!-- ============ sticky action bar ============ -->
      <div class="actionbar no-print" [class.show]="selected().size > 0" role="region" aria-label="Actions for selected records">
        <div class="ab-in">
          <div><strong>{{ selected().size }}</strong> selected
            <button class="btn btn-ghost btn-sm" (click)="selected.set(emptySet)">Clear</button></div>
          <label class="field inc"><span class="sr-only">Incident</span>
            <select [value]="target()" (change)="onTarget($any($event.target).value)" aria-label="Incident to mark the records in">
              <option value="" [selected]="!target()">Choose incident…</option>
              @for (i of incidents(); track i.incident.id) { <option [value]="i.incident.id" [selected]="i.incident.id === target()">{{ i.incident.id }} · {{ i.incident.title }}</option> }
              <option [value]="NEW">➕ New incident…</option>
            </select></label>
          <button class="btn btn-danger" [disabled]="!target() || busy() || !markIds().length" (click)="mark()">🔓 Mark {{ markIds().length }} as leaked</button>
          <button class="btn" [disabled]="!target() || !inTarget() || busy()" (click)="unmark()" [title]="'Retract selected records that are leaked in this incident'">↩ Retract ({{ inTarget() }})</button>
          @if (newer() > 0) {
            <span class="chip lv lv-moderate" title="Records created after the breach cannot have been in the file">⚠️ {{ newer() }} newer than breach</span>
            <label class="check small"><input type="checkbox" [checked]="skipNewer()" (change)="skipNewer.set($any($event.target).checked)" /> skip them</label>
          }
        </div>
      </div>
      <ms-incident-form #form (created)="onCreated($event)" />
    } @else if (!error()) { <div class="skeleton" style="height: 400px" aria-busy="true"></div> }
  `,
})
export class PatientDetailPage implements OnInit {
  readonly id = input.required<string>();
  readonly incident = input<string>();
  private readonly api = inject(ApiClient);
  private readonly toast = inject(ToastService);
  private readonly form = viewChild.required<IncidentFormComponent>('form');

  protected readonly NEW = NEW;
  protected readonly emptySet = new Set<string>();
  protected readonly d = signal<AdminPatientDetail | null>(null);
  protected readonly incidents = signal<AdminIncident[]>([]);
  protected readonly studies = signal<StudyOut[]>([]);
  protected readonly studyId = signal('STUDY-DIAB');
  protected readonly preview = signal<RiskEvaluation | null>(null);
  protected readonly selected = signal<Set<string>>(new Set());
  protected readonly target = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly src = signal('');
  protected readonly cat = signal('');
  protected readonly status = signal('all');
  protected readonly q = signal('');

  protected readonly icon = kindIcon;
  protected readonly date = fmtDate;
  protected readonly crowd = crowdText;
  protected readonly sev = sevLevel;
  private readonly sensMap = signal<Record<string, number>>({});
  protected sens(c: string) { return this.sensMap()[c] ?? 5; }

  protected readonly sources = computed(() => [...new Set((this.d()?.records ?? []).map((r) => r.source_name))].sort());
  protected readonly categories = computed(() => [...new Map((this.d()?.records ?? []).map((r) => [r.category, r.category_label] as const)).entries()].sort((a, b) => a[1].localeCompare(b[1])));
  protected readonly filtered = computed<RecordOut[]>(() => {
    const q = this.q().toLowerCase().trim();
    return (this.d()?.records ?? []).filter((r) => (!this.src() || r.source_name === this.src()) && (!this.cat() || r.category === this.cat()) &&
      (this.status() === 'all' || (this.status() === 'leaked') === r.leaked) && (!q || [r.title, r.value, r.detail, r.category_label].join(' ').toLowerCase().includes(q)));
  });
  protected readonly groups = computed(() => {
    const m = new Map<string, { name: string; kind: string; items: RecordOut[]; leaked: number }>();
    for (const r of this.filtered()) {
      const g = m.get(r.source_name) ?? { name: r.source_name, kind: this.kindOf(r.source_id), items: [], leaked: 0 };
      g.items.push(r); if (r.leaked) g.leaked++;
      m.set(r.source_name, g);
    }
    return [...m.values()].sort((a, b) => a.name.localeCompare(b.name));
  });
  private readonly targetInc = computed(() => this.incidents().find((i) => i.incident.id === this.target())?.incident ?? null);
  protected readonly selectedRecs = computed(() => (this.d()?.records ?? []).filter((r) => this.selected().has(r.id)));
  protected readonly newer = computed(() => { const t = this.targetInc(); return t ? this.selectedRecs().filter((r) => r.date > t.breach_date).length : 0; });
  protected readonly skipNewer = signal(true);
  /** Records that will actually be marked: the selection, minus (optionally) records newer than the breach date. */
  protected readonly markIds = computed(() => {
    const t = this.targetInc();
    return this.selectedRecs().filter((r) => !(this.skipNewer() && t && r.date > t.breach_date)).map((r) => r.id);
  });
  protected readonly inTarget = computed(() => this.selectedRecs().filter((r) => r.leaked_in.some((i) => i.id === this.target())).length);

  private kindOf(sourceId: string) {
    return ({ 'SRC-HOSP': 'hospital', 'SRC-LAB': 'laboratory', 'SRC-GP': 'practice', 'SRC-WEAR': 'wearable_cloud', 'SRC-INS': 'insurer', 'SRC-PHARM': 'pharmacy', 'SRC-REG': 'research' } as Record<string, string>)[sourceId] ?? '';
  }

  async ngOnInit() {
    try {
      const [meta, studies] = await Promise.all([this.api.meta(), this.api.studies()]);
      this.sensMap.set(Object.fromEntries(meta.categories.map((c) => [c.id, c.sensitivity])));
      this.studies.set(studies);
      await this.reloadAll();
      if (this.incident()) this.target.set(this.incident()!);
    } catch (e) { this.error.set(errorMessage(e)); }
  }

  private async reloadAll() {
    const [d, incs] = await Promise.all([this.api.adminPatient(this.id()), this.api.adminIncidents()]);
    this.d.set(d); this.incidents.set(incs);
    this.loadPreview();
  }
  private async loadPreview() {
    try { this.preview.set(await this.api.previewRisk(this.id(), this.studyId())); } catch { this.preview.set(null); }
  }
  protected setStudy(id: string) { this.studyId.set(id); this.preview.set(null); this.loadPreview(); }

  protected toggle(id: string) { this.selected.update((s) => { const n = new Set(s); n.has(id) ? n.delete(id) : n.add(id); return n; }); }
  protected groupAll(items: RecordOut[]) { return items.length > 0 && items.every((r) => this.selected().has(r.id)); }
  protected groupSome(items: RecordOut[]) { return !this.groupAll(items) && items.some((r) => this.selected().has(r.id)); }
  protected toggleGroup(items: RecordOut[], on: boolean) {
    this.selected.update((s) => { const n = new Set(s); items.forEach((r) => (on ? n.add(r.id) : n.delete(r.id))); return n; });
  }
  protected onTarget(v: string) {
    if (v === NEW) { this.form().open(this.defaultSource()); this.target.set(''); return; }
    this.target.set(v);
  }
  private defaultSource() { const first = this.selectedRecs()[0]; return first?.source_id; }
  protected async onCreated(inc: AdminIncident) { this.incidents.set(await this.api.adminIncidents()); this.target.set(inc.incident.id); }

  protected async mark() {
    const t = this.target(); if (!t) return;
    this.busy.set(true);
    try {
      const r = await this.api.mark(t, this.id(), this.markIds());
      this.toast.show(r.records_marked ? `Marked ${r.records_marked} record(s) as leaked in ${t} · ${r.alerts_created} alert(s) sent · ${r.consent_alerts} consent warning(s)` : 'Nothing new: those records were already marked.', r.records_marked ? 'ok' : 'info');
      this.selected.set(new Set());
      await this.reloadAll();
    } catch (e) { this.toast.error(errorMessage(e)); } finally { this.busy.set(false); }
  }
  protected async unmark() {
    const t = this.target(); if (!t) return;
    const ids = this.selectedRecs().filter((r) => r.leaked_in.some((i) => i.id === t)).map((r) => r.id);
    this.busy.set(true);
    try {
      const r = await this.api.unmark(t, this.id(), ids);
      this.toast.show(`Retracted ${r.records_unmarked} record(s) from ${t}`);
      this.selected.set(new Set());
      await this.reloadAll();
    } catch (e) { this.toast.error(errorMessage(e)); } finally { this.busy.set(false); }
  }
}
