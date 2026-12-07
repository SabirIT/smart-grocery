import axios, { AxiosError } from 'axios';
import type { ApiErrorResponse, SystemHealthResponse } from '../types/api';

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  withCredentials: true,
  timeout: 20000,
  headers: {
    'Content-Type': 'application/json',
    'X-Requested-With': 'XMLHttpRequest',
  },
});

let unauthorizedHandler: (() => void) | null = null;

export function registerUnauthorizedHandler(handler: () => void) {
  unauthorizedHandler = handler;
}

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiErrorResponse>) => {
    const status = error.response?.status;
    const reqUrl = error.config?.url ?? '';
    if (
      status === 401 &&
      !reqUrl.includes('/auth/login') &&
      !reqUrl.includes('/auth/setup-admin') &&
      !reqUrl.includes('/auth/setup-status') &&
      !reqUrl.includes('/auth/me')
    ) {
      unauthorizedHandler?.();
    }
    return Promise.reject(error);
  }
);

export function getApiErrorMessage(err: unknown, fallback = 'Operation failed'): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as Partial<ApiErrorResponse> | undefined;
    if (data?.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
      const firstFields = Object.entries(data.fieldErrors)
        .slice(0, 3)
        .map(([field, msg]) => `${field}: ${msg}`)
        .join(' · ');
      return data.message ? `${data.message} (${firstFields})` : firstFields;
    }
    if (data?.message) {
      return data.message;
    }
    if (!err.response) {
      return `Unable to reach backend at ${API_BASE_URL}. Confirm the Spring Boot server is running.`;
    }
    return `${err.response.status} ${err.response.statusText || fallback}`;
  }
  if (err instanceof Error && err.message) {
    return err.message;
  }
  return fallback;
}

export async function fetchBlobUrl(path: string, params?: Record<string, unknown>): Promise<string> {
  const response = await apiClient.get<Blob>(path, {
    params,
    responseType: 'blob',
  });
  return URL.createObjectURL(response.data);
}

export async function downloadPdfFile(
  path: string,
  filename: string,
  params?: Record<string, unknown>
): Promise<void> {
  const response = await apiClient.get<Blob>(path, {
    params,
    responseType: 'blob',
  });
  const url = URL.createObjectURL(response.data);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function fetchSystemHealth(): Promise<SystemHealthResponse> {
  const { data } = await apiClient.get<SystemHealthResponse>('/system/health');
  return data;
}

export type { SystemHealthResponse };
