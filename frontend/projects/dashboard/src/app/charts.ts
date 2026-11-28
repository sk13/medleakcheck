import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { RiskLevel } from '@ms/shared';

export interface BarItem { label: string; value: number; hint?: string; level?: RiskLevel }

/** Horizontal bar list (pure HTML/CSS). */
@Component({
  selector: 'ms-hbars',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul class="hb">
      @for (it of items(); track it.label) {
        <li>
          <span class="lab" [title]="it.label">{{ it.label }}</span>
          <span class="bar" [class]="it.level ? 'lv-' + it.level : ''"><span [style.width.%]="pct(it.value)"></span></span>
          <span class="val tnum">{{ it.value }}</span>
        </li>
      } @empty { <li class="muted small">Nothing to show yet.</li> }
    </ul>`,
  styles: `
    .hb { list-style: none; margin: 0; padding: 0; display: grid; gap: 9px; }
    li { display: grid; grid-template-columns: minmax(90px, 38%) 1fr 44px; gap: 10px; align-items: center; font-size: 0.9rem; }
    .lab { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--ink-2); }
    .bar { height: 10px; } .bar > span { background: var(--lv-solid, var(--brand)); }
    .val { text-align: right; font-weight: 700; }`,
})
export class HBarsComponent {
  readonly items = input.required<BarItem[]>();
  private readonly max = computed(() => Math.max(1, ...this.items().map((i) => i.value)));
  protected pct(v: number) { return (100 * v) / this.max(); }
}

/** Column chart (SVG) for small series, e.g. leaks per month. */
@Component({
  selector: 'ms-columns',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg [attr.viewBox]="'0 0 ' + w + ' ' + h" role="img" [attr.aria-label]="label()">
      @for (c of cols(); track c.label) {
        <g><rect [attr.x]="c.x" [attr.y]="c.y" [attr.width]="c.w" [attr.height]="c.h" rx="4"><title>{{ c.label }}: {{ c.value }}</title></rect>
          <text [attr.x]="c.x + c.w / 2" [attr.y]="c.y - 5" text-anchor="middle" class="v">{{ c.value }}</text>
          <text [attr.x]="c.x + c.w / 2" [attr.y]="h - 6" text-anchor="middle" class="l">{{ c.label }}</text></g>
      } @empty { <text x="10" y="40" class="l">No data</text> }
    </svg>`,
  styles: `svg { width: 100%; height: auto; display: block; } rect { fill: var(--brand); } .v { font-size: 11px; font-weight: 700; fill: var(--ink); } .l { font-size: 10.5px; fill: var(--muted); }`,
})
export class ColumnsComponent {
  readonly items = input.required<{ label: string; value: number }[]>();
  readonly label = input('Column chart');
  protected readonly w = 560;
  protected readonly h = 190;
  protected readonly cols = computed(() => {
    const it = this.items();
    const max = Math.max(1, ...it.map((i) => i.value));
    const slot = this.w / Math.max(it.length, 1);
    const bw = Math.min(54, slot * 0.6);
    return it.map((i, n) => {
      const bh = ((this.h - 46) * i.value) / max;
      return { label: i.label, value: i.value, w: bw, h: bh, x: n * slot + (slot - bw) / 2, y: this.h - 24 - bh };
    });
  });
}

/** One stacked bar split into coloured segments with legend (people by exposure level). */
@Component({
  selector: 'ms-segbar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="seg" role="img" [attr.aria-label]="aria()">
      @for (s of segs(); track s.label) { @if (s.value) { <span [style.flex]="s.value" [class]="'lv-' + s.level" [title]="s.label + ': ' + s.value">{{ s.value }}</span> } }
    </div>
    <ul class="lg">@for (s of segs(); track s.label) { <li [class]="'lv-' + s.level"><i></i>{{ s.label }} <b>{{ s.value }}</b></li> }</ul>`,
  styles: `
    .seg { display: flex; height: 34px; border-radius: 10px; overflow: hidden; background: var(--line); }
    .seg span { display: grid; place-items: center; color: #fff; font-weight: 800; font-size: 0.85rem; background: var(--lv-solid); min-width: 26px; }
    .seg span.lv-none { background: var(--line-2); color: var(--ink); }
    .lg { list-style: none; padding: 0; margin: 12px 0 0; display: flex; flex-wrap: wrap; gap: 8px 16px; font-size: 0.86rem; color: var(--ink-2); }
    .lg i { display: inline-block; width: 10px; height: 10px; border-radius: 3px; background: var(--lv-solid); margin-right: 6px; }`,
})
export class SegBarComponent {
  readonly counts = input.required<Record<string, number>>();
  protected readonly segs = computed(() => {
    const c = this.counts();
    return [
      { label: 'No leaks', level: 'none', value: c['none'] ?? 0 }, { label: 'Low', level: 'low', value: c['low'] ?? 0 },
      { label: 'Moderate', level: 'moderate', value: c['moderate'] ?? 0 }, { label: 'High', level: 'high', value: c['high'] ?? 0 },
      { label: 'Very high', level: 'critical', value: c['critical'] ?? 0 },
    ];
  });
  protected readonly aria = computed(() => this.segs().map((s) => `${s.label} ${s.value}`).join(', '));
}
