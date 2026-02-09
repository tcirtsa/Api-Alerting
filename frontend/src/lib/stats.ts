import { apiGet } from '@/lib/api';

export type WindowStats = {
  start: string;
  end: string;
  totalEvents: number;
  count5xx: number;
  count4xx: number;
  count429: number;
  avgLatencyMs: number | null;
  alertsTriggered: number;
};

export type RecentStats = {
  now: string;
  activeAlerts: number;
  last1h: WindowStats;
  last24h: WindowStats;
};

export type TrendPoint = {
  bucketStart: string;
  totalEvents: number;
  count5xx: number;
  count4xx: number;
  count429: number;
  avgLatencyMs: number | null;
};

export type TrendResponse = {
  now: string;
  start: string;
  end: string;
  bucketType: 'MINUTE' | 'HOUR';
  bucketSeconds: number;
  expectedBuckets: number;
  actualBuckets: number;
  coverageRatio: number;
  points: TrendPoint[];
};

export async function fetchRecentStats(params?: { serviceName?: string; environment?: string }): Promise<RecentStats> {
  const qs = new URLSearchParams();
  if (params?.serviceName) qs.set('serviceName', params.serviceName);
  if (params?.environment) qs.set('environment', params.environment);
  const s = qs.toString();
  return apiGet<RecentStats>(`/api/v1/stats/recent${s ? `?${s}` : ''}`);
}

export async function fetchTrend(params?: { serviceName?: string; environment?: string; hours?: number }): Promise<TrendResponse> {
  const qs = new URLSearchParams();
  if (params?.serviceName) qs.set('serviceName', params.serviceName);
  if (params?.environment) qs.set('environment', params.environment);
  if (params?.hours) qs.set('hours', String(params.hours));
  const s = qs.toString();
  return apiGet<TrendResponse>(`/api/v1/stats/trend${s ? `?${s}` : ''}`);
}
