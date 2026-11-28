import React from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export const AdminDashboardPage: React.FC = () => {
  const { user } = useAuth();

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Institution Administration</h1>
          <p className="subtitle">Platform governance, audit monitoring, and institution settings</p>
        </div>
      </div>

      <div className="stat-grid" style={{ marginBottom: '32px' }}>
        <div className="stat-box">
          <div className="stat-value">Active</div>
          <div className="stat-label">System Health</div>
        </div>
        <div className="stat-box">
          <div className="stat-value">{user?.role?.toUpperCase()}</div>
          <div className="stat-label">Operator Tier</div>
        </div>
        <div className="stat-box">
          <div className="stat-value">KYRO</div>
          <div className="stat-label">Core Engine</div>
        </div>
      </div>

      <div className="card" style={{ maxWidth: '720px' }}>
        <h2 style={{ fontSize: '1.25rem', marginBottom: '12px' }}>Administrative Workspace</h2>
        <p style={{ color: 'var(--muted)', marginBottom: '24px' }}>
          As an institution administrator, you have global supervision capabilities across classrooms,
          examinations, and audit logs.
        </p>

        <div style={{ display: 'flex', gap: '14px', flexWrap: 'wrap' }}>
          <Link to="/teacher/dashboard" className="button button-primary">
            Review Examinations
          </Link>
          <Link to="/teacher/classrooms" className="button">
            Manage Classrooms
          </Link>
        </div>
      </div>
    </div>
  );
};
