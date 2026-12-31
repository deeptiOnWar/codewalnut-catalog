import React from 'react'
import { describe, it, expect, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import Pagination from '../components/Pagination'

describe('Pagination', () => {
  it('renders nothing when totalPages <= 1', () => {
    const { container } = render(
      <Pagination page={0} totalPages={1} onPageChange={vi.fn()} />
    )
    expect(container.firstChild).toBeNull()
  })

  it('disables Previous on first page', () => {
    render(<Pagination page={0} totalPages={5} onPageChange={vi.fn()} />)
    expect(screen.getByRole('button', { name: /previous/i })).toBeDisabled()
  })

  it('disables Next on last page', () => {
    render(<Pagination page={4} totalPages={5} onPageChange={vi.fn()} />)
    expect(screen.getByRole('button', { name: /next/i })).toBeDisabled()
  })

  it('calls onPageChange with page - 1 on Previous click', async () => {
    const onPageChange = vi.fn()
    render(<Pagination page={3} totalPages={5} onPageChange={onPageChange} />)
    await userEvent.click(screen.getByRole('button', { name: /previous/i }))
    expect(onPageChange).toHaveBeenCalledWith(2)
  })

  it('calls onPageChange with page + 1 on Next click', async () => {
    const onPageChange = vi.fn()
    render(<Pagination page={3} totalPages={5} onPageChange={onPageChange} />)
    await userEvent.click(screen.getByRole('button', { name: /next/i }))
    expect(onPageChange).toHaveBeenCalledWith(4)
  })

  it('disables Next at page 999 (0-indexed) regardless of totalPages', () => {
    render(<Pagination page={999} totalPages={2000} onPageChange={vi.fn()} />)
    expect(screen.getByRole('button', { name: /next/i })).toBeDisabled()
  })

  it('shows truncation notice when totalPages > 1000', () => {
    render(<Pagination page={0} totalPages={1001} onPageChange={vi.fn()} />)
    expect(screen.getByText(/narrow your search/i)).toBeInTheDocument()
  })

  it('does not show truncation notice when totalPages <= 1000', () => {
    render(<Pagination page={0} totalPages={1000} onPageChange={vi.fn()} />)
    expect(screen.queryByText(/narrow your search/i)).toBeNull()
  })
})
