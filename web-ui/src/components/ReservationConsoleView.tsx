import React, { useState, useEffect } from 'react';
import { apiClient } from '../api/client';
import { Clock, RefreshCw, CheckCircle, XCircle, AlertCircle, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

interface Reservation {
  id: number;
  reservationId: string;
  sku: string;
  quantity: number;
  status: string;
  expiresAt: string;
  createdAt: string;
}

export const ReservationConsoleView: React.FC = () => {
  const { user } = useAuth();
  const [reservations, setReservations] = useState<Reservation[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchReservations = async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await apiClient.get('/api/v1/inventory/reservations/active');
      setReservations(res.data || []);
    } catch (err: any) {
      setError(err.response?.data?.message || 'Failed to fetch active stock reservations.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchReservations();
  }, []);

  const handleClaim = async (reservationId: string) => {
    try {
      await apiClient.post(`/api/v1/inventory/reservations/claim/${reservationId}`);
      fetchReservations();
    } catch (err: any) {
      alert(err.response?.data?.message || 'Claim reservation failed.');
    }
  };

  const handleRelease = async (reservationId: string) => {
    try {
      await apiClient.post(`/api/v1/inventory/reservations/release/${reservationId}`);
      fetchReservations();
    } catch (err: any) {
      alert(err.response?.data?.message || 'Release reservation failed.');
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 bg-slate-900/80 p-6 rounded-2xl border border-slate-800 shadow-xl">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-indigo-500/10 border border-indigo-500/30 flex items-center justify-center text-indigo-400">
            <Clock className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-100">Flash-Sale Reservation Console</h2>
            <p className="text-xs text-slate-400">Non-Blocking Idempotent Reservations (`FOR UPDATE SKIP LOCKED`) & TTL Expiry Management</p>
          </div>
        </div>

        <button
          onClick={fetchReservations}
          className="p-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 transition-colors border border-slate-700"
          title="Refresh List"
        >
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
        </button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-400 text-xs flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Reservations Table */}
      <div className="overflow-x-auto w-full border border-slate-800 rounded-2xl bg-slate-900/60 shadow-xl">
        <table className="w-full text-left text-xs text-slate-300">
          <thead className="bg-slate-950 text-slate-400 font-bold uppercase tracking-wider border-b border-slate-800">
            <tr>
              <th className="p-4">Reservation ID</th>
              <th className="p-4">SKU</th>
              <th className="p-4">Reserved Units</th>
              <th className="p-4">Status</th>
              <th className="p-4">Expiry Time</th>
              <th className="p-4 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-800/60">
            {reservations.length === 0 ? (
              <tr>
                <td colSpan={6} className="p-8 text-center text-slate-500">
                  No active pending reservations found. Reserve items via Stock Operations tab or REST API.
                </td>
              </tr>
            ) : (
              reservations.map((res) => (
                <tr key={res.id || res.reservationId} className="hover:bg-slate-800/30 transition-colors">
                  <td className="p-4 font-mono font-bold text-indigo-400">{res.reservationId}</td>
                  <td className="p-4 font-semibold">{res.sku}</td>
                  <td className="p-4 font-bold text-slate-100">{res.quantity}</td>
                  <td className="p-4">
                    <span
                      className={`px-2.5 py-1 rounded-full text-[10px] font-bold border ${
                        res.status === 'CLAIMED'
                          ? 'bg-emerald-500/10 text-emerald-400 border-emerald-500/30'
                          : res.status === 'RELEASED'
                          ? 'bg-slate-800 text-slate-400 border-slate-700'
                          : 'bg-amber-500/10 text-amber-400 border-amber-500/30'
                      }`}
                    >
                      {res.status}
                    </span>
                  </td>
                  <td className="p-4 text-slate-400">{res.expiresAt ? new Date(res.expiresAt).toLocaleTimeString() : 'N/A'}</td>
                  <td className="p-4 text-right space-x-2">
                    {res.status === 'PENDING_PAYMENT' && (
                      <>
                        <button
                          onClick={() => handleClaim(res.reservationId)}
                          className="px-2.5 py-1 rounded bg-emerald-600/20 hover:bg-emerald-600/30 text-emerald-300 text-xs font-medium border border-emerald-500/30"
                        >
                          Claim
                        </button>
                        <button
                          onClick={() => handleRelease(res.reservationId)}
                          className="px-2.5 py-1 rounded bg-rose-600/20 hover:bg-rose-600/30 text-rose-300 text-xs font-medium border border-rose-500/30"
                        >
                          Release
                        </button>
                      </>
                    )}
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
