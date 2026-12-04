import React, { createContext, useContext, useState, useEffect } from 'react';
import { api, authApi, clearCsrfToken } from '../api/client';

export interface User {
  id: number;
  name: string;
  email: string;
  role: 'student' | 'teacher' | 'admin';
}

interface AuthContextType {
  user: User | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<User>;
  register: (name: string, email: string, password: string, inviteCode: string) => Promise<string>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    api
      .get<User>('/api/auth/me')
      .then((u) => setUser(u))
      .catch(() => setUser(null))
      .finally(() => setLoading(false));

    const handleUnauthorized = () => setUser(null);
    window.addEventListener('kyro:unauthorized', handleUnauthorized);
    return () => window.removeEventListener('kyro:unauthorized', handleUnauthorized);
  }, []);

  const login = async (email: string, password: string): Promise<User> => {
    const res = await api.post<User>('/api/auth/login', { email, password });
    setUser(res);
    return res;
  };

  /** Registration no longer signs in: the user must verify their email (and teachers need approval). */
  const register = async (name: string, email: string, password: string, inviteCode: string): Promise<string> => {
    const res: { message: string } = await authApi.register(name, email, password, inviteCode);
    return res.message;
  };

  const logout = async () => {
    try {
      await api.post('/api/auth/logout');
    } finally {
      clearCsrfToken();
      setUser(null);
    }
  };

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
};
