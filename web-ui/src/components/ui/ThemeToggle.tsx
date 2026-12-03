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

import React from 'react';
import { Sun, Moon } from 'lucide-react';
import { useTheme } from '../../context/ThemeContext';

interface ThemeToggleProps {
  className?: string;
}

export const ThemeToggle: React.FC<ThemeToggleProps> = ({ className = '' }) => {
  const { theme, setTheme, toggleTheme } = useTheme();
  const isDark = theme === 'dark';

  return (
    <div
      onClick={toggleTheme}
      role="button"
      tabIndex={0}
      aria-label={`Switch to ${isDark ? 'light' : 'dark'} theme`}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          toggleTheme();
        }
      }}
      className={`relative inline-flex items-center bg-slate-900/90 dark:bg-slate-950/90 border border-slate-700/80 dark:border-slate-800 p-1 rounded-full cursor-pointer transition-all shadow-inner gap-1 hover:border-slate-600 focus:outline-none focus:ring-2 focus:ring-sky-500 ${className}`}
    >
      {/* Sun Icon Button */}
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setTheme('light');
        }}
        aria-label="Light mode"
        className={`w-7 h-7 rounded-full flex items-center justify-center transition-all duration-200 ${
          !isDark
            ? 'bg-amber-500/20 text-amber-400 border border-amber-500/40 shadow-md shadow-amber-500/10'
            : 'text-slate-400 hover:text-slate-200'
        }`}
      >
        <Sun className="w-4 h-4" />
      </button>

      {/* Moon Icon Button */}
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          setTheme('dark');
        }}
        aria-label="Dark mode"
        className={`w-7 h-7 rounded-full flex items-center justify-center transition-all duration-200 ${
          isDark
            ? 'bg-slate-900 text-sky-400 border border-sky-500/50 shadow-md shadow-sky-500/20'
            : 'text-slate-400 hover:text-slate-200'
        }`}
      >
        <Moon className="w-4 h-4 fill-sky-400/20" />
      </button>
    </div>
  );
};

export default ThemeToggle;
