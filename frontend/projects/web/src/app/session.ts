import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { PatientOut, TokenOut } from '@ms/shared';
import { catchError, throwError } from 'rxjs';

const KEY = 'medleakcheck.session';

function load(): TokenOut | null {
  try { return JSON.parse(sessionStorage.getItem(KEY) ?? 'null'); } catch { return null; }
}

/** Holds the signed-in person for this browser tab (sessionStorage: gone when the tab closes). */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly state = signal<TokenOut | null>(load());
  readonly patient = computed<PatientOut | null>(() => this.state()?.patient ?? null);
  readonly signedIn = computed(() => this.state() !== null);
  token(): string | null { return this.state()?.token ?? null; }
  start(t: TokenOut) {
    this.state.set(t);
    try { sessionStorage.setItem(KEY, JSON.stringify(t)); } catch { /* storage may be blocked */ }
  }
  end() {
    this.state.set(null);
    try { sessionStorage.removeItem(KEY); } catch { /* ignore */ }
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const session = inject(SessionService);
  const router = inject(Router);
  const token = session.token();
  // X-Session-Token rather than "Authorization: Bearer": behind a reverse proxy with HTTP Basic auth the browser owns the
  // Authorization header (it would be replaced, and the proxy would answer 401)
  const authed = token && req.url.startsWith('/api/me') ? req.clone({ setHeaders: { 'X-Session-Token': token } }) : req;
  return next(authed).pipe(
    catchError((e) => {
      if (e instanceof HttpErrorResponse && e.status === 401 && token) { session.end(); router.navigateByUrl('/'); }
      return throwError(() => e);
    }),
  );
};

export const authGuard: CanActivateFn = () => inject(SessionService).signedIn() || inject(Router).createUrlTree(['/']);
