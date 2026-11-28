import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

interface Props {
  children: React.ReactElement;
  roles?: ('student' | 'teacher' | 'admin')[];
  allowedRoles?: ('student' | 'teacher' | 'admin')[];
}

export const ProtectedRoute: React.FC<Props> = ({ children, roles, allowedRoles }) => {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return <div className="container" style={{ padding: '4rem 1rem' }}>Loading...</div>;
  }

  if (!user) {
    return <Navigate to={`/login?next=${encodeURIComponent(location.pathname + location.search)}`} replace />;
  }

  const effectiveRoles = allowedRoles || roles;
  if (effectiveRoles && !effectiveRoles.includes(user.role)) {
    return <Navigate to="/error/403" replace />;
  }

  return children;
};
