import React from 'react'

function formatUSD(cents) {
  return (cents / 100).toLocaleString('en-US', { style: 'currency', currency: 'USD' })
}

export default function ProductTable({ items, isAdmin, onHide }) {
  return (
    <div className="table-responsive">
      <table className="table table-hover align-middle">
        <thead className="table-light">
          <tr>
            <th scope="col">ID</th>
            <th scope="col">Name</th>
            <th scope="col">Category</th>
            <th scope="col">Price</th>
            {isAdmin && <th scope="col">Actions</th>}
          </tr>
        </thead>
        <tbody>
          {items.map(item => (
            <tr key={item.id}>
              <td><code>{item.id}</code></td>
              <td>{item.name}</td>
              <td>
                <span className="badge bg-primary-subtle text-primary-emphasis">
                  {item.category}
                </span>
              </td>
              <td>{formatUSD(item.priceCents)}</td>
              {isAdmin && (
                <td>
                  <button
                    className="btn btn-sm btn-outline-danger"
                    onClick={() => onHide(item.id)}
                    aria-label={`Hide ${item.name}`}
                  >
                    Hide
                  </button>
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
