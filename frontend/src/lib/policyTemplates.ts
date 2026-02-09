import { apiGet } from '@/lib/api';

export type PolicyTemplate = {
  type: string;
  displayName: string;
  defaultMultiplier: number;
  defaultMinSampleCount: number;
  defaultCooldownSeconds: number;
  description: string;
  triggerCondition: string;
  tuningTips: string;
};

export async function fetchPolicyTemplates(): Promise<PolicyTemplate[]> {
  return apiGet<PolicyTemplate[]>('/api/v1/policy-templates');
}

export function toPolicyTemplateMap(templates: PolicyTemplate[]): Record<string, PolicyTemplate> {
  const m: Record<string, PolicyTemplate> = {};
  for (const t of templates) {
    m[t.type] = t;
  }
  return m;
}
