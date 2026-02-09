export type ApiResponse<T> = {
  code: number;
  message: string;
  data: T;
  t: number;
};

export const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_BASE_URL?.replace(/\/$/, '') ||
  (process.env.NODE_ENV === 'production' ? '' : 'http://localhost:8080');

async function request<T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown): Promise<T> {
  const url = `${API_BASE_URL}${path}`;

  let res: Response;
  try {
    res = await fetch(url, {
      method,
      headers: {
        Accept: 'application/json',
        'Content-Type': 'application/json'
      },
      body: body === undefined ? undefined : JSON.stringify(body)
    });
  } catch {
    throw new Error('无法连接后端：请确认后端已启动（run.ps1），或检查 NEXT_PUBLIC_API_BASE_URL。');
  }

  if (res.status === 204) {
    return undefined as T;
  }

  const contentType = res.headers.get('content-type') || '';
  const looksJson = contentType.includes('application/json') || contentType.includes('application/problem+json');

  let json: ApiResponse<T> | null = null;
  let text: string | null = null;

  if (looksJson) {
    try {
      json = (await res.json()) as ApiResponse<T>;
    } catch {
      json = null;
    }
  }

  if (!json) {
    try {
      text = await res.text();
    } catch {
      text = null;
    }
  }

  if (!res.ok) {
    throw new Error(json?.message || text || `Request failed: ${res.status}`);
  }

  if (!json) {
    throw new Error('API 返回了非 JSON 响应：请确认后端路由与前端 API_BASE_URL 配置。');
  }

  if (json.code !== 0) {
    throw new Error(json.message || `Request failed: ${res.status}`);
  }

  return json.data;
}

export function apiGet<T>(path: string): Promise<T> {
  return request<T>('GET', path);
}

export function apiPost<T>(path: string, body?: unknown): Promise<T> {
  return request<T>('POST', path, body);
}

export function apiPut<T>(path: string, body?: unknown): Promise<T> {
  return request<T>('PUT', path, body);
}

export function apiDelete<T>(path: string): Promise<T> {
  return request<T>('DELETE', path);
}
