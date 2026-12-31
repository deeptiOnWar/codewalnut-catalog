import React, { useState, useEffect, useRef, useCallback } from 'react'
import { searchProducts, setVisibility } from '../api'
import { auth } from '../auth'
import ProductTable from '../components/ProductTable'
import Pagination from '../components/Pagination'

const PAGE_SIZE = 20
const DEBOUNCE_MS = 300

export default function SearchPage({ onLogout }) {
  const [q,          setQ]          = useState('')
  const [category,   setCategory]   = useState('')
  const [page,       setPage]       = useState(0)
  const [result,     setResult]     = useState(null)   // { items, total, totalPages }
  const [loading,    setLoading]    = useState(false)
  const [error,      setError]      = useState('')

  const abortRef   = useRef(null)
  const debounceRef = useRef(null)

  const isAdmin = auth.getRole() === 'ADMIN'

  // Perform a search, aborting any previous in-flight request
  const doSearch = useCallback(async (qVal, catVal, pageVal) => {
    if (abortRef.current) abortRef.current.abort()
    const controller = new AbortController()
    abortRef.current = controller

    setLoading(true)
    setError('')
    try {
      const data = await searchProducts({
        q: qVal,
        category: catVal,
        page: pageVal,
        size: PAGE_SIZE,
        signal: controller.signal,
      })
      setResult(data)
    } catch (err) {
      if (err.name === 'CanceledError' || err.name === 'AbortError') return
      if (err.response?.status === 401) {
        auth.clearSession()
        onLogout()
        return
      }
      setError(err.response?.data?.error || 'Search failed. Please try again.')
    } finally {
      setLoading(false)
    }
  }, [onLogout])

  // Debounce q/category changes and reset to page 0
  useEffect(() => {
    clearTimeout(debounceRef.current)
    debounceRef.current = setTimeout(() => {
      setPage(0)
      doSearch(q, category, 0)
    }, DEBOUNCE_MS)
    return () => clearTimeout(debounceRef.current)
  }, [q, category]) // eslint-disable-line react-hooks/exhaustive-deps

  // Immediate search on page change
  useEffect(() => {
    doSearch(q, category, page)
  }, [page]) // eslint-disable-line react-hooks/exhaustive-deps

  async function handleHide(id) {
    try {
      await setVisibility(id, false)
      doSearch(q, category, page)
    } catch (err) {
      if (err.response?.status === 401) { auth.clearSession(); onLogout(); return }
      setError(err.response?.data?.error || 'Failed to hide product.')
    }
  }

  return (
    <div className="container-fluid py-4">
      {/* Header */}
      <div className="d-flex justify-content-between align-items-center mb-4">
        <h1 className="h4 mb-0">SearchHub Catalog</h1>
        <div className="d-flex align-items-center gap-3">
          <span className="badge bg-secondary">{auth.getRole()}</span>
          <button className="btn btn-outline-secondary btn-sm" onClick={onLogout}>
            Sign out
          </button>
        </div>
      </div>

      {/* Search controls */}
      <div className="row g-3 mb-4">
        <div className="col-md-6">
          <label htmlFor="searchQ" className="form-label">Product name prefix</label>
          <input
            id="searchQ"
            type="search"
            className="form-control"
            placeholder="e.g. alpha"
            value={q}
            onChange={e => setQ(e.target.value)}
          />
        </div>
        <div className="col-md-3">
          <label htmlFor="category" className="form-label">Category</label>
          <select
            id="category"
            className="form-select"
            value={category}
            onChange={e => setCategory(e.target.value)}
          >
            <option value="">All categories</option>
            <option value="TOOLS">Tools</option>
            <option value="OFFICE">Office</option>
            <option value="ELECTRONICS">Electronics</option>
          </select>
        </div>
      </div>

      {/* Error */}
      {error && (
        <div className="alert alert-danger" role="alert" aria-live="assertive">
          {error}
        </div>
      )}

      {/* Loading */}
      {loading && (
        <div className="d-flex align-items-center gap-2 text-muted mb-3">
          <span className="spinner-border spinner-border-sm" role="status" aria-hidden="true" />
          Searching…
        </div>
      )}

      {/* Results */}
      {!loading && result && (
        <>
          <p className="text-muted small mb-2">
            {result.total === 0
              ? 'No products found.'
              : `${result.total.toLocaleString()} product${result.total === 1 ? '' : 's'} found`}
          </p>

          {result.total > 0 && (
            <>
              <ProductTable
                items={result.items}
                isAdmin={isAdmin}
                onHide={handleHide}
              />
              <Pagination
                page={page}
                totalPages={result.totalPages}
                onPageChange={setPage}
              />
            </>
          )}
        </>
      )}
    </div>
  )
}
