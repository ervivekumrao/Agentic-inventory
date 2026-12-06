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

import React, { useState } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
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

export const AppContent: React.FC = () => {
  const { isAuthenticated, isLoading } = useAuth();
  const { theme } = useTheme();
  const [activeTab, setActiveTab] = useState<TabType>('dashboard');
  const [isLoginOpen, setIsLoginOpen] = useState(false);
  const [isProfileOpen, setIsProfileOpen] = useState(false);
  const [isProjectInfoOpen, setIsProjectInfoOpen] = useState(false);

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
    if (activeTab === 'inventory') {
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
    if (activeTab === 'inventory') {
      window.dispatchEvent(new Event('inventory:open-import'));
    } else {
      setActiveTab('inventory');
    }
  };

  const isExternalServiceTab = ['catalog-service', 'forecasting-service', 'grafana', 'prometheus'].includes(activeTab);

  return (
    <div
      className={`min-h-screen transition-colors duration-200 ${
        theme === 'dark' ? 'bg-slate-950 text-slate-100' : 'bg-slate-50 text-slate-900'
      } flex flex-col`}
    >
      <Navbar
        activeTab={activeTab}
        setActiveTab={setActiveTab}
        onOpenLogin={() => setIsLoginOpen(true)}
        onOpenProfile={() => setIsProfileOpen(true)}
        onOpenProjectInfo={() => setIsProjectInfoOpen(true)}
        onNewItem={navigateToAddItem}
      />

      <main className="flex-1 p-6 max-w-7xl mx-auto w-full">
        {activeTab === 'dashboard' && (
          <InventoryDashboard
            onOpenAddItem={navigateToAddItem}
            onOpenImportCsv={navigateToImportCsv}
          />
        )}
        {activeTab === 'inventory' && <InventoryTable />}
        {activeTab === 'orders' && <PurchaseOrdersView />}
        {activeTab === 'reservations' && <ReservationConsoleView />}
        {activeTab === 'chat' && <AgenticWorkspace />}
        {activeTab === 'logging' && <LoggingAdmin />}
        {activeTab === 'users' && <UserManagementView />}
        {isExternalServiceTab && <ExternalServiceView serviceId={activeTab} />}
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
