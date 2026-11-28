export interface PvfSseProgress {
  stage?: string;
  percent: number;
  message: string;
}

function buildApiUrl(path: string): string {
  const base = (import.meta.env.VITE_API_URL || '/').replace(/\/+$/, '');
  const rel = path.startsWith('/') ? path : `/${path}`;
  return `${base}${rel}`;
}

export async function runPvfSse<T = any>(
  path: string,
  options: { method: 'POST' | 'DELETE'; body?: any },
  onProgress?: (progress: PvfSseProgress) => void
): Promise<T> {
  const token = localStorage.getItem('token');
  const headers: Record<string, string> = {
    Accept: 'text/event-stream',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  const resp = await fetch(buildApiUrl(path), {
    method: options.method,
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });

  if (!resp.ok) {
    let errMsg = `请求失败 (${resp.status})`;
    try {
      const text = await resp.text();
      if (text) {
        const parsed = JSON.parse(text);
        errMsg = parsed?.message || errMsg;
      }
    } catch {
      // ignore non-json error body
    }
    throw new Error(errMsg);
  }

  const reader = resp.body?.getReader();
  if (!reader) {
    throw new Error('浏览器不支持流式响应');
  }

  const decoder = new TextDecoder('utf-8');
  let buffer = '';
  let donePayload: any = null;
  let errorMessage = '';

  const processBlock = (block: string) => {
    const lines = block.split(/\r?\n/);
    let eventName = 'message';
    const dataLines: string[] = [];
    for (const line of lines) {
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trimStart());
      }
    }
    if (dataLines.length === 0) return;
    const rawData = dataLines.join('\n');
    let parsed: any = rawData;
    try {
      parsed = JSON.parse(rawData);
    } catch {
      // keep raw string
    }

    if (eventName === 'progress') {
      onProgress?.({
        stage: parsed?.stage,
        percent: Number(parsed?.percent ?? 0),
        message: String(parsed?.message || '处理中...'),
      });
    } else if (eventName === 'done') {
      donePayload = parsed;
    } else if (eventName === 'error') {
      errorMessage = String(parsed?.message || '操作失败');
    }
  };

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let sepIdx: number;
    while ((sepIdx = buffer.indexOf('\n\n')) !== -1) {
      const block = buffer.slice(0, sepIdx);
      buffer = buffer.slice(sepIdx + 2);
      if (block.trim()) processBlock(block);
    }
  }
  if (buffer.trim()) {
    processBlock(buffer);
  }

  if (errorMessage) {
    throw new Error(errorMessage);
  }
  if (donePayload !== null) {
    return (donePayload?.result ?? donePayload) as T;
  }
  throw new Error('SSE 连接提前结束');
}
