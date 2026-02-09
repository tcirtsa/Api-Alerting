'use client';

import { Fragment, useEffect, useMemo, useState } from 'react';
import { apiGet, apiPost } from '@/lib/api';
import { fetchPolicyTemplates, toPolicyTemplateMap, type PolicyTemplate } from '@/lib/policyTemplates';
import { fetchRecentStats, type RecentStats } from '@/lib/stats';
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
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
  Table,
  TableBody,
  TableCell,
  TableHeader,
  TableHead,
  TableRow,
} from '@/components/ui';
import { useToast } from '@/components/ui';

type AlertStatus = 'OPEN' | 'ACKED' | 'RESOLVED';

type Alert = {
  id: number;
  policyId: number;
  subscriptionId: number;
  subscriptionName: string | null;
  apiEndpointId: number;
  serviceName: string | null;
  environment: string | null;
  httpMethod: string | null;
  route: string | null;
  templateType: string;
  status: AlertStatus;
  active: boolean;
  title: string;
  details: string;
  detailsJson: Record<string, unknown> | null;
  firstTriggeredAt: string | null;
  lastTriggeredAt: string | null;
  triggerCount: number;
  lastNotifiedAt: string | null;
  ackedAt: string | null;
  resolvedAt: string | null;
};

type TimelineResponse = {
  triggered: Alert[];
  notified: Alert[];
};

function formatTime(iso: string | null) {
  if (!iso) return '-';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString();
}

function formatLatency(ms: number | null) {
  if (ms == null) return '-';
  if (Number.isNaN(ms)) return '-';
  return `${ms.toFixed(0)}ms`;
}

function formatDetailValue(key: string, value: unknown) {
  if (value == null) return '-';
  if (typeof value === 'number') {
    if (!Number.isFinite(value)) return String(value);
    const lower = key.toLowerCase();
    if (lower.includes('rate') || lower.includes('rps')) return value.toFixed(4);
    if (lower.includes('avg') || lower.includes('latency')) return value.toFixed(2);
    return Number.isInteger(value) ? String(value) : value.toFixed(2);
  }
  if (typeof value === 'string') return value;
  try {
    return JSON.stringify(value);
  } catch {
    return String(value);
  }
}

function statusBadge(status: AlertStatus) {
  switch (status) {
    case 'OPEN':
      return { className: 'badge badgeRed', label: '未确认' };
    case 'ACKED':
      return { className: 'badge badgeOrange', label: '已确认' };
    case 'RESOLVED':
      return { className: 'badge badgeGreen', label: '已解决' };
    default:
      return { className: 'badge', label: status };
  }
}

export default function AlertsPage() {
  const { push, update } = useToast();

  const [items, setItems] = useState<Alert[]>([]);
  const [expandedId, setExpandedId] = useState<number | null>(null);

  const [stats, setStats] = useState<RecentStats | null>(null);
  const [statsLoading, setStatsLoading] = useState(false);
  const [statsError, setStatsError] = useState<string | null>(null);

  const [timeline, setTimeline] = useState<TimelineResponse | null>(null);
  const [timelineLoading, setTimelineLoading] = useState(false);
  const [timelineError, setTimelineError] = useState<string | null>(null);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [templateMap, setTemplateMap] = useState<Record<string, PolicyTemplate>>({});

  const [status, setStatus] = useState<'' | AlertStatus>('');
  const [activeOnly, setActiveOnly] = useState(true);
  const [subscriptionId, setSubscriptionId] = useState('');
  const [apiEndpointId, setApiEndpointId] = useState('');

  const statusSelectValue = status || '__all__';

  const queryString = useMemo(() => {
    const qs = new URLSearchParams();
    if (status) qs.set('status', status);
    if (activeOnly) qs.set('active', 'true');

    if (subscriptionId.trim().length > 0 && !Number.isNaN(Number(subscriptionId))) {
      qs.set('subscriptionId', String(Number(subscriptionId)));
    }
    if (apiEndpointId.trim().length > 0 && !Number.isNaN(Number(apiEndpointId))) {
      qs.set('apiEndpointId', String(Number(apiEndpointId)));
    }
    const s = qs.toString();
    return s ? `?${s}` : '';
  }, [status, activeOnly, subscriptionId, apiEndpointId]);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiGet<Alert[]>(`/api/v1/alerts${queryString}`);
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
      const data = await fetchRecentStats();
      setStats(data);
    } catch (e) {
      setStatsError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setStatsLoading(false);
    }
  }

  async function loadTimeline() {
    setTimelineLoading(true);
    setTimelineError(null);
    try {
      const qs = new URLSearchParams(queryString.startsWith('?') ? queryString.slice(1) : '');
      qs.set('limit', '8');
      const s = qs.toString();
      const data = await apiGet<TimelineResponse>(`/api/v1/alerts/timeline${s ? `?${s}` : ''}`);
      setTimeline(data);
    } catch (e) {
      setTimelineError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setTimelineLoading(false);
    }
  }

  useEffect(() => {
    void load();
    void loadTimeline();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [queryString]);

  useEffect(() => {
    void loadStats();
    void loadTimeline();
  }, []);

  useEffect(() => {
    fetchPolicyTemplates()
      .then((data) => setTemplateMap(toPolicyTemplateMap(data)))
      .catch(() => {
        setTemplateMap({});
      });
  }, []);

  async function evaluateNow() {
    setLoading(true);
    setError(null);
    setNotice(null);
    const toastId = push({ variant: 'info', title: '评估中...', description: '正在触发告警引擎 evaluate。', durationMs: 0 });
    try {
      await apiPost<void>('/api/v1/alerts/evaluate');
      setNotice('已触发一次全量评估（evaluate）。');
      update(toastId, { variant: 'success', title: '已触发评估', description: '告警引擎正在进行全量 evaluate。', durationMs: 2600 });
      await load();
      await loadStats();
      await loadTimeline();
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Unknown error';
      setError(msg);
      update(toastId, { variant: 'error', title: '触发评估失败', description: msg, durationMs: 4200 });
    } finally {
      setLoading(false);
    }
  }

  async function ack(id: number) {
    setLoading(true);
    setError(null);
    setNotice(null);
    const toastId = push({ variant: 'info', title: '处理中...', description: `正在确认告警 #${id}。`, durationMs: 0 });
    try {
      await apiPost<void>(`/api/v1/alerts/${id}/ack`);
      update(toastId, { variant: 'success', title: '已确认', description: `告警 #${id} 已标记为已确认。`, durationMs: 2600 });
      await load();
      await loadStats();
      await loadTimeline();
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Unknown error';
      setError(msg);
      update(toastId, { variant: 'error', title: '确认失败', description: msg, durationMs: 4200 });
    } finally {
      setLoading(false);
    }
  }

  async function resolve(id: number) {
    setLoading(true);
    setError(null);
    setNotice(null);
    const toastId = push({ variant: 'info', title: '处理中...', description: `正在解决告警 #${id}。`, durationMs: 0 });
    try {
      await apiPost<void>(`/api/v1/alerts/${id}/resolve`);
      update(toastId, { variant: 'success', title: '已解决', description: `告警 #${id} 已标记为已解决。`, durationMs: 2600 });
      await load();
      await loadStats();
      await loadTimeline();
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Unknown error';
      setError(msg);
      update(toastId, { variant: 'error', title: '解决失败', description: msg, durationMs: 4200 });
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>告警（Alerts）</CardTitle>
            <CardDescription>
              自动策略会周期性评估，触发后进入“未确认/已确认/已解决”状态机；通知会受冷却与确认影响。
            </CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button
              onClick={() => {
                void load();
                void loadStats();
                void loadTimeline();
              }}
              disabled={loading || statsLoading || timelineLoading}
            >
              刷新
            </Button>
            <Button variant="primary" onClick={() => void evaluateNow()} disabled={loading}>
              手动评估
            </Button>
          </div>
        </CardHeader>

        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />

          <div className="grid gap-4 md:grid-cols-4">
            <div className="space-y-2">
              <Label>状态</Label>
              <Select value={statusSelectValue} onValueChange={(v) => setStatus((v === '__all__' ? '' : v) as '' | AlertStatus)}>
                <SelectTrigger>
                  <SelectValue placeholder="（全部）" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__all__">（全部）</SelectItem>
                  <SelectItem value="OPEN">未确认</SelectItem>
                  <SelectItem value="ACKED">已确认</SelectItem>
                  <SelectItem value="RESOLVED">已解决</SelectItem>
                </SelectContent>
              </Select>
            </div>

            <div className="space-y-2">
              <Label>订阅 ID</Label>
              <Input value={subscriptionId} onChange={(e) => setSubscriptionId(e.target.value)} placeholder="可选" />
            </div>

            <div className="space-y-2">
              <Label>API ID</Label>
              <Input value={apiEndpointId} onChange={(e) => setApiEndpointId(e.target.value)} placeholder="可选" />
            </div>

            <div className="flex items-center gap-2 pt-7">
              <Checkbox id="activeOnly" checked={activeOnly} onCheckedChange={(v) => setActiveOnly(Boolean(v))} />
              <Label htmlFor="activeOnly" className="text-muted-foreground">
                只显示 active=true
              </Label>
            </div>
          </div>

          <div style={{ marginTop: 12 }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap', alignItems: 'center' }}>
              <div style={{ fontWeight: 800 }}>趋势概览（近 1h / 24h）</div>
              {stats ? <span className="badge">活跃告警：{stats.activeAlerts}</span> : null}
            </div>

          <Alert variant="warning" message={statsError ? `统计加载失败：${statsError}` : null} onDismiss={() => setStatsError(null)} />

          {statsLoading && !stats ? (
            <div className="muted" style={{ marginTop: 8 }}>
              统计加载中...
            </div>
          ) : null}

          {stats ? (
            <div className="formGrid" style={{ marginTop: 10 }}>
              <div className="card" style={{ background: '#fff' }}>
                <div style={{ fontWeight: 800 }}>近 1h</div>
                <div className="muted" style={{ marginTop: 6, lineHeight: 1.6 }}>
                  告警触发：{stats.last1h.alertsTriggered} · 事件总量：{stats.last1h.totalEvents} · 平均延迟：{formatLatency(stats.last1h.avgLatencyMs)}
                </div>
                <div style={{ marginTop: 10, display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <span className="badge badgeRed">5xx {stats.last1h.count5xx}</span>
                  <span className="badge badgeOrange">4xx {stats.last1h.count4xx}</span>
                  <span className="badge badgeOrange">429 {stats.last1h.count429}</span>
                </div>
              </div>
              <div className="card" style={{ background: '#fff' }}>
                <div style={{ fontWeight: 800 }}>近 24h</div>
                <div className="muted" style={{ marginTop: 6, lineHeight: 1.6 }}>
                  告警触发：{stats.last24h.alertsTriggered} · 事件总量：{stats.last24h.totalEvents} · 平均延迟：{formatLatency(stats.last24h.avgLatencyMs)}
                </div>
                <div style={{ marginTop: 10, display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                  <span className="badge badgeRed">5xx {stats.last24h.count5xx}</span>
                  <span className="badge badgeOrange">4xx {stats.last24h.count4xx}</span>
                  <span className="badge badgeOrange">429 {stats.last24h.count429}</span>
                </div>
              </div>
            </div>
          ) : null}
          </div>

          <div style={{ marginTop: 12 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap', alignItems: 'center' }}>
            <div style={{ fontWeight: 800 }}>最近动态（Timeline）</div>
            <div className="muted">按当前筛选范围展示</div>
          </div>

          <Alert variant="warning" message={timelineError ? `时间线加载失败：${timelineError}` : null} onDismiss={() => setTimelineError(null)} />

          {timelineLoading && !timeline ? (
            <div className="muted" style={{ marginTop: 8 }}>
              时间线加载中...
            </div>
          ) : null}

          {timeline ? (
            <div className="formGrid" style={{ marginTop: 10 }}>
              <div className="card" style={{ background: '#fff' }}>
                <div style={{ fontWeight: 800 }}>最近触发</div>
                <div className="muted" style={{ marginTop: 6 }}>
                  lastTriggeredAt 近的优先
                </div>

                <div className="stack" style={{ gap: 10, marginTop: 10 }}>
                  {timeline.triggered.length === 0 ? <div className="muted">暂无</div> : null}
                  {timeline.triggered.map((a) => {
                    const badge = statusBadge(a.status);
                    const tpl = templateMap[a.templateType];
                    return (
                      <div key={a.id} className="card" style={{ background: '#f8fafc' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, alignItems: 'flex-start' }}>
                          <div style={{ minWidth: 0 }}>
                            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
                              <span className={badge.className}>{badge.label}</span>
                              <span className={`badge ${a.active ? 'badgeGreen' : 'badgeOrange'}`}>{a.active ? '启用中' : '已停止'}</span>
                              <span className="badge">#{a.id}</span>
                              <span className="muted">{formatTime(a.lastTriggeredAt)}</span>
                            </div>
                            <div style={{ fontWeight: 700, marginTop: 8, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                              {a.title}
                            </div>
                            <div className="muted" style={{ marginTop: 6, fontSize: 13 }}>
                              {(tpl?.displayName ?? a.templateType) + ' · ' + [a.serviceName, a.environment, a.httpMethod, a.route].filter(Boolean).join(' / ')}
                            </div>
                          </div>
                          <div className="actions" style={{ flexWrap: 'wrap' }}>
                            <Button onClick={() => setExpandedId((prev) => (prev === a.id ? null : a.id))} disabled={loading}>
                              {expandedId === a.id ? '收起' : '详情'}
                            </Button>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              <div className="card" style={{ background: '#fff' }}>
                <div style={{ fontWeight: 800 }}>最近通知</div>
                <div className="muted" style={{ marginTop: 6 }}>
                  lastNotifiedAt 近的优先
                </div>

                <div className="stack" style={{ gap: 10, marginTop: 10 }}>
                  {timeline.notified.length === 0 ? <div className="muted">暂无</div> : null}
                  {timeline.notified.map((a) => {
                    const badge = statusBadge(a.status);
                    const tpl = templateMap[a.templateType];
                    return (
                      <div key={a.id} className="card" style={{ background: '#f8fafc' }}>
                        <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, alignItems: 'flex-start' }}>
                          <div style={{ minWidth: 0 }}>
                            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
                              <span className={badge.className}>{badge.label}</span>
                              <span className={`badge ${a.active ? 'badgeGreen' : 'badgeOrange'}`}>{a.active ? '启用中' : '已停止'}</span>
                              <span className="badge">#{a.id}</span>
                              <span className="muted">{formatTime(a.lastNotifiedAt)}</span>
                            </div>
                            <div style={{ fontWeight: 700, marginTop: 8, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                              {a.title}
                            </div>
                            <div className="muted" style={{ marginTop: 6, fontSize: 13 }}>
                              {(tpl?.displayName ?? a.templateType) + ' · ' + [a.serviceName, a.environment, a.httpMethod, a.route].filter(Boolean).join(' / ')}
                            </div>
                          </div>
                          <div className="actions" style={{ flexWrap: 'wrap' }}>
                            <Button onClick={() => setExpandedId((prev) => (prev === a.id ? null : a.id))} disabled={loading}>
                              {expandedId === a.id ? '收起' : '详情'}
                            </Button>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            </div>
          ) : null}
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>告警列表</CardTitle>
            <CardDescription>点击“详情”可展开查看触发原因与指标。</CardDescription>
          </div>
          <div className="text-sm text-muted-foreground">{items.length} 条</div>
        </CardHeader>
        <CardContent>
          <div className="rounded-lg border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>ID</TableHead>
                  <TableHead>状态</TableHead>
                  <TableHead>服务</TableHead>
                  <TableHead>环境</TableHead>
                  <TableHead>方法</TableHead>
                  <TableHead>路由</TableHead>
                  <TableHead>策略</TableHead>
                  <TableHead>触发次数</TableHead>
                  <TableHead>最近通知</TableHead>
                  <TableHead>操作</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
              {items.map((a) => {
                const badge = statusBadge(a.status);
                const templateLabel = templateMap[a.templateType]?.displayName ?? a.templateType;
                const apiText = [a.serviceName, a.environment, a.httpMethod, a.route].filter(Boolean).join(' / ');
                const activeBadge = a.active ? 'badgeGreen' : 'badgeOrange';
                const tpl = templateMap[a.templateType];
                const tplTitle = tpl
                  ? `${tpl.displayName}\n${tpl.description}\n\n触发条件：${tpl.triggerCondition}\n\n调参建议：${tpl.tuningTips}\n\n默认参数：multiplier=${tpl.defaultMultiplier} minSamples=${tpl.defaultMinSampleCount} cooldown=${tpl.defaultCooldownSeconds}s`
                  : a.templateType;
                const detailEntries = a.detailsJson ? Object.entries(a.detailsJson) : [];

                return (
                  <Fragment key={a.id}>
                    <TableRow>
                      <TableCell>{a.id}</TableCell>
                      <TableCell>
                        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                          <span className={badge.className}>{badge.label}</span>
                          <span className={`badge ${activeBadge}`}>{a.active ? '启用中' : '已停止'}</span>
                        </div>
                      </TableCell>
                      <TableCell style={{ maxWidth: 360 }}>
                        <div style={{ fontWeight: 700 }}>{a.title}</div>
                        <div className="muted" style={{ marginTop: 6 }}>
                          策略#{a.policyId} ·{' '}
                          <a className="btn" href={`/policies?subscriptionId=${a.subscriptionId}`}>
                            策略
                          </a>
                        </div>
                      </TableCell>
                      <TableCell>
                        <div>#{a.subscriptionId}</div>
                        <div className="muted" style={{ marginTop: 6 }}>
                          {a.subscriptionName ?? '-'}
                        </div>
                      </TableCell>
                      <TableCell style={{ maxWidth: 420 }}>
                        <div>{apiText || `#${a.apiEndpointId}`}</div>
                        {!apiText ? <div className="muted">接口#{a.apiEndpointId}</div> : null}
                      </TableCell>
                      <TableCell>
                        <span className="badge" title={tplTitle}>
                          {tpl?.displayName ?? a.templateType}
                        </span>
                      </TableCell>
                      <TableCell>{a.triggerCount}</TableCell>
                      <TableCell className="muted">{formatTime(a.lastTriggeredAt)}</TableCell>
                      <TableCell className="muted">{formatTime(a.lastNotifiedAt)}</TableCell>
                      <TableCell>
                        <div className="actions">
                          <Button onClick={() => setExpandedId((prev) => (prev === a.id ? null : a.id))} disabled={loading}>
                            {expandedId === a.id ? '收起' : '详情'}
                          </Button>
                          <Button
                            variant={a.status === 'OPEN' ? 'primary' : 'default'}
                            onClick={() => void ack(a.id)}
                            disabled={loading || a.status === 'RESOLVED'}
                          >
                            确认
                          </Button>
                          <Button variant="danger" onClick={() => void resolve(a.id)} disabled={loading || a.status === 'RESOLVED'}>
                            解决
                          </Button>
                        </div>
                      </TableCell>
                    </TableRow>
                    {expandedId === a.id ? (
                      <TableRow>
                        <TableCell colSpan={10} style={{ padding: 0 }}>
                          <div style={{ padding: 12 }}>
                            <div className="muted" style={{ marginBottom: 8 }}>
                              首次触发：{formatTime(a.firstTriggeredAt)} · 已确认：{formatTime(a.ackedAt)} · 已解决：{formatTime(a.resolvedAt)}
                            </div>
                            {tpl ? (
                              <div className="stack" style={{ gap: 6, marginBottom: 12 }}>
                                <div>
                                  <span className="badge" title={tplTitle}>
                                    {tpl.displayName}
                                  </span>
                                </div>
                                <div className="muted" style={{ fontSize: 13 }}>
                                  {tpl.description}
                                </div>
                                <div className="muted" style={{ fontSize: 13 }}>
                                  触发条件：{tpl.triggerCondition}
                                </div>
                                <div className="muted" style={{ fontSize: 13 }}>
                                  调参建议：{tpl.tuningTips}
                                </div>
                              </div>
                            ) : null}
                            {detailEntries.length > 0 ? (
                              <div className="formGrid" style={{ marginBottom: 12 }}>
                                {detailEntries.map(([key, value]) => (
                                  <div key={key} className="card" style={{ background: '#fff' }}>
                                    <div className="muted" style={{ fontSize: 12 }}>{key}</div>
                                    <div style={{ fontWeight: 700 }}>{formatDetailValue(key, value)}</div>
                                  </div>
                                ))}
                              </div>
                            ) : null}
                            <div className="code" style={{ whiteSpace: 'pre-wrap' }}>
                              {a.details}
                            </div>
                          </div>
                        </TableCell>
                      </TableRow>
                    ) : null}
                  </Fragment>
                );
              })}
              </TableBody>
            </Table>
          </div>
          {loading && items.length === 0 ? (
            <div className="mt-3 text-sm text-muted-foreground">加载中...</div>
          ) : null}
          {!loading && items.length === 0 ? (
            <div className="mt-3 text-sm text-muted-foreground">
              暂无告警：先 ingest 上报一些事件，确保有订阅/策略，然后等待或点击“手动评估”。
            </div>
          ) : null}
        </CardContent>
      </Card>
    </main>
  );
}
