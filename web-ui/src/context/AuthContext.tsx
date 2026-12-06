/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import axios from 'axios';
import { useQueryClient } from '@tanstack/react-query';
import { apiClient, ensureCsrfCookie, readCookie } from '../api/client';

export interface User {
  username: string;
  roles: string[];
  permissions?: string[];
}

interface AuthContextType {
  user: User | null;
  token: string | null;
  login: (token: string | null, username: string, roles: string[], permissions?: string[]) => void;
  logout: () => Promise<void>;
  isAuthenticated: boolean;
  isLoading: boolean;
}

let onUnauthorizedHandler: (() => void) | null = null;
const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

// Ensure default axios instance uses HttpOnly cookie credentials + X-XSRF-TOKEN
axios.defaults.withCredentials = true;
axios.defaults.xsrfCookieName = 'XSRF-TOKEN';
axios.defaults.xsrfHeaderName = 'X-XSRF-TOKEN';

axios.interceptors.request.use(
  (config) => {
    const method = (config.method || 'GET').toUpperCase();
    if (MUTATING_METHODS.has(method) && config.headers) {
      const xsrfToken = readCookie('XSRF-TOKEN');
      if (xsrfToken && !config.headers['X-XSRF-TOKEN']) {
        config.headers['X-XSRF-TOKEN'] = xsrfToken;
      }
    }
    return config;
  },
  (error) => Promise.reject(error)
);

const AuthContext = createContext<AuthContextType | undefined>(undefined);

interface AuthProviderProps {
  children: React.ReactNode;
  initialUser?: User | null;
}

export const AuthProvider: React.FC<AuthProviderProps> = ({ children, initialUser }) => {
  const queryClient = useQueryClient();
  const hasInitialUserProp = initialUser !== undefined;
  const [user, setUser] = useState<User | null>(initialUser ?? null);
  const [isLoading, setIsLoading] = useState<boolean>(!hasInitialUserProp);

  const clearSessionState = useCallback(() => {
    setUser(null);
    setIsLoading(false);
    queryClient.clear();
    if (typeof window !== 'undefined') {
      window.history.replaceState(null, '', window.location.pathname);
      window.dispatchEvent(new Event('auth:session-reset'));
    }
  }, [queryClient]);

  const login = useCallback((_newToken: string | null, username: string, roles: string[], permissions?: string[]) => {
    queryClient.clear();
    setUser({ username, roles, permissions });
    setIsLoading(false);
    if (typeof window !== 'undefined') {
      window.history.replaceState(null, '', window.location.pathname);
      window.dispatchEvent(new Event('auth:session-reset'));
    }
  }, [queryClient]);

  const logout = useCallback(async () => {
    try {
      await apiClient.post('/api/v1/auth/logout');
    } catch {
      // Ignore logout errors
    } finally {
      clearSessionState();
    }
  }, [clearSessionState]);

  useEffect(() => {
    onUnauthorizedHandler = clearSessionState;
    window.addEventListener('auth:unauthorized', clearSessionState);

    return () => {
      onUnauthorizedHandler = null;
      window.removeEventListener('auth:unauthorized', clearSessionState);
    };
  }, [clearSessionState]);

  useEffect(() => {
    if (hasInitialUserProp) {
      return;
    }

    let cancelled = false;
    const restoreSession = async () => {
      try {
        await ensureCsrfCookie();
        const meRes = await apiClient.get('/api/v1/auth/me');
        if (!cancelled && meRes.data?.username) {
          setUser({
            username: meRes.data.username,
            roles: meRes.data.roles || [],
            permissions: meRes.data.permissions,
          });
          setIsLoading(false);
          return;
        }
      } catch {
        try {
          await ensureCsrfCookie();
          const refreshRes = await apiClient.post('/api/v1/auth/refresh');
          if (!cancelled && refreshRes.data?.username) {
            setUser({
              username: refreshRes.data.username,
              roles: refreshRes.data.roles || [],
              permissions: refreshRes.data.permissions,
            });
            setIsLoading(false);
            return;
          }
        } catch {
          // No active cookie session
        }
      }

      if (!cancelled) {
        setUser(null);
        setIsLoading(false);
      }
    };

    restoreSession();

    return () => {
      cancelled = true;
    };
  }, [hasInitialUserProp]);

  return (
    <AuthContext.Provider value={{ user, token: null, login, logout, isAuthenticated: !!user, isLoading }}>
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
