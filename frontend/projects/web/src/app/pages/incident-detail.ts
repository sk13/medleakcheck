import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiClient, CatChipComponent, IdentBadgeComponent, IncidentPublic, errorMessage, fmtDate, fmtNum, kindIcon } from '@ms/shared';

@Component({
  selector: 'ms-incident-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CatChipComponent, IdentBadgeComponent],
  template: `
    <div class="container page stack" style="--gap: 18px; max-width: 860px">
      <a routerLink="/incidents" class="small">← All leaks</a>
      @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
      @if (inc(); as i) {
        <header class="stack" style="--gap: 8px">
          <div class="row"><span class="chip">{{ icon(i.source.kind) }} {{ i.source.kind_label }}</span><ms-ident-badge [role]="i.identifiability" /><span class="chip">{{ i.status }}</span></div>
          <h1 class="h1" style="font-size: 2rem">{{ i.title }}</h1>
          <p class="muted">{{ i.source.name }}, {{ i.source.city }} · {{ i.type_label }}</p>
        </header>
        <div class="grid cols-3">
          <div class="card tight"><div class="eyebrow">Breach</div><strong>{{ date(i.breach_date) }}</strong></div>
          <div class="card tight"><div class="eyebrow">Discovered</div><strong>{{ date(i.discovered_date) }}</strong></div>
          <div class="card tight"><div class="eyebrow">People reported</div><strong>{{ num(i.reported_total) }}</strong></div>
        </div>
        <div class="card stack"><h2 class="h3">What happened</h2><p>{{ i.description }}</p>
          @if (i.published_on) { <p class="small muted">Where the data surfaced: {{ i.published_on }}</p> }</div>
        <div class="card stack">
          <h2 class="h3">What was in the file</h2>
          <div><p class="eyebrow">Identity details</p><div class="chips" style="margin-top: 6px">@for (x of i.identifiers; track x.category) { <span class="chip">{{ x.label }}@if (x.level_label !== x.label) { <small>{{ x.level_label }}</small> }</span> }</div></div>
          <div><p class="eyebrow">Medical data</p><div class="chips" style="margin-top: 6px">@for (c of i.categories_exposed; track c.id) { <ms-cat-chip [label]="c.label" [sensitivity]="c.sensitivity" /> } @empty { <span class="muted small">no medical records listed</span> }</div></div>
          <p class="small muted">{{ i.identifiability === 'identified' ? 'The file contains direct identifiers, so every record in it can be tied to a named person.' : 'The file contains no direct identifiers, but generalised details that can be matched with other leaks.' }}</p>
        </div>
        <div class="callout lv-moderate"><span class="ico">🔍</span><div><strong>Are you in this file?</strong> This page is public and cannot tell you. <a routerLink="/">Run the check</a> to find out.</div></div>
      }
    </div>`,
})
export class IncidentDetailPage implements OnInit {
  readonly id = input.required<string>();
  private readonly api = inject(ApiClient);
  protected readonly inc = signal<IncidentPublic | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly icon = kindIcon;
  protected readonly date = fmtDate;
  protected readonly num = fmtNum;
  async ngOnInit() { try { this.inc.set(await this.api.incident(this.id())); } catch (e) { this.error.set(errorMessage(e)); } }
}
