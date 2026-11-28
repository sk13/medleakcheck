import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import {
  ActionItem, ApiClient, CatChipComponent, ExposureCategory, ExposureReport, IdentBadgeComponent, IdentifierOut,
  RiskGaugeComponent, TimelineChartComponent, errorMessage, fmtDate, fmtDateTime, fmtNum, GROUP_LABEL, GROUP_ORDER, kindIcon, levelFor,
  crowdText, pct, sevIcon, sevLevel,
} from '@ms/shared';
import { AppInfoService } from '../app-info';
import { SessionService } from '../session';

@Component({
  selector: 'ms-results',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CatChipComponent, IdentBadgeComponent, RiskGaugeComponent, TimelineChartComponent],
  templateUrl: './results.html',
  styleUrl: './results.css',
})
export class ResultsPage implements OnInit {
  private readonly api = inject(ApiClient);
  private readonly session = inject(SessionService);
  protected readonly appInfo = inject(AppInfoService);
  private readonly router = inject(Router);

  protected readonly report = signal<ExposureReport | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly highlight = signal<string | null>(null);
  private readonly done = signal<string[]>([]);

  protected readonly date = fmtDate;
  protected readonly dateTime = fmtDateTime;
  protected readonly num = fmtNum;
  protected readonly icon = kindIcon;
  protected readonly crowd = crowdText;
  protected readonly sevIcon = sevIcon;
  protected readonly sevLevel = sevLevel;
  protected readonly levelOf = levelFor;
  protected readonly cover = (c: ExposureCategory) => pct(c.records_leaked, c.records_total);
  protected readonly sections = [
    { id: 'timeline', label: 'Timeline' }, { id: 'leaks', label: 'Leaks' }, { id: 'datamap', label: 'Data map' },
    { id: 'combined', label: 'Combined risks' }, { id: 'actions', label: 'What to do' },
  ];

  protected readonly groups = computed(() => {
    const r = this.report();
    if (!r) return [];
    return GROUP_ORDER.map((g) => ({ id: g, label: GROUP_LABEL[g] ?? g, items: r.categories.filter((c) => c.group === g) })).filter((g) => g.items.length);
  });
  protected readonly actionGroups = computed(() => {
    const r = this.report();
    if (!r) return [];
    const names = { 1: 'Do this now', 2: 'Do this soon', 3: 'Good practice' } as const;
    return ([1, 2, 3] as const).map((p) => ({ p, name: names[p], items: r.actions.filter((a) => a.priority === p) })).filter((g) => g.items.length);
  });
  protected readonly openActions = computed(() => (this.report()?.actions ?? []).filter((a) => !this.done().includes(a.id)).length);
  protected readonly totalCover = computed(() => { const t = this.report()?.totals; return t ? pct(t.records_leaked, t.records_total) : 0; });
  protected readonly sentence = computed(() => {
    const t = this.report()?.totals;
    if (!t) return '';
    const who = t.incidents === 1
      ? (t.identified_incidents ? 'It contains your name.' : 'It is pseudonymised: the file does not contain your name.')
      : `${t.identified_incidents} of them contain your name` + (t.pseudonymised_incidents ? ` and ${t.pseudonymised_incidents} ${t.pseudonymised_incidents === 1 ? 'is' : 'are'} pseudonymised.` : '.');
    return `${who} In total ${t.records_leaked} of your ${t.records_total} health-record entries and ${t.categories} kinds of data are exposed.`;
  });
  protected readonly linkable = computed(() => this.report()?.linkage.filter((l) => l.status === 'linkable') ?? []);

  private get storeKey() { return `medleakcheck.done.${this.session.patient()?.id}`; }

  async ngOnInit() {
    this.appInfo.load();
    try { this.done.set(JSON.parse(sessionStorage.getItem(this.storeKey) ?? '[]')); } catch { /* ignore */ }
    await this.load();
  }

  protected async load() {
    this.loading.set(true); this.error.set(null);
    try { this.report.set(await this.api.exposure()); } catch (e) { this.error.set(errorMessage(e)); } finally { this.loading.set(false); }
  }

  protected isDone(a: ActionItem) { return this.done().includes(a.id); }
  protected toggle(a: ActionItem) {
    this.done.update((d) => (d.includes(a.id) ? d.filter((x) => x !== a.id) : [...d, a.id]));
    try { sessionStorage.setItem(this.storeKey, JSON.stringify(this.done())); } catch { /* ignore */ }
  }

  protected scrollTo(id: string) { document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' }); }
  protected openIncident(id: string) {
    this.scrollTo('inc-' + id);
    this.highlight.set(id);
    setTimeout(() => this.highlight.set(null), 2200);
  }
  protected idDetail(i: IdentifierOut) { return i.level_label !== i.label ? i.level_label : ''; }
  protected incTitle(id: string) { return this.report()?.incidents.find((i) => i.incident.id === id)?.incident.title ?? id; }
  protected statusLabel(s: string) { return s === 'linkable' ? 'Traceable to you' : s === 'possible' ? 'Possibly traceable' : 'Unlikely to be traced'; }
  protected statusLevel(s: string) { return s === 'linkable' ? 'critical' : s === 'possible' ? 'high' : 'low'; }
  protected print() { window.print(); }
  protected signOut() { this.session.end(); this.router.navigateByUrl('/'); }
}
