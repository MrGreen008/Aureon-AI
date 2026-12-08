import { api } from './api';

export type Analysis = {
  status: string;
  documentId: string;
  summary?: string;
  findings: { kind: string; value: string; confidence: string; evidence: { page: number; excerpt: string; documentId: string } }[];
  checklist: string[];
  limitations: string[];
};
export type Step = { id: string; service: string; operation: string; status: string; attempts: number };
export type Source = { id: string; title: string; url: string; publisher: string; jurisdiction: string };
export type Report = {
  summary: string;
  summaryMode?: string;
  language: 'en' | 'hi' | 'mr';
  intent?: string;
  limitations: string[];
  documents?: Analysis[];
  fraud?: { risk: string; explanation: string; indicators: { code: string; reason: string; reference?: { page: number } }[]; verificationSteps: string[]; limitations: string[] };
  resolution?: { status: string; steps: { id: string; title: string; instructions: string; sourceIds: string[] }[]; sources: Source[]; limitations: string[]; draft?: { subject: string; body: string; sourceIds: string[] } };
};
export type Workflow = { id: string; status: string; createdAt: string; documentIds?: string[]; steps: Step[]; result?: Report; caseId?: string };
export type Evidence = { id: string; fileName: string; sizeBytes: number; mediaType: string };
export type SavedCase = { id: string; title: string; status: string; revision: number; documentIds: string[]; actions: { id: string; title: string; completed: boolean }[] };
export type Page<T> = { items: T[]; nextCursor?: string };

export function workspaceRequest<T>(token: string, path: string, options: RequestInit = {}, timeout?: number) {
  const headers = new Headers(options.headers);
  headers.set('Authorization', 'Bearer ' + token);
  return api<T>(path, { ...options, headers }, timeout);
}

export function write(method: string, body: unknown, key?: string): RequestInit {
  return {
    method,
    headers: { 'Content-Type': 'application/json', ...(key ? { 'Idempotency-Key': key } : {}) },
    body: JSON.stringify(body),
  };
}

export async function uploadEvidence(token: string, files: File[], signal: AbortSignal, remember: (document: Evidence) => void) {
  for (const file of files) {
    const form = new FormData();
    form.set('file', file);
    remember(await workspaceRequest<Evidence>(token, '/documents', { method: 'POST', body: form, signal }, 60_000));
  }
}

export function fileError(files: File[], limit: number) {
  if (files.length > limit) return 'Choose up to ' + limit + ' files.';
  if (files.some(file => file.size < 1 || file.size > 10 * 1024 * 1024)) return 'Choose nonempty files of up to 10 MiB each.';
  return '';
}

export const evidenceAccept = '.pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg';
export const activeWorkflow = (workflow: Workflow) => workflow.status === 'queued' || workflow.status === 'running';
export const readable = (value: string) => value.replaceAll('_', ' ');
