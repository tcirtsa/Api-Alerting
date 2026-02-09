'use client';

import { useEffect, useMemo, useState } from 'react';
import { apiDelete, apiGet, apiPost } from '@/lib/api';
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

type Rule = {
  id: number;
  pattern: string;
  matchType: MatchType;
  enabled: boolean;
};

type MatchResponse = {
  matched: boolean;
  rule: Rule | null;
};

export default function GlobalIgnoreRulesPage() {
  const [items, setItems] = useState<Rule[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [pattern, setPattern] = useState('');
  const [matchType, setMatchType] = useState<MatchType>('PREFIX');

  const matchTypeSelectValue = matchType;

  const [testRoute, setTestRoute] = useState('');
  const [matchResult, setMatchResult] = useState<MatchResponse | null>(null);

  const canCreate = useMemo(() => {
    return pattern.trim().length > 0;
  }, [pattern]);

  const canTest = useMemo(() => {
    return testRoute.trim().length > 0;
  }, [testRoute]);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiGet<Rule[]>('/api/v1/global-ignore-rules');
      setItems(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, []);

  async function create() {
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiPost<Rule>('/api/v1/global-ignore-rules', { pattern, matchType });
      setPattern('');
      setNotice('创建成功。');
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function toggleEnabled(rule: Rule) {
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiPost<void>(`/api/v1/global-ignore-rules/${rule.id}/${rule.enabled ? 'disable' : 'enable'}`);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function deleteRule(rule: Rule) {
    const ok = window.confirm(`确认删除规则 #${rule.id} 吗？`);
    if (!ok) return;

    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiDelete<void>(`/api/v1/global-ignore-rules/${rule.id}`);
      setNotice('删除成功。');
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function testMatch() {
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      const data = await apiGet<MatchResponse>(
        `/api/v1/global-ignore-rules/match?route=${encodeURIComponent(testRoute.trim())}`
      );
      setMatchResult(data);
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
            <CardTitle>全局忽略规则（Global Ignore Rules）</CardTitle>
            <CardDescription>这些规则会在 ingest 与合成探测中统一生效：命中后将跳过写入与告警评估。</CardDescription>
          </div>
          <Button onClick={() => void load()} disabled={loading}>
            刷新
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          <Alert variant="error" message={error} onDismiss={() => setError(null)} />
          <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
          <Alert variant="info" message={loading ? '处理中...' : null} />

          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2 md:col-span-2">
              <Label>匹配表达式</Label>
              <Input value={pattern} onChange={(e) => setPattern(e.target.value)} placeholder="例如：/health 或 ^/internal/.*" />
            </div>

            <div className="space-y-2">
              <Label>匹配类型</Label>
              <Select value={matchTypeSelectValue} onValueChange={(v) => setMatchType(v as MatchType)}>
                <SelectTrigger>
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="PREFIX">PREFIX</SelectItem>
                  <SelectItem value="REGEX">REGEX</SelectItem>
                </SelectContent>
              </Select>
            </div>

            <div className="flex items-end">
              <Button variant="primary" onClick={() => void create()} disabled={loading || !canCreate}>
                创建规则
              </Button>
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>规则测试（预览命中）</CardTitle>
          <CardDescription>输入一个 route，查看当前是否会被忽略，以及命中的是哪条规则。</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="grid gap-4 md:grid-cols-2">
            <div className="space-y-2 md:col-span-2">
              <Label>路由</Label>
              <Input value={testRoute} onChange={(e) => setTestRoute(e.target.value)} placeholder="例如：/health" />
            </div>
            <div className="flex items-end">
              <Button variant="primary" onClick={() => void testMatch()} disabled={loading || !canTest}>
                测试
              </Button>
            </div>
          </div>

          {matchResult ? (
            <div>
              {matchResult.matched && matchResult.rule ? (
                <div className="space-y-2">
                  <div>
                    <span className="badge badgeGreen">已命中</span>
                    <span className="muted" style={{ marginLeft: 8 }}>
                      命中规则 #{matchResult.rule.id}
                    </span>
                  </div>
                  <div className="text-sm text-muted-foreground">
                    {matchResult.rule.matchType} {matchResult.rule.pattern}
                  </div>
                </div>
              ) : (
                <div>
                  <span className="badge badgeOrange">未命中</span>
                  <span className="muted" style={{ marginLeft: 8 }}>
                    当前不会被忽略。
                  </span>
                </div>
              )}
            </div>
          ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>规则列表</CardTitle>
            <CardDescription>建议优先用 PREFIX（更直观、更不容易写错）；REGEX 适合批量匹配。</CardDescription>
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
                  <TableHead>匹配类型</TableHead>
                  <TableHead>匹配表达式</TableHead>
                  <TableHead>操作</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {items.map((r) => (
                  <TableRow key={r.id}>
                    <TableCell>{r.id}</TableCell>
                    <TableCell>
                      <span className={`badge ${r.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{r.enabled ? '启用' : '停用'}</span>
                    </TableCell>
                    <TableCell>{r.matchType}</TableCell>
                    <TableCell style={{ maxWidth: 680 }}>
                      <div className="code" style={{ whiteSpace: 'pre-wrap' }}>
                        {r.pattern}
                      </div>
                    </TableCell>
                    <TableCell>
                      <div className="flex flex-wrap gap-2">
                        <Button onClick={() => void toggleEnabled(r)} disabled={loading}>
                          {r.enabled ? '停用' : '启用'}
                        </Button>
                        <Button variant="danger" onClick={() => void deleteRule(r)} disabled={loading}>
                          删除
                        </Button>
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>

          {loading && items.length === 0 ? <div className="mt-3 text-sm text-muted-foreground">加载中...</div> : null}
          {!loading && items.length === 0 ? (
            <div className="mt-3 text-sm text-muted-foreground">暂无规则：建议先添加 /health、/actuator 等不需要告警的路由。</div>
          ) : null}
        </CardContent>
      </Card>
    </main>
  );
}
