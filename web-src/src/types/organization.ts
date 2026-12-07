import type { OffsetPage } from './pagination'
import type { RatingSummary } from './rating'

export interface Organization {
  id: string
  name: string
  slug: string
  autoPublish: boolean
  createdAt: string
  updatedAt: string
  description?: string
  contactEmail?: string
  instagramHandle?: string
  logoUrl?: string
  /** Lowercase tags, sorted (FR-019); empty when none */
  tags: string[]
  /** ISO timestamp when archived; null/undefined = active (FR-015) */
  archivedAt?: string | null
  /** Catalog/profile rating (FR-064); absent on create/update responses */
  rating?: RatingSummary
}

/** Tag dictionary entry for filters (FR-019). */
export interface TagSummary {
  name: string
  organizations: number
}

export type OffsetPageOrganization = OffsetPage<Organization>

export interface ListOrganizationsParams {
  offset?: number
  limit?: number
  q?: string
  /** Single tag filter (FR-019) */
  tag?: string
  /** Admin-only archived catalog (FR-015) */
  archived?: boolean
}

export interface OrganizationCreateRequest {
  name: string
  slug: string
  /** First head: registered + verified @ukma.edu.ua user (required by API). */
  headEmail: string
  description?: string
  instagramHandle?: string
  contactEmail?: string
  tags?: string[]
}

export interface OrganizationUpdateRequest {
  name?: string
  slug?: string
  description?: string
  instagramHandle?: string
  contactEmail?: string
  autoPublish?: boolean
  /** Replaces the whole set; omit to leave unchanged; [] clears */
  tags?: string[]
}
