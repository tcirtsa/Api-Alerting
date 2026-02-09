import { apiGet, apiPost } from '@/lib/api';

export type ApiEventRetentionStatus = {
  now: string;
  enabled: boolean;
  keepDays: number;
  fixedDelayMs: number;
  batchSize: number;
  maxDeletePerRun: number;
  dryRun: boolean;
  cutoff: string;
  totalEvents: number;
  eligibleToDelete: number;
  minOccurredAt: string | null;
  maxOccurredAt: string | null;
};

export type ApiEventCleanupResult = {
  now: string;
  cutoff: string;
  eligibleBefore: number;
  deleted: number;
  dryRun: boolean;
  noop: boolean;
};

export type ApiEventRollupBucketStatus = {
  bucketType: 'MINUTE' | 'HOUR';
  coverageStart: string | null;
  coverageEnd: string | null;
  expectedBuckets: number;
  actualBuckets: number;
  coverageRatio: number;
  minBucketStart: string | null;
  maxBucketStart: string | null;
  latestBucketStart: string | null;
  lagSeconds: number;
};

export type ApiEventRollupStatus = {
  now: string;
  enabled: boolean;
  keepDays: number;
  fixedDelayMs: number;
  maxBucketsPerRun: number;
  minute: ApiEventRollupBucketStatus;
  hour: ApiEventRollupBucketStatus;
};

export type AlertEngineStatus = {
  now: string;
  fixedDelayMs: number;
  currentWindowSeconds: number;
  baselineWindowSeconds: number;
  noTrafficWindowSeconds: number;
};

export async function fetchApiEventRetentionStatus(): Promise<ApiEventRetentionStatus> {
  return apiGet<ApiEventRetentionStatus>('/api/v1/ops/api-event-retention/status');
}

export async function runApiEventRetentionCleanup(dryRun: boolean): Promise<ApiEventCleanupResult> {
  const qs = new URLSearchParams();
  if (dryRun) {
    qs.set('dryRun', 'true');
  }
  const s = qs.toString();
  return apiPost<ApiEventCleanupResult>(`/api/v1/ops/api-event-retention/cleanup${s ? `?${s}` : ''}`);
}

export async function fetchApiEventRollupStatus(): Promise<ApiEventRollupStatus> {
  return apiGet<ApiEventRollupStatus>('/api/v1/ops/api-event-rollup/status');
}

export async function fetchAlertEngineStatus(): Promise<AlertEngineStatus> {
  return apiGet<AlertEngineStatus>('/api/v1/ops/alert-engine/status');
}
