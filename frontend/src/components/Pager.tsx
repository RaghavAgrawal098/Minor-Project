import React from 'react';

export const Pager: React.FC<{ page: number; totalPages: number; onChange: (page: number) => void }> = ({
  page,
  totalPages,
  onChange
}) => {
  if (totalPages <= 1) return null;
  return (
    <div className="pagination">
      <button type="button" className="button" disabled={page <= 0} onClick={() => onChange(page - 1)}>Previous</button>
      <span className="pagination-status">Page {page + 1} of {totalPages}</span>
      <button type="button" className="button" disabled={page >= totalPages - 1} onClick={() => onChange(page + 1)}>Next</button>
    </div>
  );
};
