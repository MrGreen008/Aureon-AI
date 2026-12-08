export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, detail: string) {
    super(detail);
    this.status = status;
  }
}

export async function api<T>(path: string, options: RequestInit = {}, timeout = 10_000): Promise<T> {
  const timer = AbortSignal.timeout(timeout);
  const signal = options.signal ? AbortSignal.any([options.signal, timer]) : timer;
  const response = await fetch(`/api/v1${path}`, { ...options, cache: 'no-store', signal });
  if (!response.ok) {
    const problem = response.headers.get('content-type')?.includes('application/problem+json')
      ? await response.json().catch(() => null) : null;
    const detail = typeof problem?.detail === 'string' ? problem.detail : '';
    throw new ApiError(response.status, detail);
  }
  const body = await response.text();
  return (body ? JSON.parse(body) : undefined) as T;
}

export function errorMessage(error: unknown, fallback: string) {
  if (!(error instanceof ApiError)) return fallback;
  if (error.message) return error.message;
  if (error.status === 413) return 'The file is too large. Use a file of at most 10 MiB.';
  if (error.status === 429) return 'PaperPilot is busy. Try again shortly.';
  return fallback;
}
