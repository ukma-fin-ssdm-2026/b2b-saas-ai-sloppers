import { afterEach, describe, expect, it, vi } from 'vitest'
import { addSource, deleteSource, listSources, updateSource } from './sources'

function jsonResponse(body: unknown, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    headers: new Headers({ 'Content-Type': 'application/json' }),
    json: async () => body,
    text: async () => JSON.stringify(body),
  }
}

describe('sources api', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('calls GET/POST/PATCH/DELETE on /organizations/{id}/sources', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(jsonResponse([]))
      .mockResolvedValueOnce(jsonResponse({ id: 'src-1' }, 201))
      .mockResolvedValueOnce(jsonResponse({ id: 'src-1', enabled: false }))
      .mockResolvedValueOnce({
        ok: true,
        status: 204,
        headers: new Headers(),
        text: async () => '',
      })
    vi.stubGlobal('fetch', fetchMock)

    await listSources('org-1')
    expect(fetchMock).toHaveBeenNthCalledWith(
      1,
      '/api/v1/organizations/org-1/sources',
      expect.any(Object),
    )

    await addSource('org-1', { account: '@ukma.debate' })
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      '/api/v1/organizations/org-1/sources',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ account: '@ukma.debate' }),
      }),
    )

    await updateSource('org-1', 'src-1', { enabled: false })
    expect(fetchMock).toHaveBeenNthCalledWith(
      3,
      '/api/v1/organizations/org-1/sources/src-1',
      expect.objectContaining({
        method: 'PATCH',
        body: JSON.stringify({ enabled: false }),
      }),
    )

    await deleteSource('org-1', 'src-1')
    expect(fetchMock).toHaveBeenNthCalledWith(
      4,
      '/api/v1/organizations/org-1/sources/src-1',
      expect.objectContaining({ method: 'DELETE' }),
    )
  })
})
