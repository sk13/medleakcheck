import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Identifiability, RiskLevel } from '../models';
import { LEVEL_LABEL, sensLevel } from '../util';

@Component({
  selector: 'ms-risk-chip',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="chip lv" [class]="'lv-' + level()"><i class="dot"></i>{{ text() }}@if (score() !== null) {<small>{{ score() }}</small>}</span>`,
})
export class RiskChipComponent {
  readonly level = input.required<RiskLevel>();
  readonly score = input<number | null>(null);
  readonly prefix = input('');
  protected readonly text = computed(() => (this.prefix() ? this.prefix() + ' ' : '') + LEVEL_LABEL[this.level()]);
}

/** A data category; the colour shows how sensitive it is (same palette as the risk levels). */
@Component({
  selector: 'ms-cat-chip',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="chip lv" [class]="'lv-' + lv()" [class.sm]="small()" [title]="'Sensitivity ' + sensitivity() + ' of 10'"><i class="dot"></i>{{ label() }}@if (extra()) {<small>{{ extra() }}</small>}</span>`,
})
export class CatChipComponent {
  readonly label = input.required<string>();
  readonly sensitivity = input(5);
  readonly extra = input('');
  readonly small = input(false);
  protected readonly lv = computed(() => sensLevel(this.sensitivity()));
}

/** Named leak (contains your name) vs. pseudonymised leak. */
@Component({
  selector: 'ms-ident-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="chip lv" [class]="role() === 'identified' ? 'lv-critical' : 'lv-moderate'" [title]="tip()">{{ role() === 'identified' ? '👤 Named' : '🎭 Pseudonymised' }}</span>`,
})
export class IdentBadgeComponent {
  readonly role = input.required<Identifiability>();
  protected readonly tip = computed(() =>
    this.role() === 'identified'
      ? 'The leaked file contains your name or address next to the medical data.'
      : 'The leaked file has no name, only generalised details (e.g. year of birth, 3-digit postcode). It can be traced back if combined with another leak.');
}
