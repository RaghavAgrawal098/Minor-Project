import React from 'react';
import { Routes, Route, Navigate, Outlet } from 'react-router-dom';
import { Layout } from './components/Layout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { useAuth } from './context/AuthContext';
import { HomePage } from './pages/HomePage';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { JoinPage } from './pages/JoinPage';
import { StudentDashboardPage } from './pages/StudentDashboardPage';
import { StudentClassroomsPage } from './pages/StudentClassroomsPage';
import { ExamInstructionsPage } from './pages/ExamInstructionsPage';
import { ExamAttemptPage } from './pages/ExamAttemptPage';
import { ExamResultPage } from './pages/ExamResultPage';
import { TeacherDashboardPage } from './pages/TeacherDashboardPage';
import { ExamCreatePage } from './pages/ExamCreatePage';
import { ExamDetailPage } from './pages/ExamDetailPage';
import { TeacherClassroomsPage } from './pages/TeacherClassroomsPage';
import { AdminDashboardPage } from './pages/AdminDashboardPage';
import { ErrorPage } from './pages/ErrorPage';
import { dashboardPath, Role } from './utils/navigation';

const Guard: React.FC<{ roles: Role[] }> = ({ roles }) => (
  <ProtectedRoute allowedRoles={roles}>
    <Outlet />
  </ProtectedRoute>
);

const PageContainer: React.FC = () => (
  <div className="container page">
    <Outlet />
  </div>
);

/** `/classrooms` is an old URL; send each role to its own page. */
const ClassroomsRedirect: React.FC = () => {
  const { user, loading } = useAuth();
  if (loading) return <div className="empty-state">Loading...</div>;
  if (!user) return <Navigate to="/login?next=%2Fclassrooms" replace />;
  return <Navigate to={user.role === 'student' ? '/student/classrooms' : '/teacher/classrooms'} replace />;
};

export const App: React.FC = () => (
  <Routes>
    <Route element={<Layout />}>
      <Route path="/" element={<HomePage />} />

      <Route element={<PageContainer />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/join/:code" element={<JoinPage />} />

        <Route element={<Guard roles={['student']} />}>
          <Route path="/student/dashboard" element={<StudentDashboardPage />} />
          <Route path="/student/classrooms" element={<StudentClassroomsPage />} />
          <Route path="/student/exams/:id" element={<ExamInstructionsPage />} />
          <Route path="/student/exams/:id/attempt" element={<ExamAttemptPage />} />
          <Route path="/student/exams/:id/result" element={<ExamResultPage />} />
        </Route>

        <Route element={<Guard roles={['teacher', 'admin']} />}>
          <Route path="/teacher/dashboard" element={<TeacherDashboardPage />} />
          <Route path="/teacher/exams/new" element={<ExamCreatePage />} />
          <Route path="/teacher/exams/:id" element={<ExamDetailPage />} />
          <Route path="/teacher/classrooms" element={<TeacherClassroomsPage />} />
        </Route>

        <Route element={<Guard roles={['admin']} />}>
          <Route path="/admin/dashboard" element={<AdminDashboardPage />} />
        </Route>

        <Route path="/student" element={<Navigate to="/student/dashboard" replace />} />
        <Route path="/student/exams" element={<Navigate to="/student/dashboard" replace />} />
        <Route path="/teacher" element={<Navigate to="/teacher/dashboard" replace />} />
        <Route path="/teacher/exams" element={<Navigate to="/teacher/dashboard" replace />} />
        <Route path="/admin" element={<Navigate to="/admin/dashboard" replace />} />
        <Route path="/dashboard/admin" element={<Navigate to="/admin/dashboard" replace />} />
        <Route path="/classrooms" element={<ClassroomsRedirect />} />

        <Route
          path="/error/403"
          element={<ErrorPage code={403} title="Access Denied" message="Your account cannot open this page." />}
        />
        <Route path="*" element={<ErrorPage />} />
      </Route>
    </Route>
  </Routes>
);
