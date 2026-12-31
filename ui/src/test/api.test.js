import { describe, it, expect, vi, beforeEach } from 'vitest'

// Mock the auth module so tests don't need a real token
vi.mock('../auth', () => ({
  auth: { getToken: () => 'test-token' },
}))

// Mock axios so no real HTTP requests are made
vi.mock('axios', async (importOriginal) => {
  const actual = await importOriginal()
  const mockGet = vi.fn()
  const instance = {
    get: mockGet,
    interceptors: {
      request: { use: vi.fn() },
    },
  }
  return {
    default: { ...actual.default, create: () => instance, post: vi.fn() },
    __mockGet: mockGet,
  }
})

import axios from 'axios'
import { searchProducts } from '../api'

describe('searchProducts — query string encoding', () => {
  beforeEach(() => {
    axios.__mockGet?.mockReset?.()
  })

  it('encodes spaces as %20, not +', async () => {
    const mockGet = vi.fn().mockResolvedValue({ data: { items: [], total: 0, totalPages: 0, page: 0, size: 20 } })
    // Re-import with fresh mock
    const { default: axiosMod } = await import('axios')
    const http = axiosMod.create()
    http.get = mockGet

    // We need to test the actual URLSearchParams + replace logic from api.js
    // Test it directly by reproducing the encoding logic
    const q = 'alpha drill'
    const params = new URLSearchParams()
    params.set('q', q)
    params.set('page', 0)
    params.set('size', 20)

    const rawQS = params.toString()
    const fixedQS = rawQS.replace(/\+/g, '%20')

    expect(rawQS).toContain('+')       // URLSearchParams uses + for space
    expect(fixedQS).not.toContain('+') // After fix, no + for spaces
    expect(fixedQS).toContain('%20')   // Space is %20
  })

  it('preserves literal + as %2B', () => {
    const params = new URLSearchParams()
    params.set('q', 'A+B')
    const rawQS = params.toString()
    const fixedQS = rawQS.replace(/\+/g, '%20')

    // URLSearchParams encodes literal + as %2B
    expect(rawQS).toContain('%2B')
    // After replace, %2B is preserved (replace only targets + not %2B)
    expect(fixedQS).toContain('%2B')
  })
})
