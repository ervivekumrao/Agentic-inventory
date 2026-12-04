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
import { ShoppingCart, RefreshCw, FileText, AlertCircle, Plus, Users, Package } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCan } from '../hooks/useCan';
import { Supplier, PurchaseOrder } from '../api/types';
import { getPurchaseOrders, approvePurchaseOrder, receivePurchaseOrder } from '../api/purchaseOrders';
import { getSuppliers } from '../api/suppliers';
import { NewPoModal } from './NewPoModal';
import { NewSupplierModal } from './NewSupplierModal';
import { Toast, ToastType } from './ui/Toast';
import { apiClient } from '../api/client';

export const PurchaseOrdersView: React.FC = () => {
  const { user } = useAuth();
  const canCreatePo = useCan('po:create');
  const canImportSupplier = useCan('inventory:import');

  const [activeSubTab, setActiveSubTab] = useState<'orders' | 'suppliers'>('orders');
  const [orders, setOrders] = useState<PurchaseOrder[]>([]);
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Modals state
  const [isPoModalOpen, setIsPoModalOpen] = useState(false);
  const [isSupplierModalOpen, setIsSupplierModalOpen] = useState(false);

  // Toast state
  const [toastState, setToastState] = useState<{ isOpen: boolean; message: string; type: ToastType }>({
    isOpen: false,
    message: '',
    type: 'success',
  });

  useEffect(() => {
    if (activeSubTab === 'orders') {
      fetchOrders();
    } else {
      fetchSuppliers();
    }
  }, [activeSubTab]);

  const fetchOrders = async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await getPurchaseOrders();
      setOrders(data || []);
    } catch (err: unknown) {
      if (err instanceof Error) setError(err.message);
      else setError('Failed to fetch purchase orders.');
    } finally {
      setLoading(false);
    }
  };

  const fetchSuppliers = async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await getSuppliers();
      setSuppliers(data || []);
    } catch (err: unknown) {
      if (err instanceof Error) setError(err.message);
      else setError('Failed to fetch suppliers.');
    } finally {
      setLoading(false);
    }
  };

  const handleGenerateDraft = async () => {
    try {
      await apiClient.post('/api/v1/ai/copilot/purchase-order-draft');
      setToastState({ isOpen: true, message: 'AI Draft PO generated!', type: 'success' });
      fetchOrders();
    } catch {
      setToastState({ isOpen: true, message: 'Draft generation failed.', type: 'error' });
    }
  };

  const handleApprove = async (orderNumber: string) => {
    try {
      await approvePurchaseOrder(orderNumber);
      setToastState({ isOpen: true, message: `PO ${orderNumber} approved!`, type: 'success' });
      fetchOrders();
    } catch {
      setToastState({ isOpen: true, message: 'Approval failed.', type: 'error' });
    }
  };

  const handleReceive = async (orderNumber: string) => {
    try {
      await receivePurchaseOrder(orderNumber);
      setToastState({ isOpen: true, message: `PO ${orderNumber} received into stock!`, type: 'success' });
      fetchOrders();
    } catch {
      setToastState({ isOpen: true, message: 'Receiving failed.', type: 'error' });
    }
  };

  const isManagerOrAdmin = user?.roles?.some((r) => r === 'ROLE_ADMIN' || r === 'ROLE_MANAGER');

  return (
    <div className="space-y-6">
      {/* View Header */}
      <div className="flex flex-wrap items-center justify-between gap-4 bg-slate-900/80 p-6 rounded-2xl border border-slate-800 shadow-xl">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-sky-500/10 border border-sky-500/30 flex items-center justify-center text-sky-400">
            <ShoppingCart className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-100">Purchase Orders & Suppliers</h2>
            <p className="text-xs text-slate-400">Manage Replenishment POs, Supplier Directories, and Fulfillments</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          {activeSubTab === 'orders' && (
            <>
              <button
                onClick={fetchOrders}
                className="p-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 transition-colors border border-slate-700"
                title="Refresh List"
              >
                <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
              </button>

              {canCreatePo && (
                <button
                  onClick={() => setIsPoModalOpen(true)}
                  className="px-4 py-2.5 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-bold text-xs shadow-lg shadow-sky-500/20 flex items-center gap-1.5"
                >
                  <Plus className="w-4 h-4" /> New Purchase Order
                </button>
              )}

              <button
                onClick={handleGenerateDraft}
                className="px-4 py-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-200 border border-slate-700 font-semibold text-xs flex items-center gap-2"
              >
                <FileText className="w-4 h-4 text-sky-400" /> AI Copilot Draft PO
              </button>
            </>
          )}

          {activeSubTab === 'suppliers' && (
            <>
              <button
                onClick={fetchSuppliers}
                className="p-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 transition-colors border border-slate-700"
                title="Refresh Suppliers"
              >
                <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
              </button>

              {canImportSupplier && (
                <button
                  onClick={() => setIsSupplierModalOpen(true)}
                  className="px-4 py-2.5 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-bold text-xs shadow-lg shadow-sky-500/20 flex items-center gap-1.5"
                >
                  <Plus className="w-4 h-4" /> Add Supplier
                </button>
              )}
            </>
          )}
        </div>
      </div>

      {/* Sub-tabs Navigation */}
      <div className="flex border-b border-slate-800 bg-slate-900/60 p-1 rounded-xl w-fit gap-1">
        <button
          onClick={() => setActiveSubTab('orders')}
          className={`flex items-center gap-2 px-4 py-2 rounded-lg text-xs font-semibold transition-all ${
            activeSubTab === 'orders'
              ? 'bg-sky-500/15 text-sky-400 border border-sky-500/30'
              : 'text-slate-400 hover:text-slate-200'
          }`}
        >
          <Package className="w-4 h-4" /> Purchase Orders
        </button>
        <button
          onClick={() => setActiveSubTab('suppliers')}
          className={`flex items-center gap-2 px-4 py-2 rounded-lg text-xs font-semibold transition-all ${
            activeSubTab === 'suppliers'
              ? 'bg-sky-500/15 text-sky-400 border border-sky-500/30'
              : 'text-slate-400 hover:text-slate-200'
          }`}
        >
          <Users className="w-4 h-4" /> Supplier Directory
        </button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-400 text-xs flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* TAB 1: PURCHASE ORDERS */}
      {activeSubTab === 'orders' && (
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
                    No Purchase Orders found. Click 'New Purchase Order' or 'AI Copilot Draft PO' to begin.
                  </td>
                </tr>
              ) : (
                orders.map((po) => (
                  <tr key={po.id || po.orderNumber} className="hover:bg-slate-800/30 transition-colors">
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
                    <td className="p-4 text-slate-400">
                      {po.createdAt ? new Date(po.createdAt).toLocaleDateString() : 'N/A'}
                    </td>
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
      )}

      {/* TAB 2: SUPPLIERS */}
      {activeSubTab === 'suppliers' && (
        <div className="overflow-x-auto w-full border border-slate-800 rounded-2xl bg-slate-900/60 shadow-xl">
          <table className="w-full text-left text-xs text-slate-300">
            <thead className="bg-slate-950 text-slate-400 font-bold uppercase tracking-wider border-b border-slate-800">
              <tr>
                <th className="p-4">Supplier Code</th>
                <th className="p-4">Supplier Name</th>
                <th className="p-4">Contact Email</th>
                <th className="p-4">Lead Time (Days)</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {suppliers.length === 0 ? (
                <tr>
                  <td colSpan={4} className="p-8 text-center text-slate-500">
                    No suppliers registered yet. Click 'Add Supplier' to register a new vendor.
                  </td>
                </tr>
              ) : (
                suppliers.map((s) => (
                  <tr key={s.id || s.code} className="hover:bg-slate-800/30 transition-colors">
                    <td className="p-4 font-mono font-bold text-sky-400">{s.code}</td>
                    <td className="p-4 font-semibold text-slate-100">{s.name}</td>
                    <td className="p-4 text-slate-400">{s.contactEmail || 'N/A'}</td>
                    <td className="p-4 text-slate-300 font-semibold">{s.leadTimeDays} days</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      )}

      {/* New PO Modal */}
      <NewPoModal
        isOpen={isPoModalOpen}
        onClose={() => setIsPoModalOpen(false)}
        onSuccess={() => {
          setToastState({ isOpen: true, message: 'Purchase Order created successfully!', type: 'success' });
          fetchOrders();
        }}
      />

      {/* New Supplier Modal */}
      <NewSupplierModal
        isOpen={isSupplierModalOpen}
        onClose={() => setIsSupplierModalOpen(false)}
        onSuccess={() => {
          setToastState({ isOpen: true, message: 'Supplier registered successfully!', type: 'success' });
          fetchSuppliers();
        }}
      />

      {/* Toast */}
      <Toast
        isOpen={toastState.isOpen}
        message={toastState.message}
        type={toastState.type}
        onClose={() => setToastState((prev) => ({ ...prev, isOpen: false }))}
      />
    </div>
  );
};
