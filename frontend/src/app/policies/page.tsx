'use client';

import { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { apiGet, apiPost } from '@/lib/api';
import { fetchAlertEngineStatus, type AlertEngineStatus } from '@/lib/ops';
import { fetchPolicyTemplates, toPolicyTemplateMap, type PolicyTemplate } from '@/lib/policyTemplates';
import {
  Alert,
  Button,
  Input,
  Label,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Skeleton,
  Spinner,
  useToast,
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

type Subscription = {
  id: number;
  name: string;
  serviceName: string;
  environment: string;
  routePattern: string | null;
  matchType: 'PREFIX' | 'REGEX';
  enabled: boolean;
  snoozedUntil: string | null;
};

type Policy = {
  id: number;
  subscriptionId: number;
  apiEndpointId: number;
  templateType: string;
  enabled: boolean;
  multiplier: number;
  minSampleCount: number;
  cooldownSeconds: number;
  currentWindowSeconds: number | null;
  baselineWindowSeconds: number | null;
  noTrafficWindowSeconds: number | null;
};

type TuneDraft = {
  multiplier: string;
  minSampleCount: string;
  cooldownSeconds: string;
  currentWindowSeconds: string;
  baselineWindowSeconds: string;
  noTrafficWindowSeconds: string;
};

function formatDuration(seconds: number) {
  if (!Number.isFinite(seconds)) return '-';
  if (seconds % 3600 === 0) return `${seconds / 3600}h`;
  if (seconds % 60 === 0) return `${seconds / 60}m`;
  return `${seconds}s`;
}

function formatDelay(ms: number) {
  if (!Number.isFinite(ms)) return '-';
  return formatDuration(Math.max(1, Math.round(ms / 1000)));
}

export default function PoliciesPage() {
  const params = useSearchParams();
  const initialSubId = params.get('subscriptionId');

  const { push, update } = useToast();

  const [subs, setSubs] = useState<Subscription[]>([]);
  const [subId, setSubId] = useState<number | null>(initialSubId ? Number(initialSubId) : null);
  const [policies, setPolicies] = useState<Policy[]>([]);
  const [drafts, setDrafts] = useState<Record<number, TuneDraft>>({});
  const [loading, setLoading] = useState(false);
  const [rowBusyId, setRowBusyId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [templateMap, setTemplateMap] = useState<Record<string, PolicyTemplate>>({});
  const [engineStatus, setEngineStatus] = useState<AlertEngineStatus | null>(null);

  const [density, setDensity] = useState<'comfortable' | 'compact'>('comfortable');

  const subSelectValue = subId != null ? String(subId) : '__none__';

  const selected = useMemo(() => subs.find((s) => s.id === subId) ?? null, [subs, subId]);

  async function loadSubs() {
    const data = await apiGet<Subscription[]>('/api/v1/monitor-subscriptions');
    setSubs(data);
    if (subId == null && data.length > 0) {
      setSubId(data[0].id);
    }
  }

  async function loadPolicies(subscriptionId: number) {
    const data = await apiGet<Policy[]>(`/api/v1/policies?subscriptionId=${subscriptionId}`);
    setPolicies(data);

    const nextDrafts: Record<number, TuneDraft> = {};
    for (const p of data) {
      nextDrafts[p.id] = {
        multiplier: String(p.multiplier),
        minSampleCount: String(p.minSampleCount),
        cooldownSeconds: String(p.cooldownSeconds),
        currentWindowSeconds: p.currentWindowSeconds != null ? String(p.currentWindowSeconds) : '',
        baselineWindowSeconds: p.baselineWindowSeconds != null ? String(p.baselineWindowSeconds) : '',
        noTrafficWindowSeconds: p.noTrafficWindowSeconds != null ? String(p.noTrafficWindowSeconds) : ''
      };
    }
    setDrafts(nextDrafts);
  }

  async function refreshAll() {
    setLoading(true);
    setError(null);
    try {
      await loadSubs();
      if (subId != null) {
        await loadPolicies(subId);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void refreshAll();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    try {
      const stored = window.localStorage.getItem('policyTableDensity');
      if (stored === 'comfortable' || stored === 'compact') {
        setDensity(stored);
      }
    } catch {
      // ignore
    }
  }, []);

  useEffect(() => {
    try {
      window.localStorage.setItem('policyTableDensity', density);
    } catch {
      // ignore
    }
  }, [density]);

  useEffect(() => {
    fetchPolicyTemplates()
      .then((data) => setTemplateMap(toPolicyTemplateMap(data)))
      .catch(() => {
        setTemplateMap({});
      });
  }, []);

  useEffect(() => {
    fetchAlertEngineStatus()
      .then((data) => setEngineStatus(data))
      .catch(() => {
        setEngineStatus(null);
      });
  }, []);

  useEffect(() => {
    if (subId == null) return;
    setLoading(true);
    setError(null);
    apiGet<Policy[]>(`/api/v1/policies?subscriptionId=${subId}`)
      .then((data) => {
        setPolicies(data);
        const nextDrafts: Record<number, TuneDraft> = {};
        for (const p of data) {
          nextDrafts[p.id] = {
            multiplier: String(p.multiplier),
            minSampleCount: String(p.minSampleCount),
            cooldownSeconds: String(p.cooldownSeconds),
            currentWindowSeconds: p.currentWindowSeconds != null ? String(p.currentWindowSeconds) : '',
            baselineWindowSeconds: p.baselineWindowSeconds != null ? String(p.baselineWindowSeconds) : '',
            noTrafficWindowSeconds: p.noTrafficWindowSeconds != null ? String(p.noTrafficWindowSeconds) : ''
          };
        }
        setDrafts(nextDrafts);
      })
      .catch((e) => setError(e instanceof Error ? e.message : 'Unknown error'))
      .finally(() => setLoading(false));
  }, [subId]);

  function updateDraft(id: number, patch: Partial<TuneDraft>) {
    setDrafts((prev) => ({
      ...prev,
      [id]: {
        ...prev[id],
        ...patch
      }
    }));
  }

  const templateList = useMemo(() => {
    return Object.values(templateMap).sort((a, b) => a.displayName.localeCompare(b.displayName, 'zh-CN'));
  }, [templateMap]);

  async function saveTune(id: number) {
    if (rowBusyId != null && rowBusyId !== id) return;
    const d = drafts[id];
    if (!d) return;

    const body: any = {};
    if (d.multiplier.trim().length > 0) body.multiplier = Number(d.multiplier);
    if (d.minSampleCount.trim().length > 0) body.minSampleCount = Number(d.minSampleCount);
    if (d.cooldownSeconds.trim().length > 0) body.cooldownSeconds = Number(d.cooldownSeconds);
    if (d.currentWindowSeconds.trim().length > 0) body.currentWindowSeconds = Number(d.currentWindowSeconds);
    if (d.baselineWindowSeconds.trim().length > 0) body.baselineWindowSeconds = Number(d.baselineWindowSeconds);
    if (d.noTrafficWindowSeconds.trim().length > 0) body.noTrafficWindowSeconds = Number(d.noTrafficWindowSeconds);

    setRowBusyId(id);
    setError(null);

    const toastId = push({
      variant: 'info',
      title: '保存中...',
      description: `正在保存策略 #${id} 的参数。`,
      durationMs: 0
    });
    try {
      await apiPost<Policy>(`/api/v1/policies/${id}/tune`, body);
      update(toastId, { variant: 'success', title: '已保存', description: `策略 #${id} 参数已更新。`, durationMs: 2600 });
      if (subId != null) {
        await loadPolicies(subId);
      }
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Unknown error';
      setError(msg);
      update(toastId, { variant: 'error', title: '保存失败', description: msg, durationMs: 4200 });
    } finally {
      setRowBusyId(null);
    }
  }

  async function toggleEnabled(id: number, enabled: boolean) {
    if (rowBusyId != null && rowBusyId !== id) return;
    setRowBusyId(id);
    setError(null);

    const toastId = push({
      variant: 'info',
      title: '更新中...',
      description: enabled ? `正在停用策略 #${id}。` : `正在启用策略 #${id}。`,
      durationMs: 0
    });
    try {
      await apiPost<void>(`/api/v1/policies/${id}/${enabled ? 'disable' : 'enable'}`);
      update(toastId, {
        variant: 'success',
        title: '已更新',
        description: enabled ? `策略 #${id} 已停用。` : `策略 #${id} 已启用。`,
        durationMs: 2600
      });
      if (subId != null) {
        await loadPolicies(subId);
      }
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Unknown error';
      setError(msg);
      update(toastId, { variant: 'error', title: '操作失败', description: msg, durationMs: 4200 });
    } finally {
      setRowBusyId(null);
    }
  }

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>自动策略（Policies）</CardTitle>
            <CardDescription>订阅创建后自动生成；新发现的 API 也会自动补齐策略。</CardDescription>
          </div>
          <Button onClick={() => void refreshAll()} disabled={loading || rowBusyId != null}>
            刷新
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />
          <Alert variant="warning" message={!loading && !error && subs.length === 0 ? '暂无订阅：请先去「订阅」页面创建一个订阅。' : null} />

          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2 md:col-span-2">
              <Label>选择订阅</Label>
              <Select value={subSelectValue} onValueChange={(v) => setSubId(v === '__none__' ? null : Number(v))} disabled={subs.length === 0}>
                <SelectTrigger>
                  <SelectValue placeholder={subs.length === 0 ? '（暂无订阅）' : '（请选择订阅）'} />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="__none__" disabled>
                    {subs.length === 0 ? '（暂无订阅）' : '（请选择订阅）'}
                  </SelectItem>
                  {subs.map((s) => (
                    <SelectItem key={s.id} value={String(s.id)}>
                      #{s.id} {s.name} ({s.serviceName}/{s.environment})
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
          </div>

          {selected ? (
            <div className="text-sm text-muted-foreground">
              范围：{selected.routePattern ?? '(ALL)'} · {selected.serviceName}/{selected.environment}
            </div>
          ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>策略模板说明</CardTitle>
            <CardDescription>每个模板都带有触发条件与调参建议，方便在答辩时快速解释策略逻辑。</CardDescription>
          </div>
          {engineStatus ? (
            <div className="text-sm text-muted-foreground text-right">
              评估间隔 {formatDelay(engineStatus.fixedDelayMs)} · 默认窗口：当前 {formatDuration(engineStatus.currentWindowSeconds)} /
              基线 {formatDuration(engineStatus.baselineWindowSeconds)} / 断流 {formatDuration(engineStatus.noTrafficWindowSeconds)}
            </div>
          ) : null}
        </CardHeader>

        <CardContent>

          {engineStatus ? (
            <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-4">
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">当前窗口（Current）</div>
                <div className="mt-2 text-lg font-semibold">{formatDuration(engineStatus.currentWindowSeconds)}</div>
                <div className="mt-2 text-sm text-muted-foreground">衡量当前异常是否发生。</div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">基线窗口（Baseline）</div>
                <div className="mt-2 text-lg font-semibold">{formatDuration(engineStatus.baselineWindowSeconds)}</div>
                <div className="mt-2 text-sm text-muted-foreground">用于对比历史“正常”水平。</div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">断流窗口（No Traffic）</div>
                <div className="mt-2 text-lg font-semibold">{formatDuration(engineStatus.noTrafficWindowSeconds)}</div>
                <div className="mt-2 text-sm text-muted-foreground">用于断流/无请求的判断。</div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">评估间隔</div>
                <div className="mt-2 text-lg font-semibold">{formatDelay(engineStatus.fixedDelayMs)}</div>
                <div className="mt-2 text-sm text-muted-foreground">引擎按固定间隔自动评估。</div>
              </div>
            </div>
          ) : null}

          <div className="grid" style={{ marginTop: 12 }}>
          {templateList.map((tpl) => (
            <div key={tpl.type} className="card cardSoft">
              <div className="cardHeader">
                <div>
                  <div className="cardTitle">{tpl.displayName}</div>
                  <div className="muted" style={{ marginTop: 4 }}>{tpl.description}</div>
                </div>
                <span className="badge">默认倍率 {tpl.defaultMultiplier}</span>
              </div>
              <div className="muted" style={{ marginTop: 8 }}>
                触发条件：{tpl.triggerCondition}
              </div>
              <div className="muted" style={{ marginTop: 6 }}>
                调参建议：{tpl.tuningTips}
              </div>
              <div className="muted" style={{ marginTop: 6 }}>
                默认参数：minSamples={tpl.defaultMinSampleCount} · cooldown={formatDuration(tpl.defaultCooldownSeconds)}
              </div>
            </div>
          ))}
          {templateList.length === 0 ? (
            <div className="card cardSoft" style={{ gridColumn: '1 / -1', textAlign: 'center' }}>
              <div className="muted">暂无模板数据，请稍后刷新。</div>
            </div>
          ) : null}
        </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>策略列表</CardTitle>
            <CardDescription>multiplier / minSamples / cooldown 会影响告警敏感度与噪声。窗口留空表示使用系统默认值。</CardDescription>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <div className="text-sm text-muted-foreground">{policies.length} 条</div>
            <Button
              onClick={() => setDensity((prev) => (prev === 'compact' ? 'comfortable' : 'compact'))}
              disabled={loading || rowBusyId != null}
              title={density === 'compact' ? '切换为舒适密度' : '切换为紧凑密度'}
            >
              {density === 'compact' ? '舒适' : '紧凑'}
            </Button>
          </div>
        </CardHeader>
        <CardContent>
          {(() => {
            const base = density === 'compact' ? 'p-2 text-sm' : 'p-4';
            const headBase = density === 'compact' ? 'h-10 px-2 text-sm' : undefined;
            const sticky = 'sticky top-0 z-10 bg-background/95 backdrop-blur';
            return (
              <>
          <div className="rounded-lg border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>ID</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>API</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>模板</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>状态</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>倍率</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>最小样本</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>冷却(秒)</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>当前窗(秒)</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>基线窗(秒)</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>断流窗(秒)</TableHead>
                  <TableHead className={`${sticky} ${headBase ?? ''}`.trim()}>操作</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
              {policies.map((p) => {
                const d = drafts[p.id];
                const rowBusy = rowBusyId === p.id;
                const tpl = templateMap[p.templateType];
                const tplTitle = tpl
                  ? `${tpl.displayName}\n${tpl.description}\n\n触发条件：${tpl.triggerCondition}\n\n调参建议：${tpl.tuningTips}\n\n默认参数：multiplier=${tpl.defaultMultiplier} minSamples=${tpl.defaultMinSampleCount} cooldown=${tpl.defaultCooldownSeconds}s`
                  : p.templateType;
                return (
                  <TableRow key={p.id}>
                    <TableCell className={base}>{p.id}</TableCell>
                    <TableCell className={`${base} muted`}>#{p.apiEndpointId}</TableCell>
                    <TableCell className={base}>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                        <span className="badge" title={tplTitle}>
                          {tpl?.displayName ?? p.templateType}
                        </span>
                        {tpl ? (
                          <div className="muted" style={{ fontSize: 12, maxWidth: 260 }}>
                            {tpl.description}
                          </div>
                        ) : null}
                      </div>
                    </TableCell>
                    <TableCell className={base}>
                      <span className={`badge ${p.enabled ? 'badgeGreen' : 'badgeOrange'}`}>
                        {p.enabled ? '启用' : '停用'}
                      </span>
                    </TableCell>
                    <TableCell className={base}>
                      <Input
                        value={d?.multiplier ?? ''}
                        onChange={(e) => updateDraft(p.id, { multiplier: e.target.value })}
                        style={{ maxWidth: 120 }}
                        disabled={loading || rowBusy}
                      />
                    </TableCell>
                    <TableCell className={base}>
                      <Input
                        value={d?.minSampleCount ?? ''}
                        onChange={(e) => updateDraft(p.id, { minSampleCount: e.target.value })}
                        style={{ maxWidth: 120 }}
                        disabled={loading || rowBusy}
                      />
                    </TableCell>
                    <TableCell className={base}>
                      <Input
                        value={d?.cooldownSeconds ?? ''}
                        onChange={(e) => updateDraft(p.id, { cooldownSeconds: e.target.value })}
                        style={{ maxWidth: 120 }}
                        disabled={loading || rowBusy}
                      />
                    </TableCell>
                    <TableCell className={base}>
                      <Input
                        value={d?.currentWindowSeconds ?? ''}
                        onChange={(e) => updateDraft(p.id, { currentWindowSeconds: e.target.value })}
                        style={{ maxWidth: 120 }}
                        placeholder="默认"
                        disabled={loading || rowBusy}
                      />
                    </TableCell>
                    <TableCell className={base}>
                      <Input
                        value={d?.baselineWindowSeconds ?? ''}
                        onChange={(e) => updateDraft(p.id, { baselineWindowSeconds: e.target.value })}
                        style={{ maxWidth: 120 }}
                        placeholder="默认"
                        disabled={loading || rowBusy}
                      />
                    </TableCell>
                    <TableCell className={base}>
                      <Input
                        value={d?.noTrafficWindowSeconds ?? ''}
                        onChange={(e) => updateDraft(p.id, { noTrafficWindowSeconds: e.target.value })}
                        style={{ maxWidth: 120 }}
                        placeholder="默认"
                        disabled={loading || rowBusy}
                      />
                    </TableCell>
                    <TableCell className={base}>
                      <div className="actions">
                        <Button
                          variant={p.enabled ? 'danger' : 'primary'}
                          onClick={() => void toggleEnabled(p.id, p.enabled)}
                          disabled={loading || rowBusy}
                        >
                          {rowBusy ? (
                            <>
                              <Spinner className="h-4 w-4" />
                              {p.enabled ? '停用中' : '启用中'}
                            </>
                          ) : (
                            <>{p.enabled ? '停用' : '启用'}</>
                          )}
                        </Button>
                        <Button
                          variant={p.enabled ? 'primary' : 'default'}
                          onClick={() => void saveTune(p.id)}
                          disabled={loading || rowBusy}
                        >
                          {rowBusy ? (
                            <>
                              <Spinner className="h-4 w-4" />
                              保存中
                            </>
                          ) : (
                            <>保存</>
                          )}
                        </Button>
                      </div>
                    </TableCell>
                  </TableRow>
                );
              })}
              </TableBody>
            </Table>
          </div>
          {loading && policies.length === 0 ? (
            <div className="mt-3 space-y-2">
              {Array.from({ length: 6 }).map((_, idx) => (
                <Skeleton key={idx} className="h-10 w-full" />
              ))}
            </div>
          ) : null}
          {!loading && policies.length === 0 ? (
            <div className="mt-3 text-sm text-muted-foreground">暂无策略：先创建订阅，并 ingest 上报一些 API。</div>
          ) : null}
              </>
            );
          })()}
        </CardContent>
      </Card>
    </main>
  );
}
