import axios from 'axios'
import { auth } from './auth'

const http = axios.create()

// Attach the bearer token to every request
http.interceptors.request.use(config => {
  const token = auth.getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

export async function login(username, password) {
  const { data } = await axios.post('/api/auth/login', { username, password })
  return data  // { accessToken, role }
}

/**
 * Search products. Returns a cancel-safe promise object.
 * Pass an AbortSignal so the caller can cancel stale requests.
 */
export async function searchProducts({ q, category, page, size, signal }) {
  const params = new URLSearchParams()
  if (q)        params.set('q', q)
  if (category) params.set('category', category)
  params.set('page', page)
  params.set('size', size)

  // URLSearchParams encodes spaces as '+' (form encoding).
  // The backend keeps '+' as a literal plus sign, so spaces must be %20.
  const qs = params.toString().replace(/\+/g, '%20')

  const { data } = await http.get(`/api/products/search?${qs}`, { signal })
  return data  // { items, page, size, total, totalPages }
}

export async function setVisibility(id, active) {
  await http.patch(`/api/products/${id}/visibility`, { active })
}
