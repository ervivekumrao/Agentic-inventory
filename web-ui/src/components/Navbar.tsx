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

import React, { useState, useRef, useEffect } from 'react';
import {
  LayoutDashboard,
  Package,
  ShoppingCart,
  Clock,
  Bot,
  ShieldAlert,
  LogIn,
  LogOut,
  Menu,
  X,
  ChevronDown,
  Users,
  UserCheck,
  Plus
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCan } from '../hooks/useCan';
import { ThemeToggle } from './ui/ThemeToggle';
import { UserAvatar } from './ui/UserAvatar';
import { ProjectInfoModal } from './ProjectInfoModal';

export type TabType = 'dashboard' | 'inventory' | 'orders' | 'reservations' | 'chat' | 'logging' | 'users';

interface NavbarProps {
  activeTab: TabType;
  setActiveTab: (tab: TabType) => void;
  onOpenLogin: () => void;
  onOpenProfile?: () => void;
  onOpenProjectInfo?: () => void;
  onNewItem?: () => void;
}

function formatRoleLabel(rawRole?: string): string {
  const normalized = (rawRole || 'USER').replace(/^ROLE_/i, '').toUpperCase();
  switch (normalized) {
    case 'ADMIN':
      return 'Admin';
    case 'MANAGER':
      return 'Manager';
    case 'ENTRY_OPERATOR':
      return 'Operator';
    case 'USER':
      return 'Viewer';
    default:
      return normalized.charAt(0) + normalized.slice(1).toLowerCase();
  }
}

export const Navbar: React.FC<NavbarProps> = ({ activeTab, setActiveTab, onOpenLogin, onOpenProfile, onOpenProjectInfo, onNewItem }) => {
  const { user, logout, isAuthenticated } = useAuth();
  const canCreateItem = useCan('inventory:create');
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [userMenuOpen, setUserMenuOpen] = useState(false);
  const [localProjectInfoOpen, setLocalProjectInfoOpen] = useState(false);
  const userMenuRef = useRef<HTMLDivElement>(null);

  const handleOpenProjectInfo = () => {
    if (onOpenProjectInfo) {
      onOpenProjectInfo();
    } else {
      setLocalProjectInfoOpen(true);
    }
  };

  const handleTabClick = (tab: TabType) => {
    setActiveTab(tab);
    setMobileMenuOpen(false);
  };

  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (userMenuRef.current && !userMenuRef.current.contains(event.target as Node)) {
        setUserMenuOpen(false);
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setUserMenuOpen(false);
      }
    };

    if (userMenuOpen) {
      document.addEventListener('mousedown', handleClickOutside);
      document.addEventListener('keydown', handleKeyDown);
    }
    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [userMenuOpen]);

  const userInitial = user?.username ? user.username.charAt(0).toUpperCase() : 'U';
  const userRoles = user?.roles || [];
  const isAdminOrManager = userRoles.some(r => {
    const u = String(r).toUpperCase();
    return u.includes('ADMIN') || u.includes('MANAGER');
  });
  const displayRole = userRoles[0] ? userRoles[0].replace('ROLE_', '').toUpperCase() : 'USER';
  const displayRoleLabel = formatRoleLabel(userRoles[0]);
  const permissionsList = user?.permissions || [];

  return (
    <header className="sticky top-0 z-50 bg-slate-900/95 dark:bg-slate-900/95 light:bg-white/95 backdrop-blur-md border-b border-slate-800 dark:border-slate-800 light:border-slate-200 px-4 md:px-6 py-2.5 flex flex-wrap items-center justify-between shadow-xl transition-colors duration-200">
      {/* Brand & Logo */}
      <div className="flex items-center gap-3 rounded-lg p-1">
        <button
          type="button"
          onClick={handleOpenProjectInfo}
          aria-label="Project Information"
          title="About Smart Inventory"
          className="w-9 h-9 rounded-xl bg-gradient-to-tr from-sky-500 to-indigo-600 flex items-center justify-center font-bold text-white shadow-lg shadow-sky-500/20 hover:ring-2 hover:ring-sky-400 focus:outline-none focus:ring-2 focus:ring-sky-500 transition-all cursor-pointer"
        >
          SI
        </button>
        <div
          className="cursor-pointer focus:outline-none focus:ring-2 focus:ring-sky-500 rounded-md px-1"
          onClick={() => handleTabClick('dashboard')}
          tabIndex={0}
          role="button"
          aria-label="Smart Inventory Home"
          onKeyDown={(e) => e.key === 'Enter' && handleTabClick('dashboard')}
        >
          <h1 className="text-base font-bold text-slate-100 dark:text-slate-100 light:text-slate-800 tracking-tight">
            Smart Inventory
          </h1>
          <p className="text-xs text-slate-400 dark:text-slate-400 light:text-slate-500 hidden sm:block">High-Scale Telemetry &amp; Agentic AI Hub</p>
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
      <nav className={`w-full md:w-auto ${mobileMenuOpen ? 'block' : 'hidden'} md:flex items-center gap-1 bg-slate-950/60 dark:bg-slate-950/60 light:bg-slate-100 p-1.5 rounded-xl border border-slate-800 dark:border-slate-800 light:border-slate-200 mt-3 md:mt-0`} role="tablist" aria-label="Main Navigation">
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

        {isAuthenticated && isAdminOrManager && (
          <button
            role="tab"
            aria-selected={activeTab === 'users'}
            onClick={() => handleTabClick('users')}
            className={`w-full md:w-auto flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-all focus:outline-none focus:ring-2 focus:ring-purple-500 ${
              activeTab === 'users'
                ? 'bg-purple-500/15 text-purple-400 border border-purple-500/30 shadow-md'
                : 'text-slate-400 hover:text-slate-200 hover:bg-slate-800/50'
            }`}
          >
            <Users className="w-4 h-4" />
            Users
          </button>
        )}
      </nav>

      {/* Right Header Bar Actions: + New Item, Theme Toggle & User Initial Account Button */}
      <div className={`w-full md:w-auto ${mobileMenuOpen ? 'flex' : 'hidden'} md:flex items-center gap-3 mt-3 md:mt-0 justify-end`}>
        {isAuthenticated && user && (
          <button
            onClick={() => canCreateItem && onNewItem && onNewItem()}
            disabled={!canCreateItem}
            title={!canCreateItem ? `Requires Operator, Manager or Admin. You are signed in as ${displayRoleLabel}.` : 'Add a new inventory item'}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-bold transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
              canCreateItem
                ? 'bg-sky-500 hover:bg-sky-400 text-slate-950 shadow-md shadow-sky-500/20'
                : 'bg-slate-800 border border-slate-700 text-slate-500 cursor-not-allowed opacity-60'
            }`}
          >
            <Plus className="w-3.5 h-3.5" />
            <span>+ New item</span>
          </button>
        )}

        {/* Dark / Light Theme Toggle Switch Pill */}
        <ThemeToggle />

        {/* Account Button (First Letter Circle + Role + Dropdown Chevron) */}
        {isAuthenticated && user ? (
          <div className="relative" ref={userMenuRef}>
            <button
              onClick={() => setUserMenuOpen((prev) => !prev)}
              aria-label="User Account Menu"
              aria-expanded={userMenuOpen}
              aria-haspopup="true"
              className="flex items-center gap-2 p-1 pr-2.5 rounded-full bg-slate-800/80 dark:bg-slate-800/80 light:bg-slate-200/80 hover:bg-slate-800 border border-slate-700/80 dark:border-slate-700/80 light:border-slate-300 transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 hover:border-slate-600 group shadow-sm"
            >
              {/* User initial avatar circle */}
              <UserAvatar className="w-8 h-8 text-xs font-bold" userInitial={userInitial} />

              <span className="text-xs font-semibold text-slate-200 dark:text-slate-200 light:text-slate-800 max-w-[100px] truncate hidden sm:inline-block">
                {user.username}
              </span>

              <span className="text-[10px] px-2 py-0.5 rounded-full bg-sky-500/15 text-sky-300 border border-sky-500/30 font-semibold hidden sm:inline-block">
                {displayRoleLabel}
              </span>

              <ChevronDown className={`w-3.5 h-3.5 text-slate-400 dark:text-slate-400 light:text-slate-600 transition-transform duration-200 ${userMenuOpen ? 'rotate-180' : ''}`} />
            </button>

            {/* Clean User Account Dropdown */}
            {userMenuOpen && (
              <div
                className="absolute right-0 mt-2 w-64 rounded-2xl bg-slate-900 dark:bg-slate-900 light:bg-white border border-slate-800 dark:border-slate-800 light:border-slate-200 shadow-2xl p-3 z-50 text-slate-200 dark:text-slate-200 light:text-slate-800 focus:outline-none animate-in fade-in slide-in-from-top-2 duration-150"
                role="menu"
                aria-orientation="vertical"
              >
                {/* User Header Section */}
                <div className="relative rounded-xl bg-gradient-to-r from-sky-600 to-indigo-600 p-4 text-white overflow-hidden mb-2 text-center shadow-md flex flex-col items-center">
                  <UserAvatar className="w-14 h-14 text-xl shadow-lg ring-4 ring-white/30 mb-2" userInitial={userInitial} />
                  <h3 className="text-sm font-bold tracking-tight text-white">{user.username}</h3>
                  <span className="mt-1 text-[10px] bg-white/20 px-2.5 py-0.5 rounded-full font-semibold uppercase tracking-wider text-white">
                    {displayRoleLabel}
                  </span>
                </div>

                {/* User Permissions Summary */}
                <div className="px-2 py-2 mb-2 rounded-xl bg-slate-950/60 border border-slate-800/80">
                  <div className="text-[10px] font-bold uppercase tracking-wider text-slate-400 mb-1.5">
                    Your permissions
                  </div>
                  {permissionsList.length > 0 ? (
                    <div className="flex flex-wrap gap-1">
                      {permissionsList.map((perm) => (
                        <span
                          key={perm}
                          className="text-[10px] px-1.5 py-0.5 rounded bg-slate-800 text-sky-300 border border-slate-700 font-mono"
                        >
                          {perm}
                        </span>
                      ))}
                    </div>
                  ) : (
                    <span className="text-[11px] text-slate-500">Role-based ({displayRole})</span>
                  )}
                </div>

                {/* Account Actions */}
                <button
                  onClick={() => {
                    setUserMenuOpen(false);
                    if (onOpenProfile) onOpenProfile();
                  }}
                  role="menuitem"
                  className="w-full flex items-center gap-2.5 px-3 py-2.5 text-xs font-semibold text-slate-300 dark:text-slate-300 light:text-slate-700 hover:text-sky-400 hover:bg-sky-500/10 rounded-xl transition-colors group mb-1"
                >
                  <UserCheck className="w-4 h-4 text-slate-400 group-hover:text-sky-400 transition-colors" />
                  My Profile & Security
                </button>

                <div className="my-1 border-t border-slate-800 dark:border-slate-800 light:border-slate-200" />

                {/* Sign Out Action */}
                <button
                  onClick={() => {
                    setUserMenuOpen(false);
                    logout();
                  }}
                  role="menuitem"
                  className="w-full flex items-center gap-2.5 px-3 py-2.5 text-xs font-semibold text-slate-300 dark:text-slate-300 light:text-slate-700 hover:text-rose-400 hover:bg-rose-500/10 rounded-xl transition-colors group"
                >
                  <LogOut className="w-4 h-4 text-slate-400 group-hover:text-rose-400 transition-colors" />
                  Sign Out
                </button>
              </div>
            )}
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
      {!onOpenProjectInfo && (
        <ProjectInfoModal isOpen={localProjectInfoOpen} onClose={() => setLocalProjectInfoOpen(false)} />
      )}
    </header>
  );
};
