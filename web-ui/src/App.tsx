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

import React, { useState, useEffect } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ShieldAlert } from 'lucide-react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ThemeProvider, useTheme } from './context/ThemeContext';
import { Navbar, TabType } from './components/Navbar';
import { InventoryDashboard } from './components/InventoryDashboard';
import { InventoryTable } from './components/InventoryTable';
import { PurchaseOrdersView } from './components/PurchaseOrdersView';
import { ReservationConsoleView } from './components/ReservationConsoleView';
import { AgenticWorkspace } from './components/AgenticWorkspace';
import { LoggingAdmin } from './components/LoggingAdmin';
import { UserManagementView } from './components/UserManagementView';
import { ExternalServiceView } from './components/ExternalServiceView';
import { UserProfileModal } from './components/UserProfileModal';
import { ProjectInfoModal } from './components/ProjectInfoModal';
import { LoginModal } from './components/LoginModal';
import { LoginScreen } from './components/LoginScreen';
import { isTabAuthorized } from './utils/auth';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 1000 * 60 * 5,
      refetchOnWindowFocus: false,
      retry: (failureCount, error: any) => {
        const status = error?.response?.status || error?.status;
        if (status === 401 || status === 403) return false;
        return failureCount < 2;
      },
    },
  },
});

const PageAccessGuard: React.FC<{
  tab: TabType;
  children: React.ReactNode;
  onRedirectHome: () => void;
}> = ({ tab, children, onRedirectHome }) => {
  const { user } = useAuth();
  if (!isTabAuthorized(tab, user)) {
    const userRole = user?.roles?.[0] ? user.roles[0].replace('ROLE_', '').toUpperCase() : 'USER';
    return (
      <div className="p-8 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-xl text-center max-w-xl mx-auto space-y-4 my-12 transition-colors">
        <div className="w-12 h-12 rounded-2xl bg-amber-500/10 border border-amber-500/30 flex items-center justify-center text-amber-500 mx-auto">
          <ShieldAlert className="w-6 h-6" />
        </div>
        <div className="space-y-1">
          <h2 className="text-lg font-bold text-slate-900 dark:text-slate-100">Access Restricted</h2>
          <p className="text-xs text-slate-600 dark:text-slate-400">
            You are currently signed in as <strong className="text-slate-900 dark:text-slate-200">{userRole}</strong> and do not have authorization to view this page.
          </p>
        </div>
        <button
          onClick={onRedirectHome}
          className="px-5 py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-white font-bold text-xs shadow-lg shadow-sky-500/20 transition-all cursor-pointer"
        >
          Return to Dashboard
        </button>
      </div>
    );
  }
  return <>{children}</>;
};

export const AppContent: React.FC = () => {
  const { user, isAuthenticated, isLoading } = useAuth();
  const { theme } = useTheme();
  const [activeTab, setActiveTab] = useState<TabType>('dashboard');
  const [isLoginOpen, setIsLoginOpen] = useState(false);
  const [isProfileOpen, setIsProfileOpen] = useState(false);
  const [isProjectInfoOpen, setIsProjectInfoOpen] = useState(false);

  // Compute authorized effectiveTab synchronously during render
  const effectiveTab: TabType = user && isTabAuthorized(activeTab, user) ? activeTab : 'dashboard';

  // Synchronize state if activeTab differs from effectiveTab
  useEffect(() => {
    if (activeTab !== effectiveTab) {
      setActiveTab(effectiveTab);
    }
  }, [effectiveTab, activeTab]);

  // Handle session reset events
  useEffect(() => {
    const handleReset = () => {
      setActiveTab('dashboard');
    };
    window.addEventListener('auth:session-reset', handleReset);
    return () => {
      window.removeEventListener('auth:session-reset', handleReset);
    };
  }, []);

  if (isLoading) {
    return (
      <div className="min-h-screen bg-slate-50 dark:bg-slate-950 text-slate-700 dark:text-slate-300 flex items-center justify-center text-sm">
        Restoring session...
      </div>
    );
  }

  if (!isAuthenticated) {
    return <LoginScreen />;
  }

  const navigateToAddItem = () => {
    const params = new URLSearchParams(window.location.search);
    params.set('add', '1');
    params.delete('import');
    window.history.replaceState(null, '', `?${params.toString()}`);
    if (effectiveTab === 'inventory') {
      window.dispatchEvent(new Event('inventory:open-add'));
    } else {
      setActiveTab('inventory');
    }
  };

  const navigateToImportCsv = () => {
    const params = new URLSearchParams(window.location.search);
    params.set('import', '1');
    params.delete('add');
    window.history.replaceState(null, '', `?${params.toString()}`);
    if (effectiveTab === 'inventory') {
      window.dispatchEvent(new Event('inventory:open-import'));
    } else {
      setActiveTab('inventory');
    }
  };

  const isExternalServiceTab = ['catalog-service', 'forecasting-service', 'grafana', 'prometheus'].includes(effectiveTab);

  return (
    <div
      className={`min-h-screen transition-colors duration-200 ${
        theme === 'dark' ? 'bg-slate-950 text-slate-100' : 'bg-slate-50 text-slate-900'
      } flex flex-col`}
    >
      <Navbar
        activeTab={effectiveTab}
        setActiveTab={setActiveTab}
        onOpenLogin={() => setIsLoginOpen(true)}
        onOpenProfile={() => setIsProfileOpen(true)}
        onOpenProjectInfo={() => setIsProjectInfoOpen(true)}
        onNewItem={navigateToAddItem}
      />

      <main className="flex-1 p-6 max-w-7xl mx-auto w-full">
        <PageAccessGuard tab={effectiveTab} onRedirectHome={() => setActiveTab('dashboard')}>
          {effectiveTab === 'dashboard' && (
            <InventoryDashboard
              onOpenAddItem={navigateToAddItem}
              onOpenImportCsv={navigateToImportCsv}
            />
          )}
          {effectiveTab === 'inventory' && isTabAuthorized('inventory', user) && <InventoryTable />}
          {effectiveTab === 'orders' && isTabAuthorized('orders', user) && <PurchaseOrdersView />}
          {effectiveTab === 'reservations' && isTabAuthorized('reservations', user) && <ReservationConsoleView />}
          {effectiveTab === 'chat' && isTabAuthorized('chat', user) && <AgenticWorkspace />}
          {effectiveTab === 'logging' && isTabAuthorized('logging', user) && <LoggingAdmin />}
          {effectiveTab === 'users' && isTabAuthorized('users', user) && <UserManagementView />}
          {isExternalServiceTab && isTabAuthorized(effectiveTab, user) && <ExternalServiceView serviceId={effectiveTab} />}
        </PageAccessGuard>
      </main>

      <LoginModal isOpen={isLoginOpen} onClose={() => setIsLoginOpen(false)} />
      <UserProfileModal isOpen={isProfileOpen} onClose={() => setIsProfileOpen(false)} />
      <ProjectInfoModal isOpen={isProjectInfoOpen} onClose={() => setIsProjectInfoOpen(false)} />
    </div>
  );
};

export const App: React.FC = () => {
  return (
    <QueryClientProvider client={queryClient}>
      <ThemeProvider>
        <AuthProvider>
          <AppContent />
        </AuthProvider>
      </ThemeProvider>
    </QueryClientProvider>
  );
};

export default App;
