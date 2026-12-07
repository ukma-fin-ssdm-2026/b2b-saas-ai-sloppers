import type {
  CreateSourcePayload,
  ScraperSource,
  UpdateSourcePayload,
} from '../types/source'
import { apiFetch } from './client'

export function listSources(organizationId: string): Promise<ScraperSource[]> {
  return apiFetch<ScraperSource[]>(
    `/organizations/${encodeURIComponent(organizationId)}/sources`,
  )
}

export function addSource(
  organizationId: string,
  payload: CreateSourcePayload,
): Promise<ScraperSource> {
  return apiFetch<ScraperSource>(
    `/organizations/${encodeURIComponent(organizationId)}/sources`,
    {
      method: 'POST',
      body: JSON.stringify(payload),
    },
  )
}

export function updateSource(
  organizationId: string,
  sourceId: string,
  payload: UpdateSourcePayload,
): Promise<ScraperSource> {
  return apiFetch<ScraperSource>(
    `/organizations/${encodeURIComponent(organizationId)}/sources/${encodeURIComponent(sourceId)}`,
    {
      method: 'PATCH',
      body: JSON.stringify(payload),
    },
  )
}

export function deleteSource(
  organizationId: string,
  sourceId: string,
): Promise<void> {
  return apiFetch<void>(
    `/organizations/${encodeURIComponent(organizationId)}/sources/${encodeURIComponent(sourceId)}`,
    {
      method: 'DELETE',
    },
  )
}
