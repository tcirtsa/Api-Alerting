'use client';

import { useEffect, useMemo, useState } from 'react';
import { useRouter } from 'next/navigation';
import { apiDelete, apiGet, apiPost } from '@/lib/api';
import {
  Alert,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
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
  Textarea
} from '@/components/ui';

type Project = {
  id: number;
  name: string;
};

type Service = {
  id: number;
  projectId: number;
  name: string;
};

type Environment = {
  id: number;
  serviceId: number;
  name: string;
  baseUrl: string | null;
};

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

type ImportOpenApiResponse = {
  operations: number;
  created: number;
  skippedExisting: number;
};

type Subscription = {
  id: number;
  name: string;
  serviceName: string;
  environment: string;
  routePattern: string | null;
  matchType: string;
  enabled: boolean;
  snoozedUntil: string | null;
};

type ProbeFailure = {
  serviceName: string;
  environment: string;
  httpMethod: string;
  route: string;
  url: string;
  statusCode: number;
  latencyMs: number;
  errorMessage: string | null;
};

type ProbeRunResult = {
  startedAt: string;
  finishedAt: string;
  durationMs: number;
  environmentsTotal: number;
  environmentsProbed: number;
  endpointsTotal: number;
  endpointsProbed: number;
  endpointsSkipped: number;
  eventsStored: number;
  eventsIgnoredByGlobalRule: number;
  failuresTotal: number;
  failuresTruncated: boolean;
  failures: ProbeFailure[];
};

function formatTime(iso: string) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString();
}

export default function ProjectsPage() {
  const router = useRouter();

  const [projects, setProjects] = useState<Project[]>([]);
  const [projectId, setProjectId] = useState<number | null>(null);

  const [services, setServices] = useState<Service[]>([]);
  const [serviceId, setServiceId] = useState<number | null>(null);

  const [envs, setEnvs] = useState<Environment[]>([]);
  const [envId, setEnvId] = useState<number | null>(null);

  const [apis, setApis] = useState<ApiEndpoint[]>([]);

  const [newProjectName, setNewProjectName] = useState('');
  const [newServiceName, setNewServiceName] = useState('');
  const [newEnvName, setNewEnvName] = useState('dev');
  const [newEnvBaseUrl, setNewEnvBaseUrl] = useState('');

  const [newApiMethod, setNewApiMethod] = useState('GET');
  const [newApiRoute, setNewApiRoute] = useState('/');

  const [openapiText, setOpenapiText] = useState('');

  const [subscriptionName, setSubscriptionName] = useState('');
  const [createdSub, setCreatedSub] = useState<Subscription | null>(null);
  const [probeResult, setProbeResult] = useState<ProbeRunResult | null>(null);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const selectedProject = useMemo(() => projects.find((p) => p.id === projectId) ?? null, [projects, projectId]);
  const selectedService = useMemo(() => services.find((s) => s.id === serviceId) ?? null, [services, serviceId]);
  const selectedEnv = useMemo(() => envs.find((e) => e.id === envId) ?? null, [envs, envId]);

  const projectSelectValue = projectId != null ? String(projectId) : '__none__';
  const serviceSelectValue = serviceId != null ? String(serviceId) : '__none__';
  const envSelectValue = envId != null ? String(envId) : '__none__';

  async function loadProjects() {
    const data = await apiGet<Project[]>('/api/v1/projects');
    setProjects(data);
    if (projectId == null && data.length > 0) {
      setProjectId(data[0].id);
    }
  }

  async function probeNow(evaluate: boolean) {
    if (!selectedService || !selectedEnv) return;

    setLoading(true);
    setError(null);
    setNotice(null);

    try {
      const qs = new URLSearchParams();
      qs.set('serviceName', selectedService.name);
      qs.set('environment', selectedEnv.name);
      if (evaluate) qs.set('evaluate', 'true');

      const data = await apiPost<ProbeRunResult>(`/api/v1/synthetic-monitor/probe-now?${qs.toString()}`);
      setProbeResult(data);
      setNotice(evaluate ? '探测完成并已触发一次全量评估（evaluateAll）。' : '探测完成。');
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function deleteProject() {
    if (projectId == null) return;
    const projectName = selectedProject?.name ?? `#${projectId}`;
    const ok = window.confirm(
      `确认删除项目「${projectName}」？\n该操作会删除项目下的服务/环境/API/订阅/告警/事件记录，且不可恢复。`
    );
    if (!ok) return;

    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiDelete<void>(`/api/v1/projects/${projectId}`);
      setNotice(`项目已删除：${projectName}`);
      setProjectId(null);
      await loadProjects();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function loadServices(pid: number) {
    const data = await apiGet<Service[]>(`/api/v1/services?projectId=${pid}`);
    setServices(data);
    setServiceId(data.length > 0 ? data[0].id : null);
  }

  async function loadEnvs(sid: number) {
    const data = await apiGet<Environment[]>(`/api/v1/environments?serviceId=${sid}`);
    setEnvs(data);
    setEnvId(data.length > 0 ? data[0].id : null);
  }

  async function loadApis(eid: number) {
    const data = await apiGet<ApiEndpoint[]>(`/api/v1/environments/${eid}/apis?includeIgnored=true`);
    setApis(data);
  }

  useEffect(() => {
    setLoading(true);
    setError(null);
    void loadProjects()
      .catch((e) => setError(e instanceof Error ? e.message : 'Unknown error'))
      .finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    setServices([]);
    setServiceId(null);
    setEnvs([]);
    setEnvId(null);
    setApis([]);
    setCreatedSub(null);
    setProbeResult(null);

    if (projectId == null) return;
    setLoading(true);
    setError(null);
    void loadServices(projectId)
      .catch((e) => setError(e instanceof Error ? e.message : 'Unknown error'))
      .finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [projectId]);

  useEffect(() => {
    setEnvs([]);
    setEnvId(null);
    setApis([]);
    setCreatedSub(null);
    setProbeResult(null);

    if (serviceId == null) return;
    setLoading(true);
    setError(null);
    void loadEnvs(serviceId)
      .catch((e) => setError(e instanceof Error ? e.message : 'Unknown error'))
      .finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [serviceId]);

  useEffect(() => {
    setApis([]);
    setCreatedSub(null);
    setProbeResult(null);

    if (envId == null) return;
    setLoading(true);
    setError(null);
    void loadApis(envId)
      .catch((e) => setError(e instanceof Error ? e.message : 'Unknown error'))
      .finally(() => setLoading(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [envId]);

  async function createProject() {
    if (!newProjectName.trim()) return;
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      const created = await apiPost<Project>('/api/v1/projects', { name: newProjectName.trim() });
      setNewProjectName('');
      await loadProjects();
      setProjectId(created.id);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function createService() {
    if (projectId == null) return;
    if (!newServiceName.trim()) return;
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      const created = await apiPost<Service>('/api/v1/services', { projectId, name: newServiceName.trim() });
      setNewServiceName('');
      await loadServices(projectId);
      setServiceId(created.id);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function createEnvironment() {
    if (serviceId == null) return;
    if (!newEnvName.trim()) return;
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      const created = await apiPost<Environment>('/api/v1/environments', {
        serviceId,
        name: newEnvName.trim(),
        baseUrl: newEnvBaseUrl.trim() || null
      });
      setNewEnvBaseUrl('');
      await loadEnvs(serviceId);
      setEnvId(created.id);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function addApi() {
    if (envId == null) return;
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiPost<ApiEndpoint>(`/api/v1/environments/${envId}/apis`, {
        httpMethod: newApiMethod,
        route: newApiRoute
      });
      await loadApis(envId);
      setNotice('已添加 1 个 API。');
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function importOpenApi() {
    if (envId == null) return;
    if (!openapiText.trim()) return;

    setLoading(true);
    setError(null);
    setNotice(null);

    try {
      const parsed = JSON.parse(openapiText);
      const resp = await apiPost<ImportOpenApiResponse>(`/api/v1/environments/${envId}/apis/import-openapi`, parsed);
      await loadApis(envId);
      setNotice(`导入完成：发现 ${resp.operations} 个接口；新增 ${resp.created}；已存在跳过 ${resp.skippedExisting}。`);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function createDefaultSubscription() {
    if (!selectedService || !selectedEnv) return;

    setLoading(true);
    setError(null);
    setNotice(null);

    try {
      const subs = await apiGet<Subscription[]>('/api/v1/monitor-subscriptions');
      const found = subs.find(
        (s) =>
          s.serviceName === selectedService.name &&
          s.environment === selectedEnv.name &&
          (s.routePattern == null || s.routePattern === '') &&
          s.matchType === 'PREFIX'
      );

      if (found) {
        setCreatedSub(found);
        setNotice(`已存在订阅 #${found.id}（${found.name}）。`);
        return;
      }

      const finalName = subscriptionName.trim() || `${selectedService.name}-${selectedEnv.name}`;
      const created = await apiPost<Subscription>('/api/v1/monitor-subscriptions', {
        name: finalName,
        serviceName: selectedService.name,
        environment: selectedEnv.name,
        routePattern: null,
        matchType: 'PREFIX'
      });

      setCreatedSub(created);
      setNotice(`已创建订阅 #${created.id}，并生成默认策略。`);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>项目配置（向导）</CardTitle>
            <CardDescription>先建立“项目→服务→环境→API 清单”，再一键生成订阅与默认策略。</CardDescription>
          </div>
          <Button onClick={() => void loadProjects()} disabled={loading}>
            刷新
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />
        </CardContent>
      </Card>

      <div className="space-y-4">
        <Card>
          <CardHeader>
            <CardTitle>1）项目</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 md:grid-cols-2">
              <div className="space-y-2">
                <Label>选择项目</Label>
                <div className="flex flex-wrap gap-2">
                  <Select value={projectSelectValue} onValueChange={(v) => setProjectId(v === '__none__' ? null : Number(v))}>
                    <SelectTrigger>
                      <SelectValue placeholder="（未选择）" />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value="__none__">（未选择）</SelectItem>
                      {projects.map((p) => (
                        <SelectItem key={p.id} value={String(p.id)}>
                          {p.name}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Button variant="danger" onClick={() => void deleteProject()} disabled={loading || !projectId}>
                    删除项目
                  </Button>
                </div>
              </div>

              <div className="space-y-2">
                <Label>新建项目</Label>
                <div className="flex flex-wrap gap-2">
                  <Input value={newProjectName} onChange={(e) => setNewProjectName(e.target.value)} placeholder="例如：毕业设计" />
                  <Button variant="primary" onClick={() => void createProject()} disabled={loading}>
                    创建
                  </Button>
                </div>
              </div>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>2）服务（serviceName）</CardTitle>
            <CardDescription>这里的服务名会直接用于 ingest 的 serviceName。</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 md:grid-cols-2">
              <div className="space-y-2">
                <Label>选择服务</Label>
                <Select value={serviceSelectValue} onValueChange={(v) => setServiceId(v === '__none__' ? null : Number(v))} disabled={!projectId}>
                  <SelectTrigger>
                    <SelectValue placeholder="（未选择）" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="__none__">（未选择）</SelectItem>
                    {services.map((s) => (
                      <SelectItem key={s.id} value={String(s.id)}>
                        {s.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <div className="space-y-2">
                <Label>新建服务</Label>
                <div className="flex flex-wrap gap-2">
                  <Input value={newServiceName} onChange={(e) => setNewServiceName(e.target.value)} placeholder="例如：demo-service" />
                  <Button variant="primary" onClick={() => void createService()} disabled={loading || !projectId}>
                    创建
                  </Button>
                </div>
              </div>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>3）环境（environment）</CardTitle>
            <CardDescription>环境名会直接用于 ingest 的 environment；baseUrl 为后续“主动探测/合成监控”预留。</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 md:grid-cols-2">
              <div className="space-y-2">
                <Label>选择环境</Label>
                <Select value={envSelectValue} onValueChange={(v) => setEnvId(v === '__none__' ? null : Number(v))} disabled={!serviceId}>
                  <SelectTrigger>
                    <SelectValue placeholder="（未选择）" />
                  </SelectTrigger>
                  <SelectContent>
                    <SelectItem value="__none__">（未选择）</SelectItem>
                    {envs.map((e) => (
                      <SelectItem key={e.id} value={String(e.id)}>
                        {e.name}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
                {selectedEnv?.baseUrl ? <div className="text-sm text-muted-foreground">baseUrl: {selectedEnv.baseUrl}</div> : null}
              </div>

              <div className="space-y-2">
                <Label>新建环境</Label>
                <div className="flex flex-wrap gap-2">
                  <Input value={newEnvName} onChange={(e) => setNewEnvName(e.target.value)} placeholder="例如：dev" />
                  <Input value={newEnvBaseUrl} onChange={(e) => setNewEnvBaseUrl(e.target.value)} placeholder="baseUrl（可选）" />
                  <Button variant="primary" onClick={() => void createEnvironment()} disabled={loading || !serviceId}>
                    创建
                  </Button>
                </div>
              </div>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>4）API 清单</CardTitle>
            <CardDescription>支持手工录入或导入 OpenAPI JSON。导入/录入后，将自动为已启用的订阅补齐默认策略。</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 md:grid-cols-2">
              <div className="space-y-2">
                <Label>手工添加 API</Label>
                <div className="flex flex-wrap gap-2">
                  <Select value={newApiMethod} onValueChange={setNewApiMethod} disabled={!envId}>
                    <SelectTrigger className="max-w-[120px]">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {['GET', 'POST', 'PUT', 'DELETE', 'PATCH'].map((m) => (
                        <SelectItem key={m} value={m}>
                          {m}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <Input value={newApiRoute} onChange={(e) => setNewApiRoute(e.target.value)} placeholder="例如：/api/users" disabled={!envId} />
                  <Button variant="primary" onClick={() => void addApi()} disabled={loading || !envId}>
                    添加
                  </Button>
                </div>
              </div>

              <div className="space-y-2">
                <Label>导入 OpenAPI（粘贴 JSON）</Label>
                <Textarea value={openapiText} onChange={(e) => setOpenapiText(e.target.value)} placeholder="粘贴 OpenAPI/Swagger JSON（包含 paths）" rows={6} disabled={!envId} />
                <div className="flex flex-wrap gap-2">
                  <Button variant="primary" onClick={() => void importOpenApi()} disabled={loading || !envId}>
                    导入
                  </Button>
                </div>
              </div>
            </div>

            <div className="rounded-lg border">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>ID</TableHead>
                    <TableHead>方法</TableHead>
                    <TableHead>路由</TableHead>
                    <TableHead>环境</TableHead>
                    <TableHead>采样数</TableHead>
                    <TableHead>最近出现</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {apis.map((a) => (
                    <TableRow key={a.id}>
                      <TableCell>{a.id}</TableCell>
                      <TableCell>
                        <span className="badge">{a.httpMethod}</span>
                      </TableCell>
                      <TableCell style={{ maxWidth: 420 }}>
                        <div style={{ fontWeight: 700 }}>{a.route}</div>
                      </TableCell>
                      <TableCell>{a.environment}</TableCell>
                      <TableCell>{a.sampleCount}</TableCell>
                      <TableCell className="muted">{formatTime(a.lastSeenAt)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
            {loading && apis.length === 0 ? <div className="text-sm text-muted-foreground">加载中...</div> : null}
            {!loading && apis.length === 0 ? <div className="text-sm text-muted-foreground">暂无 API：先 ingest 上报或导入 OpenAPI。</div> : null}

            <div className="space-y-2">
              <div className="font-semibold">5）一键生成订阅与策略</div>
              <div className="text-sm text-muted-foreground">订阅将匹配该环境下全部接口（routePattern 为空），并自动生成默认策略（可在“策略”页面调整）。</div>
            </div>

            <div className="grid gap-4 md:grid-cols-2">
              <div className="space-y-2">
                <Label>订阅名（可选）</Label>
                <Input
                  value={subscriptionName}
                  onChange={(e) => setSubscriptionName(e.target.value)}
                  placeholder={selectedService && selectedEnv ? `${selectedService.name}-${selectedEnv.name}` : '例如：默认订阅'}
                  disabled={!envId}
                />
              </div>
              <div className="space-y-2">
                <Label>下一步</Label>
                <div className="flex flex-wrap gap-2">
                  <Button variant="primary" onClick={() => void createDefaultSubscription()} disabled={loading || !selectedService || !selectedEnv}>
                    一键创建订阅
                  </Button>
                  <Button
                    onClick={() => {
                      if (!selectedService || !selectedEnv) return;
                      const qs = new URLSearchParams();
                      const finalName = subscriptionName.trim() || `${selectedService.name}-${selectedEnv.name}`;
                      qs.set('serviceName', selectedService.name);
                      qs.set('environment', selectedEnv.name);
                      qs.set('name', finalName);
                      qs.set('matchType', 'PREFIX');
                      qs.set('routePattern', '');
                      router.push(`/subscriptions?${qs.toString()}`);
                    }}
                    disabled={loading || !selectedService || !selectedEnv}
                  >
                    去订阅页（已填好）
                  </Button>
                </div>
              </div>
            </div>

            {createdSub ? (
              <div className="actions" style={{ marginTop: 10 }}>
                <span className="muted">
                  订阅：#{createdSub.id} {createdSub.name}
                </span>
                <Button onClick={() => router.push(`/policies?subscriptionId=${createdSub.id}`)} disabled={loading}>
                  去策略调参
                </Button>
                <Button onClick={() => router.push('/alerts')} disabled={loading}>
                  去看告警
                </Button>
              </div>
            ) : null}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>6）一键探测与评估（可选）</CardTitle>
            <CardDescription>合成探测会使用 Environment.baseUrl 对该环境的 API 做 GET/HEAD 探测，并将结果写入 ingest；可选择探测后立即触发一次告警评估。</CardDescription>
          </CardHeader>
          <CardContent className="space-y-3">

          {!selectedEnv?.baseUrl ? (
            <div className="muted" style={{ marginTop: 8 }}>
              当前环境未设置 baseUrl：合成探测会跳过。你可以回到「3）环境」填写 baseUrl。
            </div>
          ) : null}

          <div className="flex flex-wrap gap-2">
            <Button variant="primary" onClick={() => void probeNow(true)} disabled={loading || !selectedService || !selectedEnv}>
              探测并评估
            </Button>
            <Button onClick={() => void probeNow(false)} disabled={loading || !selectedService || !selectedEnv}>
              只探测
            </Button>
            <Button
              onClick={() => {
                if (!selectedService || !selectedEnv) return;
                const qs = new URLSearchParams();
                qs.set('serviceName', selectedService.name);
                qs.set('environment', selectedEnv.name);
                router.push(`/synthetic-monitor?${qs.toString()}`);
              }}
              disabled={loading || !selectedService || !selectedEnv}
            >
              去合成探测页（已填好）
            </Button>
          </div>

          {probeResult ? (
            <div style={{ marginTop: 10 }}>
              <div className="muted" style={{ lineHeight: 1.6 }}>
                Started: {formatTime(probeResult.startedAt)} · Finished: {formatTime(probeResult.finishedAt)} · Duration: {probeResult.durationMs}ms
              </div>
              <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-4" style={{ marginTop: 10 }}>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">Environments</div>
                  <div className="mt-2 font-semibold">
                    {probeResult.environmentsProbed} / {probeResult.environmentsTotal}
                  </div>
                </div>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">Endpoints</div>
                  <div className="mt-2 font-semibold">
                    {probeResult.endpointsProbed} probed · {probeResult.endpointsSkipped} skipped · {probeResult.endpointsTotal} total
                  </div>
                </div>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">Ingest Stored</div>
                  <div className="mt-2 font-semibold">{probeResult.eventsStored}</div>
                </div>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">Failures</div>
                  <div className="mt-2 font-semibold">
                    {probeResult.failuresTotal}
                    {probeResult.failuresTruncated ? ` (showing ${probeResult.failures.length})` : ''}
                  </div>
                </div>
              </div>
              <div className="actions" style={{ marginTop: 10 }}>
                <Button onClick={() => router.push('/alerts')} disabled={loading}>
                  去看告警
                </Button>
              </div>
            </div>
          ) : null}
          </CardContent>
        </Card>

        {selectedProject || selectedService || selectedEnv ? (
          <div className="muted" style={{ marginTop: 8 }}>
            当前选择：{selectedProject ? `项目=${selectedProject.name}` : '项目=未选'} · {selectedService ? `服务=${selectedService.name}` : '服务=未选'} ·{' '}
            {selectedEnv ? `环境=${selectedEnv.name}` : '环境=未选'}
          </div>
        ) : null}
      </div>
    </main>
  );
}
