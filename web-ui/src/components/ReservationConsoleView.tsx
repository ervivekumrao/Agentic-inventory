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
import { Clock, RefreshCw, AlertCircle, CheckCircle2, XCircle } from 'lucide-react';
import { apiClient } from '../api/client';
import { useAuth } from '../context/AuthContext';

export interface ReservationRecord {
  id?: number;
  reservationId: string;
  sku: string;
  quantity: number;
  status: 'ACTIVE' | 'PENDING_PAYMENT' | 'CLAIMED' | 'EXPIRED' | 'CONFIRMED' | 'CANCELLED' | string;
  expiresAt?: string;
  createdAt?: string;
}

export const ReservationConsoleView: React.FC = () => {
  const { isAuthenticated } = useAuth();
  const [reservations, setReservations] = useState<ReservationRecord[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const fetchReservations = async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await apiClient.get('/api/v1/inventory/reservations/active');
      setReservations(Array.isArray(response.data) ? response.data : []);
    } catch (err: any) {
      setError(err.response?.data?.message || err.message || 'Failed to fetch active reservations');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (isAuthenticated) {
      fetchReservations();
    }
  }, [isAuthenticated]);

  const handleClaim = async (reservationId: string) => {
    try {
      await apiClient.post(`/api/v1/inventory/reservations/claim/${reservationId}`);
      fetchReservations();
    } catch (err: any) {
      alert(`Claim failed: ${err.response?.data?.message || err.message}`);
    }
  };

  const handleRelease = async (reservationId: string) => {
    try {
      await apiClient.post(`/api/v1/inventory/reservations/release/${reservationId}`);
      fetchReservations();
    } catch (err: any) {
      alert(`Release failed: ${err.response?.data?.message || err.message}`);
    }
  };

  const handleCancel = async (reservationId: string) => {
    try {
      await apiClient.post(`/api/v1/inventory/reservations/${reservationId}/cancel`);
      fetchReservations();
    } catch (err: any) {
      alert(`Cancellation failed: ${err.response?.data?.message || err.message}`);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 bg-white dark:bg-slate-900/80 p-6 rounded-2xl border border-slate-200 dark:border-slate-800 shadow-xl text-slate-900 dark:text-slate-100 transition-colors">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-indigo-500/10 border border-indigo-500/30 flex items-center justify-center text-indigo-500">
            <Clock className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-900 dark:text-slate-100">Flash-Sale Reservation Console</h2>
            <p className="text-xs text-slate-600 dark:text-slate-400">Non-Blocking Idempotent Reservations (`FOR UPDATE SKIP LOCKED`) &amp; TTL Expiry Management</p>
          </div>
        </div>

        <button
          onClick={fetchReservations}
          className="p-2.5 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 transition-colors border border-slate-300 dark:border-slate-700"
          title="Refresh List"
        >
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
        </button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-400 text-xs flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Reservations Table */}
      <div className="overflow-x-auto w-full border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-slate-900/60 shadow-xl">
        <table className="w-full text-left text-xs text-slate-800 dark:text-slate-300">
          <thead className="bg-slate-100 dark:bg-slate-950 text-slate-600 dark:text-slate-400 font-bold uppercase tracking-wider border-b border-slate-200 dark:border-slate-800">
            <tr>
              <th className="p-4">Reservation ID</th>
              <th className="p-4">SKU</th>
              <th className="p-4">Reserved Units</th>
              <th className="p-4">Status</th>
              <th className="p-4">Expiry Time</th>
              <th className="p-4 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-200 dark:divide-slate-800/60">
            {reservations.length === 0 ? (
              <tr>
                <td colSpan={6} className="p-8 text-center text-slate-500 dark:text-slate-400">
                  No active pending reservations found.
                </td>
              </tr>
            ) : (
              reservations.map((res) => (
                <tr key={res.reservationId} className="hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors">
                  <td className="p-4 font-mono font-bold text-sky-600 dark:text-sky-400">{res.reservationId}</td>
                  <td className="p-4 font-mono font-bold text-slate-900 dark:text-slate-100">{res.sku}</td>
                  <td className="p-4 font-semibold text-slate-800 dark:text-slate-200">{res.quantity} units</td>
                  <td className="p-4">
                    {(res.status === 'ACTIVE' || res.status === 'PENDING_PAYMENT') && (
                      <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold text-sky-600 dark:text-sky-400 bg-sky-500/10 border border-sky-500/30">
                        <Clock className="w-3 h-3" /> {res.status}
                      </span>
                    )}
                    {(res.status === 'CONFIRMED' || res.status === 'CLAIMED') && (
                      <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border border-emerald-500/30">
                        <CheckCircle2 className="w-3 h-3" /> {res.status}
                      </span>
                    )}
                    {(res.status === 'EXPIRED' || res.status === 'CANCELLED') && (
                      <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold text-slate-500 bg-slate-500/10 border border-slate-500/30">
                        <XCircle className="w-3 h-3" /> {res.status}
                      </span>
                    )}
                  </td>
                  <td className="p-4 text-slate-600 dark:text-slate-400 text-[11px]">
                    {res.expiresAt ? new Date(res.expiresAt).toLocaleTimeString() : 'N/A'}
                  </td>
                  <td className="p-4 text-right">
                    <div className="flex items-center justify-end gap-2">
                      {(res.status === 'PENDING_PAYMENT' || res.status === 'ACTIVE') && (
                        <>
                          <button
                            onClick={() => handleClaim(res.reservationId)}
                            className="px-2.5 py-1 rounded-lg bg-emerald-500/15 hover:bg-emerald-500/25 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30 font-semibold text-xs transition-colors"
                          >
                            Claim
                          </button>
                          <button
                            onClick={() => handleRelease(res.reservationId)}
                            className="px-2.5 py-1 rounded-lg bg-amber-500/15 hover:bg-amber-500/25 text-amber-600 dark:text-amber-400 border border-amber-500/30 font-semibold text-xs transition-colors"
                          >
                            Release
                          </button>
                        </>
                      )}
                      {res.status === 'ACTIVE' && (
                        <button
                          onClick={() => handleCancel(res.reservationId)}
                          className="px-2.5 py-1 rounded-lg bg-rose-500/15 hover:bg-rose-500/25 text-rose-600 dark:text-rose-400 border border-rose-500/30 font-semibold text-xs transition-colors"
                        >
                          Cancel
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};
