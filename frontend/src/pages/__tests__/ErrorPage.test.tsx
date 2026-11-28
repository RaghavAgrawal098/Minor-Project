import React from 'react';
import { renderToString } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import { describe, it, expect } from 'vitest';
import { ErrorPage } from '../ErrorPage';

describe('ErrorPage', () => {
  it('renders under a non-data router', () => {
    const html = renderToString(
      <MemoryRouter>
        <ErrorPage />
      </MemoryRouter>
    );
    expect(html).toContain('Page Not Found');
  });
});
