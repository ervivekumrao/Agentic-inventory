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

import React, { useState, useEffect, useMemo, useRef } from 'react';
import {
  useReactTable,
  getCoreRowModel,
  flexRender,
  ColumnDef,
} from '@tanstack/react-table';
import {
  Search,
  Plus,
  RefreshCw,
  AlertTriangle,
  ArrowUpDown,
  Sliders,
  Upload,
  ChevronLeft,
  ChevronRight,
  ShoppingCart,
} from 'lucide-react';
import { getInventory } from '../api/inventory';
import { getLocations } from '../api/locations';
import { InventoryItem, PagedResponse, LocationEntity } from '../api/types';
import { useAuth } from '../context/AuthContext';
import { useCan } from '../hooks/useCan';
import { ItemDrawer } from './ItemDrawer';
import { AddItemModal } from './AddItemModal';
import { CsvImportWizard } from './CsvImportWizard';
import { Toast, ToastType } from './ui/Toast';
import { apiClient } from '../api/client';

export interface ToastState {
  isOpen: boolean;
  message: string;
  type: ToastType;
}

export const InventoryTable: React.FC = () => {
  const { user, isAuthenticated } = useAuth();
  const canCreateItem = useCan('inventory:create');
  const canImport = useCan('inventory:import');
  const userRole = user?.roles?.[0]?.replace('ROLE_', '') || 'USER';

  const [pagedData, setPagedData] = useState<PagedResponse<InventoryItem>>({
    content: [],
    page: 0,
    size: 25,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const [locations, setLocations] = useState<LocationEntity[]>([]);
  const [loading, setLoading] = useState(false);
  const [searchQuery, setSearchQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [warehouseFilter, setWarehouseFilter] = useState('ALL');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [sortParam, setSortParam] = useState('sku,asc');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(25);

  const [selectedItemForDrawer, setSelectedItemForDrawer] = useState<InventoryItem | null>(null);
  const [isAddModalOpen, setIsAddModalOpen] = useState(false);
  const [isImportWizardOpen, setIsImportWizardOpen] = useState(false);
  const [toastState, setToastState] = useState<ToastState>({ isOpen: false, message: '', type: 'info' });

  // Reservation modal state
  const [reserveModalItem, setReserveModalItem] = useState<InventoryItem | null>(null);
  const [reserveQty, setReserveQty] = useState(1);
  const [reserveMsg, setReserveMsg] = useState<string | null>(null);

  const fetchRequestIdRef = useRef(0);

  // Debounce search input
  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedQuery(searchQuery);
    }, 300);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  // Handle URL deep link query params
  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    let urlChanged = false;
    if (params.get('add') === '1') {
      setIsAddModalOpen(true);
      params.delete('add');
      urlChanged = true;
    }
    if (params.get('import') === '1') {
      setIsImportWizardOpen(true);
      params.delete('import');
      urlChanged = true;
    }
    if (urlChanged) {
      const newSearch = params.toString();
      const newUrl = window.location.pathname + (newSearch ? `?${newSearch}` : '');
      window.history.replaceState(null, '', newUrl);
    }

    const handleOpenAdd = () => setIsAddModalOpen(true);
    const handleOpenImport = () => setIsImportWizardOpen(true);

    window.addEventListener('inventory:open-add', handleOpenAdd);
    window.addEventListener('inventory:open-import', handleOpenImport);

    return () => {
      window.removeEventListener('inventory:open-add', handleOpenAdd);
      window.removeEventListener('inventory:open-import', handleOpenImport);
    };
  }, []);

  // Fetch available locations once on mount
  useEffect(() => {
    if (isAuthenticated) {
      getLocations()
        .then(setLocations)
        .catch((err) => console.warn('Failed to load warehouse locations:', err));
    }
  }, [isAuthenticated]);

  const fetchInventory = async () => {
    const requestId = ++fetchRequestIdRef.current;
    setLoading(true);
    try {
      const response = await getInventory({
        q: debouncedQuery.trim() || undefined,
        location: warehouseFilter !== 'ALL' ? warehouseFilter : undefined,
        lowStock: lowStockOnly ? true : undefined,
        sort: sortParam,
        page,
        size: pageSize,
      });
      if (requestId === fetchRequestIdRef.current) {
        setPagedData(response);
      }
    } catch (err) {
      console.error('Failed to load inventory', err);
    } finally {
      if (requestId === fetchRequestIdRef.current) {
        setLoading(false);
      }
    }
  };

  useEffect(() => {
    if (isAuthenticated) {
      fetchInventory();
    }
  }, [isAuthenticated, debouncedQuery, warehouseFilter, lowStockOnly, sortParam, page, pageSize]);

  const toggleSort = (field: string) => {
    if (sortParam.startsWith(field)) {
      const isAsc = sortParam.endsWith(',asc');
      setSortParam(`${field},${isAsc ? 'desc' : 'asc'}`);
    } else {
      setSortParam(`${field},asc`);
    }
    setPage(0);
  };

  const handleReserve = async () => {
    if (!reserveModalItem) return;
    setReserveMsg(null);
    try {
      const response = await apiClient.post('/api/v1/inventory/reservations/reserve', {
        sku: reserveModalItem.sku,
        quantity: reserveQty,
        reservationId: `RES-UI-${Date.now()}`,
      });
      setReserveMsg(`Successfully reserved ${reserveQty} units! Reservation ID: ${response.data?.reservationId || 'CONFIRMED'}`);
      fetchInventory();
    } catch (err: any) {
      setReserveMsg(`Reservation failed: ${err.response?.data?.message || err.message}`);
    }
  };

  const columns = useMemo<ColumnDef<InventoryItem>[]>(
    () => [
      {
        accessorKey: 'sku',
        header: () => (
          <button
            type="button"
            onClick={() => toggleSort('sku')}
            className="flex items-center gap-1 hover:text-slate-900 dark:hover:text-slate-200 transition-colors uppercase"
          >
            SKU Code <ArrowUpDown className="w-3 h-3 text-slate-400 dark:text-slate-500" />
          </button>
        ),
        cell: (info) => (
          <button
            type="button"
            onClick={() => setSelectedItemForDrawer(info.row.original)}
            className="font-mono font-bold text-sky-600 dark:text-sky-400 text-xs px-2.5 py-1 rounded-md bg-sky-500/10 border border-sky-500/20 hover:bg-sky-500/20 hover:text-sky-700 dark:hover:text-sky-300 transition-colors text-left"
          >
            {String(info.getValue())}
          </button>
        ),
      },
      {
        accessorKey: 'quantity',
        header: () => (
          <button
            type="button"
            onClick={() => toggleSort('quantity')}
            className="flex items-center gap-1 hover:text-slate-900 dark:hover:text-slate-200 transition-colors uppercase"
          >
            Stock Qty <ArrowUpDown className="w-3 h-3 text-slate-400 dark:text-slate-500" />
          </button>
        ),
        cell: (info) => {
          const qty = Number(info.getValue());
          const threshold = Number(info.row.original.reorderThreshold);
          const isLow = qty <= threshold;
          return (
            <span className={`font-semibold text-sm ${isLow ? 'text-amber-600 dark:text-amber-400 font-bold' : 'text-slate-900 dark:text-slate-100'}`}>
              {qty.toLocaleString()}
            </span>
          );
        },
      },
      {
        accessorKey: 'reorderThreshold',
        header: () => (
          <button
            type="button"
            onClick={() => toggleSort('reorderThreshold')}
            className="flex items-center gap-1 hover:text-slate-900 dark:hover:text-slate-200 transition-colors uppercase"
          >
            Reorder Point <ArrowUpDown className="w-3 h-3 text-slate-400 dark:text-slate-500" />
          </button>
        ),
        cell: (info) => <span className="text-slate-600 dark:text-slate-400 text-xs">{String(info.getValue())} units</span>,
      },
      {
        accessorKey: 'warehouseLocation',
        header: () => (
          <button
            type="button"
            onClick={() => toggleSort('warehouseLocation')}
            className="flex items-center gap-1 hover:text-slate-900 dark:hover:text-slate-200 transition-colors uppercase"
          >
            Warehouse Facility <ArrowUpDown className="w-3 h-3 text-slate-400 dark:text-slate-500" />
          </button>
        ),
        cell: (info) => (
          <span className="text-xs px-2.5 py-1 rounded-full bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 border border-slate-300 dark:border-slate-700">
            {String(info.getValue())}
          </span>
        ),
      },
      {
        id: 'status',
        header: 'Health Status',
        cell: (info) => {
          const item = info.row.original;
          const isLow = item.quantity <= item.reorderThreshold;
          return isLow ? (
            <span className="inline-flex items-center gap-1.5 text-[11px] font-bold text-amber-600 dark:text-amber-400 bg-amber-500/10 border border-amber-500/30 px-2.5 py-0.5 rounded-full">
              <AlertTriangle className="w-3 h-3" /> LOW STOCK
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5 text-[11px] font-bold text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border border-emerald-500/30 px-2.5 py-0.5 rounded-full">
              HEALTHY
            </span>
          );
        },
      },
      {
        id: 'actions',
        header: 'Actions',
        cell: (info) => (
          <div className="flex items-center gap-2">
            <button
              onClick={() => setSelectedItemForDrawer(info.row.original)}
              className="flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-800 dark:text-slate-200 border border-slate-300 dark:border-slate-700 text-xs font-semibold transition-colors"
            >
              <Sliders className="w-3.5 h-3.5 text-sky-500" /> Manage
            </button>
            <button
              onClick={() => {
                setReserveModalItem(info.row.original);
                setReserveQty(1);
                setReserveMsg(null);
              }}
              className="flex items-center gap-1.5 px-3 py-1 rounded-lg bg-sky-500/15 text-sky-600 dark:text-sky-400 hover:bg-sky-500/25 border border-sky-500/30 text-xs font-semibold transition-colors"
            >
              <ShoppingCart className="w-3.5 h-3.5" /> Reserve
            </button>
          </div>
        ),
      },
    ],
    [sortParam]
  );

  const table = useReactTable({
    data: pagedData.content,
    columns,
    getCoreRowModel: getCoreRowModel(),
    manualPagination: true,
    pageCount: pagedData.totalPages,
  });

  return (
    <div className="space-y-4">
      {/* Search & Filter Bar */}
      <div className="p-4 rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800 shadow-md flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3 flex-1 min-w-[280px]">
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3 top-3" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => {
                setSearchQuery(e.target.value);
                setPage(0);
              }}
              placeholder="Filter by SKU Code..."
              className="w-full pl-9 pr-4 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
            />
          </div>

          <select
            value={warehouseFilter}
            onChange={(e) => {
              setWarehouseFilter(e.target.value);
              setPage(0);
            }}
            className="px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-800 dark:text-slate-200 focus:outline-none"
          >
            <option value="ALL">All Warehouses</option>
            {locations.map((loc) => (
              <option key={loc.code} value={loc.code}>
                {loc.name || loc.code}
              </option>
            ))}
          </select>

          <button
            onClick={() => {
              setLowStockOnly(!lowStockOnly);
              setPage(0);
            }}
            className={`flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold border transition-all ${
              lowStockOnly
                ? 'bg-amber-500/20 text-amber-700 dark:text-amber-300 border-amber-500/40'
                : 'bg-slate-50 dark:bg-slate-950 text-slate-600 dark:text-slate-400 border-slate-300 dark:border-slate-800 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            <AlertTriangle className="w-3.5 h-3.5" />
            Low Stock Only
          </button>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={() => canImport && setIsImportWizardOpen(true)}
            disabled={!canImport}
            title={!canImport ? `Requires Manager or Admin. You are signed in as ${userRole}.` : undefined}
            className={`flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold border transition-all focus:outline-none ${
              canImport
                ? 'bg-slate-50 dark:bg-slate-950 border-slate-300 dark:border-slate-800 hover:border-slate-400 dark:hover:border-slate-700 text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                : 'bg-slate-100 dark:bg-slate-900 border-slate-200 dark:border-slate-800/50 text-slate-400 dark:text-slate-600 cursor-not-allowed opacity-60'
            }`}
          >
            <Upload className="w-3.5 h-3.5 text-sky-500" />
            Import CSV
          </button>

          <button
            onClick={() => canCreateItem && setIsAddModalOpen(true)}
            disabled={!canCreateItem}
            title={!canCreateItem ? `Requires Operator, Manager or Admin. You are signed in as ${userRole}.` : undefined}
            className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold shadow-md transition-all focus:outline-none ${
              canCreateItem
                ? 'bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white shadow-sky-500/20'
                : 'bg-slate-200 dark:bg-slate-800 border border-slate-300 dark:border-slate-700 text-slate-400 dark:text-slate-500 cursor-not-allowed opacity-60 shadow-none'
            }`}
          >
            <Plus className="w-4 h-4" />
            Add Item
          </button>

          <button
            onClick={fetchInventory}
            disabled={loading}
            className="flex items-center gap-2 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white text-xs font-medium"
          >
            <RefreshCw className={`w-3.5 h-3.5 text-sky-500 ${loading ? 'animate-spin' : ''}`} />
            Refresh Table
          </button>
        </div>
      </div>

      {/* Main Data Table */}
      <div className="rounded-2xl bg-white dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800 overflow-hidden shadow-xl">
        <table className="w-full text-left border-collapse">
          <thead>
            {table.getHeaderGroups().map((headerGroup) => (
              <tr key={headerGroup.id} className="bg-slate-100 dark:bg-slate-950/80 border-b border-slate-200 dark:border-slate-800 text-[11px] font-bold text-slate-600 dark:text-slate-400 uppercase tracking-wider">
                {headerGroup.headers.map((header) => (
                  <th key={header.id} className="px-5 py-3.5">
                    {flexRender(header.column.columnDef.header, header.getContext())}
                  </th>
                ))}
              </tr>
            ))}
          </thead>
          <tbody className="divide-y divide-slate-200 dark:divide-slate-800/60 text-xs text-slate-800 dark:text-slate-200">
            {table.getRowModel().rows.length > 0 ? (
              table.getRowModel().rows.map((row) => (
                <tr key={row.id} className="hover:bg-slate-50 dark:hover:bg-sky-500/5 transition-colors">
                  {row.getVisibleCells().map((cell) => (
                    <td key={cell.id} className="px-5 py-3">
                      {flexRender(cell.column.columnDef.cell, cell.getContext())}
                    </td>
                  ))}
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={columns.length} className="px-5 py-10 text-center text-slate-500 dark:text-slate-400 text-xs">
                  {loading ? (
                    'Loading inventory records...'
                  ) : searchQuery || (warehouseFilter && warehouseFilter !== 'ALL') || lowStockOnly ? (
                    'No inventory records match the current filters.'
                  ) : (
                    <div className="space-y-3">
                      <h4 className="text-base font-bold text-slate-900 dark:text-slate-200">No inventory yet</h4>
                      <p className="text-slate-600 dark:text-slate-400 text-xs">Get started by creating your first inventory item or importing a CSV file.</p>
                      <div className="flex items-center justify-center gap-3 pt-1">
                        <button
                          onClick={() => canCreateItem && setIsAddModalOpen(true)}
                          disabled={!canCreateItem}
                          title={!canCreateItem ? `Requires Operator, Manager or Admin. You are signed in as ${userRole}.` : undefined}
                          className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold transition-all ${
                            canCreateItem
                              ? 'bg-sky-500 hover:bg-sky-400 text-white shadow-md shadow-sky-500/20'
                              : 'bg-slate-200 dark:bg-slate-800 text-slate-400 dark:text-slate-500 cursor-not-allowed opacity-60'
                          }`}
                        >
                          <Plus className="w-4 h-4" /> Add Item
                        </button>
                        <button
                          onClick={() => canImport && setIsImportWizardOpen(true)}
                          disabled={!canImport}
                          title={!canImport ? `Requires Manager or Admin. You are signed in as ${userRole}.` : undefined}
                          className={`flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold border transition-all ${
                            canImport
                              ? 'bg-slate-50 dark:bg-slate-950 border-slate-300 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                              : 'bg-slate-100 dark:bg-slate-900 border-slate-200 dark:border-slate-800/50 text-slate-400 dark:text-slate-600 cursor-not-allowed opacity-60'
                          }`}
                        >
                          <Upload className="w-3.5 h-3.5 text-sky-500" /> Import CSV
                        </button>
                      </div>
                    </div>
                  )}
                </td>
              </tr>
            )}
          </tbody>
        </table>

        {/* Server-Side Pagination Controls */}
        <div className="px-5 py-3.5 bg-slate-100 dark:bg-slate-950/60 border-t border-slate-200 dark:border-slate-800 flex items-center justify-between text-xs text-slate-600 dark:text-slate-400">
          <div className="flex items-center gap-4">
            <span>
              Page <strong className="text-slate-900 dark:text-slate-200">{page + 1}</strong> of{' '}
              <strong className="text-slate-900 dark:text-slate-200">{pagedData.totalPages || 1}</strong> ({pagedData.totalElements} records)
            </span>

            <div className="flex items-center gap-1.5">
              <span className="text-slate-500 text-[11px]">Page Size:</span>
              <select
                aria-label="Page Size"
                value={pageSize}
                onChange={(e) => {
                  setPageSize(parseInt(e.target.value, 10));
                  setPage(0);
                }}
                className="bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-800 text-slate-800 dark:text-slate-200 text-xs rounded-lg px-2 py-1 focus:outline-none"
              >
                <option value={25}>25</option>
                <option value={50}>50</option>
                <option value={100}>100</option>
              </select>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              disabled={page === 0}
              className="p-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-800 text-slate-700 dark:text-slate-300 disabled:opacity-40"
            >
              <ChevronLeft className="w-4 h-4" />
            </button>
            <button
              onClick={() => setPage((p) => p + 1)}
              disabled={pagedData.last || page + 1 >= pagedData.totalPages}
              className="p-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-800 text-slate-700 dark:text-slate-300 disabled:opacity-40"
            >
              <ChevronRight className="w-4 h-4" />
            </button>
          </div>
        </div>
      </div>

      {/* Reservation Modal */}
      {reserveModalItem && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/70 backdrop-blur-sm p-4">
          <div className="w-full max-w-md bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl p-6 shadow-2xl relative text-slate-900 dark:text-slate-100">
            <h3 className="text-base font-bold text-slate-900 dark:text-slate-100 mb-1 flex items-center gap-2">
              <ShoppingCart className="w-4 h-4 text-sky-500" />
              Flash-Sale Stock Reservation
            </h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mb-4">
              Atomic unit-pool reservation (<code className="text-sky-500">FOR UPDATE SKIP LOCKED</code>)
            </p>

            <div className="p-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 mb-4 text-xs space-y-1">
              <div>SKU: <strong className="text-sky-600 dark:text-sky-400">{reserveModalItem.sku}</strong></div>
              <div>Available: <strong className="text-slate-800 dark:text-slate-200">{reserveModalItem.quantity} units</strong></div>
              <div>Facility: <strong className="text-slate-800 dark:text-slate-200">{reserveModalItem.warehouseLocation}</strong></div>
            </div>

            {reserveMsg && (
              <div className="mb-4 p-3 rounded-xl bg-sky-500/10 border border-sky-500/30 text-sky-700 dark:text-sky-300 text-xs">
                {reserveMsg}
              </div>
            )}

            <div className="mb-4">
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1.5">Reservation Quantity</label>
              <input
                type="number"
                min={1}
                max={50}
                value={reserveQty}
                onChange={(e) => setReserveQty(parseInt(e.target.value, 10) || 1)}
                className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-slate-900 dark:text-slate-100 text-sm focus:outline-none focus:border-sky-500"
              />
            </div>

            <div className="flex items-center justify-end gap-3">
              <button
                onClick={() => setReserveModalItem(null)}
                className="px-4 py-2 rounded-xl bg-slate-200 dark:bg-slate-800 hover:bg-slate-300 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold"
              >
                Close
              </button>
              <button
                onClick={handleReserve}
                className="px-4 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white text-xs font-bold shadow-lg shadow-sky-500/20"
              >
                Confirm Reservation
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Item Details / Edit / Adjust Drawer */}
      <ItemDrawer
        isOpen={!!selectedItemForDrawer}
        item={selectedItemForDrawer}
        onClose={() => setSelectedItemForDrawer(null)}
        onRefresh={fetchInventory}
      />

      {/* Add Item Modal */}
      <AddItemModal
        isOpen={isAddModalOpen}
        onClose={() => setIsAddModalOpen(false)}
        onSuccess={() => {
          setToastState({ isOpen: true, message: 'Item created successfully!', type: 'success' });
          fetchInventory();
        }}
      />

      {/* CSV Import Wizard */}
      <CsvImportWizard
        isOpen={isImportWizardOpen}
        onClose={() => setIsImportWizardOpen(false)}
        onSuccess={() => {
          setToastState({ isOpen: true, message: 'Inventory catalogue imported successfully!', type: 'success' });
          fetchInventory();
        }}
      />

      {/* Toast Notification */}
      <Toast
        isOpen={toastState.isOpen}
        message={toastState.message}
        type={toastState.type}
        onClose={() => setToastState((prev) => ({ ...prev, isOpen: false }))}
      />
    </div>
  );
};
