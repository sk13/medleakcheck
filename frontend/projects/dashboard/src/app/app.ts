import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ToastsComponent } from '@ms/shared';

@Component({
  selector: 'ms-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastsComponent],
  styleUrl: './app.css',
  template: `
    <a class="skip" href="#main">Skip to content</a>
    <aside class="side no-print">
      <a routerLink="/" class="brand" aria-label="MedLeakCheck Console, home">
        <svg viewBox="0 0 32 32" width="28" height="28" aria-hidden="true"><path d="M16 2 4 6.5v8.2c0 7.2 4.8 12.7 12 15.3 7.2-2.6 12-8.1 12-15.3V6.5L16 2Z" fill="#ef6b6b" opacity=".25" /><path d="M16 2 4 6.5v8.2c0 7.2 4.8 12.7 12 15.3 7.2-2.6 12-8.1 12-15.3V6.5L16 2Z" fill="none" stroke="#ff8a8a" stroke-width="2" stroke-linejoin="round" /><path d="M14 9.5h4v4.5h4.5v4H18v4.5h-4V18H9.5v-4H14V9.5Z" fill="#ffb4b4" /></svg>
        <span>MedLeakCheck <b>Console</b></span>
      </a>
      <nav aria-label="Main">
        <a routerLink="/overview" routerLinkActive="on"><span aria-hidden="true">📊</span> Overview</a>
        <a routerLink="/incidents" routerLinkActive="on"><span aria-hidden="true">🚨</span> Incidents</a>
        <a routerLink="/people" routerLinkActive="on"><span aria-hidden="true">🧑‍⚕️</span> People</a>
        <a routerLink="/settings" routerLinkActive="on"><span aria-hidden="true">⚙️</span> Settings</a>
      </nav>
      <div class="foot">
        <div class="demo">🧪 Synthetic demo data</div>
        <a href="/docs" target="_blank" rel="noopener">API docs ↗</a>
      </div>
    </aside>
    <main id="main"><router-outlet /></main>
    <ms-toasts />
  `,
})
export class App {}
