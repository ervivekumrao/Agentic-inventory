import React, { useState } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Navbar, TabType } from './components/Navbar';
import { InventoryDashboard } from './components/InventoryDashboard';
import { InventoryTable } from './components/InventoryTable';
import { PurchaseOrdersView } from './components/PurchaseOrdersView';
import { ReservationConsoleView } from './components/ReservationConsoleView';
import { AgenticWorkspace } from './components/AgenticWorkspace';
import { LoggingAdmin } from './components/LoggingAdmin';
import { LoginModal } from './components/LoginModal';
import { LoginScreen } from './components/LoginScreen';

export const AppContent: React.FC = () => {
  const { isAuthenticated } = useAuth();
  const [activeTab, setActiveTab] = useState<TabType>('dashboard');
  const [isLoginOpen, setIsLoginOpen] = useState(false);

  if (!isAuthenticated) {
    return <LoginScreen />;
  }

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col">
      <Navbar
        activeTab={activeTab}
        setActiveTab={setActiveTab}
        onOpenLogin={() => setIsLoginOpen(true)}
      />

      <main className="flex-1 p-6 max-w-7xl mx-auto w-full">
        {activeTab === 'dashboard' && <InventoryDashboard />}
        {activeTab === 'inventory' && <InventoryTable />}
        {activeTab === 'orders' && <PurchaseOrdersView />}
        {activeTab === 'reservations' && <ReservationConsoleView />}
        {activeTab === 'chat' && <AgenticWorkspace />}
        {activeTab === 'logging' && <LoggingAdmin />}
      </main>

      <LoginModal isOpen={isLoginOpen} onClose={() => setIsLoginOpen(false)} />
    </div>
  );
};

export const App: React.FC = () => {
  return (
    <AuthProvider>
      <AppContent />
    </AuthProvider>
  );
};

export default App;
