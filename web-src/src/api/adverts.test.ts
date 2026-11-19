<<<<<<< HEAD
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearSession, createSession, writeSession } from '../auth/session'
=======
import { afterEach, describe, expect, it, vi } from 'vitest'
>>>>>>> 287ab71 (fix: clear Sonar reliability findings and cover board/auth UI)
import {
  closeAdvert,
  createAdvert,
  deleteAdvert,
  getAdvert,
<<<<<<< HEAD
  listAdverts,
  listMyAdverts,
  listRepliedAdverts,
} from './adverts'
import type { Advert } from '../types/advert'

const ADVERT_ID = 'b1000000-0000-4000-8000-000000000001'

const advert: Advert = {
  id: ADVERT_ID,
  type: 'TEAM',
  title: 'Шукаю бекендера на хакатон',
  description: 'Бракує Java/Spring',
  slots: 2,
  deadline: '2026-11-20T18:00:00+02:00',
  status: 'ACTIVE',
  own: false,
  createdAt: '2026-11-16T12:00:00+02:00',
  contact: null,
  authorName: 'Теодора Гречко',
  myReplyStatus: null,
}

const page = {
  data: [advert],
  pagination: { offset: 0, limit: 20, total: 1, hasMore: false },
}

function stubFetch(response: Partial<Response> = {}) {
=======
  listAdvertReplies,
  listAdverts,
  listMyAdverts,
  listRepliedAdverts,
  replyToAdvert,
  confirmAdvertReply,
  rejectAdvertReply,
  withdrawAdvertReply,
} from './adverts'
import type { Advert, OffsetPageAdvert } from '../types/advert'

const sampleAdvert: Advert = {
  id: 'b1000000-0000-4000-8000-000000000001',
  type: 'TEAM',
  title: 'Шукаю бекендера',
  description: 'Java',
  slots: 2,
  deadline: '2026-12-01T12:00:00+02:00',
  status: 'ACTIVE',
  contact: null,
  own: false,
  authorName: null,
  myReplyStatus: null,
  myReplyId: null,
  createdAt: '2026-11-01T12:00:00+02:00',
}

const emptyPage: OffsetPageAdvert = {
  data: [],
  pagination: { offset: 0, limit: 20, total: 0, hasMore: false },
}

function mockFetch(json: unknown = emptyPage) {
>>>>>>> 287ab71 (fix: clear Sonar reliability findings and cover board/auth UI)
  const fetchMock = vi.fn().mockResolvedValue({
    ok: true,
    status: 200,
    headers: new Headers({ 'Content-Type': 'application/json' }),
<<<<<<< HEAD
    json: async () => page,
    text: async () => '',
    ...response,
=======
    json: async () => json,
    text: async () => '',
>>>>>>> 287ab71 (fix: clear Sonar reliability findings and cover board/auth UI)
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

<<<<<<< HEAD
function callOf(mock: ReturnType<typeof stubFetch>) {
  const [url, init] = mock.mock.calls[0] as [string, RequestInit]
  return { url, init }
}

beforeEach(() => {
  writeSession(createSession('student@ukma.edu.ua', 'student', 'jwt'))
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearSession()
})

describe('listAdverts', () => {
  it('без параметрів — чистий шлях', async () => {
    const fetchMock = stubFetch()

    await expect(listAdverts()).resolves.toEqual(page)
    expect(callOf(fetchMock).url).toBe('/api/v1/adverts')
  })

  it('фільтр за типом і пагінація', async () => {
    const fetchMock = stubFetch()

    await listAdverts({ type: 'LEISURE', limit: 50, offset: 100 })

    const url = new URL(callOf(fetchMock).url, 'http://localhost')
    expect(url.searchParams.get('type')).toBe('LEISURE')
    expect(url.searchParams.get('limit')).toBe('50')
    expect(url.searchParams.get('offset')).toBe('100')
  })

  it('offset=0 не губиться як falsy', async () => {
    const fetchMock = stubFetch()

    await listAdverts({ offset: 0 })

    expect(callOf(fetchMock).url).toContain('offset=0')
  })
})

describe('свої та відгукнуті', () => {
  it('mine — окремий шлях', async () => {
    const fetchMock = stubFetch()

    await listMyAdverts({ limit: 10 })

    const url = new URL(callOf(fetchMock).url, 'http://localhost')
    expect(url.pathname).toBe('/api/v1/adverts/mine')
    expect(url.searchParams.get('limit')).toBe('10')
  })

  it('replied — окремий шлях', async () => {
    const fetchMock = stubFetch()

    await listRepliedAdverts()

    expect(callOf(fetchMock).url).toBe('/api/v1/adverts/replied')
  })
})

describe('одне оголошення', () => {
  it('getAdvert', async () => {
    const fetchMock = stubFetch({ json: async () => advert })

    await expect(getAdvert(ADVERT_ID)).resolves.toEqual(advert)
    expect(callOf(fetchMock).url).toBe(`/api/v1/adverts/${ADVERT_ID}`)
  })

  it('contact приходить null, поки відгук не підтверджено (FR-049)', async () => {
    stubFetch({ json: async () => advert })

    await expect(getAdvert(ADVERT_ID)).resolves.toMatchObject({
      contact: null,
    })
  })

  it('createAdvert надсилає POST з усіма полями', async () => {
    const fetchMock = stubFetch({ status: 201, json: async () => advert })

    await createAdvert({
      type: 'TEAM',
      title: 'Шукаю бекендера на хакатон',
      description: 'Бракує Java/Spring',
      slots: 2,
      deadline: '2026-11-20T18:00:00+02:00',
      contact: '@hackathon_seeker',
    })

    const { url, init } = callOf(fetchMock)
    expect(url).toBe('/api/v1/adverts')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body as string)).toEqual({
      type: 'TEAM',
      title: 'Шукаю бекендера на хакатон',
      description: 'Бракує Java/Spring',
      slots: 2,
      deadline: '2026-11-20T18:00:00+02:00',
      contact: '@hackathon_seeker',
    })
  })

  it('дедлайн у минулому — 400 від бекенду', async () => {
    stubFetch({
      ok: false,
      status: 400,
      text: async () =>
        '{"error":{"code":"VALIDATION_ERROR","details":[{"field":"deadline"}]}}',
    })

    await expect(
      createAdvert({
        type: 'TEAM',
        title: 'Назва',
        description: 'Опис',
        slots: 1,
        deadline: '2020-01-01T00:00:00+02:00',
        contact: '@x',
      }),
    ).rejects.toMatchObject({ name: 'ApiError', status: 400 })
  })

  it('closeAdvert — POST на /close', async () => {
    const fetchMock = stubFetch({
      json: async () => ({ ...advert, status: 'CLOSED' }),
    })

    await expect(closeAdvert(ADVERT_ID)).resolves.toMatchObject({
      status: 'CLOSED',
    })
    expect(callOf(fetchMock).url).toBe(`/api/v1/adverts/${ADVERT_ID}/close`)
    expect(callOf(fetchMock).init.method).toBe('POST')
  })

  it('deleteAdvert — DELETE на 204', async () => {
    const fetchMock = stubFetch({ status: 204, headers: new Headers() })

    await expect(deleteAdvert(ADVERT_ID)).resolves.toBeUndefined()
    expect(callOf(fetchMock).init.method).toBe('DELETE')
=======
afterEach(() => {
  vi.unstubAllGlobals()
})

describe('adverts API', () => {
  it('listAdverts builds query with type and paging', async () => {
    const fetchMock = mockFetch()
    await listAdverts({ type: 'LEISURE', offset: 20, limit: 10 })
    expect(fetchMock.mock.calls[0]?.[0]).toBe(
      '/api/v1/adverts?type=LEISURE&offset=20&limit=10',
    )
  })

  it('listMyAdverts and listRepliedAdverts hit scoped paths', async () => {
    const fetchMock = mockFetch()
    await listMyAdverts({ offset: 0, limit: 5 })
    await listRepliedAdverts()
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/v1/adverts/mine?offset=0&limit=5')
    expect(fetchMock.mock.calls[1]?.[0]).toBe('/api/v1/adverts/replied')
  })

  it('get/create/close/delete advert', async () => {
    const fetchMock = mockFetch(sampleAdvert)
    await getAdvert(sampleAdvert.id)
    await createAdvert({
      type: 'TEAM',
      title: 't',
      description: 'd',
      slots: 1,
      deadline: sampleAdvert.deadline,
      contact: '@x',
    })
    await closeAdvert(sampleAdvert.id)
    await deleteAdvert(sampleAdvert.id)

    expect(fetchMock.mock.calls[0]?.[0]).toBe(`/api/v1/adverts/${sampleAdvert.id}`)
    expect(fetchMock.mock.calls[1]?.[1]).toMatchObject({ method: 'POST' })
    expect(fetchMock.mock.calls[2]?.[0]).toContain('/close')
    expect(fetchMock.mock.calls[3]?.[1]).toMatchObject({ method: 'DELETE' })
  })

  it('reply lifecycle endpoints', async () => {
    const fetchMock = mockFetch({ id: 'r1' })
    await listAdvertReplies('a1')
    await replyToAdvert('a1', '  hi  ')
    await confirmAdvertReply('a1', 'r1')
    await rejectAdvertReply('a1', 'r1')
    await withdrawAdvertReply('a1', 'r1')

    expect(fetchMock.mock.calls.map((c) => String(c[0]))).toEqual([
      '/api/v1/adverts/a1/replies',
      '/api/v1/adverts/a1/replies',
      '/api/v1/adverts/a1/replies/r1/confirm',
      '/api/v1/adverts/a1/replies/r1/reject',
      '/api/v1/adverts/a1/replies/r1/withdraw',
    ])
    const replyBody = JSON.parse(
      String((fetchMock.mock.calls[1]?.[1] as RequestInit).body),
    )
    expect(replyBody).toEqual({ message: 'hi' })
>>>>>>> 287ab71 (fix: clear Sonar reliability findings and cover board/auth UI)
  })
})
