import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiClient, CatChipComponent, IdentBadgeComponent, IncidentPublic, errorMessage, fmtDate, fmtNum, kindIcon } from '@ms/shared';

@Component({
  selector: 'ms-incidents',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CatChipComponent, IdentBadgeComponent],
  styles: `.card.inc { display: grid; gap: 10px; color: inherit; transition: transform .1s, border-color .15s; } .card.inc:hover { text-decoration: none; border-color: var(--brand); transform: translateY(-2px); }
    .filters { display: grid; grid-template-columns: 2fr 1fr 1fr; gap: 12px; } @media (max-width: 720px) { .filters { grid-template-columns: 1fr; } }`,
  template: `
    <div class="container page stack" style="--gap: 20px">
      <div><h1 class="h1">Leak catalogue</h1>
        <p class="muted" style="max-width: 70ch; margin-top: 8px">Every known leak of medical data in this demo, like the public list of breached websites. It contains no personal data: to see whether <em>you</em> are affected, use the <a routerLink="/">check</a>.</p></div>
      <div class="card tight filters">
        <label class="field">Search<input type="search" placeholder="Organisation, title, type…" [value]="q()" (input)="q.set($any($event.target).value)" /></label>
        <label class="field">Kind of organisation
          <select [value]="kind()" (change)="kind.set($any($event.target).value)"><option value="">All</option>@for (k of kinds(); track k) { <option [value]="k">{{ k }}</option> }</select></label>
        <label class="field">Named or pseudonymised
          <select [value]="role()" (change)="role.set($any($event.target).value)"><option value="">Both</option><option value="identified">Named</option><option value="pseudonymised">Pseudonymised</option></select></label>
      </div>
      @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
      <div class="grid cols-2">
        @for (i of shown(); track i.id) {
          <a class="card inc" [routerLink]="['/incidents', i.id]">
            <span class="row spread"><span class="small muted">{{ icon(i.source.kind) }} {{ i.source.name }} · {{ i.source.kind_label }}</span><ms-ident-badge [role]="i.identifiability" /></span>
            <strong class="h3">{{ i.title }}</strong>
            <span class="small muted">Discovered {{ date(i.discovered_date) }} · {{ i.type_label }} · {{ num(i.reported_total) }} people reported</span>
            <span class="chips">@for (c of i.categories_exposed.slice(0, 6); track c.id) { <ms-cat-chip [label]="c.label" [sensitivity]="c.sensitivity" [small]="true" /> }</span>
          </a>
        } @empty { <div class="empty card">@if (!error()) { No leak matches your filter. }</div> }
      </div>
    </div>`,
})
export class IncidentsPage implements OnInit {
  private readonly api = inject(ApiClient);
  protected readonly all = signal<IncidentPublic[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly q = signal('');
  protected readonly kind = signal('');
  protected readonly role = signal('');
  protected readonly kinds = computed(() => [...new Set(this.all().map((i) => i.source.kind_label))].sort());
  protected readonly shown = computed(() => {
    const q = this.q().toLowerCase().trim();
    return this.all().filter((i) =>
      (!this.kind() || i.source.kind_label === this.kind()) && (!this.role() || i.identifiability === this.role()) &&
      (!q || [i.title, i.source.name, i.type_label, i.description].join(' ').toLowerCase().includes(q)));
  });
  protected readonly icon = kindIcon;
  protected readonly date = fmtDate;
  protected readonly num = fmtNum;
  async ngOnInit() { try { this.all.set(await this.api.incidents()); } catch (e) { this.error.set(errorMessage(e)); } }
}
