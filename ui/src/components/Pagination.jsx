import React from 'react'

export default function Pagination({ page, totalPages, onPageChange }) {
  if (totalPages <= 1) return null

  return (
    <nav aria-label="Search results pages" className="mt-3">
      <ul className="pagination justify-content-center">
        <li className={`page-item ${page === 0 ? 'disabled' : ''}`}>
          <button
            className="page-link"
            onClick={() => onPageChange(page - 1)}
            disabled={page === 0}
            aria-label="Previous page"
          >
            &laquo; Previous
          </button>
        </li>

        <li className="page-item disabled">
          <span className="page-link text-muted">
            Page {page + 1} of {totalPages}
          </span>
        </li>

        <li className={`page-item ${page >= totalPages - 1 ? 'disabled' : ''}`}>
          <button
            className="page-link"
            onClick={() => onPageChange(page + 1)}
            disabled={page >= totalPages - 1 || page >= 999}
            aria-label="Next page"
          >
            Next &raquo;
          </button>
        </li>
      </ul>
      {totalPages > 1000 && (
        <p className="text-center text-muted small mt-1">
          Showing first 1,000 pages. Narrow your search to see more.
        </p>
      )}
    </nav>
  )
}
