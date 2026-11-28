import { ChangeDetectionStrategy, Component, OnInit, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ToastsComponent } from '@ms/shared';
import { AppInfoService } from './app-info';
import { SessionService } from './session';

@Component({
  selector: 'ms-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastsComponent],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit {
  protected readonly session = inject(SessionService);
  protected readonly appInfo = inject(AppInfoService);
  private readonly router = inject(Router);
  ngOnInit() { this.appInfo.load(); }
  protected signOut() { this.session.end(); this.router.navigateByUrl('/'); }
}
