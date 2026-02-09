'use client';

import { useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { apiDelete, apiGet, apiPost, apiPut } from '@/lib/api';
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

type MatchType = 'PREFIX' | 'REGEX';

type Subscription = {
  id: number;
  name: string;
  serviceName: string;
  environment: string;
  routePattern: string | null;
  matchType: MatchType;
  enabled: boolean;
  snoozedUntil: string | null;
};

type PreviewResponse = {
  matchedApiCount: number;
  matchedApis: Array<{
    id: number;
    serviceName: string;
    environment: string;
    httpMethod: string;
    route: string;
    ignored: boolean;
    sampleCount: number;
    lastSeenAt: string;
  }>;
  recommendedPolicyTemplates: string[];
};

function formatTime(iso: string) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString();
}

function isSnoozed(snoozedUntil: string | null | undefined) {
  if (!snoozedUntil) return false;
  const d = new Date(snoozedUntil);
  if (Number.isNaN(d.getTime())) return false;
  return d.getTime() > Date.now();
}

export default function SubscriptionsPage() {
  const params = useSearchParams();

  const [subs, setSubs] = useState<Subscription[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [templateMap, setTemplateMap] = useState<Record<string, PolicyTemplate>>({});

  const [name, setName] = useState('');
  const [serviceName, setServiceName] = useState('demo-service');
  const [environment, setEnvironment] = useState('dev');
  const [routePattern, setRoutePattern] = useState('/api');
  const [matchType, setMatchType] = useState<MatchType>('PREFIX');

  const matchTypeSelectValue = matchType;

  const [preview, setPreview] = useState<PreviewResponse | null>(null);
  const [previewKey, setPreviewKey] = useState<string | null>(null);

  const currentPreviewKey = useMemo(() => {
    return [serviceName, environment, matchType, routePattern || ''].join('||');
  }, [serviceName, environment, matchType, routePattern]);

  const previewValid = preview != null && previewKey === currentPreviewKey;

  const canSubmit = useMemo(() => {
    return name.trim().length > 0 && serviceName.trim().length > 0 && environment.trim().length > 0;
  }, [name, serviceName, environment]);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiGet<Subscription[]>('/api/v1/monitor-subscriptions');
      setSubs(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function deleteSubscription(id: number) {
    const sub = subs.find((s) => s.id === id);
    const name = sub ? `${sub.name} (#${sub.id})` : `#${id}`;
    const ok = window.confirm(`确认删除订阅「${name}」？\n将同步删除该订阅的策略与历史告警，且不可恢复。`);
    if (!ok) return;

    setLoading(true);
    setError(null);
    try {
      await apiDelete<void>(`/api/v1/monitor-subscriptions/${id}`);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, []);

  useEffect(() => {
    const nextName = params.get('name');
    const nextServiceName = params.get('serviceName');
    const nextEnvironment = params.get('environment');
    const nextRoutePattern = params.get('routePattern');
    const nextMatchType = params.get('matchType');

    if (nextName != null && nextName.trim() !== '') {
      setName(nextName);
    }
    if (nextServiceName != null && nextServiceName.trim() !== '') {
      setServiceName(nextServiceName);
    }
    if (nextEnvironment != null && nextEnvironment.trim() !== '') {
      setEnvironment(nextEnvironment);
    }
    if (nextRoutePattern != null) {
      setRoutePattern(nextRoutePattern);
    }
    if (nextMatchType === 'PREFIX' || nextMatchType === 'REGEX') {
      setMatchType(nextMatchType);
    }
  }, [params]);

  useEffect(() => {
    fetchPolicyTemplates()
      .then((data) => setTemplateMap(toPolicyTemplateMap(data)))
      .catch(() => {
        setTemplateMap({});
      });
  }, []);

  async function doPreview() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiPost<PreviewResponse>('/api/v1/monitor-subscriptions/preview', {
        serviceName,
        environment,
        routePattern: routePattern || null,
        matchType
      });
      setPreview(data);
      setPreviewKey(currentPreviewKey);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function doCreate() {
    if (!previewValid) {
      setError('请先预览当前订阅范围，再确认创建。');
      return;
    }
    setLoading(true);
    setError(null);
    try {
      await apiPost<Subscription>('/api/v1/monitor-subscriptions', {
        name,
        serviceName,
        environment,
        routePattern: routePattern || null,
        matchType
      });
      setName('');
      setPreview(null);
      setPreviewKey(null);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function toggle(id: number, enabled: boolean) {
    setLoading(true);
    setError(null);
    try {
      await apiPost<void>(`/api/v1/monitor-subscriptions/${id}/${enabled ? 'disable' : 'enable'}`);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function snooze(id: number) {
    const raw = window.prompt('静默分钟数（1-10080）', '60');
    if (raw == null) return;
    const minutes = Number(raw);
    if (Number.isNaN(minutes) || minutes < 1 || minutes > 10080) {
      setError('分钟数不合法：请输入 1-10080 的数字。');
      return;
    }

    setLoading(true);
    setError(null);
    try {
      await apiPost<void>(`/api/v1/monitor-subscriptions/${id}/snooze`, { minutes });
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function unsnooze(id: number) {
    setLoading(true);
    setError(null);
    try {
      await apiPost<void>(`/api/v1/monitor-subscriptions/${id}/unsnooze`);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function quickRename(id: number) {
    const newName = window.prompt('新名称', subs.find((s) => s.id === id)?.name ?? '');
    if (!newName) return;

    const sub = subs.find((s) => s.id === id);
    if (!sub) return;

    setLoading(true);
    setError(null);
    try {
      await apiPut<Subscription>(`/api/v1/monitor-subscriptions/${id}`, {
        name: newName,
        routePattern: sub.routePattern,
        matchType: sub.matchType
      });
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader>
          <CardTitle>新增监控订阅（先预览再确认）</CardTitle>
          <CardDescription>这就是“默认无需手写规则”的入口：订阅范围确定后自动生成策略。</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />

          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2">
              <Label>订阅名称</Label>
              <Input value={name} onChange={(e) => setName(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>服务名（serviceName）</Label>
              <Input
                value={serviceName}
                onChange={(e) => {
                  setServiceName(e.target.value);
                  setPreview(null);
                  setPreviewKey(null);
                }}
              />
            </div>
            <div className="space-y-2">
              <Label>环境（environment）</Label>
              <Input
                value={environment}
                onChange={(e) => {
                  setEnvironment(e.target.value);
                  setPreview(null);
                  setPreviewKey(null);
                }}
              />
            </div>
            <div className="space-y-2">
              <Label>匹配类型</Label>
              <Select
                value={matchTypeSelectValue}
                onValueChange={(v) => {
                  setMatchType(v as MatchType);
                  setPreview(null);
                  setPreviewKey(null);
                }}
              >
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="PREFIX">PREFIX</SelectItem>
                  <SelectItem value="REGEX">REGEX</SelectItem>
                </SelectContent>
              </Select>
            </div>
            <div className="space-y-2 md:col-span-2">
              <Label>路由匹配（可空）</Label>
              <Input
                value={routePattern}
                onChange={(e) => {
                  setRoutePattern(e.target.value);
                  setPreview(null);
                  setPreviewKey(null);
                }}
              />
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            <Button onClick={() => void doPreview()} disabled={loading || !serviceName || !environment}>
              预览
            </Button>
            <Button variant="primary" onClick={() => void doCreate()} disabled={loading || !canSubmit || !previewValid}>
              确认创建
            </Button>
            {preview ? (
              <Button
                onClick={() => {
                  setPreview(null);
                  setPreviewKey(null);
                }}
                disabled={loading}
              >
                清空预览
              </Button>
            ) : null}
          </div>

          {!previewValid ? (
            <div className="text-sm text-muted-foreground">
              修改了 service/env/route 后需要重新预览，才能确认创建。
            </div>
          ) : null}

          {preview ? (
            <div className="space-y-3">
              <div className="text-sm text-muted-foreground">匹配到 API 数：{preview.matchedApiCount}</div>
              <div className="flex flex-wrap gap-2">
                {preview.recommendedPolicyTemplates.map((t) => {
                  const tpl = templateMap[t];
                  const tplTitle = tpl
                    ? `${tpl.displayName}\n${tpl.description}\n\n触发条件：${tpl.triggerCondition}\n\n调参建议：${tpl.tuningTips}\n\n默认参数：multiplier=${tpl.defaultMultiplier} minSamples=${tpl.defaultMinSampleCount} cooldown=${tpl.defaultCooldownSeconds}s`
                    : t;

                  return (
                    <span key={t} className="badge" title={tplTitle}>
                      {tpl?.displayName ?? t}
                    </span>
                  );
                })}
                {preview.recommendedPolicyTemplates.length === 0 ? (
                  <span className="text-sm text-muted-foreground">无推荐模板</span>
                ) : null}
              </div>

              <div className="rounded-lg border" style={{ maxHeight: 260, overflow: 'auto' }}>
                <Table>
                  <TableHeader>
                    <TableRow>
                      <TableHead>方法</TableHead>
                      <TableHead>路由</TableHead>
                      <TableHead>状态</TableHead>
                      <TableHead>采样数</TableHead>
                      <TableHead>最近出现</TableHead>
                    </TableRow>
                  </TableHeader>
                  <TableBody>
                    {preview.matchedApis.map((a) => (
                      <TableRow key={a.id}>
                        <TableCell>{a.httpMethod}</TableCell>
                        <TableCell>{a.route}</TableCell>
                        <TableCell>
                          <span className={`badge ${a.ignored ? 'badgeOrange' : 'badgeGreen'}`}>
                            {a.ignored ? '已忽略' : '生效中'}
                          </span>
                        </TableCell>
                        <TableCell>{a.sampleCount}</TableCell>
                        <TableCell className="muted">{formatTime(a.lastSeenAt)}</TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>
              {loading && preview.matchedApis.length === 0 ? <div className="text-sm text-muted-foreground">加载中...</div> : null}
              {!loading && preview.matchedApis.length === 0 ? (
                <div className="text-sm text-muted-foreground">没匹配到 API：先 ingest 上报，或调整 routePattern。</div>
              ) : null}
            </div>
          ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>订阅列表</CardTitle>
            <CardDescription>每个订阅会自动生成默认策略，去 /policies 查看与调参。</CardDescription>
          </div>
          <Button onClick={() => void load()} disabled={loading}>
            刷新
          </Button>
        </CardHeader>
        <CardContent>
          <div className="rounded-lg border">
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead>ID</TableHead>
                  <TableHead>名称</TableHead>
                  <TableHead>服务</TableHead>
                  <TableHead>环境</TableHead>
                  <TableHead>路由匹配</TableHead>
                  <TableHead>状态</TableHead>
                  <TableHead>静默</TableHead>
                  <TableHead>操作</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {subs.map((s) => (
                  <TableRow key={s.id}>
                    <TableCell>{s.id}</TableCell>
                    <TableCell>{s.name}</TableCell>
                    <TableCell>{s.serviceName}</TableCell>
                    <TableCell>{s.environment}</TableCell>
                    <TableCell>{s.routePattern ?? '（全部）'}</TableCell>
                    <TableCell>
                      <span className={`badge ${s.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{s.enabled ? '启用' : '停用'}</span>
                    </TableCell>
                    <TableCell>
                      {s.enabled && isSnoozed(s.snoozedUntil) ? (
                        <span className="muted" title={s.snoozedUntil ?? ''}>
                          <span className="badge badgeOrange">静默中</span>
                          <span style={{ marginLeft: 8 }}>{formatTime(s.snoozedUntil as string)}</span>
                        </span>
                      ) : (
                        <span className="muted">-</span>
                      )}
                    </TableCell>
                    <TableCell>
                      <div className="flex flex-wrap gap-2">
                        <a className="btn" href={`/policies?subscriptionId=${s.id}`}>
                          策略
                        </a>
                        {s.enabled ? (
                          isSnoozed(s.snoozedUntil) ? (
                            <Button onClick={() => void unsnooze(s.id)} disabled={loading}>
                              取消静默
                            </Button>
                          ) : (
                            <Button onClick={() => void snooze(s.id)} disabled={loading}>
                              静默
                            </Button>
                          )
                        ) : null}
                        <Button variant={s.enabled ? 'danger' : 'primary'} onClick={() => void toggle(s.id, s.enabled)} disabled={loading}>
                          {s.enabled ? '停用' : '启用'}
                        </Button>
                        <Button onClick={() => void quickRename(s.id)} disabled={loading}>
                          重命名
                        </Button>
                        <Button variant="danger" onClick={() => void deleteSubscription(s.id)} disabled={loading}>
                          删除
                        </Button>
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
          {loading && subs.length === 0 ? <div className="mt-3 text-sm text-muted-foreground">加载中...</div> : null}
          {!loading && subs.length === 0 ? <div className="mt-3 text-sm text-muted-foreground">暂无订阅：先创建一个。</div> : null}
        </CardContent>
      </Card>
    </main>
  );
}
