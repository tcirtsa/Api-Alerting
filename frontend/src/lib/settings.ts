import { apiGet, apiPost } from '@/lib/api';

export type AlertEngineSettings = {
  fixedDelayMs: number;
  currentWindowSeconds: number;
  baselineWindowSeconds: number;
  noTrafficWindowSeconds: number;
};

export type SyntheticMonitorSettings = {
  enabled: boolean;
  fixedDelayMs: number;
  timeoutMs: number;
  allowedMethods: string[];
  bodyMethods: string[];
  defaultHeaders: Record<string, string>;
  defaultBody: string | null;
  skipParameterizedRoutes: boolean;
  maxConcurrency: number;
  minIntervalMs: number;
  parameterSampleValue: string;
  maxFailuresToReturn: number;
  maxErrorMessageLength: number;
  userAgent: string;

  authPreset: string;
  apiKeyHeaderName: string | null;
  apiKeyMasked: string | null;
  bearerTokenMasked: string | null;
  basicUsername: string | null;
  basicPasswordMasked: string | null;
  authExpiresAt: string | null;
  rotationDays: number | null;
  authStatus: string | null;
  authDaysRemaining: number | null;
};

export type ApiEventRetentionSettings = {
  enabled: boolean;
  keepDays: number;
  fixedDelayMs: number;
  batchSize: number;
  maxDeletePerRun: number;
  dryRun: boolean;
};

export type ApiEventRollupSettings = {
  enabled: boolean;
  fixedDelayMs: number;
  keepDays: number;
  maxBucketsPerRun: number;
};

export type SettingsSnapshot = {
  alertEngine: AlertEngineSettings;
  syntheticMonitor: SyntheticMonitorSettings;
  apiEventRetention: ApiEventRetentionSettings;
  apiEventRollup: ApiEventRollupSettings;
  customCss: string;
};

export type AlertEngineSettingsRequest = Partial<AlertEngineSettings>;

export type SyntheticMonitorSettingsRequest = Partial<SyntheticMonitorSettings> & {
  apiKeyValue?: string;
  bearerToken?: string;
  basicPassword?: string;
};

export type ApiEventRetentionSettingsRequest = Partial<ApiEventRetentionSettings>;

export type ApiEventRollupSettingsRequest = Partial<ApiEventRollupSettings>;

export type CustomCssRequest = {
  css: string;
};

export async function fetchSettingsSnapshot(): Promise<SettingsSnapshot> {
  return apiGet<SettingsSnapshot>('/api/v1/settings');
}

export async function updateAlertEngineSettings(payload: AlertEngineSettingsRequest): Promise<SettingsSnapshot> {
  return apiPost<SettingsSnapshot>('/api/v1/settings/alert-engine', payload);
}

export async function updateSyntheticMonitorSettings(payload: SyntheticMonitorSettingsRequest): Promise<SettingsSnapshot> {
  return apiPost<SettingsSnapshot>('/api/v1/settings/synthetic-monitor', payload);
}

export async function updateApiEventRetentionSettings(payload: ApiEventRetentionSettingsRequest): Promise<SettingsSnapshot> {
  return apiPost<SettingsSnapshot>('/api/v1/settings/api-event-retention', payload);
}

export async function updateApiEventRollupSettings(payload: ApiEventRollupSettingsRequest): Promise<SettingsSnapshot> {
  return apiPost<SettingsSnapshot>('/api/v1/settings/api-event-rollup', payload);
}

export async function updateCustomCss(payload: CustomCssRequest): Promise<SettingsSnapshot> {
  return apiPost<SettingsSnapshot>('/api/v1/settings/custom-css', payload);
}
