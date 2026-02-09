'use client';

import { useEffect, useMemo, useState } from 'react';
import { apiDelete, apiGet, apiPost, apiPut } from '@/lib/api';
import { fetchPolicyTemplates, toPolicyTemplateMap, type PolicyTemplate } from '@/lib/policyTemplates';
import {
  Alert,
  Button,
  Checkbox,
  Input,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Label,
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue
} from '@/components/ui';

type NotificationChannelType =
  | 'WEBHOOK'
  | 'EMAIL'
  | 'FEISHU_WEBHOOK'
  | 'DINGTALK_WEBHOOK'
  | 'WECHAT_WORK_WEBHOOK'
  | 'SLACK_WEBHOOK'
  | 'TEAMS_WEBHOOK';

type Channel = {
  id: number;
  name: string;
  type: NotificationChannelType;
  enabled: boolean;
  webhookUrl: string | null;
  smtpHost: string | null;
  smtpPort: number | null;
  smtpUsername: string | null;
  smtpFrom: string | null;
  smtpTo: string | null;
  smtpUseTls: boolean | null;
  lastSuccessAt: string | null;
  lastFailureAt: string | null;
  lastFailureReason: string | null;
};

type ChannelDraft = {
  name: string;
  type: NotificationChannelType;
  webhookUrl: string;
  smtpHost: string;
  smtpPort: string;
  smtpUsername: string;
  smtpPassword: string;
  smtpFrom: string;
  smtpTo: string;
  smtpUseTls: boolean;
};

type NotificationEventType = 'TEST' | 'ALERT_TRIGGERED' | 'ALERT_TRIGGERED_BATCH';
type NotificationTemplateFormat = 'TEXT' | 'MARKDOWN';

type NotificationTemplate = {
  id: number;
  eventType: NotificationEventType;
  format: NotificationTemplateFormat;
  enabled: boolean;
  titleTemplate: string | null;
  bodyTemplate: string;
  createdAt: string;
  updatedAt: string;
};

type RoutingRule = {
  id: number;
  name: string | null;
  serviceName: string | null;
  environment: string | null;
  templateType: string | null;
  channelId: number;
  channelName: string | null;
  enabled: boolean;
  createdAt: string;
};

type DlqEntry = {
  id: number;
  eventType: NotificationEventType;
  format: NotificationTemplateFormat;
  title: string | null;
  body: string | null;
  payload: string | null;
  failureReason: string | null;
  retryCount: number;
  lastAttemptAt: string | null;
  channelId: number | null;
  channelName: string | null;
  resolved: boolean;
  resolvedAt: string | null;
  createdAt: string;
  templateType: string | null;
};

type DlqSummary = {
  totalCount: number;
  openCount: number;
  resolvedCount: number;
  latestAttemptAt: string | null;
  latestOpenAttemptAt: string | null;
};

type DlqRetryAllResult = {
  processed: number;
  successCount: number;
  failureCount: number;
};

type DlqResolveAllResult = {
  resolvedCount: number;
};

type TemplateDraft = {
  eventType: NotificationEventType;
  format: NotificationTemplateFormat;
  titleTemplate: string;
  bodyTemplate: string;
};

type RuleDraft = {
  name: string;
  serviceName: string;
  environment: string;
  templateType: string;
  channelId: string;
};

type DlqFilter = 'open' | 'resolved' | 'all';

const EVENT_TYPE_OPTIONS: NotificationEventType[] = ['ALERT_TRIGGERED', 'ALERT_TRIGGERED_BATCH', 'TEST'];
const FORMAT_OPTIONS: NotificationTemplateFormat[] = ['MARKDOWN', 'TEXT'];

const CHANNEL_TYPE_LABELS: Record<NotificationChannelType, string> = {
  WEBHOOK: 'Webhook',
  EMAIL: 'Email (SMTP)',
  FEISHU_WEBHOOK: '飞书机器人',
  DINGTALK_WEBHOOK: '钉钉机器人',
  WECHAT_WORK_WEBHOOK: '企业微信机器人',
  SLACK_WEBHOOK: 'Slack Webhook',
  TEAMS_WEBHOOK: 'Teams Webhook'
};

const CHANNEL_TYPE_OPTIONS: NotificationChannelType[] = [
  'WEBHOOK',
  'EMAIL',
  'FEISHU_WEBHOOK',
  'DINGTALK_WEBHOOK',
  'WECHAT_WORK_WEBHOOK',
  'SLACK_WEBHOOK',
  'TEAMS_WEBHOOK'
];

const EVENT_TYPE_LABELS: Record<NotificationEventType, string> = {
  ALERT_TRIGGERED: '告警触发',
  ALERT_TRIGGERED_BATCH: '批量告警',
  TEST: '测试通知'
};

const FORMAT_LABELS: Record<NotificationTemplateFormat, string> = {
  MARKDOWN: 'Markdown',
  TEXT: '纯文本'
};

const TEMPLATE_TOKEN_HINTS: Record<NotificationEventType, string[]> = {
  TEST: ['{{time}}', '{{channelName}}', '{{channelId}}', '{{event}}'],
  ALERT_TRIGGERED: [
    '{{serviceName}}',
    '{{environment}}',
    '{{httpMethod}}',
    '{{route}}',
    '{{templateType}}',
    '{{status}}',
    '{{title}}',
    '{{details}}',
    '{{detailsJson}}',
    '{{triggerCount}}',
    '{{firstTriggeredAt}}',
    '{{lastTriggeredAt}}',
    '{{cooldownSeconds}}',
    '{{alertId}}'
  ],
  ALERT_TRIGGERED_BATCH: [
    '{{serviceName}}',
    '{{environment}}',
    '{{httpMethod}}',
    '{{route}}',
    '{{alertCount}}',
    '{{alertIds}}',
    '{{templateTypes}}',
    '{{alertSummary}}'
  ]
};

const TEMPLATE_EXAMPLES: Record<NotificationEventType, { title: string; body: string }> = {
  TEST: {
    title: '渠道联通性测试 {{channelName}}',
    body: '这是一条测试通知（{{time}}）。\n事件: {{event}}\n渠道: {{channelName}} (#{{channelId}})'
  },
  ALERT_TRIGGERED: {
    title: '[{{serviceName}}] 告警触发 {{httpMethod}} {{route}}',
    body:
      '服务: {{serviceName}}\n环境: {{environment}}\n接口: {{httpMethod}} {{route}}\n策略: {{templateType}}\n状态: {{status}}\n告警: {{title}}\n详情: {{details}}\n触发次数: {{triggerCount}}'
  },
  ALERT_TRIGGERED_BATCH: {
    title: '[{{serviceName}}] 批量告警 {{alertCount}} 条',
    body:
      '服务: {{serviceName}}\n环境: {{environment}}\n接口: {{httpMethod}} {{route}}\n告警数: {{alertCount}}\n告警ID: {{alertIds}}\n策略: {{templateTypes}}\n概览: {{alertSummary}}'
  }
};

const DLQ_FILTER_LABELS: Record<DlqFilter, string> = {
  open: '待处理',
  resolved: '已处理',
  all: '全部'
};

const EMPTY_CHANNEL_DRAFT: ChannelDraft = {
  name: '',
  type: 'WEBHOOK',
  webhookUrl: '',
  smtpHost: '',
  smtpPort: '',
  smtpUsername: '',
  smtpPassword: '',
  smtpFrom: '',
  smtpTo: '',
  smtpUseTls: true
};

function buildChannelDraft(channel?: Channel | null): ChannelDraft {
  if (!channel) {
    return { ...EMPTY_CHANNEL_DRAFT };
  }
  const isEmail = channel.type === 'EMAIL';
  return {
    name: channel.name ?? '',
    type: channel.type ?? 'WEBHOOK',
    webhookUrl: !isEmail ? channel.webhookUrl ?? '' : '',
    smtpHost: isEmail ? channel.smtpHost ?? '' : '',
    smtpPort: isEmail && channel.smtpPort ? String(channel.smtpPort) : '',
    smtpUsername: isEmail ? channel.smtpUsername ?? '' : '',
    smtpPassword: '',
    smtpFrom: isEmail ? channel.smtpFrom ?? '' : '',
    smtpTo: isEmail ? channel.smtpTo ?? '' : '',
    smtpUseTls: isEmail ? (channel.smtpUseTls ?? true) : true
  };
}

function formatTs(ts: string | null | undefined): string {
  if (!ts) return '-';
  const d = new Date(ts);
  if (Number.isNaN(d.getTime())) return ts;
  return d.toLocaleString();
}

function truncate(s: string | null | undefined, maxLen: number): string {
  if (!s) return '';
  if (s.length <= maxLen) return s;
  return s.substring(0, maxLen) + '...';
}

function fallbackText(value: string | null | undefined, fallback: string): string {
  if (!value) return fallback;
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : fallback;
}

function optionalValue(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length > 0 ? trimmed : null;
}

function parsePort(value: string): number | null {
  if (!value) return null;
  const parsed = Number(value);
  if (!Number.isFinite(parsed) || parsed <= 0) return null;
  return Math.floor(parsed);
}

function formatRuleMatch(rule: RoutingRule, templateLabel?: string | null): string {
  const parts: string[] = [];
  if (rule.serviceName) {
    parts.push(`服务=${rule.serviceName}`);
  }
  if (rule.environment) {
    parts.push(`环境=${rule.environment}`);
  }
  const templateText = templateLabel ?? rule.templateType;
  if (templateText) {
    parts.push(`策略=${templateText}`);
  }
  return parts.length > 0 ? parts.join(' · ') : '匹配全部服务/环境/策略';
}

function formatChannelTarget(channel: Channel): string {
  if (channel.type === 'EMAIL') {
    const host = channel.smtpHost ?? '-';
    const port = channel.smtpPort ? `:${channel.smtpPort}` : '';
    const from = channel.smtpFrom ?? '-';
    const to = channel.smtpTo ?? '-';
    const tls = channel.smtpUseTls === false ? 'TLS 关闭' : 'TLS 开启';
    return `SMTP ${host}${port} · From ${from} · To ${to} · ${tls}`;
  }
  return channel.webhookUrl ?? '-';
}

function webhookPlaceholder(type: NotificationChannelType): string {
  switch (type) {
    case 'FEISHU_WEBHOOK':
      return 'https://open.feishu.cn/open-apis/bot/v2/hook/xxx';
    case 'DINGTALK_WEBHOOK':
      return 'https://oapi.dingtalk.com/robot/send?access_token=xxx';
    case 'WECHAT_WORK_WEBHOOK':
      return 'https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx';
    case 'SLACK_WEBHOOK':
      return 'https://hooks.slack.com/services/xxx/xxx/xxx';
    case 'TEAMS_WEBHOOK':
      return 'https://outlook.office.com/webhook/xxx';
    default:
      return 'https://example.com/webhook/xxx';
  }
}

function webhookHint(type: NotificationChannelType): string {
  if (type === 'WEBHOOK') return '通用 Webhook：发送 JSON payload，适合自建接收端。';
  if (type === 'SLACK_WEBHOOK' || type === 'TEAMS_WEBHOOK') return '使用官方 Incoming Webhook 地址。';
  if (type === 'FEISHU_WEBHOOK') return '飞书群机器人 Webhook 地址。';
  if (type === 'DINGTALK_WEBHOOK') return '钉钉群机器人 Webhook 地址。';
  if (type === 'WECHAT_WORK_WEBHOOK') return '企业微信群机器人 Webhook 地址。';
  return '';
}

export default function NotificationsPage() {
  const [items, setItems] = useState<Channel[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [channelModalOpen, setChannelModalOpen] = useState(false);
  const [editingChannel, setEditingChannel] = useState<Channel | null>(null);
  const [channelDraft, setChannelDraft] = useState<ChannelDraft>({ ...EMPTY_CHANNEL_DRAFT });

  const [templates, setTemplates] = useState<NotificationTemplate[]>([]);
  const [templatesLoading, setTemplatesLoading] = useState(false);
  const [templatesError, setTemplatesError] = useState<string | null>(null);
  const [templatesNotice, setTemplatesNotice] = useState<string | null>(null);
  const [templateModalOpen, setTemplateModalOpen] = useState(false);
  const [templateDraft, setTemplateDraft] = useState<TemplateDraft>({
    eventType: 'ALERT_TRIGGERED',
    format: 'MARKDOWN',
    titleTemplate: '',
    bodyTemplate: ''
  });
  const [editingTemplate, setEditingTemplate] = useState<NotificationTemplate | null>(null);

  const [rules, setRules] = useState<RoutingRule[]>([]);
  const [rulesLoading, setRulesLoading] = useState(false);
  const [rulesError, setRulesError] = useState<string | null>(null);
  const [rulesNotice, setRulesNotice] = useState<string | null>(null);
  const [ruleModalOpen, setRuleModalOpen] = useState(false);
  const [ruleDraft, setRuleDraft] = useState<RuleDraft>({
    name: '',
    serviceName: '',
    environment: '',
    templateType: '',
    channelId: ''
  });
  const [editingRule, setEditingRule] = useState<RoutingRule | null>(null);

  const [dlqEntries, setDlqEntries] = useState<DlqEntry[]>([]);
  const [dlqFilter, setDlqFilter] = useState<DlqFilter>('open');
  const [dlqLoading, setDlqLoading] = useState(false);
  const [dlqError, setDlqError] = useState<string | null>(null);
  const [dlqNotice, setDlqNotice] = useState<string | null>(null);
  const [dlqSummary, setDlqSummary] = useState<DlqSummary | null>(null);
  const [dlqLimit, setDlqLimit] = useState(200);

  const [policyTemplates, setPolicyTemplates] = useState<PolicyTemplate[]>([]);
  const [policyTemplateMap, setPolicyTemplateMap] = useState<Record<string, PolicyTemplate>>({});

  const [templatesOpen, setTemplatesOpen] = useState(true);
  const [rulesOpen, setRulesOpen] = useState(true);
  const [dlqOpen, setDlqOpen] = useState(true);

  const needsChannelPassword = useMemo(() => {
    if (channelDraft.type !== 'EMAIL') return false;
    const username = channelDraft.smtpUsername.trim();
    if (!username) return false;
    if (channelDraft.smtpPassword.trim().length > 0) return false;
    if (!editingChannel) return true;
    const previousUsername = editingChannel.type === 'EMAIL' ? (editingChannel.smtpUsername ?? '').trim() : '';
    return previousUsername !== username;
  }, [channelDraft, editingChannel]);

  const canSaveChannel = useMemo(() => {
    if (channelDraft.name.trim().length === 0) return false;
    if (channelDraft.type === 'EMAIL') {
      if (!channelDraft.smtpHost.trim() || !channelDraft.smtpFrom.trim() || !channelDraft.smtpTo.trim()) return false;
      if (!parsePort(channelDraft.smtpPort)) return false;
      if (needsChannelPassword) return false;
      return true;
    }
    return channelDraft.webhookUrl.trim().length > 0;
  }, [channelDraft, needsChannelPassword]);

  const canSaveTemplate = useMemo(() => templateDraft.bodyTemplate.trim().length > 0, [templateDraft]);
  const canSaveRule = useMemo(() => ruleDraft.channelId.trim().length > 0, [ruleDraft.channelId]);

  const channelMap = useMemo(() => {
    const map: Record<number, Channel> = {};
    for (const channel of items) {
      map[channel.id] = channel;
    }
    return map;
  }, [items]);

  const enabledChannelCount = useMemo(() => items.filter((item) => item.enabled).length, [items]);
  const disabledChannelCount = useMemo(() => items.length - enabledChannelCount, [enabledChannelCount, items.length]);
  const latestFailureChannel = useMemo(() => {
    let latest: Channel | null = null;
    for (const item of items) {
      if (!item.lastFailureAt) continue;
      if (!latest) {
        latest = item;
        continue;
      }
      const latestTime = new Date(latest.lastFailureAt ?? 0).getTime();
      const itemTime = new Date(item.lastFailureAt).getTime();
      if (Number.isNaN(itemTime)) continue;
      if (Number.isNaN(latestTime) || itemTime > latestTime) {
        latest = item;
      }
    }
    return latest;
  }, [items]);

  const selectedRuleTemplate = useMemo(() => {
    if (!ruleDraft.templateType) return null;
    return policyTemplateMap[ruleDraft.templateType] ?? null;
  }, [policyTemplateMap, ruleDraft.templateType]);

  const templateTokenHints = useMemo(() => TEMPLATE_TOKEN_HINTS[templateDraft.eventType] ?? [], [templateDraft.eventType]);
  const templateExample = useMemo(() => TEMPLATE_EXAMPLES[templateDraft.eventType], [templateDraft.eventType]);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const data = await apiGet<Channel[]>('/api/v1/notification-channels');
      setItems(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  function openCreateChannel() {
    setEditingChannel(null);
    setChannelDraft(buildChannelDraft(null));
    setError(null);
    setNotice(null);
    setChannelModalOpen(true);
  }

  function openEditChannel(channel: Channel) {
    setEditingChannel(channel);
    setChannelDraft(buildChannelDraft(channel));
    setError(null);
    setNotice(null);
    setChannelModalOpen(true);
  }

  function closeChannelModal() {
    setChannelModalOpen(false);
    setEditingChannel(null);
    setChannelDraft(buildChannelDraft(null));
  }

  async function loadTemplates() {
    setTemplatesLoading(true);
    setTemplatesError(null);
    try {
      const data = await apiGet<NotificationTemplate[]>('/api/v1/notification-templates');
      setTemplates(data);
    } catch (e) {
      setTemplatesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setTemplatesLoading(false);
    }
  }

  async function loadRules() {
    setRulesLoading(true);
    setRulesError(null);
    try {
      const data = await apiGet<RoutingRule[]>('/api/v1/notification-routing-rules');
      setRules(data);
    } catch (e) {
      setRulesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setRulesLoading(false);
    }
  }

  async function loadDlq(filter: DlqFilter = dlqFilter) {
    setDlqLoading(true);
    setDlqError(null);
    try {
      const qs = new URLSearchParams();
      if (filter !== 'all') {
        qs.set('resolved', filter === 'resolved' ? 'true' : 'false');
      }
      if (dlqLimit > 0) {
        qs.set('limit', String(dlqLimit));
      }
      const query = qs.toString();

      const [summaryData, listData] = await Promise.all([
        apiGet<DlqSummary>('/api/v1/notification-dlq/summary'),
        apiGet<DlqEntry[]>(`/api/v1/notification-dlq${query ? `?${query}` : ''}`)
      ]);
      setDlqSummary(summaryData);
      setDlqEntries(listData);
    } catch (e) {
      setDlqError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setDlqLoading(false);
    }
  }

  async function retryAllDlq() {
    if (!window.confirm('确定要批量重试 DLQ 通知吗？')) return;
    setDlqLoading(true);
    setDlqError(null);
    setDlqNotice(null);
    try {
      const query = dlqLimit > 0 ? `?limit=${dlqLimit}` : '';
      const result = await apiPost<DlqRetryAllResult>(`/api/v1/notification-dlq/retry-all${query}`);
      setDlqNotice(`批量重试完成：处理 ${result.processed} 条，成功 ${result.successCount} 条，失败 ${result.failureCount} 条。`);
      await loadDlq();
    } catch (e) {
      setDlqError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setDlqLoading(false);
    }
  }

  async function resolveAllDlq() {
    if (!window.confirm('确定要将所有 DLQ 标记为已处理吗？')) return;
    setDlqLoading(true);
    setDlqError(null);
    setDlqNotice(null);
    try {
      const result = await apiPost<DlqResolveAllResult>('/api/v1/notification-dlq/resolve-all');
      setDlqNotice(`已处理 ${result.resolvedCount} 条 DLQ 记录。`);
      await loadDlq();
    } catch (e) {
      setDlqError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setDlqLoading(false);
    }
  }

  function resetTemplateDraft(template?: NotificationTemplate | null) {
    setTemplateDraft({
      eventType: template?.eventType ?? 'ALERT_TRIGGERED',
      format: template?.format ?? 'MARKDOWN',
      titleTemplate: template?.titleTemplate ?? '',
      bodyTemplate: template?.bodyTemplate ?? ''
    });
  }

  function applyTemplateExample() {
    setTemplateDraft((prev) => ({
      ...prev,
      titleTemplate: templateExample.title,
      bodyTemplate: templateExample.body
    }));
  }

  function openCreateTemplate() {
    setEditingTemplate(null);
    resetTemplateDraft(null);
    setTemplateModalOpen(true);
  }

  function openEditTemplate(template: NotificationTemplate) {
    setEditingTemplate(template);
    resetTemplateDraft(template);
    setTemplateModalOpen(true);
  }

  function closeTemplateModal() {
    setTemplateModalOpen(false);
    setEditingTemplate(null);
  }

  async function saveTemplate() {
    if (!canSaveTemplate) {
      setTemplatesError('模板正文不能为空。');
      return;
    }
    setTemplatesLoading(true);
    setTemplatesError(null);
    setTemplatesNotice(null);
    const payload = {
      eventType: templateDraft.eventType,
      format: templateDraft.format,
      titleTemplate: optionalValue(templateDraft.titleTemplate),
      bodyTemplate: templateDraft.bodyTemplate.trim()
    };
    try {
      if (editingTemplate) {
        await apiPut<NotificationTemplate>(`/api/v1/notification-templates/${editingTemplate.id}`, payload);
        setTemplatesNotice('模板已更新。');
      } else {
        await apiPost<NotificationTemplate>('/api/v1/notification-templates', payload);
        setTemplatesNotice('模板已创建。');
      }
      closeTemplateModal();
      await loadTemplates();
    } catch (e) {
      setTemplatesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setTemplatesLoading(false);
    }
  }

  async function toggleTemplateEnabled(id: number, enabled: boolean) {
    setTemplatesLoading(true);
    setTemplatesError(null);
    setTemplatesNotice(null);
    try {
      await apiPost<void>(`/api/v1/notification-templates/${id}/${enabled ? 'disable' : 'enable'}`);
      setTemplatesNotice(enabled ? '模板已停用。' : '模板已启用。');
      await loadTemplates();
    } catch (e) {
      setTemplatesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setTemplatesLoading(false);
    }
  }

  function resetRuleDraft(rule?: RoutingRule | null) {
    setRuleDraft({
      name: rule?.name ?? '',
      serviceName: rule?.serviceName ?? '',
      environment: rule?.environment ?? '',
      templateType: rule?.templateType ?? '',
      channelId: rule?.channelId ? String(rule.channelId) : ''
    });
  }

  function openCreateRule() {
    setEditingRule(null);
    resetRuleDraft(null);
    if (items.length > 0) {
      setRuleDraft((prev) => ({
        ...prev,
        channelId: prev.channelId.trim().length > 0 ? prev.channelId : String(items[0].id)
      }));
    }
    setRuleModalOpen(true);
  }

  function openEditRule(rule: RoutingRule) {
    setEditingRule(rule);
    resetRuleDraft(rule);
    setRuleModalOpen(true);
  }

  function closeRuleModal() {
    setRuleModalOpen(false);
    setEditingRule(null);
  }

  async function saveRule() {
    if (ruleDraft.channelId.trim().length === 0) {
      setRulesError('请选择通知渠道。');
      return;
    }
    const channelId = Number(ruleDraft.channelId);
    if (Number.isNaN(channelId)) {
      setRulesError('通知渠道无效。');
      return;
    }
    setRulesLoading(true);
    setRulesError(null);
    setRulesNotice(null);
    const payload = {
      name: optionalValue(ruleDraft.name),
      serviceName: optionalValue(ruleDraft.serviceName),
      environment: optionalValue(ruleDraft.environment),
      templateType: optionalValue(ruleDraft.templateType),
      channelId
    };
    try {
      if (editingRule) {
        await apiPut<RoutingRule>(`/api/v1/notification-routing-rules/${editingRule.id}`, payload);
        setRulesNotice('路由规则已更新。');
      } else {
        await apiPost<RoutingRule>('/api/v1/notification-routing-rules', payload);
        setRulesNotice('路由规则已创建。');
      }
      closeRuleModal();
      await loadRules();
    } catch (e) {
      setRulesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setRulesLoading(false);
    }
  }

  async function toggleRuleEnabled(id: number, enabled: boolean) {
    setRulesLoading(true);
    setRulesError(null);
    setRulesNotice(null);
    try {
      await apiPost<void>(`/api/v1/notification-routing-rules/${id}/${enabled ? 'disable' : 'enable'}`);
      setRulesNotice(enabled ? '路由规则已停用。' : '路由规则已启用。');
      await loadRules();
    } catch (e) {
      setRulesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setRulesLoading(false);
    }
  }

  async function deleteRule(id: number) {
    if (!window.confirm('确定要删除该路由规则吗？')) return;
    setRulesLoading(true);
    setRulesError(null);
    setRulesNotice(null);
    try {
      await apiDelete<void>(`/api/v1/notification-routing-rules/${id}`);
      setRulesNotice('路由规则已删除。');
      await loadRules();
    } catch (e) {
      setRulesError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setRulesLoading(false);
    }
  }

  async function retryDlq(id: number) {
    setDlqLoading(true);
    setDlqError(null);
    setDlqNotice(null);
    try {
      await apiPost<void>(`/api/v1/notification-dlq/${id}/retry`);
      setDlqNotice('已发起重试。');
      await loadDlq();
    } catch (e) {
      setDlqError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setDlqLoading(false);
    }
  }

  async function resolveDlq(id: number) {
    setDlqLoading(true);
    setDlqError(null);
    setDlqNotice(null);
    try {
      await apiPost<void>(`/api/v1/notification-dlq/${id}/resolve`);
      setDlqNotice('DLQ 已标记为已处理。');
      await loadDlq();
    } catch (e) {
      setDlqError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setDlqLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, []);

  useEffect(() => {
    void loadTemplates();
    void loadRules();
  }, []);

  useEffect(() => {
    fetchPolicyTemplates()
      .then((data) => {
        setPolicyTemplates(data);
        setPolicyTemplateMap(toPolicyTemplateMap(data));
      })
      .catch(() => {
        setPolicyTemplates([]);
        setPolicyTemplateMap({});
      });
  }, []);

  useEffect(() => {
    void loadDlq(dlqFilter);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [dlqFilter, dlqLimit]);

  async function saveChannel() {
    if (!canSaveChannel) {
      setError(channelDraft.type === 'EMAIL' ? '请完善邮件渠道信息。' : '请输入有效的 Webhook 地址。');
      return;
    }
    setLoading(true);
    setError(null);
    setNotice(null);
    const isEmail = channelDraft.type === 'EMAIL';
    const payload = {
      name: channelDraft.name.trim(),
      type: channelDraft.type,
      webhookUrl: isEmail ? null : optionalValue(channelDraft.webhookUrl),
      smtpHost: isEmail ? optionalValue(channelDraft.smtpHost) : null,
      smtpPort: isEmail ? parsePort(channelDraft.smtpPort) : null,
      smtpUsername: isEmail ? optionalValue(channelDraft.smtpUsername) : null,
      smtpPassword: isEmail ? optionalValue(channelDraft.smtpPassword) : null,
      smtpFrom: isEmail ? optionalValue(channelDraft.smtpFrom) : null,
      smtpTo: isEmail ? optionalValue(channelDraft.smtpTo) : null,
      smtpUseTls: isEmail ? channelDraft.smtpUseTls : null
    };
    try {
      if (editingChannel) {
        await apiPut<Channel>(`/api/v1/notification-channels/${editingChannel.id}`, payload);
        setNotice('渠道已更新。');
      } else {
        await apiPost<Channel>('/api/v1/notification-channels', payload);
        setNotice('渠道已创建。');
      }
      closeChannelModal();
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function toggleEnabled(id: number, enabled: boolean) {
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiPost<void>(`/api/v1/notification-channels/${id}/${enabled ? 'disable' : 'enable'}`);
      setNotice(enabled ? '渠道已停用。' : '渠道已启用。');
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Unknown error');
    } finally {
      setLoading(false);
    }
  }

  async function testSend(id: number) {
    setLoading(true);
    setError(null);
    setNotice(null);
    try {
      await apiPost<void>(`/api/v1/notification-channels/${id}/test`);
      setNotice('测试发送成功（TEST）。');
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
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>通知渠道（Notifications）</CardTitle>
            <CardDescription>
              支持 Webhook / Email / 常见机器人通道；当告警触发且通过冷却/去重规则时，会发送消息并记录最近一次成功/失败信息。
            </CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button variant="primary" onClick={openCreateChannel} disabled={loading}>
              新增渠道
            </Button>
            <Button onClick={() => void load()} disabled={loading}>
              刷新
            </Button>
          </div>
        </CardHeader>

        <CardContent>

        <Alert variant="error" message={error} onDismiss={() => setError(null)} />
        <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
        <Alert variant="info" message={loading ? '处理中...' : null} />

        <div
          className="grid"
          style={{
            marginTop: 12,
            gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
            gap: 10
          }}
        >
          <div className="card cardSoft">
            <div className="muted">总渠道</div>
            <div style={{ fontWeight: 800, fontSize: 18 }}>{items.length}</div>
          </div>
          <div className="card cardSoft">
            <div className="muted">已启用</div>
            <div style={{ fontWeight: 800, fontSize: 18 }}>{enabledChannelCount}</div>
          </div>
          <div className="card cardSoft">
            <div className="muted">已停用</div>
            <div style={{ fontWeight: 800, fontSize: 18 }}>{disabledChannelCount}</div>
          </div>
          <div className="card cardSoft">
            <div className="muted">最近失败</div>
            <div style={{ fontWeight: 700 }}>
              {latestFailureChannel
                ? `${latestFailureChannel.name} · ${formatTs(latestFailureChannel.lastFailureAt)}`
                : '暂无失败记录'}
            </div>
          </div>
        </div>

        <div className="inlineHint" style={{ marginTop: 10 }}>
          点击“测试”会向该渠道发送 event=TEST 的 payload；失败会进入 DLQ。
        </div>

        <div className="grid" style={{ marginTop: 12 }}>
          {items.map((c) => {
            const failurePreview = c.lastFailureReason ? truncate(c.lastFailureReason, 140) : '暂无失败记录';
            return (
              <div key={c.id} className="card cardSoft">
                <div className="cardHeader">
                  <div>
                    <div className="cardTitle">{c.name}</div>
                    <div className="muted" style={{ marginTop: 4 }}>
                      {formatChannelTarget(c)}
                    </div>
                  </div>
                  <div className="cardMeta" style={{ justifyContent: 'flex-end' }}>
                    <span className="badge">ID {c.id}</span>
                    <span className="badge">{CHANNEL_TYPE_LABELS[c.type] ?? c.type}</span>
                    <span className={`badge ${c.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{c.enabled ? '启用' : '停用'}</span>
                  </div>
                </div>
                <div className="muted" style={{ marginTop: 8 }}>
                  最近成功 {formatTs(c.lastSuccessAt)} · 最近失败 {formatTs(c.lastFailureAt)}
                </div>
                <div className="muted" style={{ marginTop: 6 }} title={c.lastFailureReason ?? ''}>
                  失败原因：{failurePreview}
                </div>
                <div className="actions" style={{ marginTop: 12 }}>
                  <Button onClick={() => openEditChannel(c)} disabled={loading}>
                    编辑
                  </Button>
                  <Button
                    variant={c.enabled ? 'danger' : 'primary'}
                    onClick={() => void toggleEnabled(c.id, c.enabled)}
                    disabled={loading}
                  >
                    {c.enabled ? '停用' : '启用'}
                  </Button>
                  <Button variant="primary" onClick={() => void testSend(c.id)} disabled={loading || !c.enabled}>
                    测试
                  </Button>
                </div>
              </div>
            );
          })}
          {loading && items.length === 0 ? (
            <div className="card cardSoft" style={{ gridColumn: '1 / -1', textAlign: 'center' }}>
              <div className="muted">加载中...</div>
            </div>
          ) : null}
          {!loading && items.length === 0 ? (
            <div className="card cardSoft" style={{ gridColumn: '1 / -1', textAlign: 'center' }}>
              <div className="muted">暂无渠道：点击“新增渠道”创建第一条通知渠道。</div>
            </div>
          ) : null}
        </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>通知链路说明与示例</CardTitle>
          <CardDescription>帮助你在答辩时快速解释 “从事件到通知” 的流程，并提供可直接复用的模板/载荷示例。</CardDescription>
        </CardHeader>
        <CardContent>
          <div className="grid" style={{ marginTop: 12 }}>
            <div className="card cardSoft">
              <div className="cardTitle">通知链路（简化）</div>
              <ol className="muted" style={{ margin: '10px 0 0', paddingLeft: 18, lineHeight: 1.7 }}>
                <li>Ingest/合成探测写入事件</li>
                <li>策略评估引擎按窗口评估</li>
                <li>触发告警 → 聚合 → 选择路由规则</li>
                <li>模板渲染（支持 {'{{变量}}'}）</li>
                <li>Webhook / Email / 机器人通知发送</li>
                <li>失败进入 DLQ，支持重试/处理</li>
              </ol>
            </div>

            <div className="card cardSoft">
              <div className="cardTitle">模板示例（ALERT_TRIGGERED）</div>
              <div className="stack" style={{ marginTop: 10 }}>
                <div>
                  <div className="muted">标题</div>
                  <div className="code" style={{ whiteSpace: 'pre-wrap' }}>
                    {`[{{serviceName}}] 告警触发 {{httpMethod}} {{route}}`}
                  </div>
                </div>
                <div>
                  <div className="muted">正文</div>
                  <div className="code" style={{ whiteSpace: 'pre-wrap' }}>
                    {`服务: {{serviceName}}\n环境: {{environment}}\n接口: {{httpMethod}} {{route}}\n策略: {{templateType}}\n状态: {{status}}\n告警: {{title}}\n详情: {{details}}\n触发次数: {{triggerCount}}`}
                  </div>
                </div>
              </div>
            </div>

            <div className="card cardSoft" style={{ gridColumn: '1 / -1' }}>
              <div className="cardTitle">Webhook Payload 示例（通用 Webhook）</div>
              <div className="code" style={{ marginTop: 10, whiteSpace: 'pre-wrap' }}>
                {`{\n  "event": "ALERT_TRIGGERED",\n  "format": "MARKDOWN",\n  "title": "[order-service] 告警触发 GET /api/orders",\n  "body": "服务: order-service\\n环境: prod\\n接口: GET /api/orders",\n  "alertId": 12,\n  "policyId": 33,\n  "serviceName": "order-service",\n  "environment": "prod"\n}`}
              </div>
            </div>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>消息模板（Notification Templates）</CardTitle>
            <CardDescription>自定义通知标题/正文，支持 {'{{变量}}'} 占位符；留空将回退到默认模板。</CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button onClick={() => setTemplatesOpen((prev) => !prev)}>{templatesOpen ? '收起' : '展开'}</Button>
            <Button onClick={() => void loadTemplates()} disabled={templatesLoading}>
              刷新
            </Button>
          </div>
        </CardHeader>

        <CardContent>

        {templatesOpen ? (
          <>
            <Alert variant="error" message={templatesError} onDismiss={() => setTemplatesError(null)} />
            <Alert variant="success" message={templatesNotice} onDismiss={() => setTemplatesNotice(null)} />
            <Alert variant="info" message={templatesLoading ? '处理中...' : null} />

            <div className="grid" style={{ marginTop: 12 }}>
              {templates.map((t) => {
                const titlePreview = fallbackText(t.titleTemplate, '（空标题，将使用默认标题模板）');
                const bodyPreview = truncate(t.bodyTemplate, 320);
                return (
                  <div key={t.id} className="card cardSoft">
                    <div className="cardHeader">
                      <div>
                        <div className="cardTitle">{EVENT_TYPE_LABELS[t.eventType]}</div>
                        <div className="muted" style={{ marginTop: 4 }}>
                          {FORMAT_LABELS[t.format]} · 最近更新 {formatTs(t.updatedAt)}
                        </div>
                      </div>
                      <span className={`badge ${t.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{t.enabled ? '启用' : '停用'}</span>
                    </div>
                    <div className="stack" style={{ marginTop: 12 }}>
                      <div>
                        <div className="muted">标题模板</div>
                        <div className="code codeClamp" style={{ whiteSpace: 'pre-wrap' }}>
                          {titlePreview}
                        </div>
                      </div>
                      <div>
                        <div className="muted">正文模板</div>
                        <div className="code codeClamp" style={{ whiteSpace: 'pre-wrap' }} title={t.bodyTemplate}>
                          {bodyPreview}
                        </div>
                      </div>
                    </div>
                    <div className="actions" style={{ marginTop: 12 }}>
                      <Button onClick={() => openEditTemplate(t)} disabled={templatesLoading}>
                        编辑
                      </Button>
                      <Button
                        variant={t.enabled ? 'danger' : 'primary'}
                        onClick={() => void toggleTemplateEnabled(t.id, t.enabled)}
                        disabled={templatesLoading}
                      >
                        {t.enabled ? '停用' : '启用'}
                      </Button>
                    </div>
                  </div>
                );
              })}
              {templates.length === 0 && !templatesLoading ? (
                <div className="card cardSoft" style={{ gridColumn: '1 / -1', textAlign: 'center' }}>
                  <div className="muted">暂无模板：点击下方按钮创建第一条模板。</div>
                </div>
              ) : null}
            </div>

            <div className="actions" style={{ marginTop: 14 }}>
              <Button variant="primary" onClick={openCreateTemplate} disabled={templatesLoading}>
                新增模板
              </Button>
            </div>
          </>
        ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>路由规则（Routing Rules）</CardTitle>
            <CardDescription>将不同服务/环境/策略类型路由到指定通知渠道；留空字段表示全匹配。</CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button onClick={() => setRulesOpen((prev) => !prev)}>{rulesOpen ? '收起' : '展开'}</Button>
            <Button onClick={() => void loadRules()} disabled={rulesLoading}>
              刷新
            </Button>
          </div>
        </CardHeader>

        <CardContent>

        {rulesOpen ? (
          <>
            <Alert variant="error" message={rulesError} onDismiss={() => setRulesError(null)} />
            <Alert variant="success" message={rulesNotice} onDismiss={() => setRulesNotice(null)} />
            <Alert variant="info" message={rulesLoading ? '处理中...' : null} />
            <Alert
              variant="warning"
              message={!rulesLoading && items.length === 0 ? '暂无通知渠道：请先创建一个渠道。' : null}
            />

            <div className="grid" style={{ marginTop: 12 }}>
              {rules.map((rule) => {
                const channelName = rule.channelName ?? channelMap[rule.channelId]?.name ?? `#${rule.channelId}`;
                const templateLabel = rule.templateType
                  ? policyTemplateMap[rule.templateType]?.displayName ?? rule.templateType
                  : null;
                return (
                  <div key={rule.id} className="card cardSoft">
                    <div className="cardHeader">
                      <div>
                        <div className="cardTitle">{fallbackText(rule.name, '未命名路由')}</div>
                        <div className="muted" style={{ marginTop: 4 }}>
                          {formatRuleMatch(rule, templateLabel)}
                        </div>
                      </div>
                      <span className={`badge ${rule.enabled ? 'badgeGreen' : 'badgeOrange'}`}>{rule.enabled ? '启用' : '停用'}</span>
                    </div>
                    <div className="cardMeta" style={{ marginTop: 8 }}>
                      <span className="badge">{channelName}</span>
                      <span className="badge">{templateLabel ?? '全部策略'}</span>
                    </div>
                    <div className="muted" style={{ marginTop: 8 }}>
                      创建时间 {formatTs(rule.createdAt)}
                    </div>
                    <div className="actions" style={{ marginTop: 12 }}>
                      <Button onClick={() => openEditRule(rule)} disabled={rulesLoading}>
                        编辑
                      </Button>
                      <Button
                        variant={rule.enabled ? 'danger' : 'primary'}
                        onClick={() => void toggleRuleEnabled(rule.id, rule.enabled)}
                        disabled={rulesLoading}
                      >
                        {rule.enabled ? '停用' : '启用'}
                      </Button>
                      <Button variant="danger" onClick={() => void deleteRule(rule.id)} disabled={rulesLoading}>
                        删除
                      </Button>
                    </div>
                  </div>
                );
              })}
              {rules.length === 0 && !rulesLoading ? (
                <div className="card cardSoft" style={{ gridColumn: '1 / -1', textAlign: 'center' }}>
                  <div className="muted">暂无路由规则：创建规则后可按服务/环境/策略路由。</div>
                </div>
              ) : null}
            </div>

            <div className="actions" style={{ marginTop: 14 }}>
              <Button variant="primary" onClick={openCreateRule} disabled={rulesLoading || items.length === 0}>
                新增规则
              </Button>
            </div>
          </>
        ) : null}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex flex-row items-start justify-between gap-4">
          <div className="space-y-1">
            <CardTitle>失败通知队列（DLQ）</CardTitle>
            <CardDescription>记录发送失败的通知，支持手动重试或标记处理完成。</CardDescription>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button onClick={() => setDlqOpen((prev) => !prev)}>{dlqOpen ? '收起' : '展开'}</Button>
            <Button onClick={() => void loadDlq(dlqFilter)} disabled={dlqLoading}>
              刷新
            </Button>
          </div>
        </CardHeader>

        <CardContent>

        {dlqOpen ? (
          <>
            <Alert variant="error" message={dlqError} onDismiss={() => setDlqError(null)} />
            <Alert variant="success" message={dlqNotice} onDismiss={() => setDlqNotice(null)} />
            <Alert variant="info" message={dlqLoading ? '处理中...' : null} />

            {dlqSummary ? (
              <div
                className="grid"
                style={{
                  marginTop: 12,
                  gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
                  gap: 10
                }}
              >
                <div className="card cardSoft">
                  <div className="muted">未处理</div>
                  <div style={{ fontWeight: 800, fontSize: 18 }}>{dlqSummary.openCount}</div>
                </div>
                <div className="card cardSoft">
                  <div className="muted">已处理</div>
                  <div style={{ fontWeight: 800, fontSize: 18 }}>{dlqSummary.resolvedCount}</div>
                </div>
                <div className="card cardSoft">
                  <div className="muted">总计</div>
                  <div style={{ fontWeight: 800, fontSize: 18 }}>{dlqSummary.totalCount}</div>
                </div>
                <div className="card cardSoft">
                  <div className="muted">最近一次失败</div>
                  <div style={{ fontWeight: 700 }}>{formatTs(dlqSummary.latestAttemptAt)}</div>
                </div>
                <div className="card cardSoft">
                  <div className="muted">最近未处理失败</div>
                  <div style={{ fontWeight: 700 }}>{formatTs(dlqSummary.latestOpenAttemptAt)}</div>
                </div>
              </div>
            ) : null}

            <div className="actions" style={{ marginTop: 12, flexWrap: 'wrap' }}>
              {(Object.keys(DLQ_FILTER_LABELS) as DlqFilter[]).map((key) => (
                <Button
                  key={key}
                  variant={dlqFilter === key ? 'primary' : 'default'}
                  onClick={() => setDlqFilter(key)}
                  disabled={dlqLoading}
                >
                  {DLQ_FILTER_LABELS[key]}
                </Button>
              ))}
              <label className="muted" style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                显示
                <Select value={String(dlqLimit)} onValueChange={(v) => setDlqLimit(Number(v))}>
                  <SelectTrigger className="h-9 w-[96px]">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {[50, 100, 200, 500].map((opt) => (
                      <SelectItem key={opt} value={String(opt)}>
                        {opt}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </label>
              <Button
                variant="primary"
                onClick={() => void retryAllDlq()}
                disabled={dlqLoading || dlqEntries.length === 0}
              >
                批量重试
              </Button>
              <Button onClick={() => void resolveAllDlq()} disabled={dlqLoading || dlqEntries.length === 0}>
                全部标记已处理
              </Button>
              <div className="muted" style={{ alignSelf: 'center' }}>
                {dlqEntries.length} 条
              </div>
            </div>

            <div className="grid" style={{ marginTop: 12 }}>
              {dlqEntries.map((entry) => {
                const templateLabel = entry.templateType
                  ? policyTemplateMap[entry.templateType]?.displayName ?? entry.templateType
                  : null;
                const channelLabel = entry.channelName ?? (entry.channelId ? `Channel #${entry.channelId}` : '未绑定渠道');
                const failurePreview = truncate(fallbackText(entry.failureReason, '暂无失败原因'), 160);
                return (
                  <div key={entry.id} className="card cardSoft">
                    <div className="cardHeader">
                      <div>
                        <div className="cardTitle">DLQ #{entry.id}</div>
                        <div className="muted" style={{ marginTop: 4 }}>
                          {EVENT_TYPE_LABELS[entry.eventType]} · {FORMAT_LABELS[entry.format]}
                        </div>
                      </div>
                      <span className={`badge ${entry.resolved ? 'badgeGreen' : 'badgeRed'}`}>
                        {entry.resolved ? '已处理' : '失败'}
                      </span>
                    </div>
                    <div className="cardMeta" style={{ marginTop: 8 }}>
                      <span className="badge">{channelLabel}</span>
                      {templateLabel ? <span className="badge">{templateLabel}</span> : null}
                    </div>
                    <div className="muted" style={{ marginTop: 8 }}>
                      失败时间 {formatTs(entry.lastAttemptAt ?? entry.createdAt)} · 重试 {entry.retryCount} 次
                    </div>
                    <div className="muted" style={{ marginTop: 6 }}>
                      失败原因：{failurePreview}
                    </div>
                    <details className="detailsBox" style={{ marginTop: 10 }}>
                      <summary>查看通知详情</summary>
                      <div className="stack" style={{ marginTop: 10 }}>
                        <div>
                          <div className="muted">标题</div>
                          <div className="code codeClamp" style={{ whiteSpace: 'pre-wrap' }}>
                            {fallbackText(entry.title, '（空标题）')}
                          </div>
                        </div>
                        <div>
                          <div className="muted">正文</div>
                          <div className="code codeClamp" style={{ whiteSpace: 'pre-wrap' }}>
                            {fallbackText(entry.body, '（空正文）')}
                          </div>
                        </div>
                        <div>
                          <div className="muted">Payload</div>
                          <div className="code codeClamp" style={{ whiteSpace: 'pre-wrap' }}>
                            {fallbackText(entry.payload, '（空 payload）')}
                          </div>
                        </div>
                        <div>
                          <div className="muted">完整失败原因</div>
                          <div className="code codeClamp" style={{ whiteSpace: 'pre-wrap' }}>
                            {fallbackText(entry.failureReason, '暂无失败原因')}
                          </div>
                        </div>
                      </div>
                    </details>
                    {entry.resolved ? (
                      <div className="muted" style={{ marginTop: 10 }}>
                        已于 {formatTs(entry.resolvedAt)} 处理
                      </div>
                    ) : (
                      <div className="actions" style={{ marginTop: 12 }}>
                        <Button variant="primary" onClick={() => void retryDlq(entry.id)} disabled={dlqLoading}>
                          重试
                        </Button>
                        <Button onClick={() => void resolveDlq(entry.id)} disabled={dlqLoading}>
                          标记已处理
                        </Button>
                      </div>
                    )}
                  </div>
                );
              })}
              {dlqEntries.length === 0 && !dlqLoading ? (
                <div className="card cardSoft" style={{ gridColumn: '1 / -1', textAlign: 'center' }}>
                  <div className="muted">暂无失败通知记录。</div>
                </div>
              ) : null}
            </div>
          </>
        ) : null}
        </CardContent>
      </Card>

      {channelModalOpen ? (
        <div className="modalOverlay" onClick={closeChannelModal}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modalHeader">
              <div className="modalTitle">{editingChannel ? '编辑通知渠道' : '新增通知渠道'}</div>
              <button type="button" className="modalClose" onClick={closeChannelModal} aria-label="关闭">
                ×
              </button>
            </div>
            <div className="modalBody">
              <Alert variant="error" message={error} onDismiss={() => setError(null)} />
              <Alert variant="success" message={notice} onDismiss={() => setNotice(null)} />
              <Alert variant="info" message={loading ? '处理中...' : null} />

              <div className="formGrid">
                <div className="formField">
                  <div className="muted">名称</div>
                  <input
                    value={channelDraft.name}
                    onChange={(e) =>
                      setChannelDraft((prev) => ({
                        ...prev,
                        name: e.target.value
                      }))
                    }
                    placeholder="例如：Team Alerts"
                  />
                </div>
                <div className="formField">
                  <div className="muted">类型</div>
                  <select
                    value={channelDraft.type}
                    onChange={(e) =>
                      setChannelDraft((prev) => ({
                        ...prev,
                        type: e.target.value as NotificationChannelType
                      }))
                    }
                  >
                    {CHANNEL_TYPE_OPTIONS.map((option) => (
                      <option key={option} value={option}>
                        {CHANNEL_TYPE_LABELS[option] ?? option}
                      </option>
                    ))}
                  </select>
                </div>

                {channelDraft.type === 'EMAIL' ? (
                  <>
                    <div className="formField">
                      <div className="muted">SMTP Host</div>
                      <input
                        value={channelDraft.smtpHost}
                        onChange={(e) =>
                          setChannelDraft((prev) => ({
                            ...prev,
                            smtpHost: e.target.value
                          }))
                        }
                        placeholder="smtp.example.com"
                      />
                    </div>
                    <div className="formField">
                      <div className="muted">SMTP Port</div>
                      <input
                        value={channelDraft.smtpPort}
                        onChange={(e) =>
                          setChannelDraft((prev) => ({
                            ...prev,
                            smtpPort: e.target.value
                          }))
                        }
                        placeholder="587"
                      />
                    </div>
                    <div className="formField">
                      <div className="muted">SMTP Username（可选）</div>
                      <input
                        value={channelDraft.smtpUsername}
                        onChange={(e) =>
                          setChannelDraft((prev) => ({
                            ...prev,
                            smtpUsername: e.target.value
                          }))
                        }
                        placeholder="username"
                      />
                    </div>
                    <div className="formField">
                      <div className="muted">SMTP Password（可选）</div>
                      <input
                        type="password"
                        value={channelDraft.smtpPassword}
                        onChange={(e) =>
                          setChannelDraft((prev) => ({
                            ...prev,
                            smtpPassword: e.target.value
                          }))
                        }
                        placeholder={editingChannel ? '留空保持原密码' : 'password'}
                      />
                      {needsChannelPassword ? (
                        <div className="inlineHint" style={{ color: '#b45309' }}>
                          已填写用户名，请补充密码。
                        </div>
                      ) : null}
                    </div>
                    <div className="formField">
                      <div className="muted">From</div>
                      <input
                        value={channelDraft.smtpFrom}
                        onChange={(e) =>
                          setChannelDraft((prev) => ({
                            ...prev,
                            smtpFrom: e.target.value
                          }))
                        }
                        placeholder="alerts@example.com"
                      />
                    </div>
                    <div className="formField">
                      <div className="muted">To</div>
                      <input
                        value={channelDraft.smtpTo}
                        onChange={(e) =>
                          setChannelDraft((prev) => ({
                            ...prev,
                            smtpTo: e.target.value
                          }))
                        }
                        placeholder="oncall@example.com"
                      />
                    </div>
                    <div className="formField" style={{ gridColumn: '1 / -1' }}>
                      <label style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                        <input
                          type="checkbox"
                          checked={channelDraft.smtpUseTls}
                          onChange={(e) =>
                            setChannelDraft((prev) => ({
                              ...prev,
                              smtpUseTls: e.target.checked
                            }))
                          }
                        />
                        <span className="muted">启用 TLS（STARTTLS/465）</span>
                      </label>
                    </div>
                  </>
                ) : (
                  <div className="formField" style={{ gridColumn: '1 / -1' }}>
                    <div className="muted">Webhook 地址</div>
                    <input
                      value={channelDraft.webhookUrl}
                      onChange={(e) =>
                        setChannelDraft((prev) => ({
                          ...prev,
                          webhookUrl: e.target.value
                        }))
                      }
                      placeholder={webhookPlaceholder(channelDraft.type)}
                    />
                    <div className="muted" style={{ fontSize: 12 }}>
                      {webhookHint(channelDraft.type)}
                    </div>
                  </div>
                )}
              </div>
            </div>
            <div className="modalFooter">
              {editingChannel ? (
                <button type="button" onClick={() => void testSend(editingChannel.id)} disabled={loading || !editingChannel.enabled}>
                  测试发送
                </button>
              ) : null}
              <button type="button" onClick={closeChannelModal}>
                取消
              </button>
              <button type="button" className="btnPrimary" onClick={() => void saveChannel()} disabled={loading || !canSaveChannel}>
                {editingChannel ? '保存修改' : '创建渠道'}
              </button>
            </div>
          </div>
        </div>
      ) : null}

      {templateModalOpen ? (
        <div className="modalOverlay" onClick={closeTemplateModal}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modalHeader">
              <div className="modalTitle">{editingTemplate ? '编辑模板' : '新增模板'}</div>
              <button type="button" className="modalClose" onClick={closeTemplateModal} aria-label="关闭">
                ×
              </button>
            </div>
            <div className="modalBody">
              <Alert variant="error" message={templatesError} onDismiss={() => setTemplatesError(null)} />
              <div className="formGrid">
                <div className="formField">
                  <div className="muted">事件类型</div>
                  <select
                    value={templateDraft.eventType}
                    onChange={(e) =>
                      setTemplateDraft((prev) => ({
                        ...prev,
                        eventType: e.target.value as NotificationEventType
                      }))
                    }
                  >
                    {EVENT_TYPE_OPTIONS.map((opt) => (
                      <option key={opt} value={opt}>
                        {EVENT_TYPE_LABELS[opt]}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="formField">
                  <div className="muted">格式</div>
                  <select
                    value={templateDraft.format}
                    onChange={(e) =>
                      setTemplateDraft((prev) => ({
                        ...prev,
                        format: e.target.value as NotificationTemplateFormat
                      }))
                    }
                  >
                    {FORMAT_OPTIONS.map((opt) => (
                      <option key={opt} value={opt}>
                        {FORMAT_LABELS[opt]}
                      </option>
                    ))}
                  </select>
                </div>
              </div>
              <div className="formField">
                <div className="muted">标题模板（可选）</div>
                <input
                  value={templateDraft.titleTemplate}
                  onChange={(e) =>
                    setTemplateDraft((prev) => ({
                      ...prev,
                      titleTemplate: e.target.value
                    }))
                  }
                  placeholder="留空使用默认标题"
                />
              </div>
              <div className="formField">
                <div className="muted">正文模板</div>
                <textarea
                  rows={8}
                  value={templateDraft.bodyTemplate}
                  onChange={(e) =>
                    setTemplateDraft((prev) => ({
                      ...prev,
                      bodyTemplate: e.target.value
                    }))
                  }
                  placeholder="请输入正文模板内容"
                />
              </div>
              <div className="formField">
                <div className="muted">可用变量</div>
                <div className="tokenList">
                  {templateTokenHints.map((token) => (
                    <span key={token} className="tokenPill">
                      {token}
                    </span>
                  ))}
                </div>
                <div className="inlineHint">变量以 {'{{name}}'} 形式替换，未匹配的字段会保留原样。</div>
              </div>
              <div className="formField" style={{ gridColumn: '1 / -1' }}>
                <div className="muted">示例模板</div>
                <div className="card cardSoft" style={{ padding: 12 }}>
                  <div className="muted" style={{ fontSize: 12 }}>
                    标题
                  </div>
                  <div className="code" style={{ marginTop: 6, whiteSpace: 'pre-wrap' }}>
                    {templateExample.title}
                  </div>
                  <div className="muted" style={{ fontSize: 12, marginTop: 10 }}>
                    正文
                  </div>
                  <div className="code" style={{ marginTop: 6, whiteSpace: 'pre-wrap' }}>
                    {templateExample.body}
                  </div>
                </div>
                <div className="inlineHint">点击“使用示例”可直接填充，再按需修改。</div>
              </div>
            </div>
            <div className="modalFooter">
              <button type="button" onClick={applyTemplateExample} disabled={templatesLoading}>
                使用示例
              </button>
              <button type="button" onClick={closeTemplateModal}>
                取消
              </button>
              <button type="button" className="btnPrimary" onClick={() => void saveTemplate()} disabled={templatesLoading || !canSaveTemplate}>
                保存模板
              </button>
            </div>
          </div>
        </div>
      ) : null}

      {ruleModalOpen ? (
        <div className="modalOverlay" onClick={closeRuleModal}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modalHeader">
              <div className="modalTitle">{editingRule ? '编辑路由规则' : '新增路由规则'}</div>
              <button type="button" className="modalClose" onClick={closeRuleModal} aria-label="关闭">
                ×
              </button>
            </div>
            <div className="modalBody">
              <Alert variant="error" message={rulesError} onDismiss={() => setRulesError(null)} />
              <div className="formGrid">
                <div className="formField">
                  <div className="muted">规则名称</div>
                  <input
                    value={ruleDraft.name}
                    onChange={(e) =>
                      setRuleDraft((prev) => ({
                        ...prev,
                        name: e.target.value
                      }))
                    }
                    placeholder="例如：生产环境告警"
                  />
                </div>
                <div className="formField">
                  <div className="muted">通知渠道</div>
                  <select
                    value={ruleDraft.channelId}
                    onChange={(e) =>
                      setRuleDraft((prev) => ({
                        ...prev,
                        channelId: e.target.value
                      }))
                    }
                  >
                    <option value="">请选择渠道</option>
                    {items.map((channel) => (
                      <option key={channel.id} value={String(channel.id)}>
                        {channel.name}
                      </option>
                    ))}
                  </select>
                </div>
                <div className="formField">
                  <div className="muted">服务名称（可选）</div>
                  <input
                    value={ruleDraft.serviceName}
                    onChange={(e) =>
                      setRuleDraft((prev) => ({
                        ...prev,
                        serviceName: e.target.value
                      }))
                    }
                    placeholder="例如：order-service"
                  />
                </div>
                <div className="formField">
                  <div className="muted">环境（可选）</div>
                  <input
                    value={ruleDraft.environment}
                    onChange={(e) =>
                      setRuleDraft((prev) => ({
                        ...prev,
                        environment: e.target.value
                      }))
                    }
                    placeholder="例如：prod"
                  />
                </div>
                <div className="formField" style={{ gridColumn: '1 / -1' }}>
                  <div className="muted">策略类型（可选）</div>
                  <select
                    value={ruleDraft.templateType}
                    onChange={(e) =>
                      setRuleDraft((prev) => ({
                        ...prev,
                        templateType: e.target.value
                      }))
                    }
                  >
                    <option value="">全部策略</option>
                    {policyTemplates.map((template) => (
                      <option key={template.type} value={template.type}>
                        {template.displayName}
                      </option>
                    ))}
                  </select>
                  {selectedRuleTemplate ? (
                    <div className="inlineHint">
                      {selectedRuleTemplate.description} | {selectedRuleTemplate.triggerCondition}
                    </div>
                  ) : (
                    <div className="inlineHint">留空表示所有策略类型都匹配。</div>
                  )}
                </div>
              </div>
            </div>
            <div className="modalFooter">
              <button type="button" onClick={closeRuleModal}>
                取消
              </button>
              <button type="button" className="btnPrimary" onClick={() => void saveRule()} disabled={rulesLoading || !canSaveRule}>
                保存规则
              </button>
            </div>
          </div>
        </div>
      ) : null}
    </main>
  );
}
