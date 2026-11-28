import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ToastService, androidVersion, fmtBytes, fmtDate } from '@ms/shared';
import { AppInfoService } from '../app-info';

@Component({
  selector: 'ms-app-download',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  styles: `
    .hero { display: grid; grid-template-columns: 1fr auto; gap: 28px; align-items: center; }
    .phone { font-size: 5rem; line-height: 1; filter: drop-shadow(0 8px 16px rgba(0,0,0,.2)); }
    .dl { display: grid; gap: 14px; }
    .meta { display: flex; flex-wrap: wrap; gap: 8px; }
    .sha { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    .sha code { word-break: break-all; font-size: .8rem; background: var(--surface-2); border: 1px solid var(--line); padding: 4px 8px; border-radius: 8px; }
    ol.steps { margin: 0; padding-left: 22px; display: grid; gap: 12px; }
    ol.steps li::marker { font-weight: 800; color: var(--brand); }
    .addr { display: inline-flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    @media (max-width: 720px) { .hero { grid-template-columns: 1fr; } .phone { display: none; } }`,
  template: `
    <div class="container page stack" style="--gap: 22px; max-width: 900px">
      <div class="hero">
        <div class="stack" style="--gap: 10px">
          <p class="eyebrow">Android app</p>
          <h1 class="h1" style="font-size: 2.2rem">MedLeakCheck Record</h1>
          <p class="muted" style="max-width: 60ch">Your health record in your pocket, with a risk check built in: see which of your records have leaked and give informed
            consent to medical research <em>knowing</em> how your leaked data changes the risk.</p>
        </div>
        <div class="phone" aria-hidden="true">📱</div>
      </div>

      @if (!svc.loaded()) {
        <div class="skeleton" style="height: 160px" aria-busy="true"></div>
      } @else if (svc.info(); as a) {
        @if (a.available) {
          <section class="card dl" aria-labelledby="dl-h">
            <h2 class="h3" id="dl-h">Download for Android</h2>
            <div class="row">
              <a class="btn btn-primary btn-lg" [href]="a.download_url" [attr.download]="a.filename">⬇ Download the app (APK)</a>
              <div class="meta">
                @if (a.version_name) { <span class="chip">Version {{ a.version_name }}</span> }
                @if (a.size_bytes) { <span class="chip">{{ size(a.size_bytes) }}</span> }
                <span class="chip">{{ android(a.min_sdk) }}</span>
                @if (a.built_at) { <span class="chip">built {{ date(a.built_at) }}</span> }
              </div>
            </div>
            <p class="small muted">This is a <strong>demo build</strong>, signed with a debug key and not distributed through the Play Store. Android will ask you to
              allow the installation.</p>
            @if (a.sha256) {
              <div class="sha small"><span class="muted">SHA-256:</span> <code>{{ a.sha256 }}</code>
                <button class="btn btn-sm" (click)="copy(a.sha256)">Copy</button></div>
            }
          </section>

          <section class="card stack" aria-labelledby="inst-h">
            <h2 class="h3" id="inst-h">Install in four steps</h2>
            <ol class="steps">
              <li><strong>Download the APK on your phone</strong>: open this page on the phone, or copy the file over from your computer.</li>
              <li><strong>Allow the installation.</strong> When Android asks, allow your browser (or file manager) to <em>install unknown apps</em>
                (<span class="muted">Settings → Apps → Special access → Install unknown apps</span>), then open the downloaded file.</li>
              @if (usesDefaultServer) {
                <li><strong>Nothing to set up.</strong> The app already talks to this server (<span class="mono">{{ origin }}</span>); the address is
                  shown on the sign-in screen and can be changed there to use another server.</li>
              } @else {
                <li><strong>Point the app at this server.</strong> On the sign-in screen tap <em>Change</em> next to <em>Server address</em> and enter:
                  <div class="addr" style="margin-top: 6px"><code class="mono">{{ origin }}</code><button class="btn btn-sm" (click)="copy(origin)">Copy</button></div></li>
              }
              <li><strong>Pick a demo person</strong> and any 4-digit PIN (demo hint: 1234). Everything in the app is synthetic.</li>
            </ol>
            <hr class="divider" />
            <p class="small muted">Prefer the command line? <span class="mono">adb install -r {{ a.filename }}</span>. To verify the download, run
              <span class="mono">sha256sum {{ a.filename }}</span> and compare with the value above.</p>
          </section>
        } @else {
          <div class="callout lv-moderate" role="status"><span class="ico">ℹ️</span>
            <div><strong>The Android app is not bundled with this deployment.</strong><br />
              <span class="small">Start the single-container build with <span class="mono">scripts/run-without-nginx.sh</span> (it builds the app into the image),
                or build the APK yourself with <span class="mono">android/build-apk.sh</span>.</span></div></div>
        }
      } @else {
        <div class="callout lv-critical" role="alert"><span class="ico">⚠️</span><div>Could not check whether the app is available. Is the backend running?</div></div>
      }

      <section class="card stack">
        <h2 class="h3">What the app does</h2>
        <ul style="margin: 0; padding-left: 20px; display: grid; gap: 6px">
          <li>Browse your (synthetic) health record and see which entries are part of a known leak.</li>
          <li>Review your privacy report: exposure, timeline, and pseudonymised leaks that can be traced to you.</li>
          <li>Give consent to medical research in three steps, with the risk <em>with and without</em> your leaks, the reasons, and ways to lower it.</li>
        </ul>
        <p class="small muted">Not sure what the risk numbers mean? <a routerLink="/how-it-works">How MedLeakCheck works</a>.</p>
      </section>
    </div>`,
})
export class AppDownloadPage implements OnInit {
  protected readonly svc = inject(AppInfoService);
  private readonly toast = inject(ToastService);
  protected readonly origin = location.origin;
  /** Same address as DEFAULT_SERVER_URL in the Android app (android/.../data/SessionStore.kt): no manual setup needed there. */
  protected readonly usesDefaultServer = location.origin === 'https://medleakcheck.trustworthy6g.net';
  protected readonly size = fmtBytes;
  protected readonly android = androidVersion;
  protected readonly date = fmtDate;

  ngOnInit() { this.svc.load(); }

  protected async copy(text: string) {
    try { await navigator.clipboard.writeText(text); this.toast.show('Copied'); }
    catch { this.toast.show('Select the text and copy it manually', 'info'); }
  }
}
