'use client';

import { useEffect, useMemo, useState } from 'react';
import { apiGet, apiPost } from '@/lib/api';
import { fetchRecentStats, fetchTrend, type RecentStats, type TrendResponse } from '@/lib/stats';
import {
  Alert,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Checkbox,
  Input,
  Label,
  Table,
  TableBody,
  TableCell,
  TableHeader,
  TableHead,
  TableRow,
} from '@/components/ui';

type ApiEndpoint = {
  id: number;
  serviceName: string;
  environment: string;
  httpMethod: string;
  route: string;
  ignored: boolean;
  sampleCount: number;
  lastSeenAt: string;
};

function formatTime(iso: string) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString();
}

function formatLatency(ms: number | null) {
  if (ms == null) return '-';
  if (Number.isNaN(ms)) return '-';
  return `${ms.toFixed(0)}ms`;
}

function formatRatio(ratio: number) {
  if (!Number.isFinite(ratio)) return '-';
  return `${(ratio * 100).toFixed(1)}%`;
}

function summarize(values: number[]) {
  if (values.length === 0) return { total: 0, max: 0, last: 0 };
  let total = 0;
  let max = values[0] ?? 0;
  for (const v of values) {
    total += v;
    if (v > max) max = v;
  }
  const last = values[values.length - 1] ?? 0;
  return { total, max, last };
}

function Sparkline({ values, color, fill }: { values: number[]; color: string; fill: string }) {
  const width = 240;
  const height = 56;
  const max = Math.max(1, ...values.map((v) => (Number.isFinite(v) ? v : 0)));
  const points = values
    .map((v, i) => {
      const x = values.length <= 1 ? 0 : (i / (values.length - 1)) * width;
      const y = height - (Math.max(0, Number.isFinite(v) ? v : 0) / max) * height;
      return `${x.toFixed(2)},${y.toFixed(2)}`;
    })
    .join(' ');

  const area = values.length
    ? `0,${height} ${points} ${width},${height}`
    : `0,${height} ${width},${height}`;

  return (
    <svg width="100%" viewBox={`0 0 ${width} ${height}`} preserveAspectRatio="none">
      <polyline points={area} fill={fill} stroke="none" />
      <polyline points={points} fill="none" stroke={color} strokeWidth="2" />
    </svg>
  );
}

export default function ApisPage() {
  const [items, setItems] = useState<ApiEndpoint[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [serviceName, setServiceName] = useState('');
  const [environment, setEnvironment] = useState('');
  const [includeIgnored, setIncludeIgnored] = useState(false);

  const [stats, setStats] = useState<RecentStats | null>(null);
  const [statsLoading, setStatsLoading] = useState(false);
  const [statsError, setStatsError] = useState<string | null>(null);

  const [trendHours, setTrendHours] = useState(24);
  const [trend, setTrend] = useState<TrendResponse | null>(null);
  const [trendLoading, setTrendLoading] = useState(false);
  const [trendError, setTrendError] = useState<string | null>(null);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const qs = new URLSearchParams();
      const s = serviceName.trim();
      const env = environment.trim();
      if (s) qs.set('serviceName', s);
      if (env) qs.set('environment', env);
      qs.set('includeIgnored', includeIgnored ? 'true' : 'false');

      const data = await apiGet<ApiEndpoint[]>(`/api/v1/apis?${qs.toString()}`);
      setItems(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function loadStats() {
    setStatsLoading(true);
    setStatsError(null);
    try {
      const s = serviceName.trim();
      const env = environment.trim();
      const data = await fetchRecentStats({
        serviceName: s || undefined,
        environment: env || undefined,
      });
      setStats(data);
    } catch (e) {
      setStatsError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setStatsLoading(false);
    }
  }

  async function loadTrend() {
    setTrendLoading(true);
    setTrendError(null);
    try {
      const s = serviceName.trim();
      const env = environment.trim();
      const data = await fetchTrend({
        serviceName: s || undefined,
        environment: env || undefined,
        hours: trendHours,
      });
      setTrend(data);
    } catch (e) {
      setTrendError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setTrendLoading(false);
    }
  }

  async function refreshAll() {
    await Promise.all([load(), loadStats(), loadTrend()]);
  }

  async function toggleIgnore(id: number, ignored: boolean) {
    setLoading(true);
    setError(null);
    try {
      await apiPost<void>(`/api/v1/apis/${id}/${ignored ? 'unignore' : 'ignore'}`);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void refreshAll();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [serviceName, environment, includeIgnored, trendHours]);

  const totalSeries = useMemo(() => trend?.points.map((p) => p.totalEvents) ?? [], [trend]);
  const errorSeries = useMemo(() => trend?.points.map((p) => p.count5xx + p.count4xx + p.count429) ?? [], [trend]);
  const latencySeries = useMemo(() => trend?.points.map((p) => p.avgLatencyMs ?? 0) ?? [], [trend]);

  const totalSummary = useMemo(() => summarize(totalSeries), [totalSeries]);
  const errorSummary = useMemo(() => summarize(errorSeries), [errorSeries]);
  const latencySummary = useMemo(() => summarize(latencySeries), [latencySeries]);

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>API 列表（自动发现）</CardTitle>
            <CardDescription>ingest 上报后会自动出现。可以在这里做“忽略/取消忽略”来降噪。</CardDescription>
          </div>
          <Button onClick={() => void refreshAll()} disabled={loading || statsLoading}>
            刷新
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />

          <div className="grid gap-4 md:grid-cols-3">
            <div className="space-y-2">
              <Label>服务名（可选）</Label>
              <Input value={serviceName} onChange={(e) => setServiceName(e.target.value)} placeholder="例如：demo-service" />
            </div>
            <div className="space-y-2">
              <Label>环境（可选）</Label>
              <Input value={environment} onChange={(e) => setEnvironment(e.target.value)} placeholder="例如：dev" />
            </div>
            <div className="flex items-center gap-2 pt-7">
              <Checkbox id="includeIgnored" checked={includeIgnored} onCheckedChange={(v) => setIncludeIgnored(Boolean(v))} />
              <Label htmlFor="includeIgnored" className="text-muted-foreground">
                包含已忽略
              </Label>
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>最近状态统计（近 1h / 24h）</CardTitle>
        </CardHeader>
        <CardContent className="space-y-3">
          <Alert variant="warning" message={statsError ? `统计加载失败：${statsError}` : null} onDismiss={() => setStatsError(null)} />

          {statsLoading && !stats ? (
            <div className="text-sm text-muted-foreground">统计加载中...</div>
          ) : null}

          {stats ? (
            <div className="grid gap-4 md:grid-cols-2">
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="font-semibold">近 1h</div>
                <div className="mt-3 text-sm text-muted-foreground leading-7">
                  事件总量：{stats.last1h.totalEvents} · 平均延迟：{formatLatency(stats.last1h.avgLatencyMs)} · 告警触发：{stats.last1h.alertsTriggered}
                </div>
                <div className="mt-3 flex flex-wrap gap-2">
                  <span className="badge badgeRed">5xx {stats.last1h.count5xx}</span>
                  <span className="badge badgeOrange">4xx {stats.last1h.count4xx}</span>
                  <span className="badge badgeOrange">429 {stats.last1h.count429}</span>
                </div>
              </div>

              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="font-semibold">近 24h</div>
                <div className="mt-3 text-sm text-muted-foreground leading-7">
                  事件总量：{stats.last24h.totalEvents} · 平均延迟：{formatLatency(stats.last24h.avgLatencyMs)} · 告警触发：{stats.last24h.alertsTriggered}
                </div>
                <div className="mt-3 flex flex-wrap gap-2">
                  <span className="badge badgeRed">5xx {stats.last24h.count5xx}</span>
                  <span className="badge badgeOrange">4xx {stats.last24h.count4xx}</span>
                  <span className="badge badgeOrange">429 {stats.last24h.count429}</span>
                </div>
              </div>
            </div>
          ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>趋势概览（rollup）</CardTitle>
            <CardDescription>基于 rollup 聚合桶，适合查看较长时间的趋势变化。</CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            {[24, 72, 168, 720].map((h) => (
              <Button
                key={h}
                variant={h === trendHours ? 'primary' : 'default'}
                onClick={() => setTrendHours(h)}
                disabled={trendLoading}
              >
                {h === 24 ? '24h' : h === 72 ? '3d' : h === 168 ? '7d' : '30d'}
              </Button>
            ))}
          </div>
        </CardHeader>
        <CardContent className="space-y-3">

          <Alert variant="warning" message={trendError ? `趋势加载失败：${trendError}` : null} onDismiss={() => setTrendError(null)} />

          {trendLoading && !trend ? <div className="text-sm text-muted-foreground">趋势加载中...</div> : null}

          {trend ? (
            <div>
            <div className="muted" style={{ lineHeight: 1.8 }}>
              窗口：<span style={{ fontWeight: 700 }}>{formatTime(trend.start)} ~ {formatTime(trend.end)}</span>
              <br />
              桶粒度：<span style={{ fontWeight: 700 }}>{trend.bucketType === 'HOUR' ? '1小时' : '1分钟'}</span>
              <br />
              覆盖率：<span style={{ fontWeight: 700 }}>{formatRatio(trend.coverageRatio)}</span>
              <span className="muted">（{trend.actualBuckets}/{trend.expectedBuckets}）</span>
            </div>
            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))',
                gap: 12,
                marginTop: 12,
              }}
            >
              <div className="card" style={{ background: '#f8fafc' }}>
                <div style={{ fontWeight: 700 }}>请求量</div>
                <div className="muted" style={{ marginTop: 6 }}>
                  总量：{totalSummary.total.toLocaleString()} · 峰值：{totalSummary.max.toLocaleString()} · 最新：{totalSummary.last.toLocaleString()}
                </div>
                <div style={{ marginTop: 8 }}>
                  <Sparkline values={totalSeries} color="#2563eb" fill="rgba(37, 99, 235, 0.12)" />
                </div>
              </div>
              <div className="card" style={{ background: '#f8fafc' }}>
                <div style={{ fontWeight: 700 }}>错误量（4xx/5xx/429）</div>
                <div className="muted" style={{ marginTop: 6 }}>
                  总量：{errorSummary.total.toLocaleString()} · 峰值：{errorSummary.max.toLocaleString()} · 最新：{errorSummary.last.toLocaleString()}
                </div>
                <div style={{ marginTop: 8 }}>
                  <Sparkline values={errorSeries} color="#dc2626" fill="rgba(220, 38, 38, 0.12)" />
                </div>
              </div>
              <div className="card" style={{ background: '#f8fafc' }}>
                <div style={{ fontWeight: 700 }}>平均延迟（ms）</div>
                <div className="muted" style={{ marginTop: 6 }}>
                  峰值：{latencySummary.max.toFixed(0)}ms · 最新：{latencySummary.last.toFixed(0)}ms
                </div>
                <div style={{ marginTop: 8 }}>
                  <Sparkline values={latencySeries} color="#0f766e" fill="rgba(15, 118, 110, 0.12)" />
                </div>
              </div>
            </div>
            </div>
          ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>接口列表</CardTitle>
        </CardHeader>
        <CardContent>
          <div className="rounded-lg border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>ID</TableHead>
                  <TableHead>服务</TableHead>
                  <TableHead>环境</TableHead>
                  <TableHead>方法</TableHead>
                  <TableHead>路由</TableHead>
                  <TableHead>采样数</TableHead>
                  <TableHead>最近出现</TableHead>
                  <TableHead>状态</TableHead>
                  <TableHead>操作</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
            {items.map((it) => (
              <TableRow key={it.id}>
                <TableCell>{it.id}</TableCell>
                <TableCell>{it.serviceName}</TableCell>
                <TableCell>{it.environment}</TableCell>
                <TableCell>{it.httpMethod}</TableCell>
                <TableCell>{it.route}</TableCell>
                <TableCell>{it.sampleCount}</TableCell>
                <TableCell className="muted">{formatTime(it.lastSeenAt)}</TableCell>
                <TableCell>
                  <span className={`badge ${it.ignored ? 'badgeOrange' : 'badgeGreen'}`}>{it.ignored ? '已忽略' : '生效中'}</span>
                </TableCell>
                <TableCell>
                  <Button
                    variant={it.ignored ? 'primary' : 'danger'}
                    onClick={() => void toggleIgnore(it.id, it.ignored)}
                    disabled={loading}
                  >
                    {it.ignored ? '取消忽略' : '忽略'}
                  </Button>
                </TableCell>
              </TableRow>
            ))}
              </TableBody>
            </Table>
          </div>
          {loading && items.length === 0 ? <div className="mt-3 text-sm text-muted-foreground">加载中...</div> : null}
          {!loading && items.length === 0 ? (
            <div className="mt-3 text-sm text-muted-foreground">暂无数据：先调用 ingest 上报几条事件。</div>
          ) : null}
        </CardContent>
      </Card>
    </main>
  );
}
