import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiClient, Meta, RiskChipComponent, crowdText, errorMessage, fmtNum } from '@ms/shared';

const CALC = ['birth_date', 'sex', 'region', 'diagnoses', 'medications', 'lab_results', 'wearable_heart', 'genetic'];

@Component({
  selector: 'ms-how-it-works',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, RiskChipComponent],
  styles: `.big { font-size: 2.4rem; font-weight: 800; letter-spacing: -.02em; } .meter { height: 14px; } ol.steps { padding-left: 20px; display: grid; gap: 10px; }
    .calc-row { display: grid; grid-template-columns: 1.3fr 1.4fr 84px; gap: 10px; align-items: center; padding: 8px 0; border-bottom: 1px solid var(--line); } .calc-row:last-child { border: 0; }
    @media (max-width: 640px) { .calc-row { grid-template-columns: 1fr 1fr; } }`,
  template: `
    <div class="container page stack" style="--gap: 28px; max-width: 900px">
      <div><h1 class="h1">How MedLeakCheck works</h1>
        <p class="muted" style="margin-top: 8px; max-width: 68ch">A transparent look at what we compute, so you can judge the results. <strong>This is a hypothetical service with synthetic data</strong>; the model is an illustrative heuristic, not a validated risk assessment.</p></div>

      <section class="card stack">
        <h2 class="h2">1. From leak to your screen</h2>
        <ol class="steps">
          <li><strong>Custodians report incidents.</strong> Hospitals, laboratories, insurers, wearable vendors and research registries notify MedLeakCheck (or are detected through monitoring) when files leave their control, including which data types and identity fields the file contains.</li>
          <li><strong>Analysts mark the affected data</strong> in the MedLeakCheck Console: which person's records were in which file.</li>
          <li><strong>You verify your identity</strong> and see only your own results. The lookup itself must never become a leak.</li>
          <li><strong>The apps combine the facts</strong>: this web page shows what is exposed; the MedLeakCheck Record app uses the same facts to evaluate research requests.</li>
        </ol>
      </section>

      <section class="card stack">
        <h2 class="h2">2. Named or pseudonymised?</h2>
        <div class="grid cols-2">
          <div><h3 class="h3">👤 Named leak</h3><p class="muted">The file contains a direct identifier: name, address or insurance number. Every record in it belongs to a named person. This is treated at full weight.</p></div>
          <div><h3 class="h3">🎭 Pseudonymised leak</h3><p class="muted">No name, but generalised details like year of birth and 3-digit postcode (typical for research exports). Counted at half weight, unless it can be <em>linked</em> to a named leak of the same person, in which case it is treated as named.</p></div>
        </div>
      </section>

      <section class="card stack">
        <h2 class="h2">3. The exposure index (0-100)</h2>
        <p>For each leak we weigh what was exposed by its sensitivity (a genome counts more than a step count) and by how much of your record of that kind leaked. Leaks are then combined, since several leaks add up, and a small bonus covers combination effects such as stalking risk from location data or a permanent genetic exposure.</p>
        @if (meta(); as m) {
          <div class="grid cols-4">@for (t of m.thresholds; track t.level) { <div class="card tight flat" [class]="'lv-' + t.level"><ms-risk-chip [level]="t.level" /><p class="xs muted" style="margin-top: 6px">{{ t.min_score }}–{{ t.max_score }}: {{ t.description }}</p></div> }</div>
        }
      </section>

      <section class="card stack">
        <h2 class="h2">4. Crowd size: why combined details identify you</h2>
        <p>About <strong>{{ bitsNeeded() }} bits</strong> of information are enough to single out one person among {{ pop() }} people. Every detail narrows the crowd you hide in. Try it: tick what an attacker could match against something that already leaked.</p>
        <div>
          @for (c of calcCats(); track c.id) {
            <div class="calc-row">
              <label class="check"><input type="checkbox" [checked]="!!picked()[c.id]" (change)="toggle(c.id, $any($event.target).checked)" /> {{ c.label }}</label>
              <select [disabled]="!picked()[c.id]" (change)="setLevel(c.id, $any($event.target).value)" [attr.aria-label]="'Granularity of ' + c.label">
                @for (l of c.levels; track l.id) { <option [value]="l.id" [selected]="l.id === (picked()[c.id] ?? c.levels[0].id)">{{ l.label }}</option> }
              </select>
              <span class="mono muted">{{ picked()[c.id] ? '+' + bitsOf(c.id) + ' bits' : '' }}</span>
            </div>
          }
        </div>
        <div class="card flat stack" style="--gap: 8px; background: var(--surface-2)">
          <div class="row spread"><span class="big">{{ crowdLabel() }}</span><span class="mono">{{ totalBits() }} / {{ bitsNeeded() }} bits</span></div>
          <div class="bar meter" [class]="'lv-' + crowdLevel()"><span [style.width.%]="progress()"></span></div>
          <p class="small muted">{{ crowdMessage() }}</p>
        </div>
      </section>

      <section class="card stack">
        <h2 class="h2">5. Research participation risk (Android app)</h2>
        <p>The MedLeakCheck Record app evaluates every research request <em>twice</em>: as if nothing had leaked, and with your real leaks. It combines <strong>re-identification risk</strong> (can the pseudonymised study record be matched with data that leaked?) and <strong>harm</strong> (how damaging is the content, including effects of combining it with leaked data). Lowering the granularity of shared data or declining optional items shows exactly how much the risk falls.</p>
      </section>

      <section class="card stack">
        <h2 class="h2">What this model cannot do</h2>
        <ul style="margin: 0; padding-left: 20px; display: grid; gap: 6px">
          <li>It is not validated against real attacks; numbers are for comparison, not prediction.</li>
          <li>It assumes a fixed population and independent attributes, and has no decay over time.</li>
          <li>It knows only leaks that were reported and marked; unknown leaks are, by definition, missing.</li>
        </ul>
      </section>
      <p><a class="btn btn-primary" routerLink="/">Check my data</a></p>
      @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
    </div>`,
})
export class HowItWorksPage implements OnInit {
  private readonly api = inject(ApiClient);
  protected readonly meta = signal<Meta | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly picked = signal<Record<string, string | undefined>>({ birth_date: 'year', sex: 'full', region: 'postal3' });

  protected readonly calcCats = computed(() => (this.meta()?.categories ?? []).filter((c) => CALC.includes(c.id)).sort((a, b) => CALC.indexOf(a.id) - CALC.indexOf(b.id)));
  protected readonly bitsNeeded = computed(() => this.meta()?.bits_needed ?? 26.3);
  protected readonly pop = computed(() => fmtNum(this.meta()?.population ?? 83_000_000));
  protected readonly totalBits = computed(() => Math.round(this.calcCats().reduce((s, c) => s + this.bits(c.id), 0) * 10) / 10);
  protected readonly crowd = computed(() => Math.max(1, Math.round((this.meta()?.population ?? 83e6) / 2 ** this.totalBits())));
  protected readonly crowdLabel = computed(() => (this.crowd() <= 1 ? 'Unique: only you' : this.crowdText(this.crowd())));
  protected readonly progress = computed(() => Math.min(100, (100 * this.totalBits()) / this.bitsNeeded()));
  protected readonly crowdLevel = computed(() => { const c = this.crowd(); return c <= 10 ? 'critical' : c <= 100 ? 'high' : c <= 1000 ? 'moderate' : 'low'; });
  protected readonly crowdMessage = computed(() => {
    const c = this.crowd();
    return c <= 10 ? 'A crowd below 10 is practically identifiable: a pseudonymised record with these details can be traced to a person.'
      : c <= 1000 ? 'Small enough that an attacker with a bit of extra effort can narrow it down.' : 'Large enough to hide in. Each further detail halves the crowd.';
  });
  protected readonly crowdText = crowdText;

  async ngOnInit() { try { this.meta.set(await this.api.meta()); } catch (e) { this.error.set(errorMessage(e)); } }

  private bits(id: string): number {
    const lvl = this.picked()[id];
    const cat = this.meta()?.categories.find((c) => c.id === id);
    return lvl && cat ? (cat.levels.find((l) => l.id === lvl)?.bits ?? 0) : 0;
  }
  protected bitsOf(id: string) { return this.bits(id).toFixed(1); }
  protected toggle(id: string, on: boolean) {
    const cat = this.meta()?.categories.find((c) => c.id === id);
    this.picked.update((p) => ({ ...p, [id]: on ? cat?.levels[Math.min(1, (cat?.levels.length ?? 1) - 1)]?.id : undefined }));
  }
  protected setLevel(id: string, level: string) { this.picked.update((p) => ({ ...p, [id]: level })); }
}
