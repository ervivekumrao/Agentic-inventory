import React, { useState } from 'react';
import { LayoutDashboard, Package, ShoppingCart, Clock, Bot, ShieldAlert, LogIn, LogOut, User, Menu, X } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export type TabType = 'dashboard' | 'inventory' | 'orders' | 'reservations' | 'chat' | 'logging';

interface NavbarProps {
  activeTab: TabType;
  setActiveTab: (tab: TabType) => void;
  onOpenLogin: () => void;
}

export const Navbar: React.FC<NavbarProps> = ({ activeTab, setActiveTab, onOpenLogin }) => {
  const { user, logout, isAuthenticated } = useAuth();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const handleTabClick = (tab: TabType) => {
    setActiveTab(tab);
    setMobileMenuOpen(false);
  };

  return (
    <header className="sticky top-0 z-50 bg-slate-900/90 backdrop-blur-md border-b border-slate-800 px-4 md:px-6 py-3 flex flex-wrap items-center justify-between shadow-xl">
      <div
        className="flex items-center gap-3 cursor-pointer focus:outline-none focus:ring-2 focus:ring-sky-500 rounded-lg p-1"
        onClick={() => handleTabClick('dashboard')}
        tabIndex={0}
        role="button"
        aria-label="Smart Inventory Enterprise Home"
        onKeyDown={(e) => e.key === 'Enter' && handleTabClick('dashboard')}
      >
        <div className="w-9 h-9 rounded-xl bg-gradient-to-tr from-sky-500 to-indigo-600 flex items-center justify-center font-bold text-white shadow-lg shadow-sky-500/20">
          SI
        </div>
        <div>
          <h1 className="text-base font-bold text-slate-100 tracking-tight flex items-center gap-2">
            Smart Inventory <span className="text-xs px-2 py-0.5 rounded-full bg-sky-500/10 text-sky-400 border border-sky-500/30">v1.0 Enterprise</span>
          </h1>
          <p className="text-xs text-slate-400 hidden sm:block">High-Scale Telemetry & Agentic AI Hub</p>
        </div>
      </div>

      {/* Mobile Menu Toggle Button */}
      <button
        onClick={() => setMobileMenuOpen(!mobileMenuOpen)}
        aria-label="Toggle Navigation Menu"
        aria-expanded={mobileMenuOpen}
        className="md:hidden p-2 rounded-lg text-slate-400 hover:text-slate-100 hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-sky-500"
      >
        {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
      </button>

      {/* Desktop & Mobile Navigation */}
      <nav className={`w-full md:w-auto ${mobileMenuOpen ? 'block' : 'hidden'} md:flex items-center gap-1 bg-slate-950/60 p-1.5 rounded-xl border border-slate-800 mt-3 md:mt-0`} role="tablist" aria-label="Main Navigation">
        <button
          role="tab"
          aria-selected={activeTab === 'dashboard'}
          onClick={() => handleTabClick('dashboard')}
          className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
            activeTab === 'dashboard'
              ? 'bg-sky-500/15 text-sky-400 border border-sky-500/30 shadow-md'
              : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
          }`}
        >
          <LayoutDashboard className="w-4 h-4" />
          Dashboard
        </button>

        <button
          role="tab"
          aria-selected={activeTab === 'inventory'}
          onClick={() => handleTabClick('inventory')}
          className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
            activeTab === 'inventory'
              ? 'bg-sky-500/15 text-sky-400 border border-sky-500/30 shadow-md'
              : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
          }`}
        >
          <Package className="w-4 h-4" />
          Stock Operations
        </button>

        <button
          role="tab"
          aria-selected={activeTab === 'orders'}
          onClick={() => handleTabClick('orders')}
          className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
            activeTab === 'orders'
              ? 'bg-sky-500/15 text-sky-400 border border-sky-500/30 shadow-md'
              : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
          }`}
        >
          <ShoppingCart className="w-4 h-4" />
          Purchase Orders
        </button>

        <button
          role="tab"
          aria-selected={activeTab === 'reservations'}
          onClick={() => handleTabClick('reservations')}
          className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
            activeTab === 'reservations'
              ? 'bg-sky-500/15 text-sky-400 border border-sky-500/30 shadow-md'
              : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
          }`}
        >
          <Clock className="w-4 h-4" />
          Reservations
        </button>

        <button
          role="tab"
          aria-selected={activeTab === 'chat'}
          onClick={() => handleTabClick('chat')}
          className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-indigo-500 ${
            activeTab === 'chat'
              ? 'bg-indigo-500/15 text-indigo-400 border border-indigo-500/30 shadow-md'
              : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
          }`}
        >
          <Bot className="w-4 h-4" />
          AI Workspace
        </button>

        <button
          role="tab"
          aria-selected={activeTab === 'logging'}
          onClick={() => handleTabClick('logging')}
          className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-amber-500 ${
            activeTab === 'logging'
              ? 'bg-amber-500/15 text-amber-400 border border-amber-500/30 shadow-md'
              : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
          }`}
        >
          <ShieldAlert className="w-4 h-4" />
          Log Admin
        </button>
      </nav>

      <div className={`w-full md:w-auto ${mobileMenuOpen ? 'flex' : 'hidden'} md:flex items-center gap-4 mt-3 md:mt-0 justify-end`}>
        {isAuthenticated && user ? (
          <div className="flex items-center gap-3">
            <div className="flex items-center gap-2 px-3 py-1.5 rounded-lg bg-slate-800/80 border border-slate-700 text-xs text-slate-300">
              <User className="w-3.5 h-3.5 text-sky-400" />
              <span className="font-semibold">{user.username}</span>
              <span className="text-[10px] bg-sky-950 text-sky-300 px-1.5 py-0.5 rounded border border-sky-800">
                {user.roles?.[0]?.replace('ROLE_', '') || 'USER'}
              </span>
            </div>
            <button
              onClick={logout}
              aria-label="Sign Out"
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-medium transition-colors border border-slate-700 focus:outline-none focus:ring-2 focus:ring-slate-400"
            >
              <LogOut className="w-3.5 h-3.5" />
              Sign Out
            </button>
          </div>
        ) : (
          <button
            onClick={onOpenLogin}
            aria-label="Sign In"
            className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white text-xs font-bold transition-all shadow-lg shadow-sky-500/20 focus:outline-none focus:ring-2 focus:ring-sky-400"
          >
            <LogIn className="w-4 h-4" />
            Sign In / JWT
          </button>
        )}
      </div>
    </header>
  );
};
