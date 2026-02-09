'use client';

import { useEffect, useMemo, useState } from 'react';
import { apiGet, apiPost } from '@/lib/api';
import {
  Alert,
  Button,
  Checkbox,
  Input,
  Label,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Table,
  TableBody,
  TableCell,
  TableHeader,
  TableHead,
  TableRow,
  Textarea
} from '@/components/ui';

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
  requestHeaders?: Record<string, string>;
  requestBodyPreview?: string | null;
  allowedMethods?: string[];
  bodyMethods?: string[];
  skipParameterizedRoutes?: boolean;
  parameterSampleValue?: string | null;
  avgLatencyMs: number | null;
  failuresTotal: number;
  failuresTruncated: boolean;
  failures: ProbeFailure[];
};

type SyntheticMonitorStatus = {
  now: string;
  enabled: boolean;
  fixedDelayMs: number;
  timeoutMs: number;
  allowedMethods: string[];
  bodyMethods: string[];
  skipParameterizedRoutes: boolean;
  maxConcurrency: number;
  minIntervalMs: number;
  parameterSampleValue: string;
  maxFailuresToReturn: number;
  maxErrorMessageLength: number;
  userAgent: string;
};

type ProbeRequestConfig = {
  headers?: Record<string, string>;
  body?: string;
  allowedMethods?: string[];
  bodyMethods?: string[];
  skipParameterizedRoutes?: boolean;
  parameterSampleValue?: string;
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

function formatMs(ms: number) {
  if (!Number.isFinite(ms)) return String(ms);
  if (ms < 1000) return `${ms}ms`;
  const s = ms / 1000;
  if (s < 60) return `${s.toFixed(0)}s`;
  const m = s / 60;
  if (m < 60) return `${m.toFixed(0)}m`;
  const h = m / 60;
  return `${h.toFixed(1)}h`;
}

function parseMethodList(input: string) {
  const parts = input
    .split(/[\s,]+/)
    .map((item) => item.trim())
    .filter((item) => item.length > 0)
    .map((item) => item.toUpperCase());
  return parts.length > 0 ? Array.from(new Set(parts)) : undefined;
}

function tryParseJsonHeaders(input: string): Record<string, string> | null {
  try {
    const parsed = JSON.parse(input) as Record<string, unknown>;
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return null;
    }
    const normalized: Record<string, string> = {};
    for (const [key, value] of Object.entries(parsed)) {
      if (!key || value == null) continue;
      normalized[key] = typeof value === 'string' ? value : JSON.stringify(value);
    }
    return normalized;
  } catch {
    return null;
  }
}

function parseHeadersInput(input: string) {
  const trimmed = input.trim();
  if (!trimmed) return undefined;

  const jsonHeaders = tryParseJsonHeaders(trimmed);
  if (jsonHeaders) {
    return Object.keys(jsonHeaders).length > 0 ? jsonHeaders : undefined;
  }
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    throw new Error('Headers JSON 无法解析，请检查格式。');
  }

  const lines = trimmed.split(/\r?\n/);
  const headers: Record<string, string> = {};
  for (const line of lines) {
    const clean = line.trim();
    if (!clean) continue;
    const idx = clean.indexOf(':');
    if (idx <= 0) {
      throw new Error('Headers 格式错误：请使用 JSON 或 Key: Value 多行格式。');
    }
    const key = clean.slice(0, idx).trim();
    const value = clean.slice(idx + 1).trim();
    if (!key) {
      throw new Error('Headers 格式错误：Header 名称不能为空。');
    }
    headers[key] = value;
  }
  return Object.keys(headers).length > 0 ? headers : undefined;
}

export default function SyntheticMonitorPage() {
  const [serviceName, setServiceName] = useState('');
  const [environment, setEnvironment] = useState('');
  const [evaluate, setEvaluate] = useState(false);
  const [allowedMethodsInput, setAllowedMethodsInput] = useState('');
  const [bodyMethodsInput, setBodyMethodsInput] = useState('');
  const [headersInput, setHeadersInput] = useState('');
  const [bodyInput, setBodyInput] = useState('');
  const [paramOverrideEnabled, setParamOverrideEnabled] = useState(false);
  const [skipParameterizedRoutes, setSkipParameterizedRoutes] = useState(true);
  const [parameterSampleValueInput, setParameterSampleValueInput] = useState('');

  useEffect(() => {
    try {
      const qs = new URLSearchParams(window.location.search);
      const initialServiceName = qs.get('serviceName');
      const initialEnvironment = qs.get('environment');
      const initialEvaluate = qs.get('evaluate');

      if (initialServiceName != null && initialServiceName.trim() !== '') {
        setServiceName(initialServiceName);
      }
      if (initialEnvironment != null && initialEnvironment.trim() !== '') {
        setEnvironment(initialEnvironment);
      }
      if (initialEvaluate === 'true') {
        setEvaluate(true);
      }
    } catch {
      return;
    }
  }, []);

  const [status, setStatus] = useState<SyntheticMonitorStatus | null>(null);

  useEffect(() => {
    apiGet<SyntheticMonitorStatus>('/api/v1/synthetic-monitor/status')
      .then((data) => setStatus(data))
      .catch(() => setStatus(null));
  }, []);

  useEffect(() => {
    if (!status || paramOverrideEnabled) return;
    setSkipParameterizedRoutes(status.skipParameterizedRoutes);
    setParameterSampleValueInput(status.parameterSampleValue ?? '');
  }, [status, paramOverrideEnabled]);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [result, setResult] = useState<ProbeRunResult | null>(null);

  const queryString = useMemo(() => {
    const qs = new URLSearchParams();
    if (serviceName.trim().length > 0) qs.set('serviceName', serviceName.trim());
    if (environment.trim().length > 0) qs.set('environment', environment.trim());
    if (evaluate) qs.set('evaluate', 'true');
    const s = qs.toString();
    return s ? `?${s}` : '';
  }, [serviceName, environment, evaluate]);

  function buildRequestConfig(): ProbeRequestConfig | undefined {
    const allowedMethods = parseMethodList(allowedMethodsInput);
    const bodyMethods = parseMethodList(bodyMethodsInput);
    const headers = parseHeadersInput(headersInput);
    const body = bodyInput.trim().length > 0 ? bodyInput : undefined;
    const skipOverride = paramOverrideEnabled ? skipParameterizedRoutes : undefined;
    const sampleOverride = paramOverrideEnabled && parameterSampleValueInput.trim().length > 0 ? parameterSampleValueInput.trim() : undefined;

    if (!allowedMethods && !bodyMethods && !headers && body === undefined && skipOverride === undefined && sampleOverride === undefined) {
      return undefined;
    }

    return {
      allowedMethods,
      bodyMethods,
      headers,
      body,
      skipParameterizedRoutes: skipOverride,
      parameterSampleValue: sampleOverride
    };
  }

  async function probeNow() {
    setLoading(true);
    setError(null);
    setNotice(null);

    try {
      const requestConfig = buildRequestConfig();
      const data = await apiPost<ProbeRunResult>(`/api/v1/synthetic-monitor/probe-now${queryString}`, requestConfig);
      setResult(data);
      setNotice(evaluate ? '探测完成并已触发一次全量评估（evaluateAll）。' : '探测完成。');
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
            <CardTitle>合成探测（Synthetic Monitor）</CardTitle>
            <CardDescription>
              手动触发一次探测：对已发现的 API 做默认 GET/HEAD 探测（可覆盖方法/Headers/Body），并将结果写入 ingest 以触发既有告警/通知链路。
            </CardDescription>
          </div>
          <Button variant="primary" onClick={() => void probeNow()} disabled={loading}>
            立即探测
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          {status ? (
            <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-4">
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">运行状态</div>
                <div className="mt-2">
                  <span className={`badge ${status.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{status.enabled ? '启用' : '关闭'}</span>
                </div>
                <div className="mt-2 text-sm text-muted-foreground">
                  间隔 {formatMs(status.fixedDelayMs)} · 超时 {formatMs(status.timeoutMs)}
                </div>
                <div className="mt-2 text-sm text-muted-foreground">
                  并发 {status.maxConcurrency} · 最小间隔 {formatMs(status.minIntervalMs)}
                </div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">默认方法</div>
                <div className="mt-2 font-semibold">
                  {status.allowedMethods.length > 0 ? status.allowedMethods.join(', ') : '-'}
                </div>
                <div className="mt-2 text-sm text-muted-foreground">
                  Body 方法：{status.bodyMethods.length > 0 ? status.bodyMethods.join(', ') : '-'}
                </div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">参数化路由</div>
                <div className="mt-2 font-semibold">{status.skipParameterizedRoutes ? '默认跳过' : '默认允许'}</div>
                <div className="mt-2 text-sm text-muted-foreground">样本值：{status.parameterSampleValue}</div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">失败返回上限</div>
                <div className="mt-2 font-semibold">最多 {status.maxFailuresToReturn} 条</div>
                <div className="mt-2 text-sm text-muted-foreground">错误最长 {status.maxErrorMessageLength} 字符</div>
              </div>
            </div>
          ) : null}

          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />

          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2">
              <Label>服务名（可选）</Label>
              <Input value={serviceName} onChange={(e) => setServiceName(e.target.value)} placeholder="例如：demo-service" />
            </div>
            <div className="space-y-2">
              <Label>环境（可选）</Label>
              <Input value={environment} onChange={(e) => setEnvironment(e.target.value)} placeholder="例如：dev" />
            </div>
            <div className="flex items-center gap-2 md:col-span-2">
              <Checkbox id="evaluateAll" checked={evaluate} onCheckedChange={(v) => setEvaluate(Boolean(v))} />
              <Label htmlFor="evaluateAll" className="text-muted-foreground">
                探测后立即触发一次告警评估（evaluateAll）
              </Label>
            </div>
          </div>

          <div className="space-y-1">
            <div className="font-semibold">请求覆盖（可选）</div>
            <div className="text-sm text-muted-foreground">留空=沿用后端 synthetic.monitor.* 默认值；Headers 支持 JSON 或 Key: Value 多行格式。</div>
          </div>

          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2">
              <Label>允许方法覆盖</Label>
              <Input value={allowedMethodsInput} onChange={(e) => setAllowedMethodsInput(e.target.value)} placeholder="GET, HEAD, POST" />
              <div className="text-sm text-muted-foreground">逗号/空格分隔，留空沿用默认允许方法。</div>
            </div>
            <div className="space-y-2">
              <Label>Body 方法覆盖</Label>
              <Input value={bodyMethodsInput} onChange={(e) => setBodyMethodsInput(e.target.value)} placeholder="POST, PUT, PATCH" />
              <div className="text-sm text-muted-foreground">仅这些方法会携带 Body（留空沿用默认）。</div>
            </div>

            <div className="space-y-2 md:col-span-2">
              <div className="flex items-center gap-2">
                <Checkbox id="paramOverrideEnabled" checked={paramOverrideEnabled} onCheckedChange={(v) => setParamOverrideEnabled(Boolean(v))} />
                <Label htmlFor="paramOverrideEnabled" className="text-muted-foreground">
                  覆盖参数化路由设置
                </Label>
              </div>
              <div className="text-sm text-muted-foreground">
                默认：{status ? (status.skipParameterizedRoutes ? '跳过参数化路由' : '允许参数化路由') : '跳过参数化路由'} · 样本值{' '}
                {status?.parameterSampleValue ?? '1'}
              </div>
            </div>

            <div className="space-y-2">
              <div className="flex items-center gap-2">
                <Checkbox
                  id="skipParameterizedRoutes"
                  checked={skipParameterizedRoutes}
                  onCheckedChange={(v) => setSkipParameterizedRoutes(Boolean(v))}
                  disabled={!paramOverrideEnabled}
                />
                <Label htmlFor="skipParameterizedRoutes" className="text-muted-foreground">
                  跳过参数化路由
                </Label>
              </div>
              <div className="text-sm text-muted-foreground">关闭后将使用样本值替换 {'{'}param{'}'}。</div>
            </div>

            <div className="space-y-2">
              <Label>参数样本值</Label>
              <Input
                value={parameterSampleValueInput}
                onChange={(e) => setParameterSampleValueInput(e.target.value)}
                placeholder={status?.parameterSampleValue ?? '1'}
                disabled={!paramOverrideEnabled}
              />
              <div className="text-sm text-muted-foreground">仅在允许参数化路由时生效。</div>
            </div>

            <div className="space-y-2 md:col-span-2">
              <Label>自定义 Headers</Label>
              <Textarea
                value={headersInput}
                onChange={(e) => setHeadersInput(e.target.value)}
                placeholder='{"Content-Type":"application/json","X-Demo":"1"}\n或\nX-Demo: 1\nX-Token: abc'
                rows={4}
              />
            </div>
            <div className="space-y-2 md:col-span-2">
              <Label>请求 Body</Label>
              <Textarea value={bodyInput} onChange={(e) => setBodyInput(e.target.value)} placeholder='{"hello":"world"}' rows={4} />
            </div>
          </div>

          <div className="text-sm text-muted-foreground leading-6">
            定时探测由后端配置 synthetic.monitor.* 控制；默认仅允许 GET/HEAD，且默认跳过含 {'{'}{'}'} 的参数化 route。
          </div>
        </CardContent>
      </Card>

      {result ? (
        <Card>
          <CardHeader className="flex flex-row items-start justify-between gap-4">
            <div className="space-y-1">
              <CardTitle>本次结果</CardTitle>
              <CardDescription>{`开始：${formatTime(result.startedAt)} · 结束：${formatTime(result.finishedAt)} · 耗时：${result.durationMs}ms`}</CardDescription>
            </div>
            <div className="text-sm text-muted-foreground">
              失败 {result.failuresTotal} 条{result.failuresTruncated ? `（显示 ${result.failures.length} 条）` : ''}
            </div>
          </CardHeader>
          <CardContent className="space-y-4">

            <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-3">
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">环境</div>
                <div className="mt-2 font-semibold">
                  {result.environmentsProbed} / {result.environmentsTotal}
                </div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">接口</div>
                <div className="mt-2 font-semibold">
                  {result.endpointsProbed} 已探测 · {result.endpointsSkipped} 跳过 · {result.endpointsTotal} 总计
                </div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">已入库</div>
                <div className="mt-2 font-semibold">{result.eventsStored}</div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">被全局忽略</div>
                <div className="mt-2 font-semibold">{result.eventsIgnoredByGlobalRule}</div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">成功率</div>
                <div className="mt-2 font-semibold">
                  {result.endpointsProbed > 0
                    ? `${(((result.endpointsProbed - result.failuresTotal) / result.endpointsProbed) * 100).toFixed(1)}%`
                    : '-'}
                </div>
              </div>
              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="text-sm text-muted-foreground">平均延迟</div>
                <div className="mt-2 font-semibold">{formatLatency(result.avgLatencyMs)}</div>
              </div>
            </div>

          <div className="font-semibold">请求配置概览</div>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="rounded-lg border bg-card p-4 text-card-foreground">
              <div className="text-sm text-muted-foreground">允许方法</div>
              <div className="mt-2 font-semibold">
                {result.allowedMethods && result.allowedMethods.length > 0 ? result.allowedMethods.join(', ') : '-'}
              </div>
            </div>
            <div className="rounded-lg border bg-card p-4 text-card-foreground">
              <div className="text-sm text-muted-foreground">Body 方法</div>
              <div className="mt-2 font-semibold">
                {result.bodyMethods && result.bodyMethods.length > 0 ? result.bodyMethods.join(', ') : '-'}
              </div>
            </div>
            <div className="rounded-lg border bg-card p-4 text-card-foreground">
              <div className="text-sm text-muted-foreground">参数化路由</div>
              <div className="mt-2 font-semibold">{result.skipParameterizedRoutes == null ? '-' : result.skipParameterizedRoutes ? '跳过' : '允许'}</div>
            </div>
            <div className="rounded-lg border bg-card p-4 text-card-foreground">
              <div className="text-sm text-muted-foreground">参数样本值</div>
              <div className="mt-2 font-semibold">{result.parameterSampleValue ?? '-'}</div>
            </div>
            <div className="md:col-span-2 space-y-2">
              <div className="text-sm text-muted-foreground">Headers</div>
              {result.requestHeaders && Object.keys(result.requestHeaders).length > 0 ? (
                <pre className="code codeClamp">{JSON.stringify(result.requestHeaders, null, 2)}</pre>
              ) : (
                <div className="text-sm text-muted-foreground">-</div>
              )}
            </div>
            <div className="md:col-span-2 space-y-2">
              <div className="text-sm text-muted-foreground">Body 预览（最多 1KB）</div>
              {result.requestBodyPreview && result.requestBodyPreview.trim().length > 0 ? (
                <pre className="code codeClamp">{result.requestBodyPreview}</pre>
              ) : (
                <div className="text-sm text-muted-foreground">-</div>
              )}
            </div>
          </div>
          </CardContent>
        </Card>
      ) : null}

      {result && result.failures.length > 0 ? (
        <Card>
          <CardHeader className="flex flex-row items-start justify-between gap-4">
            <div className="space-y-1">
              <CardTitle>失败列表（status&gt;=400 或异常）</CardTitle>
              <CardDescription>
                用于快速验证告警是否会触发；若需要更完整的方法覆盖/实时异常发现，应通过 SDK/网关实时上报 traffic（ingest）。
              </CardDescription>
            </div>
            <div className="text-sm text-muted-foreground">
              {result.failures.length} / {result.failuresTotal} 条{result.failuresTruncated ? '（已截断）' : ''}
            </div>
          </CardHeader>
          <CardContent>
            <div className="rounded-lg border">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>服务</TableHead>
                    <TableHead>环境</TableHead>
                    <TableHead>方法</TableHead>
                    <TableHead>路由</TableHead>
                    <TableHead>状态</TableHead>
                    <TableHead>延迟(ms)</TableHead>
                    <TableHead>错误</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {result.failures.map((f, idx) => (
                    <TableRow key={idx}>
                      <TableCell>{f.serviceName}</TableCell>
                      <TableCell>{f.environment}</TableCell>
                      <TableCell>
                        <span className="badge">{f.httpMethod}</span>
                      </TableCell>
                      <TableCell style={{ maxWidth: 360 }}>
                        <div style={{ fontWeight: 700 }}>{f.route}</div>
                        <div className="muted" style={{ marginTop: 6 }}>
                          {f.url}
                        </div>
                      </TableCell>
                      <TableCell>
                        <span className={`badge ${f.statusCode >= 500 ? 'badgeRed' : 'badgeOrange'}`}>{f.statusCode}</span>
                      </TableCell>
                      <TableCell>{f.latencyMs}</TableCell>
                      <TableCell style={{ maxWidth: 420 }}>
                        <span className="muted">{f.errorMessage ?? '-'}</span>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      ) : null}
    </main>
  );
}
