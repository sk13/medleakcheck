import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { TimelinePoint } from '../models';
import { LEVEL_LABEL, fmtDate } from '../util';

interface Marker { id: string; n: number; x: number; y: number; level: TimelinePoint['level_after']; title: string; date: string; score: number }

/** Step chart: how the exposure index of one person grew as leaks accumulated, with a numbered legend. */
@Component({
  selector: 'ms-timeline-chart',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" role="img" [attr.aria-label]="'Exposure over time: ' + points().length + ' leaks'">
      @for (b of bands; track b.from) {
        <rect [attr.x]="pl" [attr.y]="yOf(b.to)" [attr.width]="W - pl - pr" [attr.height]="yOf(b.from) - yOf(b.to)" [class]="'band lv-' + b.level" />
        <text [attr.x]="pl + 8" [attr.y]="yOf(b.to) + 15" text-anchor="start" class="band-label">{{ b.label }}</text>
      }
      @for (t of [0, 25, 50, 75, 100]; track t) {
        <line [attr.x1]="pl" [attr.x2]="W - pr" [attr.y1]="yOf(t)" [attr.y2]="yOf(t)" class="grid" />
        <text [attr.x]="pl - 8" [attr.y]="yOf(t) + 4" text-anchor="end" class="axis">{{ t }}</text>
      }
      @for (tk of ticks(); track tk.label) {
        <line [attr.x1]="tk.x" [attr.x2]="tk.x" [attr.y1]="yOf(0)" [attr.y2]="yOf(0) + 5" class="grid" />
        <text [attr.x]="tk.x" [attr.y]="yOf(0) + 20" text-anchor="middle" class="axis">{{ tk.label }}</text>
      }
      @if (points().length) {
        <path [attr.d]="area()" class="area" />
        <path [attr.d]="line()" class="line" />
      }
      @for (m of markers(); track m.id) {
        <g class="marker" [class]="'lv-' + m.level" tabindex="0" role="button" [attr.aria-label]="m.n + ': ' + m.title + ', exposure ' + m.score"
           (click)="pick.emit(m.id)" (keydown.enter)="pick.emit(m.id)">
          <title>{{ fmtDate(m.date) }}: {{ m.title }} (exposure {{ m.score }})</title>
          <circle [attr.cx]="m.x" [attr.cy]="m.y" r="12" />
          <text [attr.x]="m.x" [attr.y]="m.y + 4" text-anchor="middle">{{ m.n }}</text>
        </g>
      }
    </svg>
    @if (!points().length) { <p class="muted small empty">No leaks yet, so there is nothing to plot.</p> }
    <ol class="legend">
      @for (m of markers(); track m.id) {
        <li [class]="'lv-' + m.level">
          <span class="n">{{ m.n }}</span>
          <span class="grow"><strong>{{ m.title }}</strong><br /><span class="muted small">{{ fmtDate(m.date) }}@if (newCats(m.id).length) { · new: {{ newCats(m.id).join(', ') }}}</span></span>
          <span class="score">{{ m.score }}<small>{{ levelLabel(m.level) }}</small></span>
        </li>
      }
    </ol>
  `,
  styles: `
    svg { width: 100%; height: auto; display: block; }
    .band { opacity: 0.55; fill: var(--lv-bg); }
    .band-label { font-size: 11px; fill: var(--lv); font-weight: 700; opacity: 0.9; }
    .grid { stroke: var(--line-2); stroke-width: 1; stroke-dasharray: 2 4; }
    .axis { font-size: 11px; fill: var(--muted); }
    .line { fill: none; stroke: var(--ink); stroke-width: 2.5; stroke-linejoin: round; }
    .area { fill: color-mix(in srgb, var(--ink) 8%, transparent); }
    .marker { cursor: pointer; }
    .marker circle { fill: var(--lv-solid); stroke: var(--surface); stroke-width: 3; }
    .marker text { fill: #fff; font-size: 12px; font-weight: 800; pointer-events: none; }
    .marker:hover circle, .marker:focus-visible circle { stroke: var(--ink); }
    .legend { list-style: none; margin: 14px 0 0; padding: 0; display: grid; gap: 8px; }
    .legend li { display: flex; align-items: center; gap: 12px; padding: 8px 10px; border-radius: 10px; background: var(--surface-2); border: 1px solid var(--line); }
    .n { flex: none; width: 24px; height: 24px; border-radius: 50%; display: grid; place-items: center; background: var(--lv-solid); color: #fff; font-weight: 800; font-size: 0.8rem; }
    .score { font-weight: 800; font-size: 1.15rem; color: var(--lv); text-align: right; font-variant-numeric: tabular-nums; }
    .score small { display: block; font-size: 0.68rem; font-weight: 700; }
  `,
})
export class TimelineChartComponent {
  readonly points = input.required<TimelinePoint[]>();
  readonly end = input<string | null>(null);
  readonly pick = output<string>();

  protected readonly W = 860;
  protected readonly H = 290;
  protected readonly pl = 40;
  protected readonly pr = 16;
  private readonly pt = 16;
  private readonly pb = 34;
  protected readonly bands = [
    { from: 0, to: 25, level: 'low' as const, label: 'Low' },
    { from: 25, to: 50, level: 'moderate' as const, label: 'Moderate' },
    { from: 50, to: 75, level: 'high' as const, label: 'High' },
    { from: 75, to: 100, level: 'critical' as const, label: 'Very high' },
  ];
  protected readonly fmtDate = fmtDate;
  protected readonly levelLabel = (l: TimelinePoint['level_after']) => LEVEL_LABEL[l];

  private readonly range = computed(() => {
    const ts = this.points().map((p) => +new Date(p.date));
    const endMs = this.end() ? +new Date(this.end()!) : Math.max(Date.now(), ...ts);
    const first = ts.length ? Math.min(...ts) : endMs - 365 * 864e5;
    return { t0: first - 120 * 864e5, t1: Math.max(endMs, ...(ts.length ? ts : [0])) + 30 * 864e5 };
  });
  protected readonly yOf = (v: number) => this.pt + (1 - v / 100) * (this.H - this.pt - this.pb);
  private readonly xOf = (ms: number) => this.pl + ((ms - this.range().t0) / (this.range().t1 - this.range().t0)) * (this.W - this.pl - this.pr);

  protected readonly markers = computed<Marker[]>(() =>
    this.points().map((p, i) => ({ id: p.incident_id, n: i + 1, x: this.xOf(+new Date(p.date)), y: this.yOf(p.exposure_after), level: p.level_after, title: p.title, date: p.date, score: p.exposure_after })));
  protected readonly line = computed(() => {
    const m = this.markers();
    if (!m.length) return '';
    let d = `M ${this.pl} ${this.yOf(0)}`;
    let y = this.yOf(0);
    for (const k of m) { d += ` L ${k.x} ${y} L ${k.x} ${k.y}`; y = k.y; }
    return d + ` L ${this.W - this.pr} ${y}`;
  });
  protected readonly area = computed(() => (this.line() ? `${this.line()} L ${this.W - this.pr} ${this.yOf(0)} L ${this.pl} ${this.yOf(0)} Z` : ''));
  protected readonly ticks = computed(() => {
    const { t0, t1 } = this.range();
    const out: { x: number; label: string }[] = [];
    const y0 = new Date(t0).getFullYear(), y1 = new Date(t1).getFullYear();
    for (let y = y0; y <= y1 + 1; y++) {
      for (const [mo, lab] of [[0, String(y)], [6, `Jul ${y}`]] as const) {
        const ms = +new Date(y, mo, 1);
        if (ms >= t0 && ms <= t1) out.push({ x: this.xOf(ms), label: mo === 0 ? lab : '' });
      }
    }
    return out.filter((t, i, a) => t.label || a.length < 8);
  });
  protected newCats(id: string): string[] { return this.points().find((p) => p.incident_id === id)?.new_categories.map((c) => c.replace(/_/g, ' ')) ?? []; }
}
