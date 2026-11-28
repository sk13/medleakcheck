import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import {
  ApiClient, CatChipComponent, IdentBadgeComponent, IncidentPublic, PersonaOut, PublicStats, RequestCodeOut, errorMessage,
  fmtDate, fmtNum, kindIcon,
} from '@ms/shared';
import { AppInfoService } from '../app-info';
import { SessionService } from '../session';

@Component({
  selector: 'ms-landing',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, CatChipComponent, IdentBadgeComponent],
  styleUrl: './landing.css',
  template: `
    <section class="hero">
      <div class="container hero-grid">
        <div class="copy">
          <p class="eyebrow">Medical data leak check</p>
          <h1>Has your medical data been leaked?</h1>
          <p class="lead">Hospitals, laboratories, insurers and fitness trackers lose data every year. Find out what is already out there
            about you, and how that changes the risk of sharing data with medical research.</p>
          <ul class="points">
            <li><span aria-hidden="true">✔</span> Covers hospitals, labs, GP practices, wearables, insurers, pharmacies and research registries</li>
            <li><span aria-hidden="true">✔</span> Shows what leaked, from where, and what an attacker can do with it</li>
            <li><span aria-hidden="true">✔</span> Spots <em>pseudonymised</em> leaks that can be traced back to you</li>
          </ul>
          @if (appInfo.info(); as app) {
            @if (app.available) {
              <p class="getapp"><a class="btn btn-lg" [href]="app.download_url" [attr.download]="app.filename">📱 Download the Android app</a>
                <a class="more" routerLink="/app">Install instructions</a></p>
            }
          }
        </div>

        <div class="check card" id="check">
          @if (session.patient(); as p) {
            <h2 class="h3">Welcome back, {{ p.first_name }}</h2>
            <p class="muted">You are signed in as <strong>{{ p.name }}</strong>.</p>
            <a class="btn btn-primary btn-lg" routerLink="/results">Show my results</a>
          } @else if (step() === 'id') {
            <h2 class="h3">Check my medical data</h2>
            <p class="muted small">Enter your health insurance number. We verify that it is really you before showing anything.</p>
            <form class="stack" (submit)="$event.preventDefault(); requestCode(insurance())">
              <label class="field">Insurance number
                <input name="ins" autocomplete="off" inputmode="text" placeholder="e.g. SYN-10016830" [value]="insurance()" (input)="insurance.set($any($event.target).value)" required />
              </label>
              @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
              <button class="btn btn-primary btn-lg" [disabled]="busy() || !insurance().trim()">
                @if (busy()) { <span class="spinner"></span> } Check my data
              </button>
            </form>
            <p class="xs muted">No account needed. Demo: pick one of the synthetic people below.</p>
          } @else {
            <h2 class="h3">Verify it is you</h2>
            <p class="muted small">We sent a one-time code to <strong>{{ challenge()?.masked_name }}</strong> ({{ challenge()?.delivery }}).</p>
            <div class="callout lv-moderate"><span class="ico">🧪</span><div class="small"><strong>Demo only:</strong> {{ challenge()?.hint }}</div></div>
            <form class="stack" (submit)="$event.preventDefault(); verify()">
              <label class="field">One-time code
                <input name="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="6 digits" [value]="code()" (input)="code.set($any($event.target).value)" required />
              </label>
              @if (error()) { <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>{{ error() }}</div></div> }
              <div class="row">
                <button class="btn btn-primary btn-lg grow" [disabled]="busy() || code().length < 6">@if (busy()) { <span class="spinner"></span> } Show my results</button>
                <button type="button" class="btn" (click)="back()">Back</button>
              </div>
            </form>
          }
        </div>
      </div>
    </section>

    <section class="container page">
      @if (stats(); as s) {
        <div class="grid cols-4 stats">
          <div class="card tight stat"><b>{{ s.incidents }}</b><span>leaks in the catalogue</span></div>
          <div class="card tight stat"><b>{{ millions(s.reported_people_total) }}</b><span>people affected (as reported)</span></div>
          <div class="card tight stat"><b>{{ s.sources }}</b><span>kinds of organisations hit</span></div>
          <div class="card tight stat"><span class="eyebrow">Most leaked</span><div class="chips">@for (c of s.categories_most_leaked.slice(0, 4); track c.id) { <ms-cat-chip [label]="c.label" [sensitivity]="c.sensitivity" [small]="true" /> }</div></div>
        </div>
      }

      <div class="section">
        <div class="head"><h2 class="h2">Try it with a demo person</h2>
          <p>Everyone below is synthetic. Pick someone to run the check with their record, including a person without any leak.</p></div>
        <div class="grid cols-3 personas">
          @for (p of personas(); track p.id) {
            <button class="card tight persona" type="button" (click)="useDemo(p)" [disabled]="busy()">
              <span class="row spread"><strong>{{ p.name }}</strong><span class="muted small">{{ p.age }}, {{ p.city }}</span></span>
              <span class="small muted">{{ p.blurb }}</span>
              <span class="chips">@for (t of p.tags.slice(0, 3); track t) { <span class="chip sm">{{ t }}</span> }</span>
            </button>
          }
        </div>
      </div>

      <div class="section">
        <div class="head"><h2 class="h2">How it works</h2></div>
        <div class="grid cols-3 steps">
          <div class="card"><span class="step">1</span><h3 class="h3">Prove it is you</h3><p class="muted">A leak lookup for medical data must never leak itself. Only you can see your results, after a simulated identity check.</p></div>
          <div class="card"><span class="step">2</span><h3 class="h3">See every known leak</h3><p class="muted">Timeline, affected organisations, exactly which data types were exposed and whether your name was in the file.</p></div>
          <div class="card"><span class="step">3</span><h3 class="h3">Understand and act</h3><p class="muted">Combined risks, such as a pseudonymised research file that can be traced to you, and concrete steps to take.</p></div>
        </div>
      </div>

      <div class="section">
        <div class="head row spread"><h2 class="h2">Latest leaks</h2><a routerLink="/incidents">See all {{ stats()?.incidents }} →</a></div>
        <div class="grid cols-3">
          @for (i of latest(); track i.id) {
            <a class="card inc" [routerLink]="['/incidents', i.id]">
              <span class="row spread"><span class="small muted">{{ icon(i.source.kind) }} {{ i.source.name }}</span><ms-ident-badge [role]="i.identifiability" /></span>
              <strong class="h3">{{ i.title }}</strong>
              <span class="small muted">Discovered {{ date(i.discovered_date) }} · {{ num(i.reported_total) }} people</span>
              <span class="chips">@for (c of i.categories_exposed.slice(0, 4); track c.id) { <ms-cat-chip [label]="c.label" [sensitivity]="c.sensitivity" [small]="true" /> }</span>
            </a>
          }
        </div>
      </div>

      <div class="section">
        <div class="head"><h2 class="h2">Why medical leaks are different</h2></div>
        <div class="grid cols-3 facts">
          <div class="card flat"><h3 class="h3">You cannot change a diagnosis</h3><p class="muted">A password can be reset. A diagnosis, a genome or an ECG trace stays true for life and may affect your relatives too.</p></div>
          <div class="card flat"><h3 class="h3">Leaks add up</h3><p class="muted">One file has your name and address, another your lab values. Combined, they tell a story neither tells alone.</p></div>
          <div class="card flat"><h3 class="h3">"Pseudonymised" is not "anonymous"</h3><p class="muted">Research data without names can often be matched to a person using details that already leaked elsewhere.</p></div>
        </div>
      </div>
    </section>
  `,
})
export class LandingPage implements OnInit {
  private readonly api = inject(ApiClient);
  private readonly router = inject(Router);
  protected readonly session = inject(SessionService);
  protected readonly appInfo = inject(AppInfoService);

  protected readonly insurance = signal('');
  protected readonly code = signal('');
  protected readonly step = signal<'id' | 'code'>('id');
  protected readonly challenge = signal<RequestCodeOut | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly personas = signal<PersonaOut[]>([]);
  protected readonly stats = signal<PublicStats | null>(null);
  private readonly incidents = signal<IncidentPublic[]>([]);
  protected readonly latest = computed(() => this.incidents().slice(0, 3));

  protected readonly icon = kindIcon;
  protected readonly date = fmtDate;
  protected readonly num = fmtNum;
  protected millions(n: number) { return n >= 1e6 ? (n / 1e6).toFixed(1) + ' M' : fmtNum(n); }

  async ngOnInit() {
    this.appInfo.load();
    try {
      const [p, s, i] = await Promise.all([this.api.personas(), this.api.stats(), this.api.incidents()]);
      this.personas.set(p); this.stats.set(s); this.incidents.set(i);
    } catch (e) { this.error.set(errorMessage(e)); }
  }

  protected async requestCode(id: string) {
    this.busy.set(true); this.error.set(null);
    try {
      this.challenge.set(await this.api.requestCode(id.trim()));
      this.step.set('code'); this.code.set('');
      document.getElementById('check')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    } catch (e) { this.error.set(errorMessage(e)); } finally { this.busy.set(false); }
  }

  protected async verify() {
    const ch = this.challenge();
    if (!ch) return;
    this.busy.set(true); this.error.set(null);
    try {
      this.session.start(await this.api.verify(ch.challenge_id, this.code().trim()));
      await this.router.navigateByUrl('/results');
    } catch (e) { this.error.set(errorMessage(e)); } finally { this.busy.set(false); }
  }

  protected useDemo(p: PersonaOut) {
    this.insurance.set(p.insurance_id);
    window.scrollTo({ top: 0, behavior: 'smooth' });
    this.requestCode(p.insurance_id);
  }
  protected back() { this.step.set('id'); this.error.set(null); }
}
