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
import { apiClient } from '../api/client';
import { Package, DollarSign, AlertTriangle, Layers, Building2, RefreshCw, Plus, Upload } from 'lucide-react';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, Cell, PieChart, Pie } from 'recharts';
import { useAuth } from '../context/AuthContext';
import { useCan } from '../hooks/useCan';

interface InventoryItem {
  id: number;
  sku: string;
  quantity: number;
  reorderThreshold: number;
  warehouseLocation: string;
  category?: string;
  price?: number;
}

interface InventoryDashboardProps {
  onOpenAddItem?: () => void;
  onOpenImportCsv?: () => void;
}

const COLORS = ['#38bdf8', '#818cf8', '#34d399', '#fbbf24', '#f87171', '#a78bfa'];

export const InventoryDashboard: React.FC<InventoryDashboardProps> = ({ onOpenAddItem, onOpenImportCsv }) => {
  const { user, isAuthenticated } = useAuth();
  const canCreateItem = useCan('inventory:create');
  const canImport = useCan('inventory:import');
  const userRole = user?.roles?.[0]?.replace('ROLE_', '') || 'USER';
  const [items, setItems] = useState<InventoryItem[]>([]);
  const [summary, setSummary] = useState<{
    totalSkus: number;
    totalQuantity: number;
    lowStockCount: number;
    outOfStockCount: number;
    totalValuation?: number | null;
    pricedSkuCount?: number;
    valuationStale?: boolean;
    categoryValuation?: Array<{ category: string; value: number }>;
    warehouseBreakdown?: Array<{ warehouseLocation: string; totalQuantity: number }>;
  } | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const fetchInventory = async () => {
    setLoading(true);
    setError(null);
    try {
      const [summaryRes, itemsRes] = await Promise.all([
        apiClient.get('/api/v1/inventory/summary').catch((e) => {
          console.warn('Summary API fetch failed:', e);
          return null;
        }),
        apiClient.get('/api/v1/inventory?page=0&size=100'),
      ]);
      if (summaryRes?.data) {
        setSummary(summaryRes.data);
      }
      setItems(Array.isArray(itemsRes.data) ? itemsRes.data : itemsRes.data?.content || []);
    } catch (err: any) {
      const detail = err.response?.data?.error || err.response?.data?.message || err.message || 'Network or authentication error';
      setError(`Failed to fetch stock telemetry data: ${detail}`);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (isAuthenticated) {
      fetchInventory();
    }
  }, [isAuthenticated]);

  const totalSkus = summary?.totalSkus ?? items.length;
  const totalQuantity = summary?.totalQuantity ?? items.reduce((acc, curr) => acc + (curr.quantity || 0), 0);
  const lowStockCount = summary?.lowStockCount ?? items.filter((item) => (item.quantity || 0) <= (item.reorderThreshold || 10)).length;
  const totalValuation =
    summary?.totalValuation !== undefined && summary?.totalValuation !== null
      ? summary.totalValuation
      : items.some((i) => i.price !== undefined && i.price !== null && i.price > 0)
      ? items.reduce((acc, curr) => acc + (curr.quantity || 0) * (curr.price || 0), 0)
      : null;

  // Warehouse breakdown aggregation
  const warehouseMap: Record<string, number> = {};
  items.forEach((item) => {
    const wh = item.warehouseLocation || 'Unassigned';
    warehouseMap[wh] = (warehouseMap[wh] || 0) + (item.quantity || 0);
  });
  const warehouseData = Object.keys(warehouseMap).map((key) => ({
    name: key,
    quantity: warehouseMap[key],
  }));

  // Category valuation aggregation
  const categoryData =
    summary?.categoryValuation && summary.categoryValuation.length > 0
      ? summary.categoryValuation
          .map((entry) => ({ name: entry.category || 'General', value: Math.round(entry.value || 0) }))
          .filter((d) => d.value > 0)
      : (() => {
          const categoryMap: Record<string, number> = {};
          items.forEach((item) => {
            if (item.price !== undefined && item.price !== null && item.price > 0) {
              const cat = item.category || 'General';
              const val = (item.quantity || 0) * item.price;
              categoryMap[cat] = (categoryMap[cat] || 0) + val;
            }
          });
          return Object.keys(categoryMap)
            .map((key) => ({
              name: key,
              value: Math.round(categoryMap[key]),
            }))
            .filter((d) => d.value > 0);
        })();

  return (
    <div className="space-y-6">
      {/* Top Controls & Header */}
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-xl font-bold text-slate-900 dark:text-slate-100 flex items-center gap-2">
            Operations Telemetry & Stock Overview
          </h2>
          <p className="text-xs text-slate-600 dark:text-slate-400">Real-time telemetry and warehouse distribution metrics</p>
        </div>
        <button
          onClick={fetchInventory}
          disabled={loading}
          className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white text-xs font-semibold shadow-sm transition-colors"
        >
          <RefreshCw className={`w-3.5 h-3.5 text-sky-500 ${loading ? 'animate-spin' : ''}`} />
          Refresh Metrics
        </button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-400 text-xs">
          {error}
        </div>
      )}

      {/* Empty State Card when total items is 0 */}
      {!loading && !error && totalSkus === 0 && (
        <div className="p-6 rounded-2xl bg-white dark:bg-slate-900/90 border border-sky-500/30 shadow-xl flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
          <div>
            <h3 className="text-base font-bold text-slate-900 dark:text-slate-100">Your inventory is empty</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              Add your first stock item or import an existing CSV catalogue to begin tracking telemetry.
            </p>
          </div>
          <div className="flex items-center gap-3">
            <button
              onClick={() => canCreateItem && onOpenAddItem && onOpenAddItem()}
              disabled={!canCreateItem}
              title={!canCreateItem ? `Requires Operator, Manager or Admin. You are signed in as ${userRole}.` : undefined}
              className={`flex items-center gap-1.5 px-4 py-2 rounded-xl font-bold text-xs transition-all ${
                canCreateItem
                  ? 'bg-sky-500 hover:bg-sky-400 text-white shadow-md shadow-sky-500/20'
                  : 'bg-slate-200 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-slate-400 dark:text-slate-500 cursor-not-allowed opacity-60'
              }`}
            >
              <Plus className="w-4 h-4" />
              Add your first item
            </button>
            <button
              onClick={() => canImport && onOpenImportCsv && onOpenImportCsv()}
              disabled={!canImport}
              title={!canImport ? `Requires Manager or Admin. You are signed in as ${userRole}.` : undefined}
              className={`flex items-center gap-1.5 px-4 py-2 rounded-xl font-semibold text-xs border transition-all ${
                canImport
                  ? 'bg-slate-100 dark:bg-slate-950 border-slate-300 dark:border-slate-700 hover:border-slate-400 dark:hover:border-slate-500 text-slate-800 dark:text-slate-200'
                  : 'bg-slate-100 dark:bg-slate-900 border-slate-200 dark:border-slate-800/50 text-slate-400 dark:text-slate-600 cursor-not-allowed opacity-60'
              }`}
            >
              <Upload className="w-3.5 h-3.5 text-sky-500" />
              Import CSV
            </button>
          </div>
        </div>
      )}

      {/* Quick Actions Card */}
      <div className="p-5 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800 shadow-md flex items-center justify-between gap-4">
        <div>
          <h3 className="text-sm font-bold text-slate-900 dark:text-slate-100">Quick Inventory Management Actions</h3>
          <p className="text-xs text-slate-600 dark:text-slate-400">Add new items directly or manage warehouse stock records</p>
        </div>
        <div className="flex items-center gap-3">
          <button
            onClick={() => canCreateItem && onOpenAddItem && onOpenAddItem()}
            disabled={!canCreateItem}
            title={!canCreateItem ? `Requires Operator, Manager or Admin. You are signed in as ${userRole}.` : undefined}
            className={`flex items-center gap-1.5 px-4 py-2 rounded-xl font-bold text-xs shadow-md transition-all ${
              canCreateItem
                ? 'bg-sky-500 hover:bg-sky-400 text-white shadow-sky-500/20'
                : 'bg-slate-200 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-slate-400 dark:text-slate-500 cursor-not-allowed opacity-60 shadow-none'
            }`}
          >
            <Package className="w-4 h-4" /> + Add Item Modal
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="p-5 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/80 shadow-md relative overflow-hidden group">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-slate-600 dark:text-slate-400">Total Distinct SKUs</span>
            <div className="w-9 h-9 rounded-xl bg-sky-500/10 border border-sky-500/20 flex items-center justify-center text-sky-500">
              <Package className="w-4 h-4" />
            </div>
          </div>
          <div className="mt-3">
            <span className="text-2xl font-extrabold text-slate-900 dark:text-slate-100">{totalSkus}</span>
            <span className="text-xs text-slate-500 dark:text-slate-400 ml-2">Active SKUs</span>
          </div>
        </div>

        <div className="p-5 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/80 shadow-md relative overflow-hidden group">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-slate-600 dark:text-slate-400">Total Physical Units</span>
            <div className="w-9 h-9 rounded-xl bg-emerald-500/10 border border-emerald-500/20 flex items-center justify-center text-emerald-500">
              <Layers className="w-4 h-4" />
            </div>
          </div>
          <div className="mt-3">
            <span className="text-2xl font-extrabold text-slate-900 dark:text-slate-100">{totalQuantity.toLocaleString()}</span>
            <span className="text-xs text-emerald-600 dark:text-emerald-400 ml-2 font-medium">In Stock</span>
          </div>
        </div>

        <div className="p-5 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/80 shadow-md relative overflow-hidden group">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-slate-600 dark:text-slate-400">Low Stock Reorders</span>
            <div className="w-9 h-9 rounded-xl bg-amber-500/10 border border-amber-500/20 flex items-center justify-center text-amber-500">
              <AlertTriangle className="w-4 h-4" />
            </div>
          </div>
          <div className="mt-3">
            <span className="text-2xl font-extrabold text-amber-600 dark:text-amber-400">{lowStockCount}</span>
            <span className="text-xs text-slate-500 dark:text-slate-400 ml-2">Items Below Reorder Point</span>
          </div>
        </div>

        <div className="p-5 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/80 shadow-md relative overflow-hidden group">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-slate-600 dark:text-slate-400">Est. Holding Valuation</span>
            <div className="w-9 h-9 rounded-xl bg-indigo-500/10 border border-indigo-500/20 flex items-center justify-center text-indigo-500">
              <DollarSign className="w-4 h-4" />
            </div>
          </div>
          <div className="mt-3">
            {totalValuation !== null && totalValuation !== undefined && totalValuation > 0 ? (
              <div className="flex flex-wrap items-baseline gap-2">
                <span className="text-2xl font-extrabold text-slate-900 dark:text-slate-100">${totalValuation.toLocaleString(undefined, { minimumFractionDigits: 2 })}</span>
                <span className="text-xs text-indigo-600 dark:text-indigo-400 font-medium">Asset Valuation</span>
                {summary?.valuationStale && (
                  <span className="px-1.5 py-0.5 rounded bg-amber-500/15 border border-amber-500/30 text-amber-600 dark:text-amber-300 text-[10px] font-semibold">
                    Cached / Catalog Offline
                  </span>
                )}
              </div>
            ) : (
              <>
                <span className="text-2xl font-extrabold text-slate-400 dark:text-slate-400">Unavailable</span>
                <span className="text-xs text-slate-500 ml-2 font-medium">
                  {summary?.valuationStale ? 'Catalog Offline' : 'Pricing Pending'}
                </span>
              </>
            )}
          </div>
        </div>
      </div>

      {/* Visual Charts Row */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Warehouse Unit Distribution Bar Chart */}
        <div className="p-6 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/80 shadow-lg">
          <h3 className="text-sm font-bold text-slate-900 dark:text-slate-200 mb-1 flex items-center gap-2">
            <Building2 className="w-4 h-4 text-sky-500" />
            Physical Unit Volume per Storage Facility
          </h3>
          <p className="text-xs text-slate-600 dark:text-slate-400 mb-6">Stock unit distribution across warehouses</p>
          <div className="h-64">
            {warehouseData.length > 0 ? (
              <ResponsiveContainer width="100%" height="100%" minWidth={0} minHeight={0}>
                <BarChart data={warehouseData}>
                  <XAxis dataKey="name" stroke="#64748b" fontSize={11} tickLine={false} />
                  <YAxis stroke="#64748b" fontSize={11} tickLine={false} />
                  <Tooltip
                    contentStyle={{ backgroundColor: '#0f172a', borderColor: '#334155', borderRadius: '12px', fontSize: '12px', color: '#f8fafc' }}
                  />
                  <Bar dataKey="quantity" radius={[6, 6, 0, 0]}>
                    {warehouseData.map((_, index) => (
                      <Cell key={`cell-${index}`} fill={COLORS[index % COLORS.length]} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            ) : (
              <div className="h-full flex flex-col items-center justify-center text-slate-500 border border-dashed border-slate-200 dark:border-slate-800 rounded-xl bg-slate-50 dark:bg-slate-950/40">
                <Building2 className="w-8 h-8 mb-2 text-slate-400 dark:text-slate-600" />
                <span className="text-xs">{loading ? 'Loading warehouse distribution...' : 'No warehouse stock telemetry available'}</span>
              </div>
            )}
          </div>
        </div>

        {/* Category Valuation Pie Chart */}
        <div className="p-6 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/80 shadow-lg">
          <h3 className="text-sm font-bold text-slate-900 dark:text-slate-200 mb-1 flex items-center gap-2">
            <DollarSign className="w-4 h-4 text-indigo-500" />
            Holding Valuation by Product Category ($)
          </h3>
          <p className="text-xs text-slate-600 dark:text-slate-400 mb-6">Capital allocation across inventory categories</p>
          <div className="h-64 flex items-center justify-center">
            {categoryData.length > 0 ? (
              <ResponsiveContainer width="100%" height="100%" minWidth={0} minHeight={0}>
                <PieChart>
                  <Pie
                    data={categoryData}
                    dataKey="value"
                    nameKey="name"
                    cx="50%"
                    cy="50%"
                    outerRadius={80}
                    innerRadius={45}
                    paddingAngle={4}
                    label={({ name, percent }) => `${name} (${(percent * 100).toFixed(0)}%)`}
                  >
                    {categoryData.map((_, index) => (
                      <Cell key={`pie-cell-${index}`} fill={COLORS[index % COLORS.length]} />
                    ))}
                  </Pie>
                  <Tooltip
                    contentStyle={{ backgroundColor: '#0f172a', borderColor: '#334155', borderRadius: '12px', fontSize: '12px', color: '#f8fafc' }}
                    formatter={(val: number) => `$${val.toLocaleString()}`}
                  />
                </PieChart>
              </ResponsiveContainer>
            ) : (
              <div className="w-full h-full flex flex-col items-center justify-center text-slate-500 border border-dashed border-slate-200 dark:border-slate-800 rounded-xl bg-slate-50 dark:bg-slate-950/40">
                <DollarSign className="w-8 h-8 mb-2 text-slate-400 dark:text-slate-600" />
                <span className="text-xs">{loading ? 'Loading category valuation...' : 'No category valuation telemetry available'}</span>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};
