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
import { canAccessPage, visiblePages } from '../access/pages';
import { BrandLogo } from './ui/BrandLogo';
import { useBranding } from '../branding/BrandingContext';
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
  Users,
  UserCheck,
  BookOpen,
  TrendingUp,
  BarChart2,
  Flame,
  ChevronLeft,
  ChevronRight,
  ChevronDown,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { ThemeToggle } from './ui/ThemeToggle';
import { UserAvatar } from './ui/UserAvatar';
import { ProjectInfoModal } from './ProjectInfoModal';

export type TabType =
  | 'dashboard'
  | 'inventory'
  | 'orders'
  | 'reservations'
  | 'chat'
  | 'logging'
  | 'users'
  | 'catalog-service'
  | 'forecasting-service'
  | 'grafana'
  | 'prometheus';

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

export const Navbar: React.FC<NavbarProps> = ({
  activeTab,
  setActiveTab,
  onOpenLogin,
  onOpenProfile,
  onOpenProjectInfo,
}) => {
  const { user, logout, isAuthenticated } = useAuth();
  const branding = useBranding();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [userMenuOpen, setUserMenuOpen] = useState(false);
  const [localProjectInfoOpen, setLocalProjectInfoOpen] = useState(false);
  const userMenuRef = useRef<HTMLDivElement>(null);
  const navRef = useRef<HTMLElement>(null);

  const [canScrollLeft, setCanScrollLeft] = useState(false);
  const [canScrollRight, setCanScrollRight] = useState(false);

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

  const updateScrollState = () => {
    const el = navRef.current;
    if (!el) return;
    setCanScrollLeft(el.scrollLeft > 2);
    setCanScrollRight(el.scrollLeft < el.scrollWidth - el.clientWidth - 2);
  };

  useEffect(() => {
    const el = navRef.current;
    if (!el) return;

    updateScrollState();

    const handleWheel = (e: WheelEvent) => {
      if (e.deltaY !== 0) {
        e.preventDefault();
        el.scrollLeft += e.deltaY;
      }
    };

    el.addEventListener('wheel', handleWheel, { passive: false });
    el.addEventListener('scroll', updateScrollState);
    window.addEventListener('resize', updateScrollState);

    return () => {
      el.removeEventListener('wheel', handleWheel);
      el.removeEventListener('scroll', updateScrollState);
      window.removeEventListener('resize', updateScrollState);
    };
  }, []);

  const scrollNav = (direction: 'left' | 'right') => {
    const el = navRef.current;
    if (!el) return;
    const amount = direction === 'left' ? -220 : 220;
    el.scrollBy({ left: amount, behavior: 'smooth' });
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
  const isAdminOrManager = userRoles.some((r) => {
    const u = String(r).toUpperCase();
    return u.includes('ADMIN') || u.includes('MANAGER');
  });
  const displayRole = userRoles[0] ? userRoles[0].replace('ROLE_', '').toUpperCase() : 'USER';
  const displayRoleLabel = formatRoleLabel(userRoles[0]);
  const permissionsList = user?.permissions || [];
  const allowedPages = visiblePages(user);

  return (
    <header className="sticky top-0 z-[100] bg-white/90 dark:bg-slate-900/95 backdrop-blur-md border-b border-slate-200 dark:border-slate-800 px-4 md:px-6 py-2.5 flex flex-nowrap items-center justify-between shadow-md transition-colors duration-200 gap-3 w-full">
      {/* Left Section: Logo & Title (Strictly No Subtitle) */}
      <div className="flex items-center gap-2.5 shrink-0">
        <button
          type="button"
          onClick={handleOpenProjectInfo}
          aria-label="Project Information"
          title={`About ${branding.productName}`}
          className="rounded-xl hover:ring-2 hover:ring-sky-400 focus:outline-none focus:ring-2 focus:ring-sky-500 transition-all cursor-pointer shrink-0"
        >
          <BrandLogo size={36} variant="symbol" />
        </button>
        <div
          className="cursor-pointer focus:outline-none focus:ring-2 focus:ring-sky-500 rounded-md shrink-0"
          onClick={() => handleTabClick('dashboard')}
          tabIndex={0}
          role="button"
          aria-label={`${branding.productName} Home`}
          onKeyDown={(e) => e.key === 'Enter' && handleTabClick('dashboard')}
        >
          <h1 className="text-base font-bold text-slate-900 dark:text-slate-100 tracking-tight whitespace-nowrap truncate max-w-[240px] sm:max-w-none" title={branding.productName}>
            <span className="hidden sm:inline">{branding.productName}</span>
            <span className="sm:hidden">{branding.shortName}</span>
          </h1>
        </div>
      </div>

      {/* Mobile Menu Toggle Button */}
      <button
        onClick={() => setMobileMenuOpen(!mobileMenuOpen)}
        aria-label="Toggle Navigation Menu"
        aria-expanded={mobileMenuOpen}
        className="md:hidden p-2 rounded-lg text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-800 focus:outline-none focus:ring-2 focus:ring-sky-500 shrink-0"
      >
        {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
      </button>

      {/* Center Section: Navigation Options (Horizontally Scrollable via wheel & arrows) */}
      <div className={`relative w-full md:w-auto md:flex-1 ${mobileMenuOpen ? 'block' : 'hidden'} md:flex items-center justify-center min-w-0 overflow-hidden px-2 group`}>
        {canScrollLeft && (
          <button
            type="button"
            onClick={() => scrollNav('left')}
            aria-label="Scroll navigation left"
            className="absolute left-1 z-20 p-1 rounded-full bg-white/90 dark:bg-slate-900/90 text-slate-700 dark:text-slate-200 border border-slate-300 dark:border-slate-700 shadow-lg hover:bg-slate-100 dark:hover:bg-slate-800 transition-all shrink-0 cursor-pointer"
          >
            <ChevronLeft className="w-3.5 h-3.5" />
          </button>
        )}

        <nav
          ref={navRef}
          className="flex items-center gap-1 bg-slate-100 dark:bg-slate-950/80 p-1.5 rounded-xl border border-slate-200 dark:border-slate-800 overflow-x-auto no-scrollbar max-w-full scroll-smooth"
          role="tablist"
          aria-label="Main Navigation"
        >
          <button
            role="tab"
            aria-selected={activeTab === 'dashboard'}
            onClick={() => handleTabClick('dashboard')}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
              activeTab === 'dashboard'
                ? 'bg-sky-500/15 text-sky-600 dark:text-sky-400 border border-sky-500/30 shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
            }`}
          >
            <LayoutDashboard className="w-3.5 h-3.5" />
            Dashboard
          </button>

          <button
            role="tab"
            aria-selected={activeTab === 'inventory'}
            onClick={() => handleTabClick('inventory')}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
              activeTab === 'inventory'
                ? 'bg-sky-500/15 text-sky-600 dark:text-sky-400 border border-sky-500/30 shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
            }`}
          >
            <Package className="w-3.5 h-3.5" />
            Stock Operations
          </button>

          {allowedPages.some((p) => p.id === 'orders') && (
            <button
              role="tab"
              aria-selected={activeTab === 'orders'}
              onClick={() => handleTabClick('orders')}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
                activeTab === 'orders'
                  ? 'bg-sky-500/15 text-sky-600 dark:text-sky-400 border border-sky-500/30 shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
              }`}
            >
              <ShoppingCart className="w-3.5 h-3.5" />
              Purchase Orders
            </button>
          )}

          <button
            role="tab"
            aria-selected={activeTab === 'reservations'}
            onClick={() => handleTabClick('reservations')}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
              activeTab === 'reservations'
                ? 'bg-sky-500/15 text-sky-600 dark:text-sky-400 border border-sky-500/30 shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
            }`}
          >
            <Clock className="w-3.5 h-3.5" />
            Reservations
          </button>

          <button
            role="tab"
            aria-selected={activeTab === 'chat'}
            onClick={() => handleTabClick('chat')}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-indigo-500 ${
              activeTab === 'chat'
                ? 'bg-indigo-500/15 text-indigo-600 dark:text-indigo-400 border border-indigo-500/30 shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
            }`}
          >
            <Bot className="w-3.5 h-3.5" />
            AI Workspace
          </button>

          {allowedPages.some((p) => p.id === 'logging') && (
            <button
              role="tab"
              aria-selected={activeTab === 'logging'}
              onClick={() => handleTabClick('logging')}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-amber-500 ${
                activeTab === 'logging'
                  ? 'bg-amber-500/15 text-amber-600 dark:text-amber-400 border border-amber-500/30 shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
              }`}
            >
              <ShieldAlert className="w-3.5 h-3.5" />
              Log Admin
            </button>
          )}

          {allowedPages.some((p) => p.id === 'users') && (
            <button
              role="tab"
              aria-selected={activeTab === 'users'}
              onClick={() => handleTabClick('users')}
              className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-purple-500 ${
                activeTab === 'users'
                  ? 'bg-purple-500/15 text-purple-600 dark:text-purple-400 border border-purple-500/30 shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
              }`}
            >
              <Users className="w-3.5 h-3.5" />
              Users
            </button>
          )}

          {/* Additional External Service Tabs */}
          {allowedPages.some((p) => p.group === 'tools') && (
            <>
              <div className="h-4 w-[1px] bg-slate-300 dark:bg-slate-800 mx-1 shrink-0" />

              {allowedPages.some((p) => p.id === 'catalog-service') && (
                <button
                  role="tab"
                  aria-selected={activeTab === 'catalog-service'}
                  onClick={() => handleTabClick('catalog-service')}
                  className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-sky-500 ${
                    activeTab === 'catalog-service'
                      ? 'bg-sky-500/15 text-sky-600 dark:text-sky-400 border border-sky-500/30 shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
                  }`}
                >
                  <BookOpen className="w-3.5 h-3.5 text-sky-500" />
                  Catalog Service
                </button>
              )}

              {allowedPages.some((p) => p.id === 'forecasting-service') && (
                <button
                  role="tab"
                  aria-selected={activeTab === 'forecasting-service'}
                  onClick={() => handleTabClick('forecasting-service')}
                  className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-emerald-500 ${
                    activeTab === 'forecasting-service'
                      ? 'bg-emerald-500/15 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30 shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
                  }`}
                >
                  <TrendingUp className="w-3.5 h-3.5 text-emerald-500" />
                  Forecasting Service
                </button>
              )}

              {allowedPages.some((p) => p.id === 'grafana') && (
                <button
                  role="tab"
                  aria-selected={activeTab === 'grafana'}
                  onClick={() => handleTabClick('grafana')}
                  className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-orange-500 ${
                    activeTab === 'grafana'
                      ? 'bg-amber-500/15 text-amber-600 dark:text-amber-400 border border-amber-500/30 shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
                  }`}
                >
                  <BarChart2 className="w-3.5 h-3.5 text-amber-500" />
                  Grafana
                </button>
              )}

              {allowedPages.some((p) => p.id === 'prometheus') && (
                <button
                  role="tab"
                  aria-selected={activeTab === 'prometheus'}
                  onClick={() => handleTabClick('prometheus')}
                  className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-all focus:outline-none focus:ring-2 focus:ring-rose-500 ${
                    activeTab === 'prometheus'
                      ? 'bg-rose-500/15 text-rose-600 dark:text-rose-400 border border-rose-500/30 shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-800/50'
                  }`}
                >
                  <Flame className="w-3.5 h-3.5 text-rose-500" />
                  Prometheus
                </button>
              )}
            </>
          )}
        </nav>

        {canScrollRight && (
          <button
            type="button"
            onClick={() => scrollNav('right')}
            aria-label="Scroll navigation right"
            className="absolute right-1 z-20 p-1 rounded-full bg-white/90 dark:bg-slate-900/90 text-slate-700 dark:text-slate-200 border border-slate-300 dark:border-slate-700 shadow-lg hover:bg-slate-100 dark:hover:bg-slate-800 transition-all shrink-0 cursor-pointer"
          >
            <ChevronRight className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      {/* Right Section: Theme Toggle BEFORE Account Avatar Icon */}
      <div className={`w-full md:w-auto ${mobileMenuOpen ? 'flex' : 'hidden'} md:flex items-center gap-3 justify-end shrink-0`}>
        {/* Theme Switcher Toggle */}
        <ThemeToggle />

        {/* Account Button (Avatar Image + Expand Chevron) */}
        {isAuthenticated && user ? (
          <div className="relative" ref={userMenuRef}>
            <button
              onClick={() => setUserMenuOpen((prev) => !prev)}
              aria-label="User Account Menu"
              aria-expanded={userMenuOpen}
              aria-haspopup="true"
              className="flex items-center gap-1.5 rounded-full focus:outline-none focus:ring-2 focus:ring-sky-500 hover:ring-2 hover:ring-sky-400 transition-all cursor-pointer p-0.5 shrink-0 text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100"
            >
              <UserAvatar className="w-8 h-8 text-xs font-bold shadow-md" userInitial={userInitial} />
              <ChevronDown className={`w-3.5 h-3.5 transition-transform duration-200 ${userMenuOpen ? 'rotate-180' : ''}`} />
            </button>

            {/* User Account Dropdown Menu */}
            {userMenuOpen && (
              <div
                className="absolute right-0 mt-2 w-64 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-2xl p-3 z-50 text-slate-900 dark:text-slate-100 focus:outline-none animate-in fade-in slide-in-from-top-2 duration-150"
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
                <div className="px-2.5 py-2 mb-2 rounded-xl bg-slate-50 dark:bg-slate-950/80 border border-slate-200 dark:border-slate-800/80">
                  <div className="text-[10px] font-bold uppercase tracking-wider text-slate-500 dark:text-slate-400 mb-1.5">
                    Your permissions
                  </div>
                  {permissionsList.length > 0 ? (
                    <div className="flex flex-wrap gap-1">
                      {permissionsList.map((perm) => (
                        <span
                          key={perm}
                          className="text-[10px] px-1.5 py-0.5 rounded bg-white dark:bg-slate-800 text-sky-600 dark:text-sky-300 border border-slate-200 dark:border-slate-700 font-mono"
                        >
                          {perm}
                        </span>
                      ))}
                    </div>
                  ) : (
                    <span className="text-[11px] text-slate-500 dark:text-slate-400">Role-based ({displayRole})</span>
                  )}
                </div>

                {/* Account Actions */}
                <button
                  onClick={() => {
                    setUserMenuOpen(false);
                    if (onOpenProfile) onOpenProfile();
                  }}
                  role="menuitem"
                  className="w-full flex items-center gap-2.5 px-3 py-2.5 text-xs font-semibold text-slate-700 dark:text-slate-300 hover:text-sky-600 dark:hover:text-sky-400 hover:bg-sky-500/10 rounded-xl transition-colors group mb-1"
                >
                  <UserCheck className="w-4 h-4 text-slate-400 group-hover:text-sky-500 transition-colors" />
                  My Profile &amp; Security
                </button>

                <div className="my-1 border-t border-slate-200 dark:border-slate-800" />

                {/* Sign Out Action */}
                <button
                  onClick={() => {
                    setUserMenuOpen(false);
                    logout();
                  }}
                  role="menuitem"
                  className="w-full flex items-center gap-2.5 px-3 py-2.5 text-xs font-semibold text-slate-700 dark:text-slate-300 hover:text-rose-600 dark:hover:text-rose-400 hover:bg-rose-500/10 rounded-xl transition-colors group"
                >
                  <LogOut className="w-4 h-4 text-slate-400 group-hover:text-rose-500 transition-colors" />
                  Sign Out
                </button>
              </div>
            )}
          </div>
        ) : (
          <button
            onClick={onOpenLogin}
            aria-label="Sign In"
            className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white text-xs font-bold transition-all shadow-lg shadow-sky-500/20 focus:outline-none focus:ring-2 focus:ring-sky-400 shrink-0"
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
