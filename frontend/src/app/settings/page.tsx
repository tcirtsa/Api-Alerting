'use client';

import { useEffect, useMemo, useState } from 'react';
import { emitCustomCssUpdate } from '@/app/_components/CustomCss';
import {
  fetchSettingsSnapshot,
  updateAlertEngineSettings,
  updateApiEventRetentionSettings,
  updateApiEventRollupSettings,
  updateCustomCss,
  updateSyntheticMonitorSettings,
  type SettingsSnapshot
} from '@/lib/settings';
import {
  Alert,
  Button,
  Checkbox,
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
  Input,
  Label,
  Spinner,
  Textarea
} from '@/components/ui';
import { useToast } from '@/components/ui';

function parseNumber(value: string, label: string, min?: number) {
  const trimmed = value.trim();
  if (!trimmed) {
    throw new Error(`${label}不能为空`);
  }
  const parsed = Number(trimmed);
  if (!Number.isFinite(parsed)) {
    throw new Error(`${label}需要是数字`);
  }
  if (min != null && parsed < min) {
    throw new Error(`${label}不能小于 ${min}`);
  }
  return Math.round(parsed);
}

function requireText(value: string, label: string) {
  const trimmed = value.trim();
  if (!trimmed) {
    throw new Error(`${label}不能为空`);
  }
  return trimmed;
}

function parseMethodList(input: string, label: string) {
  const parts = input
    .split(/[\s,]+/)
    .map((item) => item.trim())
    .filter((item) => item.length > 0)
    .map((item) => item.toUpperCase());
  const unique = Array.from(new Set(parts));
  if (unique.length === 0) {
    throw new Error(`${label}至少需要一个方法`);
  }
  return unique;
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
  if (!trimmed) return {};

  const jsonHeaders = tryParseJsonHeaders(trimmed);
  if (jsonHeaders) {
    return jsonHeaders;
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
  return headers;
}

function formatHeaders(headers: Record<string, string>) {
  if (!headers || Object.keys(headers).length === 0) return '';
  return JSON.stringify(headers, null, 2);
}

function formatMethods(methods: string[]) {
  if (!methods || methods.length === 0) return '';
  return methods.join(', ');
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

const savingLabels: Record<string, string> = {
  alert: '告警引擎',
  synthetic: '合成探测',
  retention: 'Retention',
  rollup: 'Rollup',
  css: '自定义 CSS',
};

export default function SettingsPage() {
  const { push, update } = useToast();

  const [snapshot, setSnapshot] = useState<SettingsSnapshot | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState<null | 'alert' | 'synthetic' | 'retention' | 'rollup' | 'css'>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [alertFixedDelayMs, setAlertFixedDelayMs] = useState('');
  const [alertCurrentWindowSeconds, setAlertCurrentWindowSeconds] = useState('');
  const [alertBaselineWindowSeconds, setAlertBaselineWindowSeconds] = useState('');
  const [alertNoTrafficWindowSeconds, setAlertNoTrafficWindowSeconds] = useState('');

  const [syntheticEnabled, setSyntheticEnabled] = useState(true);
  const [syntheticFixedDelayMs, setSyntheticFixedDelayMs] = useState('');
  const [syntheticTimeoutMs, setSyntheticTimeoutMs] = useState('');
  const [syntheticAllowedMethods, setSyntheticAllowedMethods] = useState('');
  const [syntheticBodyMethods, setSyntheticBodyMethods] = useState('');
  const [syntheticHeaders, setSyntheticHeaders] = useState('');
  const [syntheticDefaultBody, setSyntheticDefaultBody] = useState('');
  const [syntheticSkipParameterizedRoutes, setSyntheticSkipParameterizedRoutes] = useState(true);
  const [syntheticMaxConcurrency, setSyntheticMaxConcurrency] = useState('');
  const [syntheticMinIntervalMs, setSyntheticMinIntervalMs] = useState('');
  const [syntheticParameterSampleValue, setSyntheticParameterSampleValue] = useState('');
  const [syntheticMaxFailuresToReturn, setSyntheticMaxFailuresToReturn] = useState('');
  const [syntheticMaxErrorMessageLength, setSyntheticMaxErrorMessageLength] = useState('');
  const [syntheticUserAgent, setSyntheticUserAgent] = useState('');

  const [syntheticAuthPreset, setSyntheticAuthPreset] = useState('NONE');
  const [syntheticApiKeyHeaderName, setSyntheticApiKeyHeaderName] = useState('X-API-Key');
  const [syntheticApiKeyMasked, setSyntheticApiKeyMasked] = useState<string | null>(null);
  const [syntheticApiKeyValue, setSyntheticApiKeyValue] = useState('');
  const [syntheticBearerMasked, setSyntheticBearerMasked] = useState<string | null>(null);
  const [syntheticBearerToken, setSyntheticBearerToken] = useState('');
  const [syntheticBasicUsername, setSyntheticBasicUsername] = useState('');
  const [syntheticBasicPasswordMasked, setSyntheticBasicPasswordMasked] = useState<string | null>(null);
  const [syntheticBasicPassword, setSyntheticBasicPassword] = useState('');
  const [syntheticAuthExpiresAt, setSyntheticAuthExpiresAt] = useState('');
  const [syntheticRotationDays, setSyntheticRotationDays] = useState('');
  const [syntheticAuthStatus, setSyntheticAuthStatus] = useState<string | null>(null);
  const [syntheticAuthDaysRemaining, setSyntheticAuthDaysRemaining] = useState<number | null>(null);

  const [retentionEnabled, setRetentionEnabled] = useState(true);
  const [retentionKeepDays, setRetentionKeepDays] = useState('');
  const [retentionFixedDelayMs, setRetentionFixedDelayMs] = useState('');
  const [retentionBatchSize, setRetentionBatchSize] = useState('');
  const [retentionMaxDeletePerRun, setRetentionMaxDeletePerRun] = useState('');
  const [retentionDryRun, setRetentionDryRun] = useState(false);

  const [rollupEnabled, setRollupEnabled] = useState(true);
  const [rollupFixedDelayMs, setRollupFixedDelayMs] = useState('');
  const [rollupKeepDays, setRollupKeepDays] = useState('');
  const [rollupMaxBucketsPerRun, setRollupMaxBucketsPerRun] = useState('');

  const [customCss, setCustomCss] = useState('');

  const isBusy = loading || saving !== null;

  const saveMessage = useMemo(() => {
    if (!saving) return null;
    return `正在保存 ${savingLabels[saving]} 设置...`;
  }, [saving]);

  function hydrate(data: SettingsSnapshot) {
    setSnapshot(data);

    setAlertFixedDelayMs(String(data.alertEngine.fixedDelayMs));
    setAlertCurrentWindowSeconds(String(data.alertEngine.currentWindowSeconds));
    setAlertBaselineWindowSeconds(String(data.alertEngine.baselineWindowSeconds));
    setAlertNoTrafficWindowSeconds(String(data.alertEngine.noTrafficWindowSeconds));

    setSyntheticEnabled(data.syntheticMonitor.enabled);
    setSyntheticFixedDelayMs(String(data.syntheticMonitor.fixedDelayMs));
    setSyntheticTimeoutMs(String(data.syntheticMonitor.timeoutMs));
    setSyntheticAllowedMethods(formatMethods(data.syntheticMonitor.allowedMethods));
    setSyntheticBodyMethods(formatMethods(data.syntheticMonitor.bodyMethods));
    setSyntheticHeaders(formatHeaders(data.syntheticMonitor.defaultHeaders));
    setSyntheticDefaultBody(data.syntheticMonitor.defaultBody ?? '');
    setSyntheticSkipParameterizedRoutes(data.syntheticMonitor.skipParameterizedRoutes);
    setSyntheticMaxConcurrency(String(data.syntheticMonitor.maxConcurrency));
    setSyntheticMinIntervalMs(String(data.syntheticMonitor.minIntervalMs));
    setSyntheticParameterSampleValue(data.syntheticMonitor.parameterSampleValue ?? '');
    setSyntheticMaxFailuresToReturn(String(data.syntheticMonitor.maxFailuresToReturn));
    setSyntheticMaxErrorMessageLength(String(data.syntheticMonitor.maxErrorMessageLength));
    setSyntheticUserAgent(data.syntheticMonitor.userAgent ?? '');

    setSyntheticAuthPreset((data.syntheticMonitor.authPreset ?? 'NONE').toUpperCase());
    setSyntheticApiKeyHeaderName(data.syntheticMonitor.apiKeyHeaderName ?? 'X-API-Key');
    setSyntheticApiKeyMasked(data.syntheticMonitor.apiKeyMasked ?? null);
    setSyntheticBearerMasked(data.syntheticMonitor.bearerTokenMasked ?? null);
    setSyntheticBasicUsername(data.syntheticMonitor.basicUsername ?? '');
    setSyntheticBasicPasswordMasked(data.syntheticMonitor.basicPasswordMasked ?? null);
    setSyntheticAuthExpiresAt(data.syntheticMonitor.authExpiresAt ?? '');
    setSyntheticRotationDays(data.syntheticMonitor.rotationDays == null ? '' : String(data.syntheticMonitor.rotationDays));
    setSyntheticAuthStatus(data.syntheticMonitor.authStatus ?? null);
    setSyntheticAuthDaysRemaining(data.syntheticMonitor.authDaysRemaining ?? null);

    // Do not hydrate raw secrets back into inputs.
    setSyntheticApiKeyValue('');
    setSyntheticBearerToken('');
    setSyntheticBasicPassword('');

    setRetentionEnabled(data.apiEventRetention.enabled);
    setRetentionKeepDays(String(data.apiEventRetention.keepDays));
    setRetentionFixedDelayMs(String(data.apiEventRetention.fixedDelayMs));
    setRetentionBatchSize(String(data.apiEventRetention.batchSize));
    setRetentionMaxDeletePerRun(String(data.apiEventRetention.maxDeletePerRun));
    setRetentionDryRun(data.apiEventRetention.dryRun);

    setRollupEnabled(data.apiEventRollup.enabled);
    setRollupFixedDelayMs(String(data.apiEventRollup.fixedDelayMs));
    setRollupKeepDays(String(data.apiEventRollup.keepDays));
    setRollupMaxBucketsPerRun(String(data.apiEventRollup.maxBucketsPerRun));

    setCustomCss(data.customCss ?? '');
  }

  async function refresh() {
    setLoading(true);
    setError(null);
    try {
      const data = await fetchSettingsSnapshot();
      hydrate(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : '无法加载设置');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void refresh();
  }, []);

  async function saveAlertEngine() {
    setSaving('alert');
    setError(null);
    setNotice(null);

    const toastId = push({ variant: 'info', title: '保存中...', description: '正在保存告警引擎配置。', durationMs: 0 });
    try {
      const payload = {
        fixedDelayMs: parseNumber(alertFixedDelayMs, '执行间隔', 1000),
        currentWindowSeconds: parseNumber(alertCurrentWindowSeconds, '当前窗口秒数', 10),
        baselineWindowSeconds: parseNumber(alertBaselineWindowSeconds, '基线窗口秒数', 10),
        noTrafficWindowSeconds: parseNumber(alertNoTrafficWindowSeconds, '无流量窗口秒数', 10),
      };
      const data = await updateAlertEngineSettings(payload);
      hydrate(data);
      setNotice('告警引擎配置已保存。');
      update(toastId, { variant: 'success', title: '保存成功', description: '告警引擎配置已更新。', durationMs: 2600 });
    } catch (e) {
      const msg = e instanceof Error ? e.message : '保存失败';
      setError(msg);
      update(toastId, { variant: 'error', title: '保存失败', description: msg, durationMs: 4200 });
    } finally {
      setSaving(null);
    }
  }

  async function saveSyntheticMonitor() {
    setSaving('synthetic');
    setError(null);
    setNotice(null);

    const toastId = push({ variant: 'info', title: '保存中...', description: '正在保存合成探测配置。', durationMs: 0 });
    try {
      const payload: Record<string, unknown> = {
        enabled: syntheticEnabled,
        fixedDelayMs: parseNumber(syntheticFixedDelayMs, '执行间隔', 1000),
        timeoutMs: parseNumber(syntheticTimeoutMs, '超时', 100),
        allowedMethods: parseMethodList(syntheticAllowedMethods, '允许方法'),
        bodyMethods: parseMethodList(syntheticBodyMethods, '请求体方法'),
        defaultHeaders: parseHeadersInput(syntheticHeaders),
        defaultBody: syntheticDefaultBody.trim() === '' ? null : syntheticDefaultBody,
        skipParameterizedRoutes: syntheticSkipParameterizedRoutes,
        maxConcurrency: parseNumber(syntheticMaxConcurrency, '并发数', 1),
        minIntervalMs: parseNumber(syntheticMinIntervalMs, '最小间隔', 0),
        parameterSampleValue: requireText(syntheticParameterSampleValue, '参数样例值'),
        maxFailuresToReturn: parseNumber(syntheticMaxFailuresToReturn, '最大失败返回数', 1),
        maxErrorMessageLength: parseNumber(syntheticMaxErrorMessageLength, '错误信息长度', 1),
        userAgent: requireText(syntheticUserAgent, 'User-Agent'),
      };

      payload.authPreset = (syntheticAuthPreset || 'NONE').toUpperCase();
      if (syntheticApiKeyHeaderName.trim()) {
        payload.apiKeyHeaderName = syntheticApiKeyHeaderName.trim();
      }
      if (syntheticBasicUsername.trim()) {
        payload.basicUsername = syntheticBasicUsername.trim();
      }
      if (syntheticAuthExpiresAt.trim()) {
        payload.authExpiresAt = syntheticAuthExpiresAt.trim();
      }
      if (syntheticRotationDays.trim()) {
        payload.rotationDays = parseNumber(syntheticRotationDays, '轮换周期天数', 1);
      }

      // Secrets: only send when user provided non-empty input.
      if (syntheticApiKeyValue.trim()) {
        payload.apiKeyValue = syntheticApiKeyValue.trim();
      }
      if (syntheticBearerToken.trim()) {
        payload.bearerToken = syntheticBearerToken.trim();
      }
      if (syntheticBasicPassword.trim()) {
        payload.basicPassword = syntheticBasicPassword;
      }

      const data = await updateSyntheticMonitorSettings(payload);
      hydrate(data);
      setNotice('合成探测配置已保存。');
      update(toastId, { variant: 'success', title: '保存成功', description: '合成探测配置已更新。', durationMs: 2600 });
    } catch (e) {
      const msg = e instanceof Error ? e.message : '保存失败';
      setError(msg);
      update(toastId, { variant: 'error', title: '保存失败', description: msg, durationMs: 4200 });
    } finally {
      setSaving(null);
    }
  }

  async function saveRetention() {
    setSaving('retention');
    setError(null);
    setNotice(null);

    const toastId = push({ variant: 'info', title: '保存中...', description: '正在保存 Retention 配置。', durationMs: 0 });
    try {
      const payload = {
        enabled: retentionEnabled,
        keepDays: parseNumber(retentionKeepDays, '保留天数', 1),
        fixedDelayMs: parseNumber(retentionFixedDelayMs, '执行间隔', 1000),
        batchSize: parseNumber(retentionBatchSize, '批次大小', 1),
        maxDeletePerRun: parseNumber(retentionMaxDeletePerRun, '单次最大删除量', 1),
        dryRun: retentionDryRun,
      };
      const data = await updateApiEventRetentionSettings(payload);
      hydrate(data);
      setNotice('Retention 配置已保存。');
      update(toastId, { variant: 'success', title: '保存成功', description: 'Retention 配置已更新。', durationMs: 2600 });
    } catch (e) {
      const msg = e instanceof Error ? e.message : '保存失败';
      setError(msg);
      update(toastId, { variant: 'error', title: '保存失败', description: msg, durationMs: 4200 });
    } finally {
      setSaving(null);
    }
  }

  async function saveRollup() {
    setSaving('rollup');
    setError(null);
    setNotice(null);

    const toastId = push({ variant: 'info', title: '保存中...', description: '正在保存 Rollup 配置。', durationMs: 0 });
    try {
      const payload = {
        enabled: rollupEnabled,
        fixedDelayMs: parseNumber(rollupFixedDelayMs, '执行间隔', 1000),
        keepDays: parseNumber(rollupKeepDays, '保留天数', 1),
        maxBucketsPerRun: parseNumber(rollupMaxBucketsPerRun, '单次最大桶数', 1),
      };
      const data = await updateApiEventRollupSettings(payload);
      hydrate(data);
      setNotice('Rollup 配置已保存。');
      update(toastId, { variant: 'success', title: '保存成功', description: 'Rollup 配置已更新。', durationMs: 2600 });
    } catch (e) {
      const msg = e instanceof Error ? e.message : '保存失败';
      setError(msg);
      update(toastId, { variant: 'error', title: '保存失败', description: msg, durationMs: 4200 });
    } finally {
      setSaving(null);
    }
  }

  async function saveCss(nextCss?: string) {
    setSaving('css');
    setError(null);
    setNotice(null);

    const toastId = push({ variant: 'info', title: '保存中...', description: '正在保存自定义 CSS。', durationMs: 0 });
    try {
      const payload = { css: nextCss ?? customCss ?? '' };
      const data = await updateCustomCss(payload);
      hydrate(data);
      emitCustomCssUpdate(data.customCss || '');
      setNotice('自定义 CSS 已保存。');
      update(toastId, { variant: 'success', title: '保存成功', description: '自定义 CSS 已更新。', durationMs: 2600 });
    } catch (e) {
      const msg = e instanceof Error ? e.message : '保存失败';
      setError(msg);
      update(toastId, { variant: 'error', title: '保存失败', description: msg, durationMs: 4200 });
    } finally {
      setSaving(null);
    }
  }

  async function clearCss() {
    const emptyCss = '';
    setCustomCss(emptyCss);
    await saveCss(emptyCss);
  }

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>设置中心</CardTitle>
            <CardDescription>在这里集中管理告警、合成探测、数据保留与 Rollup 的运行参数，并支持自定义 CSS 覆盖主题。</CardDescription>
          </div>
          <Button onClick={() => void refresh()} disabled={isBusy}>
            刷新
          </Button>
        </CardHeader>
        <CardContent className="space-y-3">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
          <Alert variant="info" message={loading ? '正在加载设置...' : saveMessage} />
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>告警引擎</CardTitle>
            <CardDescription>用于影响告警评估窗口、基线计算与定时调度的关键参数。</CardDescription>
          </div>
          <Button variant="primary" onClick={() => void saveAlertEngine()} disabled={isBusy}>
            {saving === 'alert' ? (
              <>
                <Spinner className="h-4 w-4" />
                保存中
              </>
            ) : (
              <>保存设置</>
            )}
          </Button>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2">
              <Label>执行间隔（毫秒）</Label>
              {snapshot ? <div className="text-sm text-muted-foreground">当前：{formatMs(snapshot.alertEngine.fixedDelayMs)}。</div> : null}
              <Input value={alertFixedDelayMs} onChange={(e) => setAlertFixedDelayMs(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>当前窗口（秒）</Label>
              <div className="text-sm text-muted-foreground">用于实时告警评估窗口。</div>
              <Input value={alertCurrentWindowSeconds} onChange={(e) => setAlertCurrentWindowSeconds(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>基线窗口（秒）</Label>
              <div className="text-sm text-muted-foreground">用于计算历史基线对比。</div>
              <Input value={alertBaselineWindowSeconds} onChange={(e) => setAlertBaselineWindowSeconds(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>无流量窗口（秒）</Label>
              <div className="text-sm text-muted-foreground">判断无流量异常的时间窗口。</div>
              <Input value={alertNoTrafficWindowSeconds} onChange={(e) => setAlertNoTrafficWindowSeconds(e.target.value)} />
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>合成探测</CardTitle>
            <CardDescription>用于定期探测 API 健康度的全局参数。可在"合成探测"页面临时覆盖。</CardDescription>
          </div>
          <Button variant="primary" onClick={() => void saveSyntheticMonitor()} disabled={isBusy}>
            {saving === 'synthetic' ? (
              <>
                <Spinner className="h-4 w-4" />
                保存中
              </>
            ) : (
              <>保存设置</>
            )}
          </Button>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2 md:col-span-2">
              <div className="flex items-center gap-2">
                <Checkbox id="syntheticEnabled" checked={syntheticEnabled} onCheckedChange={(v) => setSyntheticEnabled(Boolean(v))} />
                <Label htmlFor="syntheticEnabled" className="muted">
                  启用合成探测定时任务
                </Label>
              </div>
            </div>

            <div className="space-y-2">
              <Label>执行间隔（毫秒）</Label>
              <Input value={syntheticFixedDelayMs} onChange={(e) => setSyntheticFixedDelayMs(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>请求超时（毫秒）</Label>
              <Input value={syntheticTimeoutMs} onChange={(e) => setSyntheticTimeoutMs(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>并发数</Label>
              <Input value={syntheticMaxConcurrency} onChange={(e) => setSyntheticMaxConcurrency(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>最小间隔（毫秒）</Label>
              <div className="text-sm text-muted-foreground">用于限速，避免同时大量探测。</div>
              <Input value={syntheticMinIntervalMs} onChange={(e) => setSyntheticMinIntervalMs(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>最大失败返回数</Label>
              <Input value={syntheticMaxFailuresToReturn} onChange={(e) => setSyntheticMaxFailuresToReturn(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>错误信息最大长度</Label>
              <Input value={syntheticMaxErrorMessageLength} onChange={(e) => setSyntheticMaxErrorMessageLength(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>User-Agent</Label>
              <Input value={syntheticUserAgent} onChange={(e) => setSyntheticUserAgent(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>允许方法（逗号分隔）</Label>
              <Input value={syntheticAllowedMethods} onChange={(e) => setSyntheticAllowedMethods(e.target.value)} placeholder="GET, HEAD" />
            </div>
            <div className="space-y-2">
              <Label>请求体方法（逗号分隔）</Label>
              <Input value={syntheticBodyMethods} onChange={(e) => setSyntheticBodyMethods(e.target.value)} placeholder="POST, PUT" />
            </div>
            <div className="space-y-2">
              <Label>参数样例值</Label>
              <Input value={syntheticParameterSampleValue} onChange={(e) => setSyntheticParameterSampleValue(e.target.value)} />
            </div>

            <div className="space-y-2 md:col-span-2">
              <div className="flex items-center gap-2">
                <Checkbox
                  id="syntheticSkipParameterizedRoutes"
                  checked={syntheticSkipParameterizedRoutes}
                  onCheckedChange={(v) => setSyntheticSkipParameterizedRoutes(Boolean(v))}
                />
                <Label htmlFor="syntheticSkipParameterizedRoutes" className="muted">
                  默认跳过带参数的路由（/users/{'{id}'})
                </Label>
              </div>
            </div>

            <div className="space-y-2 md:col-span-2">
              <Label>默认 Headers（JSON 或 Key: Value 多行）</Label>
              <Textarea rows={6} value={syntheticHeaders} onChange={(e) => setSyntheticHeaders(e.target.value)} placeholder='{"Authorization": "Bearer ..."}' />
            </div>
            <div className="space-y-2 md:col-span-2">
              <Label>默认 Body</Label>
              <Textarea rows={4} value={syntheticDefaultBody} onChange={(e) => setSyntheticDefaultBody(e.target.value)} />
            </div>

            <div className="space-y-2 md:col-span-2">
              <Label>鉴权预设</Label>
              {snapshot ? (
                <div className="text-sm text-muted-foreground">
                  当前状态：{syntheticAuthStatus ?? 'UNKNOWN'}
                  {syntheticAuthDaysRemaining == null ? '' : `（剩余 ${syntheticAuthDaysRemaining} 天）`}
                </div>
              ) : null}
              <Select value={syntheticAuthPreset} onValueChange={(v) => setSyntheticAuthPreset(v)}>
                <SelectTrigger>
                  <SelectValue placeholder="NONE" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="NONE">NONE（不注入鉴权）</SelectItem>
                  <SelectItem value="API_KEY">API_KEY（X-API-Key 等）</SelectItem>
                  <SelectItem value="BEARER">BEARER（Authorization: Bearer）</SelectItem>
                  <SelectItem value="BASIC">BASIC（Authorization: Basic）</SelectItem>
                </SelectContent>
              </Select>
            </div>

            {syntheticAuthPreset === 'API_KEY' ? (
              <>
                <div className="space-y-2">
                  <Label>API Key Header 名</Label>
                  <Input value={syntheticApiKeyHeaderName} onChange={(e) => setSyntheticApiKeyHeaderName(e.target.value)} placeholder="X-API-Key" />
                </div>
                <div className="space-y-2">
                  <Label>API Key</Label>
                  <div className="text-sm text-muted-foreground">当前：{syntheticApiKeyMasked ?? '未设置'}。留空表示保持不变。</div>
                  <Input value={syntheticApiKeyValue} onChange={(e) => setSyntheticApiKeyValue(e.target.value)} placeholder="输入新 API Key（不会回显）" />
                </div>
              </>
            ) : null}

            {syntheticAuthPreset === 'BEARER' ? (
              <div className="space-y-2 md:col-span-2">
                <Label>Bearer Token</Label>
                <div className="text-sm text-muted-foreground">当前：{syntheticBearerMasked ?? '未设置'}。留空表示保持不变。</div>
                <Input value={syntheticBearerToken} onChange={(e) => setSyntheticBearerToken(e.target.value)} placeholder="输入新 token（可带或不带 Bearer 前缀）" />
              </div>
            ) : null}

            {syntheticAuthPreset === 'BASIC' ? (
              <>
                <div className="space-y-2">
                  <Label>Basic Username</Label>
                  <Input value={syntheticBasicUsername} onChange={(e) => setSyntheticBasicUsername(e.target.value)} placeholder="robot" />
                </div>
                <div className="space-y-2">
                  <Label>Basic Password</Label>
                  <div className="text-sm text-muted-foreground">当前：{syntheticBasicPasswordMasked ?? '未设置'}。留空表示保持不变。</div>
                  <Input value={syntheticBasicPassword} onChange={(e) => setSyntheticBasicPassword(e.target.value)} placeholder="输入新密码（不会回显）" />
                </div>
              </>
            ) : null}

            <div className="space-y-2">
              <Label>鉴权过期时间（ISO-8601，可选）</Label>
              <Input value={syntheticAuthExpiresAt} onChange={(e) => setSyntheticAuthExpiresAt(e.target.value)} placeholder="2026-03-01T00:00:00Z" />
            </div>
            <div className="space-y-2">
              <Label>轮换周期（天，可选）</Label>
              <Input value={syntheticRotationDays} onChange={(e) => setSyntheticRotationDays(e.target.value)} placeholder="30" />
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>Retention（数据保留）</CardTitle>
            <CardDescription>控制 api_event 数据清理节奏，减少长期运行带来的数据膨胀。</CardDescription>
          </div>
          <Button variant="primary" onClick={() => void saveRetention()} disabled={isBusy}>
            {saving === 'retention' ? (
              <>
                <Spinner className="h-4 w-4" />
                保存中
              </>
            ) : (
              <>保存设置</>
            )}
          </Button>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2 md:col-span-2">
              <div className="flex items-center gap-2">
                <Checkbox id="retentionEnabled" checked={retentionEnabled} onCheckedChange={(v) => setRetentionEnabled(Boolean(v))} />
                <Label htmlFor="retentionEnabled" className="muted">
                  启用 retention 定时任务
                </Label>
              </div>
            </div>
            <div className="space-y-2">
              <Label>保留天数</Label>
              <Input value={retentionKeepDays} onChange={(e) => setRetentionKeepDays(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>执行间隔（毫秒）</Label>
              <Input value={retentionFixedDelayMs} onChange={(e) => setRetentionFixedDelayMs(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>批次大小</Label>
              <Input value={retentionBatchSize} onChange={(e) => setRetentionBatchSize(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>单次最大删除量</Label>
              <Input value={retentionMaxDeletePerRun} onChange={(e) => setRetentionMaxDeletePerRun(e.target.value)} />
            </div>
            <div className="space-y-2 md:col-span-2">
              <div className="flex items-center gap-2">
                <Checkbox id="retentionDryRun" checked={retentionDryRun} onCheckedChange={(v) => setRetentionDryRun(Boolean(v))} />
                <Label htmlFor="retentionDryRun" className="muted">
                  默认使用演练模式（仅统计，不删除）
                </Label>
              </div>
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>Rollup（聚合统计）</CardTitle>
            <CardDescription>控制分钟/小时桶的聚合频率与保留策略。</CardDescription>
          </div>
          <Button variant="primary" onClick={() => void saveRollup()} disabled={isBusy}>
            {saving === 'rollup' ? (
              <>
                <Spinner className="h-4 w-4" />
                保存中
              </>
            ) : (
              <>保存设置</>
            )}
          </Button>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2 md:col-span-2">
              <div className="flex items-center gap-2">
                <Checkbox id="rollupEnabled" checked={rollupEnabled} onCheckedChange={(v) => setRollupEnabled(Boolean(v))} />
                <Label htmlFor="rollupEnabled" className="muted">
                  启用 rollup 定时任务
                </Label>
              </div>
            </div>
            <div className="space-y-2">
              <Label>保留天数</Label>
              <Input value={rollupKeepDays} onChange={(e) => setRollupKeepDays(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>执行间隔（毫秒）</Label>
              <Input value={rollupFixedDelayMs} onChange={(e) => setRollupFixedDelayMs(e.target.value)} />
            </div>
            <div className="space-y-2">
              <Label>单次最大桶数</Label>
              <Input value={rollupMaxBucketsPerRun} onChange={(e) => setRollupMaxBucketsPerRun(e.target.value)} />
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>自定义 CSS</CardTitle>
            <CardDescription>支持为全站注入 CSS，用于快速调整主题、品牌色或布局细节。</CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button variant="primary" onClick={() => void saveCss()} disabled={isBusy}>
              {saving === 'css' ? (
                <>
                  <Spinner className="h-4 w-4" />
                  保存中
                </>
              ) : (
                <>保存</>
              )}
            </Button>
            <Button onClick={() => void clearCss()} disabled={isBusy}>
              清空
            </Button>
          </div>
        </CardHeader>
        <CardContent className="space-y-3">
          <div className="space-y-2">
            <Label>自定义 CSS</Label>
            <div className="text-sm text-muted-foreground">留空将清空当前自定义样式。保存后立即全局生效。</div>
            <Textarea rows={10} value={customCss} onChange={(e) => setCustomCss(e.target.value)} placeholder="例如：.topbar { background: #0f172a; }" />
          </div>
          <div className="flex flex-wrap gap-2">
            <Button onClick={() => void saveCss()} disabled={isBusy}>
              {saving === 'css' ? (
                <>
                  <Spinner className="h-4 w-4" />
                  保存中
                </>
              ) : (
                <>立即应用</>
              )}
            </Button>
            <Button variant="danger" onClick={() => void clearCss()} disabled={isBusy}>
              清空样式
            </Button>
          </div>
        </CardContent>
      </Card>
    </main>
  );
}
