import React, { useState } from 'react';
import { Lock, User, AlertCircle, ShieldCheck, Database, Server } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { apiClient, ensureCsrfCookie } from '../api/client';
import { BrandLogo } from './ui/BrandLogo';
import { useBranding } from '../branding/BrandingContext';

export const LoginScreen: React.FC = () => {
  const { login } = useAuth();
  const branding = useBranding();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const isDemoMode = import.meta.env.VITE_DEMO_MODE === 'true';

  const handleQuickLogin = (roleUser: string, rolePass: string) => {
    setUsername(roleUser);
    setPassword(rolePass);
    executeLogin(roleUser, rolePass);
  };

  const executeLogin = async (userToSubmit: string, passToSubmit: string) => {
    setLoading(true);
    setError(null);

    try {
      await ensureCsrfCookie();
      const response = await apiClient.post('/api/v1/auth/login', { username: userToSubmit, password: passToSubmit });
      const { username: authUsername, roles, permissions } = response.data;
      login(null, authUsername, roles, permissions);
    } catch (err: any) {
      setError(err.response?.data?.error || err.response?.data?.message || 'Authentication failed. Please check backend connection.');
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    executeLogin(username, password);
  };

  return (
    <div className="min-h-screen bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100 flex flex-col justify-center items-center p-6 relative overflow-hidden transition-colors">
      {/* Background Glow Accents */}
      <div className="absolute top-1/4 left-1/2 -translate-x-1/2 -translate-y-1/2 w-[600px] h-[600px] bg-sky-500/10 rounded-full blur-3xl pointer-events-none" />
      <div className="absolute bottom-10 right-10 w-[400px] h-[400px] bg-indigo-500/10 rounded-full blur-3xl pointer-events-none" />

      <div className="w-full max-w-xl bg-white dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 rounded-3xl p-8 shadow-2xl backdrop-blur-xl relative z-10 transition-colors">
        <div className="text-center mb-8">
          <div className="inline-flex items-center justify-center mb-4">
            <BrandLogo size={64} variant="symbol" />
          </div>
          <h1 className="text-2xl font-black text-slate-900 dark:text-slate-100 tracking-tight">{branding.productName}</h1>
          <p className="text-xs text-sky-600 dark:text-sky-400 font-semibold tracking-wider uppercase mt-1">{branding.tagline || 'High-Scale Telemetry & Agentic AI Hub'}</p>
        </div>

        {error && (
          <div className="mb-6 p-4 rounded-2xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-400 text-xs flex items-center gap-3">
            <AlertCircle className="w-5 h-5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-5">
          <div>
            <label htmlFor="login-username" className="block text-xs font-bold uppercase tracking-wider text-slate-600 dark:text-slate-400 mb-2">Username</label>
            <div className="relative">
              <User className="w-5 h-5 text-slate-400 dark:text-slate-500 absolute left-3.5 top-3.5" />
              <input
                id="login-username"
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                required
                autoComplete="username"
                className="w-full pl-11 pr-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950/80 border border-slate-300 dark:border-slate-800 text-slate-900 dark:text-slate-100 text-sm focus:outline-none focus:border-sky-500 transition-all"
                placeholder="Enter username"
              />
            </div>
          </div>

          <div>
            <label htmlFor="login-password" className="block text-xs font-bold uppercase tracking-wider text-slate-600 dark:text-slate-400 mb-2">Password</label>
            <div className="relative">
              <Lock className="w-5 h-5 text-slate-400 dark:text-slate-500 absolute left-3.5 top-3.5" />
              <input
                id="login-password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
                autoComplete="current-password"
                className="w-full pl-11 pr-4 py-3 rounded-xl bg-slate-50 dark:bg-slate-950/80 border border-slate-300 dark:border-slate-800 text-slate-900 dark:text-slate-100 text-sm focus:outline-none focus:border-sky-500 transition-all"
                placeholder="Enter password"
              />
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full py-3.5 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white font-bold text-sm shadow-xl shadow-sky-500/25 transition-all disabled:opacity-50 flex items-center justify-center gap-2"
          >
            <ShieldCheck className="w-5 h-5" />
            <span>{loading ? 'Authenticating...' : 'Sign In & Access Platform'}</span>
          </button>
        </form>

        {isDemoMode && (
          <div className="mt-8 pt-6 border-t border-slate-200 dark:border-slate-800/80">
            <p className="text-xs font-bold text-slate-600 dark:text-slate-400 uppercase tracking-wider mb-3 text-center">1-Click Fast Pilot Sign-In</p>
            <div className="grid grid-cols-2 gap-2">
              <button
                onClick={() => handleQuickLogin('admin', 'admin123')}
                className="px-3 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 hover:border-sky-500/50 text-xs font-medium text-slate-700 dark:text-slate-300 hover:text-sky-600 dark:hover:text-sky-400 transition-all text-left flex items-center gap-2"
              >
                <div className="w-2 h-2 rounded-full bg-sky-400 shrink-0" />
                <div>
                  <div className="font-bold text-slate-800 dark:text-slate-200">Admin</div>
                  <div className="text-[10px] text-slate-500">ROLE_ADMIN</div>
                </div>
              </button>

              <button
                onClick={() => handleQuickLogin('manager', 'manager123')}
                className="px-3 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 hover:border-indigo-500/50 text-xs font-medium text-slate-700 dark:text-slate-300 hover:text-indigo-600 dark:hover:text-indigo-400 transition-all text-left flex items-center gap-2"
              >
                <div className="w-2 h-2 rounded-full bg-indigo-400 shrink-0" />
                <div>
                  <div className="font-bold text-slate-800 dark:text-slate-200">Manager</div>
                  <div className="text-[10px] text-slate-500">ROLE_MANAGER</div>
                </div>
              </button>

              <button
                onClick={() => handleQuickLogin('operator', 'operator123')}
                className="px-3 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 hover:border-emerald-500/50 text-xs font-medium text-slate-700 dark:text-slate-300 hover:text-emerald-600 dark:hover:text-emerald-400 transition-all text-left flex items-center gap-2"
              >
                <div className="w-2 h-2 rounded-full bg-emerald-400 shrink-0" />
                <div>
                  <div className="font-bold text-slate-800 dark:text-slate-200">Operator</div>
                  <div className="text-[10px] text-slate-500">ENTRY_OPERATOR</div>
                </div>
              </button>

              <button
                onClick={() => handleQuickLogin('viewer', 'viewer123')}
                className="px-3 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 hover:border-amber-500/50 text-xs font-medium text-slate-700 dark:text-slate-300 hover:text-amber-600 dark:hover:text-amber-400 transition-all text-left flex items-center gap-2"
              >
                <div className="w-2 h-2 rounded-full bg-amber-400 shrink-0" />
                <div>
                  <div className="font-bold text-slate-800 dark:text-slate-200">Viewer</div>
                  <div className="text-[10px] text-slate-500">ROLE_VIEWER</div>
                </div>
              </button>
            </div>
          </div>
        )}

        <div className="mt-6 flex items-center justify-between text-[11px] text-slate-500 dark:text-slate-400 px-1">
          <div className="flex items-center gap-1.5">
            <Database className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400" />
            <span>PostgreSQL + Redis Connected</span>
          </div>
          <div className="flex items-center gap-1.5">
            <Server className="w-3.5 h-3.5 text-sky-600 dark:text-sky-400" />
            <span>Java 21 Spring Boot Active</span>
          </div>
        </div>
      </div>
    </div>
  );
};
