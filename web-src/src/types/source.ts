export type SourceType = 'INSTAGRAM'

export type RunStatus = 'SUCCESS' | 'FAILED'

export interface ScraperSource {
  id: string
  organizationId: string
  type: SourceType
  handle: string
  url: string
  enabled: boolean
  lastRunAt: string | null
  lastRunStatus: RunStatus | null
  lastError: string | null
  createdAt: string
  updatedAt: string
}

export interface CreateSourcePayload {
  account: string
  type?: SourceType
}

export interface UpdateSourcePayload {
  enabled: boolean
}
