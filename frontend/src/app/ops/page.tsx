'use client';

import { useEffect, useMemo, useState } from 'react';
import {
  fetchApiEventRetentionStatus,
  fetchApiEventRollupStatus,
  runApiEventRetentionCleanup,
  type ApiEventCleanupResult,
  type ApiEventRetentionStatus,
  type ApiEventRollupBucketStatus,
  type ApiEventRollupStatus,
} from '@/lib/ops';
import {
  Alert,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
  Skeleton,
  useToast
} from '@/components/ui';

function formatTime(iso: string | null) {
  if (!iso) return '-';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString();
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

function formatRatio(ratio: number) {
  if (!Number.isFinite(ratio)) return '-';
  return `${(ratio * 100).toFixed(1)}%`;
}

function formatLagSeconds(seconds: number) {
  if (!Number.isFinite(seconds) || seconds < 0) return '-';
  return formatMs(seconds * 1000);
}

function renderBucketStatus(title: string, bucket: ApiEventRollupBucketStatus) {
  return (
    <div className="card" style={{ background: '#f8fafc' }}>
      <div style={{ fontWeight: 700 }}>{title}</div>
      <div className="muted" style={{ marginTop: 8, lineHeight: 1.8 }}>
        覆盖窗口：<span style={{ fontWeight: 700 }}>{formatTime(bucket.coverageStart)} ~ {formatTime(bucket.coverageEnd)}</span>
        <br />
        覆盖率：<span style={{ fontWeight: 700 }}>{formatRatio(bucket.coverageRatio)}</span>
        <span className="muted">（{bucket.actualBuckets}/{bucket.expectedBuckets}）</span>
        <br />
        最新桶：<span style={{ fontWeight: 700 }}>{formatTime(bucket.latestBucketStart)}</span>
        <br />
        延迟：<span style={{ fontWeight: 700 }}>{formatLagSeconds(bucket.lagSeconds)}</span>
        <br />
        起始/结束桶：<span style={{ fontWeight: 700 }}>{formatTime(bucket.minBucketStart)} ~ {formatTime(bucket.maxBucketStart)}</span>
      </div>
    </div>
  );
}

const MVP_API_LIST = `POST /api/v1/ingest/events
GET  /api/v1/apis
POST /api/v1/apis/{id}/ignore
POST /api/v1/apis/{id}/unignore
POST /api/v1/synthetic-monitor/probe-now
POST /api/v1/monitor-subscriptions/preview
POST /api/v1/monitor-subscriptions
GET  /api/v1/monitor-subscriptions
GET  /api/v1/policy-templates
GET  /api/v1/policies?subscriptionId=...
GET  /api/v1/alerts
POST /api/v1/alerts/evaluate
POST /api/v1/alerts/{id}/ack
POST /api/v1/alerts/{id}/resolve
GET  /api/v1/notification-channels
POST /api/v1/notification-channels
POST /api/v1/notification-channels/{id}/test`;

async function copyTextToClipboard(text: string) {
  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(text);
    return;
  }

  const el = document.createElement('textarea');
  el.value = text;
  el.setAttribute('readonly', '');
  el.style.position = 'fixed';
  el.style.left = '-9999px';
  document.body.appendChild(el);
  el.select();
  const ok = document.execCommand('copy');
  document.body.removeChild(el);
  if (!ok) {
    throw new Error('复制失败：浏览器不支持剪贴板写入');
  }
}

export default function OpsPage() {
  const { push, update } = useToast();

  const [status, setStatus] = useState<ApiEventRetentionStatus | null>(null);
  const [rollupStatus, setRollupStatus] = useState<ApiEventRollupStatus | null>(null);
  const [lastResult, setLastResult] = useState<ApiEventCleanupResult | null>(null);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [confirmOpen, setConfirmOpen] = useState(false);

  const [copying, setCopying] = useState(false);

  const eligiblePct = useMemo(() => {
    if (!status) return null;
    if (status.totalEvents <= 0) return 0;
    return (status.eligibleToDelete / status.totalEvents) * 100;
  }, [status]);

  const rollupMinuteCoveragePct = useMemo(() => {
    if (!rollupStatus) return null;
    return rollupStatus.minute.coverageRatio * 100;
  }, [rollupStatus]);

  const rollupHourCoveragePct = useMemo(() => {
    if (!rollupStatus) return null;
    return rollupStatus.hour.coverageRatio * 100;
  }, [rollupStatus]);

  async function refresh() {
    setLoading(true);
    setError(null);
    try {
      const [retentionData, rollupData] = await Promise.all([
        fetchApiEventRetentionStatus(),
        fetchApiEventRollupStatus(),
      ]);
      setStatus(retentionData);
      setRollupStatus(rollupData);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void refresh();
  }, []);

  async function cleanup(dryRun: boolean) {
    setLoading(true);
    setError(null);
    setNotice(null);

    const toastId = push({
      variant: 'info',
      title: dryRun ? '演练中...' : '清理中...',
      description: dryRun ? '正在计算预计清理量。' : '正在执行清理任务，请稍候。',
      durationMs: 0
    });
    try {
      const res = await runApiEventRetentionCleanup(dryRun);
      setLastResult(res);
      setNotice(dryRun ? `演练：预计将清理 ${res.deleted} 条（截止=${formatTime(res.cutoff)}）。` : `已清理 ${res.deleted} 条（截止=${formatTime(res.cutoff)}）。`);
      update(toastId, {
        variant: 'success',
        title: dryRun ? '演练完成' : '清理完成',
        description: dryRun ? `预计清理 ${res.deleted} 条（截止=${formatTime(res.cutoff)}）。` : `已清理 ${res.deleted} 条（截止=${formatTime(res.cutoff)}）。`,
        durationMs: 3200
      });
      await refresh();
    } catch (e) {
      const msg = e instanceof Error ? e.message : 'Unknown error';
      setError(msg);
      update(toastId, { variant: 'error', title: '执行失败', description: msg, durationMs: 4200 });
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="space-y-6">
      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>运维（Ops）</CardTitle>
            <CardDescription>
              这里提供 api_event 的数据保留/清理能力，避免长期运行导致数据膨胀影响性能。
            </CardDescription>
          </div>
          <Button onClick={() => void refresh()} disabled={loading}>
            刷新
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />

          {!status && loading ? (
            <div className="grid gap-4 md:grid-cols-2">
              <div className="rounded-lg border bg-card p-4">
                <Skeleton className="h-4 w-40" />
                <Skeleton className="mt-3 h-3 w-full" />
                <Skeleton className="mt-2 h-3 w-5/6" />
                <Skeleton className="mt-2 h-3 w-4/6" />
              </div>
              <div className="rounded-lg border bg-card p-4">
                <Skeleton className="h-4 w-32" />
                <Skeleton className="mt-3 h-3 w-full" />
                <Skeleton className="mt-2 h-3 w-2/3" />
                <Skeleton className="mt-2 h-3 w-1/2" />
              </div>
              <div className="rounded-lg border bg-card p-4 md:col-span-2">
                <Skeleton className="h-4 w-48" />
                <Skeleton className="mt-3 h-3 w-full" />
                <Skeleton className="mt-2 h-3 w-4/6" />
              </div>
            </div>
          ) : !status ? (
            <div className="text-sm text-muted-foreground">暂无数据。</div>
          ) : (
            <div className="space-y-4">
              <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-4">
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">事件总量</div>
                  <div className="mt-2 text-2xl font-semibold">{status.totalEvents}</div>
                </div>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">可清理</div>
                  <div className="mt-2 text-2xl font-semibold">{status.eligibleToDelete}</div>
                  {eligiblePct != null ? <div className="mt-1 text-sm text-muted-foreground">{eligiblePct.toFixed(1)}%</div> : null}
                </div>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">分钟桶覆盖率</div>
                  <div className="mt-2 text-2xl font-semibold">{rollupMinuteCoveragePct != null ? `${rollupMinuteCoveragePct.toFixed(1)}%` : '-'}</div>
                  {rollupStatus ? <div className="mt-1 text-sm text-muted-foreground">lag {formatLagSeconds(rollupStatus.minute.lagSeconds)}</div> : null}
                </div>
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="text-sm text-muted-foreground">小时桶覆盖率</div>
                  <div className="mt-2 text-2xl font-semibold">{rollupHourCoveragePct != null ? `${rollupHourCoveragePct.toFixed(1)}%` : '-'}</div>
                  {rollupStatus ? <div className="mt-1 text-sm text-muted-foreground">lag {formatLagSeconds(rollupStatus.hour.lagSeconds)}</div> : null}
                </div>
              </div>

              <div className="grid gap-4 md:grid-cols-2">
                <div className="rounded-lg border bg-card p-4 text-card-foreground">
                  <div className="font-semibold">api_event 保留策略</div>
                  <div className="mt-3 text-sm text-muted-foreground leading-7">
                    启用状态：<span className={`badge ${status.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{status.enabled ? '开启' : '关闭'}</span>
                    <br />
                    保留天数：<span className="font-semibold text-foreground">{status.keepDays}</span>
                    <br />
                    清理截止：<span className="font-semibold text-foreground">{formatTime(status.cutoff)}</span>
                    <br />
                    执行间隔：<span className="font-semibold text-foreground">{formatMs(status.fixedDelayMs)}</span>
                    <br />
                    批次大小：<span className="font-semibold text-foreground">{status.batchSize}</span>
                    <br />
                    单次最大清理：<span className="font-semibold text-foreground">{status.maxDeletePerRun}</span>
                    <br />
                    默认演练：<span className={`badge ${status.dryRun ? 'badgeOrange' : 'badgeGreen'}`}>{status.dryRun ? '是' : '否'}</span>
                  </div>
                </div>

              <div className="rounded-lg border bg-card p-4 text-card-foreground">
                <div className="font-semibold">数据概览</div>
                <div className="mt-3 text-sm text-muted-foreground leading-7">
                  事件总量：<span className="font-semibold text-foreground">{status.totalEvents}</span>
                  <br />
                  可清理数量：<span className="font-semibold text-foreground">{status.eligibleToDelete}</span>
                  {eligiblePct != null ? (
                    <>
                      {' '}
                      <span className="text-muted-foreground">({eligiblePct.toFixed(1)}%)</span>
                    </>
                  ) : null}
                  <br />
                  最早发生：<span className="font-semibold text-foreground">{formatTime(status.minOccurredAt)}</span>
                  <br />
                  最近发生：<span className="font-semibold text-foreground">{formatTime(status.maxOccurredAt)}</span>
                </div>
              </div>
              </div>

              {rollupStatus ? (
                <div className="rounded-lg border bg-card p-4 text-card-foreground md:col-span-2">
                  <div className="font-semibold">api_event rollup 状态</div>
                  <div className="mt-3 text-sm text-muted-foreground leading-7">
                    启用状态：<span className={`badge ${rollupStatus.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{rollupStatus.enabled ? '开启' : '关闭'}</span>
                    <br />
                    保留天数：<span className="font-semibold text-foreground">{rollupStatus.keepDays}</span>
                    <br />
                    执行间隔：<span className="font-semibold text-foreground">{formatMs(rollupStatus.fixedDelayMs)}</span>
                    <br />
                    单次最大桶数：<span className="font-semibold text-foreground">{rollupStatus.maxBucketsPerRun}</span>
                  </div>

                  <div className="mt-4 grid gap-4 md:grid-cols-2">
                    {renderBucketStatus('分钟桶', rollupStatus.minute)}
                    {renderBucketStatus('小时桶', rollupStatus.hour)}
                  </div>
                </div>
              ) : null}

              <div className="rounded-lg border bg-card p-4 text-card-foreground md:col-span-2">
                <div className="font-semibold">开发者信息</div>
                <div className="mt-2 text-sm text-muted-foreground">
                  用于调试/验收时快速查看后端已实现接口；不影响正常使用流程。
                </div>
                <details className="mt-3">
                  <summary className="cursor-pointer select-none text-sm text-muted-foreground">
                    后端已实现的 MVP API（点击展开）
                  </summary>
                  <div className="mt-3 flex flex-wrap items-center gap-2">
                    <Button
                      onClick={() => {
                        if (copying) return;
                        setCopying(true);
                        const toastId = push({ variant: 'info', title: '复制中...', description: '正在复制 API 清单到剪贴板。', durationMs: 0 });
                        copyTextToClipboard(MVP_API_LIST)
                          .then(() => {
                            update(toastId, { variant: 'success', title: '已复制', description: 'API 清单已复制到剪贴板。', durationMs: 2200 });
                          })
                          .catch((e) => {
                            const msg = e instanceof Error ? e.message : '复制失败';
                            update(toastId, { variant: 'error', title: '复制失败', description: msg, durationMs: 4200 });
                          })
                          .finally(() => setCopying(false));
                      }}
                      disabled={copying}
                    >
                      {copying ? '复制中' : '复制清单'}
                    </Button>
                    <div className="text-xs text-muted-foreground">用于粘贴到文档/答辩 PPT。</div>
                  </div>
                  <pre className="mt-3 max-h-[360px] overflow-auto rounded-md bg-muted p-3 text-xs leading-6">
                    {MVP_API_LIST}
                  </pre>
                </details>
              </div>

              <div className="rounded-lg border bg-card p-4 text-card-foreground md:col-span-2">
                <div className="font-semibold">手动执行</div>
                <div className="mt-2 text-sm text-muted-foreground">
                  建议先执行“演练”查看预计清理量，再进行真正清理。
                </div>
                <div className="mt-4 flex flex-wrap gap-2">
                  <Button variant="primary" onClick={() => void cleanup(true)} disabled={loading}>
                    演练
                  </Button>
                  <Button variant="danger" onClick={() => setConfirmOpen(true)} disabled={loading}>
                    立即清理
                  </Button>
                </div>

                {lastResult ? (
                  <div className="mt-3 text-sm text-muted-foreground leading-7">
                    最近执行：{formatTime(lastResult.now)} · 截止：{formatTime(lastResult.cutoff)} · 清理前可删：{lastResult.eligibleBefore} · 已清理：{lastResult.deleted}{' '}
                    {lastResult.dryRun ? '（演练）' : ''}
                  </div>
                ) : null}
              </div>
            </div>
          )}
        </CardContent>
      </Card>

      <Dialog open={confirmOpen} onOpenChange={setConfirmOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>确认立即清理？</DialogTitle>
            <DialogDescription>
              该操作会删除历史 api_event 数据（按 Retention 配置的截止时间计算）。建议先执行一次“演练”确认预计清理量，并在低峰期执行。
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button onClick={() => setConfirmOpen(false)} disabled={loading}>
              取消
            </Button>
            <Button
              variant="danger"
              onClick={() => {
                setConfirmOpen(false);
                void cleanup(false);
              }}
              disabled={loading}
            >
              确认清理
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </main>
  );
}
