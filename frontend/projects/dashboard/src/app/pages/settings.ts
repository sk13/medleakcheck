import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ApiClient, AuditOut, ToastService, errorMessage, fmtDateTime } from '@ms/shared';

@Component({
  selector: 'ms-settings',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head"><div><h1 class="h1" style="font-size: 2rem">Settings</h1><p>Demo housekeeping and the audit log of everything staff changed.</p></div></div>
    <section class="card" style="margin-bottom: 16px">
      <div class="row spread"><div><h2 class="h3">Reset demo data</h2><p class="small muted" style="max-width: 62ch">Discards every incident, exposure, consent and alert created in this session and re-generates the synthetic data set (12 people, 6 historic incidents). The web and Android apps see the reset immediately.</p></div>
        <button class="btn btn-danger" (click)="reset()" [disabled]="busy()">@if (busy()) { <span class="spinner"></span> } Reset demo data</button></div>
    </section>
    <section class="card">
      <div class="card-head"><h2 class="h3">Audit log</h2><button class="btn btn-sm" (click)="load()">↻ Refresh</button></div>
      @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
      <div class="table-wrap"><table class="table"><thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Details</th></tr></thead>
        <tbody>@for (a of log(); track a.ts + a.action + a.details) { <tr><td class="nowrap-text small">{{ dt(a.ts) }}</td><td>{{ a.actor }}</td><td class="mono small">{{ a.action }}</td><td>{{ a.details }}</td></tr> }
          @empty { <tr><td colspan="4" class="empty">No activity yet.</td></tr> }</tbody></table></div>
    </section>`,
})
export class SettingsPage implements OnInit {
  private readonly api = inject(ApiClient);
  private readonly toast = inject(ToastService);
  protected readonly log = signal<AuditOut[]>([]);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly dt = fmtDateTime;
  ngOnInit() { this.load(); }
  protected async load() { try { this.log.set(await this.api.audit(100)); } catch (e) { this.error.set(errorMessage(e)); } }
  protected async reset() {
    if (!confirm('Reset all demo data to the initial synthetic state?')) return;
    this.busy.set(true);
    try { await this.api.reset(); this.toast.show('Demo data reset'); await this.load(); }
    catch (e) { this.toast.error(errorMessage(e)); } finally { this.busy.set(false); }
  }
}
