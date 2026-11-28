import { Injectable, computed, inject, signal } from '@angular/core';
import { AndroidAppInfo, ApiClient } from '@ms/shared';

/** Is the Android app bundled with this deployment? Loaded once, shared by the header, the landing page and the download page. */
@Injectable({ providedIn: 'root' })
export class AppInfoService {
  private readonly api = inject(ApiClient);
  readonly info = signal<AndroidAppInfo | null>(null);
  readonly loaded = signal(false);
  readonly available = computed(() => this.info()?.available === true);

  async load() {
    if (this.loaded()) return;
    try { this.info.set(await this.api.androidApp()); } catch { this.info.set(null); } finally { this.loaded.set(true); }
  }
}
