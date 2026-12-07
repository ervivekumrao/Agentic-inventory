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
import { ShoppingCart, Plus, RefreshCw, FileText, CheckCircle2, Clock, AlertCircle } from 'lucide-react';
import { getPurchaseOrders, receivePurchaseOrder, approvePurchaseOrder } from '../api/purchaseOrders';
import { getSuppliers } from '../api/suppliers';
import { PurchaseOrder, Supplier } from '../api/types';
import { createIdempotencyKey } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useCan } from '../hooks/useCan';
import { NewPoModal } from './NewPoModal';
import { NewSupplierModal } from './NewSupplierModal';

export const PurchaseOrdersView: React.FC = () => {
  const { user, isAuthenticated } = useAuth();
  const canCreatePo = useCan('po:create');
  const canApprovePo = useCan('po:approve');

  const [orders, setOrders] = useState<PurchaseOrder[]>([]);
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [activeSubTab, setActiveSubTab] = useState<'orders' | 'suppliers'>('orders');
  const [isPoModalOpen, setIsPoModalOpen] = useState(false);
  const [isSupplierModalOpen, setIsSupplierModalOpen] = useState(false);

  const fetchOrders = async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await getPurchaseOrders();
      setOrders(data);
    } catch (err: any) {
      setError(err.message || 'Failed to fetch purchase orders');
    } finally {
      setLoading(false);
    }
  };

  const fetchSuppliersList = async () => {
    try {
      const data = await getSuppliers();
      setSuppliers(data);
    } catch (err) {
      console.warn('Failed to fetch suppliers:', err);
    }
  };

  useEffect(() => {
    if (isAuthenticated) {
      fetchOrders();
      fetchSuppliersList();
    }
  }, [isAuthenticated]);

  const handleApprove = async (orderNumber: string) => {
    try {
      await approvePurchaseOrder(orderNumber);
      fetchOrders();
    } catch (err: any) {
      alert(`Approval failed: ${err.message}`);
    }
  };

  const handleReceive = async (orderNumber: string) => {
    try {
      await receivePurchaseOrder(orderNumber, createIdempotencyKey());
      fetchOrders();
    } catch (err: any) {
      alert(`Receive failed: ${err.message}`);
    }
  };

  const handleGenerateDraft = () => {
    setIsPoModalOpen(true);
  };

  return (
    <div className="space-y-6">
      {/* View Header */}
      <div className="flex flex-wrap items-center justify-between gap-4 bg-white dark:bg-slate-900/80 p-6 rounded-2xl border border-slate-200 dark:border-slate-800 shadow-xl text-slate-900 dark:text-slate-100 transition-colors">
        <div className="flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-sky-500/10 border border-sky-500/30 flex items-center justify-center text-sky-500">
            <ShoppingCart className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-lg font-bold text-slate-900 dark:text-slate-100">Purchase Orders &amp; Suppliers</h2>
            <p className="text-xs text-slate-600 dark:text-slate-400">Manage Replenishment POs, Supplier Directories, and Fulfillments</p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          {activeSubTab === 'orders' && (
            <>
              <button
                onClick={fetchOrders}
                className="p-2.5 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 transition-colors border border-slate-300 dark:border-slate-700"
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
                className="px-4 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-800 dark:text-slate-200 border border-slate-300 dark:border-slate-700 font-semibold text-xs flex items-center gap-2"
              >
                <FileText className="w-4 h-4 text-sky-500" /> AI Copilot Draft PO
              </button>
            </>
          )}

          {activeSubTab === 'suppliers' && (
            <button
              onClick={() => setIsSupplierModalOpen(true)}
              className="px-4 py-2.5 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-bold text-xs shadow-lg shadow-sky-500/20 flex items-center gap-1.5"
            >
              <Plus className="w-4 h-4" /> Add Supplier
            </button>
          )}
        </div>
      </div>

      {/* Navigation Sub-Tabs */}
      <div className="flex border-b border-slate-200 dark:border-slate-800 bg-slate-100 dark:bg-slate-900/60 p-1 rounded-xl w-fit gap-1">
        <button
          onClick={() => setActiveSubTab('orders')}
          className={`px-4 py-2 rounded-lg text-xs font-semibold transition-all ${
            activeSubTab === 'orders'
              ? 'bg-white dark:bg-slate-800 text-sky-600 dark:text-sky-400 shadow-sm'
              : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
          }`}
        >
          Purchase Orders ({orders.length})
        </button>

        <button
          onClick={() => setActiveSubTab('suppliers')}
          className={`px-4 py-2 rounded-lg text-xs font-semibold transition-all ${
            activeSubTab === 'suppliers'
              ? 'bg-white dark:bg-slate-800 text-sky-600 dark:text-sky-400 shadow-sm'
              : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
          }`}
        >
          Supplier Directory ({suppliers.length})
        </button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-400 text-xs flex items-center gap-2">
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Orders Tab View */}
      {activeSubTab === 'orders' && (
        <div className="overflow-x-auto w-full border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-slate-900/60 shadow-xl">
          <table className="w-full text-left text-xs text-slate-800 dark:text-slate-300">
            <thead className="bg-slate-100 dark:bg-slate-950 text-slate-600 dark:text-slate-400 font-bold uppercase tracking-wider border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="p-4">PO Number</th>
                <th className="p-4">Supplier</th>
                <th className="p-4">Items / SKUs</th>
                <th className="p-4">Status</th>
                <th className="p-4">Created At</th>
                <th className="p-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800/60">
              {orders.length === 0 ? (
                <tr>
                  <td colSpan={6} className="p-8 text-center text-slate-500 dark:text-slate-400">
                    No purchase orders found. Click "New Purchase Order" to create one.
                  </td>
                </tr>
              ) : (
                orders.map((po) => {
                  const num = po.orderNumber || `PO-${po.id}`;
                  return (
                    <tr key={po.id || num} className="hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors">
                      <td className="p-4 font-mono font-bold text-sky-600 dark:text-sky-400">{num}</td>
                      <td className="p-4 font-semibold text-slate-900 dark:text-slate-100">{po.supplierName || po.supplierCode || 'General Supplier'}</td>
                      <td className="p-4">
                        <span className="px-2.5 py-1 rounded-full bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 text-[11px] font-mono border border-slate-300 dark:border-slate-700">
                          {po.items?.length || 0} line items
                        </span>
                      </td>
                      <td className="p-4">
                        {po.status === 'RECEIVED' ? (
                          <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border border-emerald-500/30">
                            <CheckCircle2 className="w-3 h-3" /> RECEIVED
                          </span>
                        ) : po.status === 'APPROVED' ? (
                          <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold text-sky-600 dark:text-sky-400 bg-sky-500/10 border border-sky-500/30">
                            <CheckCircle2 className="w-3 h-3" /> APPROVED
                          </span>
                        ) : (
                          <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-bold text-amber-600 dark:text-amber-400 bg-amber-500/10 border border-amber-500/30">
                            <Clock className="w-3 h-3" /> {po.status || 'DRAFT'}
                          </span>
                        )}
                      </td>
                      <td className="p-4 text-slate-500 dark:text-slate-400 text-[11px]">
                        {po.createdAt ? new Date(po.createdAt).toLocaleDateString() : 'N/A'}
                      </td>
                      <td className="p-4 text-right">
                        <div className="flex items-center justify-end gap-2">
                          {po.status === 'DRAFT' && (
                            <button
                              onClick={() => handleApprove(num)}
                              disabled={!canApprovePo}
                              className="px-3 py-1.5 rounded-lg bg-sky-500/15 hover:bg-sky-500/25 text-sky-600 dark:text-sky-400 border border-sky-500/30 font-semibold text-xs transition-colors disabled:opacity-50"
                            >
                              Approve
                            </button>
                          )}
                          {po.status === 'APPROVED' && (
                            <button
                              onClick={() => handleReceive(num)}
                              className="px-3 py-1.5 rounded-lg bg-emerald-500/15 hover:bg-emerald-500/25 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30 font-semibold text-xs transition-colors disabled:opacity-50"
                            >
                              Receive Stock
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      )}

      {/* Suppliers Tab View */}
      {activeSubTab === 'suppliers' && (
        <div className="overflow-x-auto w-full border border-slate-200 dark:border-slate-800 rounded-2xl bg-white dark:bg-slate-900/60 shadow-xl">
          <table className="w-full text-left text-xs text-slate-800 dark:text-slate-300">
            <thead className="bg-slate-100 dark:bg-slate-950 text-slate-600 dark:text-slate-400 font-bold uppercase tracking-wider border-b border-slate-200 dark:border-slate-800">
              <tr>
                <th className="p-4">Code</th>
                <th className="p-4">Supplier Name</th>
                <th className="p-4">Contact Email</th>
                <th className="p-4">Lead Time</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800/60">
              {suppliers.length === 0 ? (
                <tr>
                  <td colSpan={4} className="p-8 text-center text-slate-500 dark:text-slate-400">
                    No suppliers found. Click "Add Supplier" to register one.
                  </td>
                </tr>
              ) : (
                suppliers.map((s) => (
                  <tr key={s.id || s.code} className="hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors">
                    <td className="p-4 font-mono font-bold text-sky-600 dark:text-sky-400">{s.code}</td>
                    <td className="p-4 font-bold text-slate-900 dark:text-slate-100">{s.name}</td>
                    <td className="p-4 text-slate-600 dark:text-slate-400">{s.contactEmail || 'N/A'}</td>
                    <td className="p-4 text-slate-600 dark:text-slate-400">{s.leadTimeDays ? `${s.leadTimeDays} days` : 'N/A'}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      )}

      {/* Modals */}
      <NewPoModal
        isOpen={isPoModalOpen}
        onClose={() => setIsPoModalOpen(false)}
        onSuccess={() => fetchOrders()}
      />
      <NewSupplierModal
        isOpen={isSupplierModalOpen}
        onClose={() => setIsSupplierModalOpen(false)}
        onSuccess={() => fetchSuppliersList()}
      />
    </div>
  );
};
