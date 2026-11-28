import React from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { dashboardPath } from '../utils/navigation';

export const HomePage: React.FC = () => {
  const { user } = useAuth();

  const startPath = user ? dashboardPath(user.role) : '/register';

  return (
    <>
      <section className="hero container">
        <div>
          <span className="eyebrow">A smarter examination experience</span>
          <h1>Intelligence.<br /><span>In Control.</span></h1>
          <p className="hero-description">
            A modern examination platform built to bring secure assessments,
            intelligent monitoring, and meaningful insights into one cohesive experience.
          </p>
          <div className="hero-actions">
            <Link className="button button-primary" to={startPath}>
              {user ? 'Go to dashboard' : 'Create an account'}
            </Link>
            <a className="button" href="#features">Explore KYRO</a>
          </div>
        </div>

        <aside className="preview" aria-label="Platform preview">
          <p className="preview-label">THE KYRO EXPERIENCE</p>
          <h2>Examinations, reimagined.</h2>
          <div className="status">
            <span className="status-dot"></span>
            Built for secure assessments
          </div>
          <div className="preview-divider"></div>
          <div className="preview-row">
            <span>Assessment management</span>
            <span className="preview-value">Designed</span>
          </div>
          <div className="preview-row">
            <span>Real-time insights</span>
            <span className="preview-value">Planned</span>
          </div>
          <div className="preview-row">
            <span>Intelligent monitoring</span>
            <span className="preview-value">Planned</span>
          </div>
        </aside>
      </section>

      <section className="features" id="features">
        <div className="container">
          <div className="section-heading">
            <h2>More than an exam platform.</h2>
            <p>One cohesive platform for assessments, monitoring, and actionable insights.</p>
          </div>
          <div className="feature-grid">
            <article className="feature-card">
              <h3>Secure assessments</h3>
              <p>A foundation for structured online examinations and controlled access.</p>
            </article>
            <article className="feature-card">
              <h3>Intelligent monitoring</h3>
              <p>A future-ready foundation for AI-assisted proctoring and incident review.</p>
            </article>
            <article className="feature-card">
              <h3>Real-time insights</h3>
              <p>A planned analytics experience for exam progress, performance, and review.</p>
            </article>
          </div>
        </div>
      </section>
    </>
  );
};
