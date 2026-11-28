import { ChangeDetectionStrategy, Component, ElementRef, OnInit, computed, inject, output, signal, viewChild } from '@angular/core';
import { AdminIncident, ApiClient, CategoryOut, IncidentCreate, Meta, ToastService, errorMessage } from '@ms/shared';

const IDENTITY = ['name', 'contact', 'insurance_id', 'birth_date', 'sex', 'region'];
const DIRECT = ['name', 'contact', 'insurance_id'];
const today = () => new Date().toISOString().slice(0, 10);

/** Modal form to register a new incident (breach at a custodian). Call open() to show it. */
@Component({
  selector: 'ms-incident-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dialog #dlg (cancel)="close()">
      <form class="stack f" (submit)="$event.preventDefault(); submit()" style="--gap: 14px">
        <header class="row spread"><h2 class="h2">New incident</h2><button type="button" class="btn btn-ghost btn-sm" (click)="close()" aria-label="Close">✕</button></header>
        <label class="field">Title<input name="title" [value]="title()" (input)="title.set($any($event.target).value)" placeholder="e.g. Klinikum Süd patient portal breach" required /></label>
        <div class="grid cols-2" style="--gap: 12px">
          <label class="field">Custodian (where the data was held)
            <select name="source" [value]="sourceId()" (change)="sourceId.set($any($event.target).value)">@for (s of meta()?.sources ?? []; track s.id) { <option [value]="s.id" [selected]="s.id === sourceId()">{{ s.name }} · {{ s.kind_label }}</option> }</select></label>
          <label class="field">Type of incident
            <select name="type" [value]="type()" (change)="type.set($any($event.target).value)">@for (t of types(); track t[0]) { <option [value]="t[0]" [selected]="t[0] === type()">{{ t[1] }}</option> }</select></label>
          <label class="field">Breach date<input type="date" name="breach" [value]="breach()" (input)="breach.set($any($event.target).value)" required /></label>
          <label class="field">Discovered<input type="date" name="disc" [value]="discovered()" (input)="discovered.set($any($event.target).value)" /></label>
          <label class="field">Status<select name="status" [value]="status()" (change)="status.set($any($event.target).value)"><option value="confirmed" [selected]="status() === 'confirmed'">Confirmed</option><option value="suspected" [selected]="status() === 'suspected'">Suspected</option></select></label>
          <label class="field">People affected (reported)<input type="number" min="0" name="total" [value]="total()" (input)="total.set(+$any($event.target).value)" /></label>
        </div>
        <label class="field">Where the data surfaced<input name="pub" [value]="published()" (input)="published.set($any($event.target).value)" placeholder="e.g. Dark-web leak site" /></label>
        <label class="field">Description<textarea name="desc" [value]="description()" (input)="description.set($any($event.target).value)" placeholder="What happened?"></textarea></label>

        <fieldset class="idf">
          <legend>Identity fields contained in the leaked file</legend>
          <p class="small muted">Decides whether the leak is <strong>named</strong> (contains a direct identifier) or <strong>pseudonymised</strong> (only generalised details). This drives the whole risk model.</p>
          <div class="row" style="margin: 6px 0"><button type="button" class="btn btn-sm" (click)="preset('named')">Preset: named</button><button type="button" class="btn btn-sm" (click)="preset('pseudo')">Preset: pseudonymised export</button><button type="button" class="btn btn-sm btn-ghost" (click)="preset('none')">Clear</button></div>
          <div class="grid cols-2" style="--gap: 6px 14px">
            @for (c of idCats(); track c.id) {
              <div class="idrow">
                <label class="check"><input type="checkbox" [checked]="!!ids()[c.id]" (change)="toggleId(c, $any($event.target).checked)" /> {{ c.label }}</label>
                @if (ids()[c.id] && c.levels.length > 1) {
                  <select [attr.aria-label]="'Granularity of ' + c.label" (change)="setLevel(c.id, $any($event.target).value)">@for (l of c.levels; track l.id) { <option [value]="l.id" [selected]="l.id === ids()[c.id]">{{ l.label }}</option> }</select>
                }
              </div>
            }
          </div>
          <div class="callout" [class]="named() ? 'lv-critical' : 'lv-moderate'" style="margin-top: 10px"><span class="ico">{{ named() ? '👤' : '🎭' }}</span>
            <div>This will be a <strong>{{ named() ? 'named' : 'pseudonymised' }}</strong> leak. {{ named() ? 'Every leaked record can be tied to a named person.' : 'Leaked records have no name; they count at half weight unless they can be linked to a named leak.' }}</div></div>
        </fieldset>

        @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
        <footer class="row" style="justify-content: flex-end"><button type="button" class="btn" (click)="close()">Cancel</button><button class="btn btn-primary" [disabled]="busy() || !title().trim()">@if (busy()) { <span class="spinner"></span> } Create incident</button></footer>
      </form>
    </dialog>`,
  styles: `
    .f { padding: 22px; overflow: auto; max-height: calc(100vh - 36px); }
    fieldset { border: 1px solid var(--line-2); border-radius: 12px; padding: 12px 14px; margin: 0; }
    legend { font-weight: 700; padding: 0 6px; }
    .idrow { display: flex; align-items: center; justify-content: space-between; gap: 8px; } .idrow select { width: auto; min-height: 32px; padding: 4px 8px; font-size: 0.85rem; max-width: 55%; }`,
})
export class IncidentFormComponent implements OnInit {
  private readonly api = inject(ApiClient);
  private readonly toast = inject(ToastService);
  private readonly dlg = viewChild.required<ElementRef<HTMLDialogElement>>('dlg');
  readonly created = output<AdminIncident>();

  protected readonly meta = signal<Meta | null>(null);
  protected readonly title = signal('');
  protected readonly sourceId = signal('SRC-HOSP');
  protected readonly type = signal('hacking');
  protected readonly status = signal<'confirmed' | 'suspected'>('confirmed');
  protected readonly breach = signal(today());
  protected readonly discovered = signal(today());
  protected readonly total = signal(0);
  protected readonly published = signal('');
  protected readonly description = signal('');
  protected readonly ids = signal<Record<string, string | undefined>>({ name: 'full', contact: 'full', birth_date: 'exact', sex: 'full' });
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly types = computed(() => Object.entries(this.meta()?.incident_types ?? {}));
  protected readonly idCats = computed<CategoryOut[]>(() => (this.meta()?.categories ?? []).filter((c) => IDENTITY.includes(c.id)).sort((a, b) => IDENTITY.indexOf(a.id) - IDENTITY.indexOf(b.id)));
  protected readonly named = computed(() => DIRECT.some((c) => this.ids()[c]));

  async ngOnInit() { try { this.meta.set(await this.api.meta()); } catch (e) { this.error.set(errorMessage(e)); } }

  open(sourceId?: string) {
    if (sourceId) this.sourceId.set(sourceId);
    this.error.set(null);
    if (!this.dlg().nativeElement.open) this.dlg().nativeElement.showModal();
  }
  close() { this.dlg().nativeElement.close(); }

  protected toggleId(c: CategoryOut, on: boolean) {
    this.ids.update((m) => ({ ...m, [c.id]: on ? (c.levels[0].id) : undefined }));
  }
  protected setLevel(id: string, level: string) { this.ids.update((m) => ({ ...m, [id]: level })); }
  protected preset(p: 'named' | 'pseudo' | 'none') {
    this.ids.set(p === 'named' ? { name: 'full', contact: 'full', birth_date: 'exact', sex: 'full' }
      : p === 'pseudo' ? { birth_date: 'year', sex: 'full', region: 'postal3' } : {});
  }

  protected async submit() {
    this.busy.set(true); this.error.set(null);
    const body: IncidentCreate = {
      title: this.title().trim(), source_id: this.sourceId(), type: this.type(), status: this.status(), breach_date: this.breach(),
      discovered_date: this.discovered() || this.breach(), published_on: this.published().trim() || null, description: this.description().trim(),
      reported_total: this.total() || 0,
      identifiers: Object.entries(this.ids()).filter((e): e is [string, string] => !!e[1]).map(([category, level]) => ({ category, level })),
    };
    try {
      const inc = await this.api.createIncident(body);
      this.toast.show(`Incident ${inc.incident.id} created`);
      this.title.set(''); this.description.set('');
      this.close();
      this.created.emit(inc);
    } catch (e) { this.error.set(errorMessage(e)); } finally { this.busy.set(false); }
  }
}
