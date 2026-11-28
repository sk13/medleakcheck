import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'overview' },
  { path: 'overview', title: 'Overview – MedLeakCheck Console', loadComponent: () => import('./pages/overview').then((m) => m.OverviewPage) },
  { path: 'incidents', title: 'Incidents – MedLeakCheck Console', loadComponent: () => import('./pages/incidents').then((m) => m.IncidentsPage) },
  { path: 'incidents/:id', title: 'Incident – MedLeakCheck Console', loadComponent: () => import('./pages/incident-detail').then((m) => m.IncidentDetailPage) },
  { path: 'people', title: 'People – MedLeakCheck Console', loadComponent: () => import('./pages/patients').then((m) => m.PatientsPage) },
  { path: 'people/:id', title: 'Person – MedLeakCheck Console', loadComponent: () => import('./pages/patient-detail').then((m) => m.PatientDetailPage) },
  { path: 'settings', title: 'Settings – MedLeakCheck Console', loadComponent: () => import('./pages/settings').then((m) => m.SettingsPage) },
  { path: '**', redirectTo: 'overview' },
];
