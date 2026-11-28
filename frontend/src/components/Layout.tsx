import React from 'react';
import { Link, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export const Layout: React.FC = () => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async (e: React.FormEvent) => {
    e.preventDefault();
    await logout();
    navigate('/login');
  };

  return (
    <div>
      <header>
        <nav className="container" aria-label="Main navigation">
          <Link className="brand" to="/" aria-label="KYRO home">
            KYR<span>O</span>
          </Link>

          <div className="nav-links">
            <Link className="nav-secondary" to="/#features">Features</Link>

            {user ? (
              <>
                <span className="nav-status">Signed in</span>
                {user.role === 'student' ? (
                  <>
                    <Link to="/student/exams">Examinations</Link>
                    <Link to="/student/classrooms">Classrooms</Link>
                    <Link to="/student/dashboard">Dashboard</Link>
                  </>
                ) : (
                  <>
                    <Link to="/teacher/exams">Examinations</Link>
                    <Link to="/teacher/classrooms">Classrooms</Link>
                    <Link to={user.role === 'admin' ? '/admin/dashboard' : '/teacher/dashboard'}>Dashboard</Link>
                  </>
                )}
                <button type="button" className="button" onClick={handleLogout} style={{ border: 'none', cursor: 'pointer' }}>
                  Sign out
                </button>
              </>
            ) : (
              <>
                <Link to="/login">Sign in</Link>
                <Link className="button button-primary" to="/register">Get started</Link>
              </>
            )}
          </div>
        </nav>
      </header>

      <main>
        <Outlet />
      </main>

      <footer>
        <div className="container">
          KYRO — Intelligence. In Control.
        </div>
      </footer>
    </div>
  );
};
