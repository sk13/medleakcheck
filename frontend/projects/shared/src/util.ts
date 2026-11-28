import { RiskLevel } from './models';

export const LEVEL_LABEL: Record<RiskLevel, string> = { low: 'Low', moderate: 'Moderate', high: 'High', critical: 'Very high' };
export const LEVEL_ORDER: RiskLevel[] = ['low', 'moderate', 'high', 'critical'];

/** Same thresholds as the backend (backend/app/risk.py THRESHOLDS). */
export function levelFor(score: number): RiskLevel {
  return score <= 24 ? 'low' : score <= 49 ? 'moderate' : score <= 74 ? 'high' : 'critical';
}

/** Colour band of a sensitivity value (1-10) so that categories reuse the risk palette. */
export function sensLevel(sensitivity: number): RiskLevel {
  return sensitivity <= 3 ? 'low' : sensitivity <= 5 ? 'moderate' : sensitivity <= 8 ? 'high' : 'critical';
}

const dateFmt = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' });
const monthFmt = new Intl.DateTimeFormat('en-GB', { month: 'short', year: 'numeric' });
const timeFmt = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
const numFmt = new Intl.NumberFormat('en-GB');

export const fmtDate = (iso: string | null | undefined) => (iso ? dateFmt.format(new Date(iso)) : '–');
export const fmtMonth = (iso: string) => monthFmt.format(new Date(iso.length === 7 ? iso + '-01' : iso));
export const fmtDateTime = (iso: string) => timeFmt.format(new Date(iso));
export const fmtNum = (n: number) => numFmt.format(n);
export const pct = (a: number, b: number) => (b > 0 ? Math.round((100 * a) / b) : 0);

/** "only you", "about 12 people", "about 1.2 million people" */
export function crowdText(n: number): string {
  if (n <= 1) return 'only you';
  if (n >= 1_000_000) return `about ${(n / 1_000_000).toFixed(1).replace(/\.0$/, '')} million people`;
  return `about ${fmtNum(n)} people`;
}

const KIND_ICON: Record<string, string> = {
  hospital: '🏥', laboratory: '🧪', practice: '🩺', wearable_cloud: '⌚', insurer: '🛡️', pharmacy: '💊', research: '🔬',
};
export const kindIcon = (kind: string) => KIND_ICON[kind] ?? '🏢';

export const GROUP_ORDER = ['identity', 'demographic', 'sensitive', 'clinical', 'wearable', 'administrative'];
export const GROUP_LABEL: Record<string, string> = {
  identity: 'Identity & contact', demographic: 'Demographics', clinical: 'Clinical record', sensitive: 'Especially sensitive',
  wearable: 'Wearables & sensors', administrative: 'Insurance & lifestyle',
};

export function sevIcon(sev: string): string {
  return sev === 'high' ? '⛔' : sev === 'medium' ? '⚠️' : 'ℹ️';
}
export function sevLevel(sev: string): RiskLevel {
  return sev === 'high' ? 'critical' : sev === 'medium' ? 'high' : sev === 'low' ? 'moderate' : 'low';
}

/** "10.6 MB" */
export function fmtBytes(n: number): string {
  return n >= 1 << 20 ? `${(n / (1 << 20)).toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1024))} KB`;
}
const ANDROID_VERSIONS: Record<number, string> = { 21: '5.0', 23: '6.0', 24: '7.0', 26: '8.0', 28: '9', 29: '10', 30: '11', 31: '12', 33: '13', 34: '14', 35: '15' };
/** minSdk -> "Android 8.0 or newer" */
export function androidVersion(minSdk: number | null): string {
  if (!minSdk) return 'a recent Android version';
  const v = ANDROID_VERSIONS[minSdk] ?? Object.entries(ANDROID_VERSIONS).filter(([k]) => +k <= minSdk).pop()?.[1];
  return v ? `Android ${v} or newer` : `Android (API ${minSdk}) or newer`;
}
