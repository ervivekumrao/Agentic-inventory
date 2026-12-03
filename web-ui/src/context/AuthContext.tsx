import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import axios from 'axios';

interface User {
  username: string;
  roles: string[];
  permissions?: string[];
}

interface AuthContextType {
  user: User | null;
  token: string | null;
  login: (token: string, username: string, roles: string[], permissions?: string[]) => void;
  logout: () => void;
  isAuthenticated: boolean;
}

function isTokenExpired(token: string | null): boolean {
  if (!token) return true;
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return true;
    const payload = JSON.parse(atob(parts[1]));
    if (!payload.exp) return false;
    return payload.exp * 1000 < Date.now();
  } catch {
    return true;
  }
}

let onUnauthorizedHandler: (() => void) | null = null;

// Synchronously configure axios request interceptor to attach JWT token
axios.interceptors.request.use(
  (config) => {
    const savedToken = localStorage.getItem('smart_inventory_jwt');
    if (savedToken && config.headers) {
      config.headers['Authorization'] = `Bearer ${savedToken}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Synchronously configure axios response interceptor to handle 401 and 403 unauthenticated failures
axios.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && (error.response.status === 401 || error.response.status === 403)) {
      localStorage.removeItem('smart_inventory_jwt');
      localStorage.removeItem('smart_inventory_user');
      delete axios.defaults.headers.common['Authorization'];
      if (onUnauthorizedHandler) {
        onUnauthorizedHandler();
      } else {
        window.dispatchEvent(new Event('auth:unauthorized'));
      }
    }
    return Promise.reject(error);
  }
);

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [token, setToken] = useState<string | null>(() => {
    const savedToken = localStorage.getItem('smart_inventory_jwt');
    if (isTokenExpired(savedToken)) {
      localStorage.removeItem('smart_inventory_jwt');
      localStorage.removeItem('smart_inventory_user');
      return null;
    }
    return savedToken;
  });

  const [user, setUser] = useState<User | null>(() => {
    const savedToken = localStorage.getItem('smart_inventory_jwt');
    if (isTokenExpired(savedToken)) {
      return null;
    }
    const saved = localStorage.getItem('smart_inventory_user');
    return saved ? JSON.parse(saved) : null;
  });

  const login = (newToken: string, username: string, roles: string[], permissions?: string[]) => {
    axios.defaults.headers.common['Authorization'] = `Bearer ${newToken}`;
    setToken(newToken);
    const userInfo = { username, roles, permissions };
    setUser(userInfo);
    localStorage.setItem('smart_inventory_jwt', newToken);
    localStorage.setItem('smart_inventory_user', JSON.stringify(userInfo));
  };

  const logout = useCallback(() => {
    delete axios.defaults.headers.common['Authorization'];
    setToken(null);
    setUser(null);
    localStorage.removeItem('smart_inventory_jwt');
    localStorage.removeItem('smart_inventory_user');
  }, []);

  useEffect(() => {
    onUnauthorizedHandler = logout;
    const handleUnauthorizedEvent = () => logout();
    window.addEventListener('auth:unauthorized', handleUnauthorizedEvent);

    return () => {
      onUnauthorizedHandler = null;
      window.removeEventListener('auth:unauthorized', handleUnauthorizedEvent);
    };
  }, [logout]);

  return (
    <AuthContext.Provider value={{ user, token, login, logout, isAuthenticated: !!token }}>
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
