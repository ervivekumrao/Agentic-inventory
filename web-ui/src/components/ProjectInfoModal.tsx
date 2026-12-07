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

import React, { useEffect, useState } from 'react';
import { Copy, Check, Cpu, Database, ExternalLink, Info, Layers, RefreshCw } from 'lucide-react';
import { Modal } from './ui/Modal';
import { getAdminSystemRuntime, getSystemAbout, SystemAboutInfo, SystemRuntimeInfo } from '../api/system';
import { useAuth } from '../context/AuthContext';
import { BrandLogo } from './ui/BrandLogo';
import { useBranding } from '../branding/BrandingContext';

interface ProjectInfoModalProps {
  isOpen: boolean;
  onClose: () => void;
}

function formatUptime(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 0) return 'N/A';
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const mins = Math.floor((seconds % 3600) / 60);
  const secs = Math.floor(seconds % 60);
  const parts: string[] = [];
  if (days > 0) parts.push(`${days}d`);
  if (hours > 0 || days > 0) parts.push(`${hours}h`);
  if (mins > 0 || hours > 0 || days > 0) parts.push(`${mins}m`);
  parts.push(`${secs}s`);
  return parts.join(' ');
}

export const ProjectInfoModal: React.FC<ProjectInfoModalProps> = ({ isOpen, onClose }) => {
  const { isAuthenticated, user } = useAuth();
  const branding = useBranding();
  const isAdmin = Boolean(
    user?.roles?.some((r) => String(r).toUpperCase().replace(/^ROLE_/, '') === 'ADMIN')
  );

  const [about, setAbout] = useState<SystemAboutInfo | null>(null);
  const [runtime, setRuntime] = useState<SystemRuntimeInfo | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const loadInfo = async () => {
    if (!isAuthenticated) return;
    setLoading(true);
    setError(null);
    try {
      const aboutData = await getSystemAbout();
      setAbout(aboutData);
      if (isAdmin) {
        try {
          const runtimeData = await getAdminSystemRuntime();
          setRuntime(runtimeData);
        } catch {
          setRuntime(null);
        }
      } else {
        setRuntime(null);
      }
    } catch {
      setError('Unable to load project information from inventory-service.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (isOpen && isAuthenticated) {
      loadInfo();
    }
    if (!isOpen) {
      setCopied(false);
    }
  }, [isOpen, isAuthenticated, isAdmin]);

  const handleCopy = async () => {
    if (!about || !navigator?.clipboard?.writeText) return;
    const lines = [
      `${about.name} (${about.version}, build #${about.buildNumber}, commit ${about.commit})`,
      `Build Time: ${about.buildTime ?? 'N/A'}`,
      `License: ${about.license}`,
    ];
    if (isAdmin && runtime) {
      lines.push(
        `Spring Boot: ${runtime.springBootVersion} | Profiles: ${runtime.activeProfiles.join(', ')}`,
        `JVM: Java ${runtime.javaVersion} (${runtime.javaVendor})`,
        `OS: ${runtime.osName} (${runtime.osArch}) | CPUs: ${runtime.availableProcessors} | Max Heap: ${runtime.maxMemoryMb} MB`,
        `Database: ${runtime.databaseProduct} ${runtime.databaseVersion} (${runtime.databaseDialect}, tier=${runtime.databaseTier})`,
        `Reservation Locking: ${runtime.reservationStrategy} (${runtime.skipLockedSyntax})`
      );
    }

    try {
      await navigator.clipboard.writeText(lines.join('\n'));
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard write unavailable in non-secure contexts
    }
  };

  return (
    <Modal isOpen={isOpen} onClose={onClose} title={`About ${branding.productName}`} maxWidth="max-w-2xl">
      <div className="space-y-5">
        {/* Project Header Card */}
        <div className="flex flex-wrap items-center justify-between gap-3 p-4 rounded-xl bg-slate-100 dark:bg-slate-950/70 border border-slate-200 dark:border-slate-800">
          <div className="flex items-center gap-3">
            <BrandLogo size={44} variant="symbol" />
            <div>
              <h3 className="text-base font-bold text-slate-900 dark:text-slate-100">{about?.name ?? branding.productName}</h3>
              <p className="text-xs text-slate-600 dark:text-slate-400">
                {branding.tagline || 'High-Scale Telemetry & Agentic AI Hub'}
                {branding.organization && <span className="ml-2 font-medium">({branding.organization})</span>}
              </p>
              {branding.supportUrl && (
                <a
                  href={branding.supportUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="text-[11px] text-sky-500 hover:underline flex items-center gap-1 mt-0.5"
                >
                  <span>Support Page</span>
                  <ExternalLink className="w-3 h-3" />
                </a>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2">
            <span className="text-[11px] font-mono px-2.5 py-1 rounded-lg bg-slate-200 dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-300">
              {about?.license ?? 'Apache-2.0'}
            </span>
            {isAuthenticated && (
              <button
                type="button"
                onClick={loadInfo}
                disabled={loading}
                aria-label="Refresh Project Info"
                className="p-2 rounded-lg bg-slate-200 dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-slate-600 dark:text-slate-400 hover:text-sky-600 dark:hover:text-sky-400 hover:border-sky-500/40 transition-colors disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
              </button>
            )}
          </div>
        </div>

        {loading && !about && (
          <div className="py-8 text-center text-xs text-slate-600 dark:text-slate-400">
            Loading project details...
          </div>
        )}

        {error && !about && (
          <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-xs text-rose-600 dark:text-rose-300">
            {error}
          </div>
        )}

        {about && (
          <>
            {/* Application & Build */}
            <section className="space-y-2">
              <h4 className="text-xs font-bold uppercase tracking-wider text-slate-600 dark:text-slate-400 flex items-center gap-1.5">
                <Layers className="w-3.5 h-3.5 text-sky-600 dark:text-sky-400" />
                Application &amp; Build
              </h4>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 text-xs">
                <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                  <div className="text-slate-600 dark:text-slate-400">Version</div>
                  <div className="font-mono font-semibold text-slate-900 dark:text-slate-100 mt-0.5">{about.version}</div>
                </div>
                <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                  <div className="text-slate-600 dark:text-slate-400">Build Number / Commit</div>
                  <div className="font-mono font-semibold text-slate-900 dark:text-slate-100 mt-0.5">
                    #{about.buildNumber} ({about.commit})
                  </div>
                </div>
                <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                  <div className="text-slate-600 dark:text-slate-400">Build Timestamp</div>
                  <div className="font-mono font-semibold text-slate-800 dark:text-slate-200 mt-0.5 truncate">
                    {about.buildTime ?? 'Local dev build'}
                  </div>
                </div>
                {about.links && (
                  <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 flex items-center gap-3 flex-wrap">
                    <a
                      href={about.links.documentation}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 text-sky-600 dark:text-sky-400 hover:text-sky-500 font-semibold"
                    >
                      Docs <ExternalLink className="w-3 h-3" />
                    </a>
                    <a
                      href={about.links.source}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 text-sky-600 dark:text-sky-400 hover:text-sky-500 font-semibold"
                    >
                      Source <ExternalLink className="w-3 h-3" />
                    </a>
                    <a
                      href={about.links.issues}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1 text-sky-600 dark:text-sky-400 hover:text-sky-500 font-semibold"
                    >
                      Issues <ExternalLink className="w-3 h-3" />
                    </a>
                  </div>
                )}
              </div>
            </section>

            {/* Runtime & JVM (ADMIN only) */}
            {isAdmin && runtime && (
              <>
                <section className="space-y-2">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-slate-600 dark:text-slate-400 flex items-center gap-1.5">
                    <Cpu className="w-3.5 h-3.5 text-indigo-600 dark:text-indigo-400" />
                    Runtime &amp; JVM
                  </h4>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 text-xs">
                    <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                      <div className="text-slate-600 dark:text-slate-400">Java Runtime</div>
                      <div className="font-mono font-semibold text-slate-900 dark:text-slate-100 mt-0.5">
                        Java {runtime.javaVersion} ({runtime.javaVendor})
                      </div>
                    </div>
                    <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                      <div className="text-slate-600 dark:text-slate-400">Spring Boot &amp; Profiles</div>
                      <div className="font-mono font-semibold text-slate-800 dark:text-slate-200 mt-0.5 truncate">
                        {runtime.springBootVersion} [{runtime.activeProfiles.join(', ')}]
                      </div>
                    </div>
                    <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                      <div className="text-slate-600 dark:text-slate-400">Operating System &amp; Arch</div>
                      <div className="font-mono font-semibold text-slate-800 dark:text-slate-200 mt-0.5 truncate">
                        {runtime.osName} ({runtime.osArch})
                      </div>
                    </div>
                    <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                      <div className="text-slate-600 dark:text-slate-400">Compute, Heap &amp; Uptime</div>
                      <div className="font-mono font-semibold text-slate-800 dark:text-slate-200 mt-0.5">
                        {runtime.availableProcessors} vCPU · {runtime.maxMemoryMb} MB heap · {formatUptime(runtime.uptimeSeconds)}
                      </div>
                    </div>
                  </div>
                </section>

                {/* Database & Locking (ADMIN only) */}
                <section className="space-y-2">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-slate-600 dark:text-slate-400 flex items-center gap-1.5">
                    <Database className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400" />
                    Database &amp; Reservation Engine
                  </h4>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 text-xs">
                    <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                      <div className="text-slate-600 dark:text-slate-400">Database Engine</div>
                      <div className="font-semibold text-slate-900 dark:text-slate-100 mt-0.5">
                        {runtime.databaseProduct} {runtime.databaseVersion} ({runtime.databaseDialect})
                      </div>
                    </div>
                    <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                      <div className="text-slate-600 dark:text-slate-400">Locking Strategy &amp; Tier</div>
                      <div className="font-mono font-semibold text-emerald-700 dark:text-emerald-300 mt-0.5 truncate">
                        {runtime.reservationStrategy} · {runtime.databaseTier}
                      </div>
                    </div>
                  </div>
                </section>
              </>
            )}
          </>
        )}

        {!isAuthenticated && (
          <div className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs text-slate-600 dark:text-slate-400 flex items-center gap-2">
            <Info className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
            Sign in to view live build and version information.
          </div>
        )}

        {/* Modal Footer */}
        <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-200 dark:border-slate-800">
          {about && (
            <button
              type="button"
              onClick={handleCopy}
              className="flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-800 dark:text-slate-200 text-xs font-semibold transition-colors"
            >
              {copied ? <Check className="w-3.5 h-3.5 text-emerald-600 dark:text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
              {copied ? 'Copied' : 'Copy details'}
            </button>
          )}
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 text-xs font-bold transition-colors"
          >
            Close
          </button>
        </div>
      </div>
    </Modal>
  );
};
