import React, { useState, useEffect } from 'react';
import { apiClient } from '../api/client';
import { ShieldAlert, Search, RefreshCw, CheckCircle, RotateCcw, X, Filter, Database, Inbox } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

interface DeadLetterEvent {
  id: number;
  aggregateType: string;
  aggregateId: string;
  eventType: string;
  status: string;
  retryCount: number;
  createdAt: string;
}

interface SystemCapabilities {
  product: string;
  version: string;
  probeResult: string;
  supportsSkipLocked: boolean;
  skipLockedSyntax: string;
  tier: string;
  effectiveStrategy: string;
  configuredStrategy: string;
  flywayVendorFolder: string;
  hotSkus: string[];
  explanation: string;
}

interface ServiceStatus {
  id: string;
  name: string;
  status: string;
  url: string;
}

interface LoggerEntry {
  serviceId: string;
  serviceName: string;
  name: string;
  effectiveLevel: string;
  configuredLevel: string | null;
}

const LOG_LEVELS = ['TRACE', 'DEBUG', 'INFO', 'WARN', 'ERROR', 'OFF'];

export const LoggingAdmin: React.FC = () => {
  const { isAuthenticated, user } = useAuth();
  const isAdmin = (user?.roles || []).some((r) => String(r).toUpperCase().includes('ADMIN'));
  const [loggers, setLoggers] = useState<LoggerEntry[]>([]);
  const [services, setServices] = useState<ServiceStatus[]>([]);
  const [capabilities, setCapabilities] = useState<SystemCapabilities | null>(null);
  const [deadLetters, setDeadLetters] = useState<DeadLetterEvent[]>([]);
  const [dlqLoading, setDlqLoading] = useState(false);
  const [filterName, setFilterName] = useState('');
  const [filterService, setFilterService] = useState('ALL');
  const [filterEffectiveLevel, setFilterEffectiveLevel] = useState('ALL');
  const [filterSetLevel, setFilterSetLevel] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  const fetchLoggers = async () => {
    setLoading(true);
    setStatusMsg(null);
    try {
      // First attempt multi-service aggregator endpoint
      const response = await apiClient.get('/api/v1/admin/multi-loggers');
      const data = response.data;
      if (data && Array.isArray(data.loggers)) {
        setLoggers(data.loggers);
        if (Array.isArray(data.services)) {
          setServices(data.services);
        }
        setLoading(false);
        return;
      }
    } catch (err: any) {
      // Fallback to single-service Spring Boot actuator
      try {
        const response = await apiClient.get('/actuator/loggers');
        const loggerMap = response.data.loggers || {};
        const list: LoggerEntry[] = Object.keys(loggerMap).map((key) => ({
          serviceId: 'inventory-service',
          serviceName: 'Inventory Service',
          name: key,
          effectiveLevel: loggerMap[key].effectiveLevel,
          configuredLevel: loggerMap[key].configuredLevel,
        }));
        setLoggers(list);
        setServices([
          { id: 'inventory-service', name: 'Inventory Service', status: 'UP', url: 'local:8081' }
        ]);
      } catch (fallbackErr: any) {
        setStatusMsg(`Failed to fetch loggers across services: ${err.response?.data?.message || err.message}`);
      }
    } finally {
      setLoading(false);
    }
  };

  const fetchCapabilities = async () => {
    if (!isAdmin) return;
    try {
      const response = await apiClient.get<SystemCapabilities>('/api/v1/admin/system/capabilities');
      setCapabilities(response.data);
    } catch {
      // Optional diagnostic card for ADMIN role only
    }
  };

  const fetchDeadLetters = async () => {
    if (!isAdmin) return;
    setDlqLoading(true);
    try {
      const response = await apiClient.get<DeadLetterEvent[]>('/api/v1/admin/outbox/dead-letters');
      setDeadLetters(Array.isArray(response.data) ? response.data : []);
    } catch {
      // Optional admin DLQ panel
    } finally {
      setDlqLoading(false);
    }
  };

  const replayDeadLetter = async (id: number) => {
    try {
      await apiClient.post(`/api/v1/admin/outbox/dead-letters/${id}/replay`);
      setStatusMsg(`Queued outbox event #${id} for replay.`);
      await fetchDeadLetters();
    } catch (err: any) {
      setStatusMsg(`Failed to replay outbox event #${id}: ${err.response?.data?.error || err.message}`);
    }
  };

  const replayAllDeadLetters = async () => {
    try {
      const res = await apiClient.post('/api/v1/admin/outbox/dead-letters/replay-all');
      const count = res.data?.replayedCount ?? deadLetters.length;
      setStatusMsg(`Queued ${count} dead-letter outbox event(s) for replay.`);
      await fetchDeadLetters();
    } catch (err: any) {
      setStatusMsg(`Failed to replay dead-letter events: ${err.response?.data?.error || err.message}`);
    }
  };

  useEffect(() => {
    if (isAuthenticated) {
      fetchLoggers();
      fetchCapabilities();
      fetchDeadLetters();
    }
  }, [isAuthenticated, isAdmin]);

  const updateLoggerLevel = async (serviceId: string, loggerName: string, level: string | null) => {
    try {
      try {
        await apiClient.post(`/api/v1/admin/multi-loggers/${serviceId}/${encodeURIComponent(loggerName)}`, {
          configuredLevel: level,
        });
      } catch {
        // Fallback for direct actuator endpoint
        await apiClient.post(`/actuator/loggers/${loggerName}`, { configuredLevel: level });
      }
      setStatusMsg(`Updated logger '${loggerName}' [${serviceId}] level to ${level || 'DEFAULT (Inherited)'}`);
      fetchLoggers();
    } catch (err: any) {
      setStatusMsg(`Failed to update logger '${loggerName}': ${err.response?.data?.message || err.message}`);
    }
  };

  const handleRevertAllOverrides = async () => {
    const overridden = filteredLoggers.filter((l) => l.configuredLevel !== null);
    if (overridden.length === 0) return;
    setLoading(true);
    try {
      for (const logger of overridden) {
        await updateLoggerLevel(logger.serviceId, logger.name, null);
      }
      setStatusMsg(`Reverted ${overridden.length} overridden loggers back to default level.`);
      fetchLoggers();
    } catch (err: any) {
      setStatusMsg(`Failed to revert loggers: ${err.message}`);
    } finally {
      setLoading(false);
    }
  };

  const overriddenCount = loggers.filter((l) => l.configuredLevel !== null).length;

  const filteredLoggers = loggers.filter((l) => {
    if (filterService !== 'ALL' && l.serviceId !== filterService) {
      return false;
    }

    const matchesName =
      l.name.toLowerCase().includes(filterName.toLowerCase()) ||
      l.serviceName.toLowerCase().includes(filterName.toLowerCase());
    if (!matchesName) return false;

    if (filterEffectiveLevel !== 'ALL' && l.effectiveLevel !== filterEffectiveLevel) {
      return false;
    }

    if (filterSetLevel === 'OVERRIDDEN' && l.configuredLevel === null) return false;
    if (filterSetLevel === 'DEFAULT' && l.configuredLevel !== null) return false;
    if (
      filterSetLevel !== 'ALL' &&
      filterSetLevel !== 'OVERRIDDEN' &&
      filterSetLevel !== 'DEFAULT' &&
      l.configuredLevel !== filterSetLevel
    ) {
      return false;
    }

    return true;
  });

  const hasActiveFilter =
    filterName !== '' || filterService !== 'ALL' || filterEffectiveLevel !== 'ALL' || filterSetLevel !== 'ALL';

  const clearFilters = () => {
    setFilterName('');
    setFilterService('ALL');
    setFilterEffectiveLevel('ALL');
    setFilterSetLevel('ALL');
  };

  const getServiceBadgeColor = (serviceId: string) => {
    switch (serviceId) {
      case 'inventory-service':
        return 'bg-sky-500/10 text-sky-400 border-sky-500/30';
      case 'catalog-service':
        return 'bg-emerald-500/10 text-emerald-400 border-emerald-500/30';
      case 'forecasting-service':
        return 'bg-purple-500/10 text-purple-400 border-purple-500/30';
      default:
        return 'bg-slate-800 text-slate-400 border-slate-700';
    }
  };

  return (
    <div className="space-y-5">
      {/* Top Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h2 className="text-xl font-bold text-slate-100 flex items-center gap-2">
            <ShieldAlert className="w-5 h-5 text-amber-400" />
            Dynamic Log Level Governance (Actuator Admin)
          </h2>
          <p className="text-xs text-slate-400">
            Zero-downtime logback level adjustments for production telemetry & connection pools
          </p>
        </div>
        <div className="flex items-center gap-3">
          {overriddenCount > 0 && (
            <button
              onClick={handleRevertAllOverrides}
              className="flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-amber-500/10 border border-amber-500/30 text-amber-400 hover:bg-amber-500/20 text-xs font-bold transition-all shadow-sm"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              Revert {overriddenCount} Overrides
            </button>
          )}
          <button
            onClick={fetchLoggers}
            disabled={loading}
            className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-slate-900 border border-slate-800 text-slate-300 hover:text-white text-xs font-medium transition-all"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh Loggers
          </button>
        </div>
      </div>

      {statusMsg && (
        <div className="p-3.5 rounded-xl bg-slate-900 border border-slate-800 text-xs text-sky-300 flex items-center gap-2">
          <CheckCircle className="w-4 h-4 text-sky-400 shrink-0" />
          <span>{statusMsg}</span>
        </div>
      )}

      {/* Filter Toolbar Card */}
      <div className="p-4 rounded-2xl bg-slate-900/90 border border-slate-800 shadow-xl space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3 text-xs border-b border-slate-800 pb-3">
          <div className="flex items-center gap-2 text-slate-300 font-bold">
            <Filter className="w-4 h-4 text-sky-400" />
            <span>LOGGER FILTERS & SEARCH</span>
            <span className="text-slate-500 font-normal">
              (Showing <strong className="text-slate-200">{filteredLoggers.length}</strong> of{' '}
              <strong className="text-slate-400">{loggers.length}</strong> loggers)
            </span>
          </div>

          {hasActiveFilter && (
            <button
              onClick={clearFilters}
              className="text-sky-400 hover:text-sky-300 text-xs font-semibold flex items-center gap-1 transition-colors bg-sky-500/10 px-2.5 py-1 rounded-lg border border-sky-500/20"
            >
              <X className="w-3.5 h-3.5" /> Clear All Filters
            </button>
          )}
        </div>

        {/* Filter Controls Grid */}
        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-4 gap-3">
          {/* Category Search Input */}
          <div className="relative flex items-center min-w-0">
            <Search className="w-3.5 h-3.5 text-slate-500 absolute left-3 pointer-events-none" />
            <input
              type="text"
              value={filterName}
              onChange={(e) => setFilterName(e.target.value)}
              placeholder="Filter by category (e.g. ROOT, hikari)..."
              className="w-full pl-9 pr-7 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs font-mono text-slate-100 placeholder:text-slate-500 focus:outline-none focus:border-sky-500 transition-colors"
            />
            {filterName && (
              <button onClick={() => setFilterName('')} className="absolute right-2.5 text-slate-500 hover:text-slate-200">
                <X className="w-3.5 h-3.5" />
              </button>
            )}
          </div>

          {/* Service Selector */}
          <div className="min-w-0">
            <select
              value={filterService}
              onChange={(e) => setFilterService(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs font-medium text-slate-200 focus:outline-none focus:border-sky-500 transition-colors"
            >
              <option value="ALL">All Services</option>
              <option value="inventory-service">Inventory Service</option>
              <option value="catalog-service">Catalog Service</option>
              <option value="forecasting-service">Forecasting Service</option>
            </select>
          </div>

          {/* Effective Level Selector */}
          <div className="min-w-0">
            <select
              value={filterEffectiveLevel}
              onChange={(e) => setFilterEffectiveLevel(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs font-medium text-slate-200 focus:outline-none focus:border-sky-500 transition-colors"
            >
              <option value="ALL">All Effective Levels</option>
              <option value="TRACE">TRACE</option>
              <option value="DEBUG">DEBUG</option>
              <option value="INFO">INFO</option>
              <option value="WARN">WARN</option>
              <option value="ERROR">ERROR</option>
              <option value="OFF">OFF</option>
            </select>
          </div>

          {/* Configured Level State Selector */}
          <div className="min-w-0">
            <select
              value={filterSetLevel}
              onChange={(e) => setFilterSetLevel(e.target.value)}
              className="w-full px-3 py-2 rounded-xl bg-slate-950 border border-slate-800 text-xs font-medium text-slate-200 focus:outline-none focus:border-sky-500 transition-colors"
            >
              <option value="ALL">All Override States</option>
              <option value="OVERRIDDEN">Overridden Only ({overriddenCount})</option>
              <option value="DEFAULT">Default / Inherited Only</option>
              <option value="TRACE">Configured TRACE</option>
              <option value="DEBUG">Configured DEBUG</option>
              <option value="INFO">Configured INFO</option>
              <option value="WARN">Configured WARN</option>
              <option value="ERROR">Configured ERROR</option>
              <option value="OFF">Configured OFF</option>
            </select>
          </div>
        </div>
      </div>

      {/* Main Logger Governance Table with Fixed Table Layout */}
      <div className="rounded-2xl bg-slate-900/80 border border-slate-800 overflow-hidden shadow-xl">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse table-fixed">
            <thead>
              <tr className="bg-slate-950/90 border-b border-slate-800 text-[11px] font-bold text-slate-300 uppercase tracking-wider">
                <th className="px-5 py-3.5 w-5/12">LOGGER CATEGORY NAME</th>
                <th className="px-5 py-3.5 w-2/12">EFFECTIVE LEVEL</th>
                <th className="px-5 py-3.5 w-5/12">SET LOG LEVEL</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60 text-xs text-slate-200">
              {filteredLoggers.length > 0 ? (
                filteredLoggers.slice(0, 150).map((logger) => {
                  const isOverridden = logger.configuredLevel !== null && logger.configuredLevel !== undefined;
                  const isRootLogger = logger.name === 'ROOT';

                  return (
                    <tr key={`${logger.serviceId}-${logger.name}`} className="hover:bg-slate-800/40 transition-colors">
                      {/* Logger Category Name */}
                      <td className="px-5 py-3 font-mono text-xs overflow-hidden">
                        <div className="flex items-center gap-2 flex-wrap min-w-0">
                          {services.length > 1 && (
                            <span
                              className={`px-1.5 py-0.5 rounded text-[9px] font-bold border uppercase shrink-0 ${getServiceBadgeColor(
                                logger.serviceId
                              )}`}
                            >
                              {logger.serviceName.replace(' Service', '')}
                            </span>
                          )}

                          <span
                            className={`font-semibold break-all ${
                              isRootLogger ? 'text-amber-400 font-extrabold tracking-wider' : 'text-sky-400'
                            }`}
                            title={logger.name}
                          >
                            {logger.name}
                          </span>

                          {isRootLogger && (
                            <span className="px-1.5 py-0.5 rounded text-[9px] font-extrabold uppercase bg-amber-500/20 text-amber-300 border border-amber-500/40 shrink-0">
                              GLOBAL PARENT
                            </span>
                          )}

                          {isOverridden && !isRootLogger && (
                            <span className="px-1.5 py-0.5 rounded text-[9px] font-extrabold uppercase bg-amber-500/20 text-amber-400 border border-amber-500/30 shrink-0">
                              OVERRIDDEN
                            </span>
                          )}
                        </div>
                      </td>

                      {/* Effective Level */}
                      <td className="px-5 py-3">
                        <span
                          className={`px-2.5 py-1 rounded-md text-[11px] font-bold border inline-block ${
                            logger.effectiveLevel === 'DEBUG' || logger.effectiveLevel === 'TRACE'
                              ? 'bg-amber-500/10 text-amber-400 border-amber-500/30'
                              : logger.effectiveLevel === 'WARN' || logger.effectiveLevel === 'ERROR'
                              ? 'bg-rose-500/10 text-rose-400 border-rose-500/30'
                              : 'bg-slate-800 text-slate-300 border-slate-700'
                          }`}
                        >
                          {logger.effectiveLevel}
                        </span>
                      </td>

                      {/* Set Log Level */}
                      <td className="px-5 py-3">
                        <div className="flex items-center gap-1.5 flex-wrap">
                          {LOG_LEVELS.map((lvl) => {
                            const isActive = logger.effectiveLevel === lvl;
                            return (
                              <button
                                key={lvl}
                                onClick={() => updateLoggerLevel(logger.serviceId, logger.name, lvl)}
                                className={`px-2.5 py-1 rounded-md text-[10px] font-bold transition-all ${
                                  isActive
                                    ? 'bg-sky-500 text-white shadow-md shadow-sky-500/20'
                                    : 'bg-slate-950 text-slate-400 hover:text-slate-200 border border-slate-800 hover:bg-slate-800'
                                }`}
                              >
                                {lvl}
                              </button>
                            );
                          })}

                          {isOverridden && (
                            <button
                              onClick={() => updateLoggerLevel(logger.serviceId, logger.name, null)}
                              title="Revert override to default level"
                              className="px-2 py-1 rounded-md text-[10px] font-bold bg-amber-500/10 text-amber-400 hover:bg-amber-500/20 border border-amber-500/30 transition-all flex items-center gap-1"
                            >
                              <RotateCcw className="w-3 h-3" /> Revert
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              ) : (
                <tr>
                  <td colSpan={3} className="px-5 py-8 text-center text-slate-500 text-xs">
                    No loggers matching current filters.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* System Capabilities Footer Card (ADMIN only) */}
      {isAdmin && capabilities && (
        <section
          aria-label="Database and Reservation Capabilities"
          className="p-4 rounded-2xl bg-slate-900/90 border border-slate-800 shadow-xl space-y-3"
        >
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800 pb-2.5">
            <h3 className="text-sm font-bold text-slate-100 flex items-center gap-2">
              <Database className="w-4 h-4 text-sky-400" />
              Database &amp; Reservation Capabilities
            </h3>
            <div className="flex items-center gap-2 text-[11px] font-bold">
              <span className="px-2 py-0.5 rounded-md bg-slate-800 text-slate-200 border border-slate-700">
                Tier: {capabilities.tier}
              </span>
              <span
                className={`px-2 py-0.5 rounded-md border ${
                  capabilities.effectiveStrategy === 'UNIT_POOL_SKIP_LOCKED'
                    ? 'bg-emerald-500/10 text-emerald-400 border-emerald-500/30'
                    : 'bg-amber-500/10 text-amber-400 border-amber-500/30'
                }`}
              >
                Strategy: {capabilities.effectiveStrategy}
              </span>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 text-xs">
            <div className="p-2.5 rounded-xl bg-slate-950 border border-slate-800">
              <div className="text-slate-500">Engine</div>
              <div className="font-semibold text-slate-200 mt-0.5">
                {capabilities.product} {capabilities.version}
              </div>
            </div>
            <div className="p-2.5 rounded-xl bg-slate-950 border border-slate-800">
              <div className="text-slate-500">Probe Result</div>
              <div className="font-mono font-semibold text-slate-200 mt-0.5">
                {capabilities.probeResult}
              </div>
            </div>
            <div className="p-2.5 rounded-xl bg-slate-950 border border-slate-800">
              <div className="text-slate-500">Flyway Vendor</div>
              <div className="font-mono font-semibold text-slate-200 mt-0.5">
                {capabilities.flywayVendorFolder}
              </div>
            </div>
            <div className="p-2.5 rounded-xl bg-slate-950 border border-slate-800">
              <div className="text-slate-500">Skip-Locked Syntax</div>
              <div className="font-mono font-semibold text-slate-200 mt-0.5">
                {capabilities.skipLockedSyntax}
              </div>
            </div>
            <div className="p-2.5 rounded-xl bg-slate-950 border border-slate-800">
              <div className="text-slate-500">Hot SKUs</div>
              <div className="font-mono font-semibold text-slate-200 mt-0.5 truncate">
                {capabilities.hotSkus.length > 0 ? capabilities.hotSkus.join(', ') : 'None'}
              </div>
            </div>
          </div>

          <p className="text-xs text-slate-400">{capabilities.explanation}</p>
        </section>
      )}

      {/* Dead-Letter Outbox Replay Panel (ADMIN only) */}
      {isAdmin && (
        <section
          aria-label="Dead-Letter Outbox Replay"
          className="p-4 rounded-2xl bg-slate-900/90 border border-slate-800 shadow-xl space-y-3"
        >
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-800 pb-2.5">
            <h3 className="text-sm font-bold text-slate-100 flex items-center gap-2">
              <Inbox className="w-4 h-4 text-amber-400" />
              Dead-Letter Outbox Replay ({deadLetters.length})
            </h3>
            <div className="flex items-center gap-2">
              {deadLetters.length > 0 && (
                <button
                  onClick={replayAllDeadLetters}
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-500/15 border border-amber-500/30 text-amber-300 hover:bg-amber-500/25 text-xs font-bold transition-colors"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  Replay All
                </button>
              )}
              <button
                onClick={fetchDeadLetters}
                disabled={dlqLoading}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-slate-950 border border-slate-800 text-slate-300 hover:text-white text-xs font-medium transition-colors"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${dlqLoading ? 'animate-spin' : ''}`} />
                Refresh DLQ
              </button>
            </div>
          </div>

          {deadLetters.length === 0 ? (
            <p className="text-xs text-slate-400">No dead-lettered outbox events awaiting replay.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse text-xs">
                <thead>
                  <tr className="border-b border-slate-800 text-[11px] font-bold text-slate-400 uppercase">
                    <th className="py-2 pr-3">ID</th>
                    <th className="py-2 pr-3">Aggregate</th>
                    <th className="py-2 pr-3">Event Type</th>
                    <th className="py-2 pr-3">Retries</th>
                    <th className="py-2 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/60 text-slate-200">
                  {deadLetters.map((evt) => (
                    <tr key={evt.id}>
                      <td className="py-2 pr-3 font-mono">#{evt.id}</td>
                      <td className="py-2 pr-3 font-mono">{evt.aggregateType}:{evt.aggregateId}</td>
                      <td className="py-2 pr-3">{evt.eventType}</td>
                      <td className="py-2 pr-3">{evt.retryCount}</td>
                      <td className="py-2 text-right">
                        <button
                          onClick={() => replayDeadLetter(evt.id)}
                          className="px-2.5 py-1 rounded-md bg-sky-500/15 border border-sky-500/30 text-sky-300 hover:bg-sky-500/25 font-bold"
                        >
                          Replay
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
};
