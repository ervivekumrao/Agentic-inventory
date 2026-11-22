import React, { useState, useEffect } from 'react';
import axios from 'axios';
import { ShoppingCart, RefreshCw, FileText, CheckCircle, Clock, AlertCircle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

interface PurchaseOrder {
  id: number;
  orderNumber: string;
  supplierCode: string;
  status: string;
  createdAt: string;
  items: Array<{
    sku: string;
    orderedQuantity: number;
    receivedQuantity: number;
    unitCost: number;
  }>;
}

export const PurchaseOrdersView: React.FC = () => {
  const { user } = useAuth();
  const [orders, setOrders] = useState<PurchaseOrder[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchOrders = async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await axios.get('/api/inventory/po');
      setOrders(res.data || []);
    } catch (err: any) {
      setError(err.response?.data?.message || 'Failed to fetch purchase orders.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchOrders();
  }, []);

  const handleGenerateDraft = async () => {
    try {
      await axios.post('/api/ai/copilot/purchase-order-draft');
      fetchOrders();
    } catch (err: any) {
      alert(err.response?.data?.message || 'Draft generation failed.');
    }
  };

  const handleApprove = async (orderNumber: string) => {
    try {
      await axios.post(`/api/inventory/po/${orderNumber}/approve`);
      fetchOrders();
    } catch (err: any) {
      alert(err.response?.data?.message || 'Approval failed.');
    }
  };

  const handleReceive = async (orderNumber: string) => {
    try {
      await axios.post(`/api/inventory/po/${orderNumber}/receive`);
      fetchOrders();
    } catch (err: any) {
      alert(err.response?.data?.message || 'Receiving failed.');
    }
  };

  const isManagerOrAdmin = user?.roles?.some((r) => r === 'ROLE_ADMIN' || r === 'ROLE_MANAGER');

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 bg-slate-900/80 p-6 rounded-2xl border border-slate-800 shadow-xl">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-sky-500/10 border border-sky-500/30 flex items-center justify-center text-sky-400">
            <ShoppingCart className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-100">Purchase Orders Lifecycle Management</h2>
            <p className="text-xs text-slate-400">Human-Approvable Draft POs, Supplier Replenishment, and Receiving Fulfillments</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={fetchOrders}
            className="p-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 transition-colors border border-slate-700"
            title="Refresh List"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
          </button>
          <button
            onClick={handleGenerateDraft}
            className="px-4 py-2.5 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white font-bold text-xs shadow-lg shadow-sky-500/20 flex items-center gap-2"
          >
            <FileText className="w-4 h-4" /> AI Copilot Draft PO
          </button>
        </div>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-400 text-xs flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Orders List Table */}
      <div className="overflow-x-auto w-full border border-slate-800 rounded-2xl bg-slate-900/60 shadow-xl">
        <table className="w-full text-left text-xs text-slate-300">
          <thead className="bg-slate-950 text-slate-400 font-bold uppercase tracking-wider border-b border-slate-800">
            <tr>
              <th className="p-4">Order #</th>
              <th className="p-4">Supplier</th>
              <th className="p-4">Status</th>
              <th className="p-4">Line Items</th>
              <th className="p-4">Created Date</th>
              <th className="p-4 text-right">Lifecycle Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-800/60">
            {orders.length === 0 ? (
              <tr>
                <td colSpan={6} className="p-8 text-center text-slate-500">
                  No Purchase Orders found. Click 'AI Copilot Draft PO' to generate replenishment drafts.
                </td>
              </tr>
            ) : (
              orders.map((po) => (
                <tr key={po.id} className="hover:bg-slate-800/30 transition-colors">
                  <td className="p-4 font-mono font-bold text-sky-400">{po.orderNumber}</td>
                  <td className="p-4 font-semibold">{po.supplierCode}</td>
                  <td className="p-4">
                    <span
                      className={`px-2.5 py-1 rounded-full text-[10px] font-bold border ${
                        po.status === 'APPROVED'
                          ? 'bg-emerald-500/10 text-emerald-400 border-emerald-500/30'
                          : po.status === 'RECEIVED'
                          ? 'bg-sky-500/10 text-sky-400 border-sky-500/30'
                          : po.status === 'CANCELLED'
                          ? 'bg-rose-500/10 text-rose-400 border-rose-500/30'
                          : 'bg-amber-500/10 text-amber-400 border-amber-500/30'
                      }`}
                    >
                      {po.status}
                    </span>
                  </td>
                  <td className="p-4">{po.items ? po.items.length : 0} items</td>
                  <td className="p-4 text-slate-400">{po.createdAt ? new Date(po.createdAt).toLocaleDateString() : 'N/A'}</td>
                  <td className="p-4 text-right space-x-2">
                    {po.status === 'DRAFT' && isManagerOrAdmin && (
                      <button
                        onClick={() => handleApprove(po.orderNumber)}
                        className="px-2.5 py-1 rounded bg-emerald-600/20 hover:bg-emerald-600/30 text-emerald-300 text-xs font-medium border border-emerald-500/30"
                      >
                        Approve
                      </button>
                    )}
                    {po.status === 'APPROVED' && (
                      <button
                        onClick={() => handleReceive(po.orderNumber)}
                        className="px-2.5 py-1 rounded bg-sky-600/20 hover:bg-sky-600/30 text-sky-300 text-xs font-medium border border-sky-500/30"
                      >
                        Receive
                      </button>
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
