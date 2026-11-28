import { Routes } from '@angular/router';
import { authGuard } from './session';

export const routes: Routes = [
  { path: '', pathMatch: 'full', title: 'MedLeakCheck – Has your medical data been leaked?',
    loadComponent: () => import('./pages/landing').then((m) => m.LandingPage) },
  { path: 'results', canActivate: [authGuard], title: 'Your results – MedLeakCheck',
    loadComponent: () => import('./pages/results').then((m) => m.ResultsPage) },
  { path: 'incidents', title: 'Leak catalogue – MedLeakCheck',
    loadComponent: () => import('./pages/incidents').then((m) => m.IncidentsPage) },
  { path: 'incidents/:id', title: 'Leak details – MedLeakCheck',
    loadComponent: () => import('./pages/incident-detail').then((m) => m.IncidentDetailPage) },
  { path: 'how-it-works', title: 'How it works – MedLeakCheck',
    loadComponent: () => import('./pages/how-it-works').then((m) => m.HowItWorksPage) },
  { path: 'app', title: 'Get the Android app – MedLeakCheck',
    loadComponent: () => import('./pages/app-download').then((m) => m.AppDownloadPage) },
  { path: '**', redirectTo: '' },
];
