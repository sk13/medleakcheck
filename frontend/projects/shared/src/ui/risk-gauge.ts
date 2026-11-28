import { ChangeDetectionStrategy, Component, afterNextRender, computed, input, signal } from '@angular/core';
import { RiskLevel } from '../models';
import { LEVEL_LABEL, levelFor } from '../util';

/** Semicircle gauge 0-100 coloured by risk level (the number AND the text label carry the meaning, not only the colour). */
@Component({
  selector: 'ms-risk-gauge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="gauge" [class]="'lv-' + lv()" role="img" [attr.aria-label]="aria()" [style.width.px]="width()">
      <svg viewBox="0 0 200 124" aria-hidden="true">
        <path class="track" d="M 14 104 A 86 86 0 0 1 186 104" pathLength="100" />
        <path class="fill" d="M 14 104 A 86 86 0 0 1 186 104" pathLength="100" [style.stroke-dasharray]="dash()" [style.opacity]="value() > 0 ? 1 : 0" />
        <text class="num" x="100" y="92" text-anchor="middle">{{ value() }}</text>
        <text class="lbl" x="100" y="116" text-anchor="middle">{{ label() }}</text>
      </svg>
    </div>
  `,
  styles: `
    .gauge { max-width: 100%; margin: 0 auto; }
    svg { display: block; width: 100%; height: auto; overflow: visible; }
    .track, .fill { fill: none; stroke-width: 15; stroke-linecap: round; }
    .track { stroke: var(--line); }
    .fill { stroke: var(--lv-solid); transition: stroke-dasharray 1s cubic-bezier(0.2, 0.8, 0.2, 1); }
    .num { font-size: 46px; font-weight: 800; fill: var(--ink); font-variant-numeric: tabular-nums; }
    .lbl { font-size: 13.5px; font-weight: 700; fill: var(--lv); letter-spacing: 0.02em; }
  `,
})
export class RiskGaugeComponent {
  readonly value = input.required<number>();
  readonly level = input<RiskLevel | null>(null);
  readonly caption = input<string | null>(null);
  readonly width = input(220);

  private readonly shown = signal(false);
  protected readonly lv = computed(() => this.level() ?? levelFor(this.value()));
  protected readonly label = computed(() => this.caption() ?? LEVEL_LABEL[this.lv()]);
  protected readonly dash = computed(() => `${this.shown() ? Math.max(0, Math.min(100, this.value())) : 0} 100`);
  protected readonly aria = computed(() => `${this.value()} out of 100, ${LEVEL_LABEL[this.lv()]}`);

  constructor() {
    afterNextRender(() => requestAnimationFrame(() => this.shown.set(true)));
  }
}
