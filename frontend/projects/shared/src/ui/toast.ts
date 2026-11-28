import { ChangeDetectionStrategy, Component, Injectable, inject, signal } from '@angular/core';

export interface Toast { id: number; text: string; kind: 'ok' | 'error' | 'info' }

@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly toasts = signal<Toast[]>([]);
  private n = 0;
  show(text: string, kind: Toast['kind'] = 'ok', ms = 4200) {
    const t = { id: ++this.n, text, kind };
    this.toasts.update((l) => [...l, t]);
    setTimeout(() => this.dismiss(t.id), ms);
  }
  error(text: string) { this.show(text, 'error', 7000); }
  dismiss(id: number) { this.toasts.update((l) => l.filter((t) => t.id !== id)); }
}

@Component({
  selector: 'ms-toasts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="wrap" aria-live="polite">
      @for (t of svc.toasts(); track t.id) {
        <div class="toast" [class]="t.kind" role="status" (click)="svc.dismiss(t.id)">{{ t.text }}</div>
      }
    </div>`,
  styles: `
    .wrap { position: fixed; right: 16px; bottom: 16px; display: flex; flex-direction: column; gap: 8px; z-index: 1000; max-width: min(420px, calc(100vw - 32px)); }
    .toast { background: var(--ink); color: var(--surface); padding: 11px 16px; border-radius: 10px; box-shadow: var(--shadow-lg); cursor: pointer; font-weight: 500; border-left: 5px solid var(--low-solid); }
    .toast.error { border-left-color: var(--critical-solid); }
    .toast.info { border-left-color: var(--brand); }`,
})
export class ToastsComponent {
  protected readonly svc = inject(ToastService);
}
