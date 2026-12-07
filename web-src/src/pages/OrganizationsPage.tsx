import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import {
  ApiError,
  listOrganizationTags,
  listOrganizations,
} from '../api/organizations'
import CircularCarousel, {
  type CircularCarouselHandle,
  type CircularCarouselItem,
} from '../components/CircularCarousel'
import { useTheme } from '../theme/ThemeContext'
import { paletteOf } from '../theme/appearance'
import type { Organization, TagSummary } from '../types/organization'
import { compareOrgNames } from '../utils/orgSort'
import { formatRating } from '../utils/rating'
import './OrganizationsPage.css'
import '../components/TagInput.css'

const PAGE_SIZE = 20
const DIRECTORY_PAGE_SIZE = 100
const SEARCH_DEBOUNCE_MS = 300

function logoPlaceholder(name: string): string {
  const letter = (name.charAt(0) || '?').toUpperCase()
  const svg = `
<svg xmlns="http://www.w3.org/2000/svg" width="900" height="900" viewBox="0 0 900 900">
  <rect width="900" height="900" fill="#161616"/>
  <rect x="48" y="48" width="804" height="804" fill="none" stroke="#2f2f2f" stroke-width="2"/>
  <text x="450" y="510" text-anchor="middle" fill="#cfcfcf"
    font-family="Georgia, Times New Roman, serif" font-size="280">${letter}</text>
</svg>`.trim()
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`
}

function toCarouselItem(org: Organization): CircularCarouselItem {
  const rating = formatRating(org.rating)
  const tags = (org.tags ?? []).join(', ')
  return {
    src: org.logoUrl || logoPlaceholder(org.name),
    // рейтинг у каталозі (FR-064): у підписі картки й для скрінрідера
    alt: `Логотип ${org.name}. Рейтинг: ${rating}${tags ? `. Теги: ${tags}` : ''}`,
    title: org.name,
    subtitle: tags ? `${rating} · ${tags}` : rating,
  }
}

async function fetchAllOrganizations(
  q?: string,
  tag?: string,
): Promise<{ data: Organization[]; total: number }> {
  const all: Organization[] = []
  let offset = 0
  let total = 0
  let hasMore = true

  while (hasMore) {
    const page = await listOrganizations({
      limit: DIRECTORY_PAGE_SIZE,
      offset,
      q: q || undefined,
      tag: tag || undefined,
    })
    all.push(...page.data)
    total = page.pagination.total
    hasMore = page.pagination.hasMore
    offset += page.data.length
    if (page.data.length === 0) break
  }

  return { data: all, total }
}

function OrganizationsPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const selectedTag = searchParams.get('tag') ?? ''
  const { appearance } = useTheme()
  const [searchInput, setSearchInput] = useState('')
  const [query, setQuery] = useState('')
  const [organizations, setOrganizations] = useState<Organization[]>([])
  const [tagCatalog, setTagCatalog] = useState<TagSummary[]>([])
  const [hasMore, setHasMore] = useState(false)
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [reloadToken, setReloadToken] = useState(0)
  const requestIdRef = useRef(0)
  const carouselRef = useRef<CircularCarouselHandle>(null)

  const fadeColor = paletteOf(
    appearance.theme,
    appearance.accent,
    appearance.accentStyle,
  ).appSurface

  useEffect(() => {
    const timeout = window.setTimeout(() => {
      setQuery(searchInput.trim())
    }, SEARCH_DEBOUNCE_MS)

    return () => window.clearTimeout(timeout)
  }, [searchInput])

  useEffect(() => {
    let cancelled = false
    void listOrganizationTags()
      .then((tags) => {
        if (!cancelled) setTagCatalog(tags)
      })
      .catch(() => {
        if (!cancelled) setTagCatalog([])
      })
    return () => {
      cancelled = true
    }
  }, [reloadToken])

  useEffect(() => {
    const requestId = ++requestIdRef.current
    let cancelled = false

    async function load() {
      setLoading(true)
      setError(null)
      setOrganizations([])
      setHasMore(false)
      setTotal(0)

      try {
        const { data, total: nextTotal } = await fetchAllOrganizations(
          query || undefined,
          selectedTag || undefined,
        )
        if (cancelled || requestId !== requestIdRef.current) return

        setOrganizations(data)
        setHasMore(false)
        setTotal(nextTotal)
      } catch (err) {
        if (cancelled || requestId !== requestIdRef.current) return

        const message =
          err instanceof ApiError
            ? `Не вдалося завантажити (${err.status})`
            : 'Не вдалося завантажити організації'
        setError(message)
      } finally {
        if (!cancelled && requestId === requestIdRef.current) {
          setLoading(false)
        }
      }
    }

    void load()

    return () => {
      cancelled = true
    }
  }, [query, selectedTag, reloadToken])

  const setTagFilter = useCallback(
    (tag: string) => {
      const next = new URLSearchParams(searchParams)
      if (!tag || tag === selectedTag) next.delete('tag')
      else next.set('tag', tag)
      setSearchParams(next, { replace: true })
    },
    [searchParams, selectedTag, setSearchParams],
  )

  const loadMore = useCallback(async () => {
    if (loading || loadingMore || !hasMore) return

    const requestId = ++requestIdRef.current
    setLoadingMore(true)
    setError(null)

    try {
      const page = await listOrganizations({
        limit: PAGE_SIZE,
        offset: organizations.length,
        q: query || undefined,
        tag: selectedTag || undefined,
      })
      if (requestId !== requestIdRef.current) return

      setOrganizations((prev) => [...prev, ...page.data])
      setHasMore(page.pagination.hasMore)
      setTotal(page.pagination.total)
    } catch (err) {
      if (requestId !== requestIdRef.current) return
      const message =
        err instanceof ApiError
          ? `Не вдалося завантажити (${err.status})`
          : 'Не вдалося завантажити організації'
      setError(message)
    } finally {
      if (requestId === requestIdRef.current) {
        setLoadingMore(false)
      }
    }
  }, [hasMore, loading, loadingMore, organizations.length, query, selectedTag])

  const retry = useCallback(() => {
    setReloadToken((token) => token + 1)
  }, [])

  const carouselItems = useMemo(
    () => organizations.map(toCarouselItem),
    [organizations],
  )

  const sortedDirectory = useMemo(
    () => [...organizations].sort(compareOrgNames),
    [organizations],
  )

  const carouselIndexById = useMemo(() => {
    const map = new Map<string, number>()
    organizations.forEach((org, index) => map.set(org.id, index))
    return map
  }, [organizations])

  const focusOrgInCarousel = useCallback((orgId: string) => {
    const index = carouselIndexById.get(orgId)
    if (index === undefined) return
    carouselRef.current?.focusIndex(index)
  }, [carouselIndexById])

  const showEmpty =
    !loading && !error && organizations.length === 0 && !loadingMore
  const showCarousel = organizations.length > 0

  return (
    <main className="orgs-page">
      <div className="orgs-page__inner">
        <div className="orgs-page__heading">
          <h1 className="orgs-page__title">Організації</h1>
          <div className="orgs-page__toolbar">
            <label className="orgs-search">
              <span className="orgs-search__label">Пошук</span>
              <input
                className="orgs-search__input"
                type="search"
                value={searchInput}
                onChange={(event) => setSearchInput(event.target.value)}
                placeholder="Назва або slug…"
                autoComplete="off"
                spellCheck={false}
              />
            </label>
            {!loading && !error && total > 0 ? (
              <p className="orgs-page__meta" aria-live="polite">
                Знайдено: {total}
              </p>
            ) : null}
          </div>
          {tagCatalog.length > 0 ? (
            <div className="orgs-tag-filter" aria-label="Фільтр за тегом">
              <span className="orgs-tag-filter__label">Теги</span>
              {tagCatalog.map((tag) => (
                <button
                  key={tag.name}
                  type="button"
                  className="tag-chip"
                  aria-pressed={selectedTag === tag.name}
                  onClick={() => setTagFilter(tag.name)}
                >
                  {tag.name} ({tag.organizations})
                </button>
              ))}
            </div>
          ) : null}
        </div>

        {loading && <p className="orgs-page__status">Завантаження…</p>}

        {!loading && error && organizations.length === 0 && (
          <div className="orgs-page__status-block" role="alert">
            <p className="orgs-page__status orgs-page__status--error">{error}</p>
            <button type="button" className="orgs-btn" onClick={retry}>
              Спробувати знову
            </button>
          </div>
        )}

        {showEmpty && (
          <p className="orgs-page__status">
            {query || selectedTag
              ? `Нічого не знайдено${query ? ` за запитом «${query}»` : ''}${selectedTag ? ` з тегом «${selectedTag}»` : ''}.`
              : 'Поки немає організацій.'}
          </p>
        )}

        {showCarousel && (
          <>
            <div className="orgs-page__stage">
              <nav className="orgs-directory" aria-label="Алфавітний список">
                <ul className="orgs-directory__list">
                  {sortedDirectory.map((org) => (
                    <li key={org.id} className="orgs-directory__item">
                      <Link
                        to={`/organizations/${org.id}`}
                        className="orgs-directory__link"
                        onMouseEnter={() => focusOrgInCarousel(org.id)}
                        onFocus={() => focusOrgInCarousel(org.id)}
                      >
                        {org.name}
                        {(org.tags ?? []).length > 0 ? (
                          <span className="orgs-directory__tags">
                            {' '}
                            · {(org.tags ?? []).join(', ')}
                          </span>
                        ) : null}
                      </Link>
                    </li>
                  ))}
                </ul>
              </nav>

              <div className="orgs-page__carousel">
                <CircularCarousel
                  ref={carouselRef}
                  items={carouselItems}
                  preset="cylinder"
                  intro="rise"
                  cardWidth={220}
                  aspectRatio={1}
                  speed={14}
                  captions={false}
                  gap={25}
                  tilt={-5}
                  curve={1}
                  perspective={2500}
                  autoplay="drift"
                  interval={3}
                  direction="left"
                  momentum={0.6}
                  snap
                  pauseOnHover
                  focusOnClick
                  draggable
                  parallax={0.3}
                  stretch={0.5}
                  fadeColor={fadeColor}
                  depthFade={0.55}
                  innerShade={0.6}
                  cornerRadius={12}
                  onItemClick={(_item, index) => {
                    const org = organizations.at(index)
                    if (org) navigate(`/organizations/${org.id}`)
                  }}
                />
              </div>
            </div>

            {error && (
              <div className="orgs-page__status-block" role="alert">
                <p className="orgs-page__status orgs-page__status--error">
                  {error}
                </p>
                <button type="button" className="orgs-btn" onClick={loadMore}>
                  Спробувати знову
                </button>
              </div>
            )}

            {!error && hasMore && (
              <div className="orgs-page__more">
                <button
                  type="button"
                  className="orgs-btn"
                  onClick={() => void loadMore()}
                  disabled={loadingMore}
                >
                  {loadingMore ? 'Завантаження…' : 'Показати ще'}
                </button>
              </div>
            )}
          </>
        )}
      </div>
    </main>
  )
}

export default OrganizationsPage
