import React from 'react';
import { Link } from 'react-router-dom';

interface ErrorProps {
  code?: number;
  title?: string;
  message?: string;
}

export const ErrorPage: React.FC<ErrorProps> = ({
  code = 404,
  title = 'Page Not Found',
  message = 'The requested page or resource could not be found.'
}) => (
  <div style={{ maxWidth: '520px', margin: '80px auto', textAlign: 'center' }}>
    <div className="card">
      <h1 style={{ fontSize: '3.5rem', color: 'var(--accent)', marginBottom: '8px' }}>{code}</h1>
      <h2 style={{ fontSize: '1.5rem', marginBottom: '12px' }}>{title}</h2>
      <p style={{ color: 'var(--muted)', marginBottom: '24px' }}>{message}</p>
      <Link to="/" className="button button-primary">
        Back to Safety
      </Link>
    </div>
  </div>
);
