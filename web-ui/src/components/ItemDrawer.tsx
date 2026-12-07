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

import React, { useState, useEffect, useRef } from 'react';
import { X, Edit3, SlidersHorizontal, History, Trash2, AlertTriangle, RefreshCw, ChevronLeft, ChevronRight, MapPin, ArrowRightLeft } from 'lucide-react';
import { InventoryItem, LocationEntity, StockPosition, StockTransaction, PagedResponse } from '../api/types';
import { updateInventoryItem, adjustStock, deleteInventoryItem, getInventoryTransactions, getInventoryBySku, getInventoryLocations, transferStock } from '../api/inventory';
import { getLocations } from '../api/locations';
import { normalizeError, createIdempotencyKey } from '../api/client';
import { useCan } from '../hooks/useCan';

export type DrawerTab = 'details' | 'adjust' | 'locations' | 'history';

export interface ItemDrawerProps {
  isOpen: boolean;
  item: InventoryItem | null;
  onClose: () => void;
  onRefresh: () => void;
}

const TRANSACTION_TYPES = [
  { value: 'ADJUSTMENT', label: 'Manual Adjustment' },
  { value: 'SALE', label: 'Customer Sale' },
  { value: 'DAMAGE', label: 'Damaged / Expired Write-off' },
  { value: 'RETURN', label: 'Customer Return' },
  { value: 'TRANSFER_OUT', label: 'Transfer Out' },
  { value: 'INITIAL', label: 'Initial Setup' },
];

export const ItemDrawer: React.FC<ItemDrawerProps> = ({ isOpen, item, onClose, onRefresh }) => {
  const [activeTab, setActiveTab] = useState<DrawerTab>('details');
  const [currentItem, setCurrentItem] = useState<InventoryItem | null>(item);

  // Details / Edit tab state
  const [reorderThreshold, setReorderThreshold] = useState<number>(10);
  const [warehouseLocation, setWarehouseLocation] = useState<string>('');
  const [locations, setLocations] = useState<LocationEntity[]>([]);
  const [isUpdating, setIsUpdating] = useState(false);
  const [editSuccess, setEditSuccess] = useState(false);
  const [editError, setEditError] = useState<string | null>(null);
  const [isConflict409, setIsConflict409] = useState(false);

  // Delete confirm state
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [confirmSkuInput, setConfirmSkuInput] = useState('');
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  // Adjust tab state
  const [quantityChange, setQuantityChange] = useState<number | ''>(0);
  const [transactionType, setTransactionType] = useState('ADJUSTMENT');
  const [referenceId, setReferenceId] = useState('');
  const [isAdjusting, setIsAdjusting] = useState(false);
  const [adjustError, setAdjustError] = useState<string | null>(null);
  const [adjustSuccess, setAdjustSuccess] = useState(false);

  // History tab state
  const [transactions, setTransactions] = useState<PagedResponse<StockTransaction> | null>(null);
  const [historyPage, setHistoryPage] = useState(0);
  const [isLoadingHistory, setIsLoadingHistory] = useState(false);

  // Locations & Transfer tab state
  const [stockPositions, setStockPositions] = useState<StockPosition[]>([]);
  const [isLoadingPositions, setIsLoadingPositions] = useState(false);
  const [fromLocationId, setFromLocationId] = useState('');
  const [toLocationId, setToLocationId] = useState('');
  const [transferQty, setTransferQty] = useState<number | ''>(1);
  const [transferRefId, setTransferRefId] = useState('');
  const [isTransferring, setIsTransferring] = useState(false);
  const [transferError, setTransferError] = useState<string | null>(null);
  const [transferSuccess, setTransferSuccess] = useState<string | null>(null);

  const adjustKeyRef = useRef<string>(createIdempotencyKey());
  const transferKeyRef = useRef<string>(createIdempotencyKey());

  const canDelete = useCan('inventory:delete');
  const canAdjust = useCan('inventory:adjust');

  useEffect(() => {
    if (isOpen && item) {
      setCurrentItem(item);
      setReorderThreshold(item.reorderThreshold);
      setWarehouseLocation(item.warehouseLocation);
      setActiveTab('details');
      setEditSuccess(false);
      setEditError(null);
      setIsConflict409(false);
      setShowDeleteConfirm(false);
      setConfirmSkuInput('');
      setDeleteError(null);
      setQuantityChange(0);
      setTransactionType('ADJUSTMENT');
      setReferenceId('');
      setAdjustError(null);
      setAdjustSuccess(false);
      setHistoryPage(0);
      setFromLocationId(item.warehouseLocation || '');
      setToLocationId('');
      setTransferQty(1);
      setTransferRefId('');
      adjustKeyRef.current = createIdempotencyKey();
      transferKeyRef.current = createIdempotencyKey();
      setTransferError(null);
      setTransferSuccess(null);
      fetchLocations();
    }
  }, [isOpen, item]);

  useEffect(() => {
    if (isOpen && currentItem && activeTab === 'history') {
      fetchHistory(currentItem.sku, historyPage);
    }
  }, [isOpen, currentItem, activeTab, historyPage]);

  useEffect(() => {
    if (isOpen && currentItem && activeTab === 'locations') {
      fetchPositions(currentItem.sku);
    }
  }, [isOpen, currentItem, activeTab]);

  const fetchLocations = async () => {
    const fallback: LocationEntity[] = [
      { code: 'Warehouse-North', name: 'Warehouse North' },
      { code: 'Warehouse-South', name: 'Warehouse South' },
      { code: 'Central-Hub', name: 'Central Hub' },
    ];
    try {
      const locs = await getLocations();
      setLocations(locs.length > 0 ? locs : fallback);
    } catch {
      setLocations(fallback);
    }
  };

  const fetchHistory = async (sku: string, page: number) => {
    setIsLoadingHistory(true);
    try {
      const res = await getInventoryTransactions(sku, page, 10);
      setTransactions(res);
    } catch (err) {
      console.error('Failed to load transactions', err);
    } finally {
      setIsLoadingHistory(false);
    }
  };

  const fetchPositions = async (sku: string) => {
    setIsLoadingPositions(true);
    try {
      const pos = await getInventoryLocations(sku);
      setStockPositions(pos);
      if (pos.length > 0 && !fromLocationId) {
        setFromLocationId(pos[0].locationId);
      }
    } catch (err) {
      console.error('Failed to load stock positions', err);
      setStockPositions([]);
    } finally {
      setIsLoadingPositions(false);
    }
  };

  const handleTransfer = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentItem) return;
    setTransferError(null);
    setTransferSuccess(null);

    const qty = Number(transferQty);
    if (!fromLocationId || !toLocationId) {
      setTransferError('Select both source and destination locations.');
      return;
    }
    if (fromLocationId === toLocationId) {
      setTransferError('Source and destination locations must be different.');
      return;
    }
    if (isNaN(qty) || qty <= 0) {
      setTransferError('Transfer quantity must be at least 1.');
      return;
    }

    setIsTransferring(true);
    try {
      const res = await transferStock(
        {
          sku: currentItem.sku,
          fromLocationId,
          toLocationId,
          quantity: qty,
          referenceId: transferRefId.trim() || undefined,
        },
        transferKeyRef.current
      );
      transferKeyRef.current = createIdempotencyKey();
      setTransferSuccess(`Transferred ${res.transferredQuantity} units from ${res.fromLocationId} to ${res.toLocationId} (Ref: ${res.referenceId})`);
      setTransferQty(1);
      setTransferRefId('');
      await fetchPositions(currentItem.sku);
      onRefresh();
    } catch (err) {
      const normalized = normalizeError(err);
      setTransferError(normalized.message);
    } finally {
      setIsTransferring(false);
    }
  };

  const handleReloadItem = async () => {
    if (!currentItem) return;
    try {
      const fresh = await getInventoryBySku(currentItem.sku);
      setCurrentItem(fresh);
      setReorderThreshold(fresh.reorderThreshold);
      setWarehouseLocation(fresh.warehouseLocation);
      setIsConflict409(false);
      setEditError(null);
    } catch {
      onRefresh();
    }
  };

  const handleUpdate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentItem) return;
    setEditError(null);
    setEditSuccess(false);
    setIsConflict409(false);

    if (reorderThreshold < 0) {
      setEditError('Reorder threshold cannot be negative');
      return;
    }

    setIsUpdating(true);
    try {
      const updated = await updateInventoryItem(currentItem.sku, {
        reorderThreshold,
        warehouseLocation,
      });
      setCurrentItem(updated);
      setEditSuccess(true);
      onRefresh();
    } catch (err) {
      const normalized = normalizeError(err);
      if (normalized.status === 409) {
        setIsConflict409(true);
        setEditError('Someone else changed this item. Reload required before saving.');
      } else {
        setEditError(normalized.message);
      }
    } finally {
      setIsUpdating(false);
    }
  };

  const handleAdjust = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentItem) return;
    setAdjustError(null);
    setAdjustSuccess(false);

    const changeVal = Number(quantityChange);
    if (isNaN(changeVal) || changeVal === 0) {
      setAdjustError('Please specify a non-zero quantity change');
      return;
    }

    if (currentItem.quantity + changeVal < 0) {
      setAdjustError(`Adjustment would cause negative stock level (${currentItem.quantity + changeVal})`);
      return;
    }

    setIsAdjusting(true);
    try {
      const updated = await adjustStock(
        currentItem.sku,
        {
          quantityChange: changeVal,
          transactionType,
          referenceId: referenceId.trim() || 'UI-ADJUSTMENT',
        },
        adjustKeyRef.current
      );
      adjustKeyRef.current = createIdempotencyKey();
      setCurrentItem(updated);
      setAdjustSuccess(true);
      setQuantityChange(0);
      setReferenceId('');
      onRefresh();
    } catch (err) {
      const normalized = normalizeError(err);
      setAdjustError(normalized.message);
    } finally {
      setIsAdjusting(false);
    }
  };

  const handleDelete = async () => {
    if (!currentItem || confirmSkuInput !== currentItem.sku) return;
    setIsDeleting(true);
    setDeleteError(null);
    try {
      await deleteInventoryItem(currentItem.sku);
      onRefresh();
      onClose();
    } catch (err) {
      const normalized = normalizeError(err);
      setDeleteError(normalized.message);
    } finally {
      setIsDeleting(false);
    }
  };

  if (!isOpen || !currentItem) return null;

  const resultingQty = currentItem.quantity + (Number(quantityChange) || 0);

  return (
    <div className="fixed inset-0 z-50 flex justify-end bg-slate-950/60 dark:bg-slate-950/80 backdrop-blur-sm animate-fadeIn">
      <div className="w-full max-w-lg bg-white dark:bg-slate-900 border-l border-slate-200 dark:border-slate-800 shadow-2xl flex flex-col h-full overflow-hidden text-slate-900 dark:text-slate-100 transition-colors">
        {/* Drawer Header */}
        <div className="p-6 border-b border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950/60 flex items-center justify-between">
          <div>
            <div className="flex items-center gap-2 mb-1">
              <span className="font-mono font-bold text-sky-600 dark:text-sky-400 text-sm px-2.5 py-0.5 rounded bg-sky-500/10 border border-sky-500/20">
                {currentItem.sku}
              </span>
              <span className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                currentItem.quantity <= currentItem.reorderThreshold
                  ? 'bg-amber-500/10 text-amber-600 dark:text-amber-400 border border-amber-500/30'
                  : 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/30'
              }`}>
                {currentItem.quantity <= currentItem.reorderThreshold ? 'LOW STOCK' : 'HEALTHY'}
              </span>
            </div>
            <p className="text-xs text-slate-600 dark:text-slate-400">
              Current Stock: <strong className="text-slate-900 dark:text-slate-100">{currentItem.quantity.toLocaleString()} units</strong>
            </p>
          </div>

          <button
            onClick={onClose}
            aria-label="Close drawer"
            className="p-1.5 rounded-xl text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-200 dark:hover:bg-slate-800 transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Tab Navigation */}
        <div className="flex border-b border-slate-200 dark:border-slate-800 bg-slate-100 dark:bg-slate-950/40 px-6 gap-2">
          <button
            onClick={() => setActiveTab('details')}
            className={`flex items-center gap-2 px-3 py-3 text-xs font-semibold border-b-2 transition-all ${
              activeTab === 'details'
                ? 'border-sky-500 text-sky-600 dark:text-sky-400'
                : 'border-transparent text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            <Edit3 className="w-4 h-4" /> Details / Edit
          </button>
          <button
            onClick={() => setActiveTab('adjust')}
            className={`flex items-center gap-2 px-3 py-3 text-xs font-semibold border-b-2 transition-all ${
              activeTab === 'adjust'
                ? 'border-sky-500 text-sky-600 dark:text-sky-400'
                : 'border-transparent text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            <SlidersHorizontal className="w-4 h-4" /> Adjust Stock
          </button>
          <button
            onClick={() => setActiveTab('locations')}
            className={`flex items-center gap-2 px-3 py-3 text-xs font-semibold border-b-2 transition-all ${
              activeTab === 'locations'
                ? 'border-sky-500 text-sky-600 dark:text-sky-400'
                : 'border-transparent text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            <MapPin className="w-4 h-4" /> Locations
          </button>
          <button
            onClick={() => setActiveTab('history')}
            className={`flex items-center gap-2 px-3 py-3 text-xs font-semibold border-b-2 transition-all ${
              activeTab === 'history'
                ? 'border-sky-500 text-sky-600 dark:text-sky-400'
                : 'border-transparent text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
            }`}
          >
            <History className="w-4 h-4" /> History
          </button>
        </div>

        {/* Drawer Body Content */}
        <div className="p-6 flex-1 overflow-y-auto">
          {/* TAB 1: DETAILS & EDIT */}
          {activeTab === 'details' && (
            <div className="space-y-6">
              {isConflict409 && (
                <div className="p-4 rounded-xl bg-amber-500/10 border border-amber-500/30 text-amber-200 text-xs space-y-2">
                  <p className="font-semibold flex items-center gap-1.5">
                    <AlertTriangle className="w-4 h-4 text-amber-400" /> Someone else changed this item. Reload required.
                  </p>
                  <button
                    onClick={handleReloadItem}
                    className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-500 hover:bg-amber-400 text-slate-950 font-bold text-xs"
                  >
                    <RefreshCw className="w-3.5 h-3.5" /> Reload Latest Data
                  </button>
                </div>
              )}

              {editError && !isConflict409 && (
                <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-300 text-xs">
                  {editError}
                </div>
              )}

              {editSuccess && (
                <div className="p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-emerald-300 text-xs font-medium">
                  Item updated successfully!
                </div>
              )}

              <form onSubmit={handleUpdate} className="space-y-4">
                <div>
                  <label className="block text-xs font-semibold text-slate-600 dark:text-slate-400 mb-1">SKU Code (Read Only)</label>
                  <input
                    type="text"
                    disabled
                    value={currentItem.sku}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 text-xs cursor-not-allowed font-mono"
                  />
                </div>

                <div>
                  <label className="block text-xs font-semibold text-slate-600 dark:text-slate-400 mb-1">Current Stock Quantity</label>
                  <input
                    type="text"
                    disabled
                    value={`${currentItem.quantity} units`}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 text-xs cursor-not-allowed font-bold"
                  />
                </div>

                <div>
                  <label htmlFor="edit-reorder" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                    Reorder Threshold
                  </label>
                  <input
                    id="edit-reorder"
                    type="number"
                    min={0}
                    value={reorderThreshold}
                    onChange={(e) => setReorderThreshold(parseInt(e.target.value, 10) || 0)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                  />
                </div>

                <div>
                  <label htmlFor="edit-location" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                    Warehouse Facility
                  </label>
                  <select
                    id="edit-location"
                    value={warehouseLocation}
                    onChange={(e) => setWarehouseLocation(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                  >
                    {locations.map((loc) => (
                      <option key={loc.code} value={loc.code}>
                        {loc.name || loc.code} ({loc.code})
                      </option>
                    ))}
                  </select>
                </div>

                <button
                  type="submit"
                  disabled={isUpdating}
                  className="w-full py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-bold text-xs transition-all shadow-md shadow-sky-500/20 disabled:opacity-50"
                >
                  {isUpdating ? 'Saving...' : 'Save Changes'}
                </button>
              </form>

              {/* Delete Danger Zone */}
              {canDelete && (
                <div className="pt-6 border-t border-slate-800/80">
                  <h4 className="text-xs font-bold text-rose-400 mb-2 flex items-center gap-1.5">
                    <Trash2 className="w-4 h-4" /> Danger Zone: Delete Item
                  </h4>

                  {!showDeleteConfirm ? (
                    <button
                      type="button"
                      onClick={() => setShowDeleteConfirm(true)}
                      className="px-3.5 py-2 rounded-xl bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/30 text-rose-300 text-xs font-semibold transition-colors"
                    >
                      Delete Item...
                    </button>
                  ) : (
                    <div className="p-4 rounded-xl bg-rose-950/40 border border-rose-500/30 space-y-3">
                      <p className="text-xs text-rose-200">
                        Type <strong className="font-mono text-white">{currentItem.sku}</strong> to confirm deletion:
                      </p>
                      <input
                        type="text"
                        value={confirmSkuInput}
                        onChange={(e) => setConfirmSkuInput(e.target.value)}
                        placeholder={currentItem.sku}
                        className="w-full px-3 py-2 rounded-lg bg-slate-50 dark:bg-slate-950 border border-rose-500/50 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
                      />
                      {deleteError && <p className="text-xs text-rose-500 dark:text-rose-400 font-medium">{deleteError}</p>}
                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => setShowDeleteConfirm(false)}
                          className="px-3 py-1.5 rounded-lg bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-medium"
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          disabled={confirmSkuInput !== currentItem.sku || isDeleting}
                          onClick={handleDelete}
                          className="px-3.5 py-1.5 rounded-lg bg-rose-600 hover:bg-rose-500 text-white text-xs font-bold disabled:opacity-40"
                        >
                          {isDeleting ? 'Deleting...' : 'Permanently Delete'}
                        </button>
                      </div>
                    </div>
                  )}
                </div>
              )}
            </div>
          )}

          {/* TAB 2: ADJUST STOCK */}
          {activeTab === 'adjust' && (
            <form onSubmit={handleAdjust} className="space-y-4">
              {adjustError && (
                <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs font-medium">
                  {adjustError}
                </div>
              )}

              {adjustSuccess && (
                <div className="p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-emerald-600 dark:text-emerald-300 text-xs font-medium">
                  Stock adjusted successfully!
                </div>
              )}

              <div>
                <label htmlFor="adjust-qty" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                  Quantity Change (+ / -)
                </label>
                <input
                  id="adjust-qty"
                  type="number"
                  value={quantityChange}
                  onChange={(e) => setQuantityChange(e.target.value === '' ? '' : parseInt(e.target.value, 10))}
                  placeholder="e.g. +10 or -5"
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                />
                <p className={`mt-1.5 text-xs font-semibold ${resultingQty < 0 ? 'text-rose-500 dark:text-rose-400' : 'text-slate-600 dark:text-slate-400'}`}>
                  Resulting Quantity: <strong className="text-slate-900 dark:text-slate-100">{resultingQty} units</strong>
                </p>
              </div>

              <div>
                <label htmlFor="adjust-type" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                  Transaction Type
                </label>
                <select
                  id="adjust-type"
                  value={transactionType}
                  onChange={(e) => setTransactionType(e.target.value)}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                >
                  {TRANSACTION_TYPES.map((t) => (
                    <option key={t.value} value={t.value}>
                      {t.label} ({t.value})
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label htmlFor="adjust-ref" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                  Reference ID (Optional)
                </label>
                <input
                  id="adjust-ref"
                  type="text"
                  value={referenceId}
                  onChange={(e) => setReferenceId(e.target.value)}
                  placeholder="e.g. PO-1002 or AUDIT-2026"
                  maxLength={100}
                  className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                />
              </div>

              <button
                type="submit"
                disabled={isAdjusting || resultingQty < 0 || !quantityChange}
                className="w-full py-2.5 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white font-bold text-xs shadow-lg shadow-sky-500/20 disabled:opacity-50"
              >
                {isAdjusting ? 'Adjusting...' : 'Confirm Stock Adjustment'}
              </button>
            </form>
          )}

          {/* TAB 3: LOCATIONS & TRANSFERS */}
          {activeTab === 'locations' && (
            <div className="space-y-6">
              <div>
                <h4 className="text-xs font-bold text-slate-800 dark:text-slate-200 mb-2 flex items-center gap-1.5">
                  <MapPin className="w-4 h-4 text-sky-600 dark:text-sky-400" /> Per-Location Stock Positions
                </h4>
                {isLoadingPositions ? (
                  <div className="text-center py-6 text-slate-500 text-xs flex items-center justify-center gap-2">
                    <RefreshCw className="w-4 h-4 animate-spin text-sky-500" /> Loading locations...
                  </div>
                ) : stockPositions.length > 0 ? (
                  <div className="rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 overflow-x-auto">
                    <table className="w-full text-left text-xs">
                      <thead className="bg-slate-100 dark:bg-slate-900/70 text-slate-600 dark:text-slate-400 border-b border-slate-200 dark:border-slate-800">
                        <tr>
                          <th className="px-3 py-2 font-semibold">Location</th>
                          <th className="px-3 py-2 font-semibold">Lot</th>
                          <th className="px-3 py-2 font-semibold text-right">On-Hand</th>
                          <th className="px-3 py-2 font-semibold text-right">Reserved</th>
                          <th className="px-3 py-2 font-semibold text-right">ATP</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-200 dark:divide-slate-800/70 text-slate-800 dark:text-slate-200">
                        {stockPositions.map((pos) => (
                          <tr key={`${pos.locationId}-${pos.lotId}`}>
                            <td className="px-3 py-2 font-medium">{pos.locationId}</td>
                            <td className="px-3 py-2 font-mono text-[11px] text-slate-600 dark:text-slate-400">{pos.lotId}</td>
                            <td className="px-3 py-2 text-right font-semibold">{pos.onHandQuantity}</td>
                            <td className="px-3 py-2 text-right text-amber-600 dark:text-amber-300">{pos.reservedQuantity}</td>
                            <td className="px-3 py-2 text-right text-emerald-600 dark:text-emerald-400 font-semibold">{pos.availableToPromise}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                ) : (
                  <p className="text-xs text-slate-600 dark:text-slate-400 p-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800">
                    No multi-location breakdown recorded yet (primary warehouse: <strong className="text-slate-800 dark:text-slate-200">{currentItem.warehouseLocation}</strong>).
                  </p>
                )}
              </div>

              {canAdjust && (
                <form onSubmit={handleTransfer} className="space-y-3 pt-4 border-t border-slate-200 dark:border-slate-800/80">
                  <h4 className="text-xs font-bold text-slate-800 dark:text-slate-200 flex items-center gap-1.5">
                    <ArrowRightLeft className="w-4 h-4 text-sky-600 dark:text-sky-400" /> Transfer Stock Between Locations
                  </h4>

                  {transferError && (
                    <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs">
                      {transferError}
                    </div>
                  )}
                  {transferSuccess && (
                    <div className="p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-emerald-600 dark:text-emerald-300 text-xs">
                      {transferSuccess}
                    </div>
                  )}

                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label htmlFor="transfer-from" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                        From Location
                      </label>
                      <select
                        id="transfer-from"
                        value={fromLocationId}
                        onChange={(e) => setFromLocationId(e.target.value)}
                        className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                      >
                        <option value="">Select source...</option>
                        {Array.from(new Set([
                          ...stockPositions.map((p) => p.locationId),
                          ...locations.map((l) => l.code),
                          currentItem.warehouseLocation,
                        ].filter(Boolean))).map((code) => (
                          <option key={`from-${code}`} value={code}>
                            {code}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div>
                      <label htmlFor="transfer-to" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                        To Location
                      </label>
                      <select
                        id="transfer-to"
                        value={toLocationId}
                        onChange={(e) => setToLocationId(e.target.value)}
                        className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                      >
                        <option value="">Select destination...</option>
                        {Array.from(new Set([
                          ...locations.map((l) => l.code),
                          ...stockPositions.map((p) => p.locationId),
                        ].filter(Boolean))).map((code) => (
                          <option key={`to-${code}`} value={code}>
                            {code}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  <div className="grid grid-cols-2 gap-3">
                    <div>
                      <label htmlFor="transfer-qty" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                        Transfer Quantity
                      </label>
                      <input
                        id="transfer-qty"
                        type="number"
                        min={1}
                        value={transferQty}
                        onChange={(e) => setTransferQty(e.target.value === '' ? '' : parseInt(e.target.value, 10))}
                        className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                      />
                    </div>
                    <div>
                      <label htmlFor="transfer-ref" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                        Transfer Reference (Optional)
                      </label>
                      <input
                        id="transfer-ref"
                        type="text"
                        value={transferRefId}
                        onChange={(e) => setTransferRefId(e.target.value)}
                        placeholder="e.g. XFER-1001"
                        maxLength={100}
                        className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
                      />
                    </div>
                  </div>

                  <button
                    type="submit"
                    disabled={isTransferring || !fromLocationId || !toLocationId || fromLocationId === toLocationId || !transferQty || Number(transferQty) <= 0}
                    className="w-full py-2.5 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-bold text-xs transition-all disabled:opacity-50"
                  >
                    {isTransferring ? 'Transferring...' : 'Transfer Stock'}
                  </button>
                </form>
              )}
            </div>
          )}

          {/* TAB 3: HISTORY */}
          {activeTab === 'history' && (
            <div className="space-y-4">
              {isLoadingHistory ? (
                <div className="text-center py-8 text-slate-500 text-xs flex items-center justify-center gap-2">
                  <RefreshCw className="w-4 h-4 animate-spin text-sky-500" /> Loading transaction history...
                </div>
              ) : transactions && transactions.content.length > 0 ? (
                <div className="space-y-3">
                  <div className="divide-y divide-slate-200 dark:divide-slate-800/80 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 overflow-hidden">
                    {transactions.content.map((tx, idx) => (
                      <div key={tx.id || idx} className="p-3 flex items-center justify-between text-xs">
                        <div>
                          <div className="flex items-center gap-2">
                            <span className="font-bold text-slate-800 dark:text-slate-200">
                              {tx.quantityChange > 0 ? `+${tx.quantityChange}` : tx.quantityChange} units
                            </span>
                            <span className="px-2 py-0.5 rounded text-[10px] font-bold bg-slate-200 dark:bg-slate-800 text-slate-700 dark:text-slate-300 border border-slate-300 dark:border-slate-700">
                              {tx.transactionType}
                            </span>
                          </div>
                          <p className="text-[11px] text-slate-500 mt-0.5">Ref: {tx.referenceId || 'N/A'}</p>
                        </div>
                        {tx.timestamp && (
                          <span className="text-[10px] text-slate-500">
                            {new Date(tx.timestamp).toLocaleString()}
                          </span>
                        )}
                      </div>
                    ))}
                  </div>

                  {/* Pagination controls */}
                  <div className="flex items-center justify-between text-xs text-slate-600 dark:text-slate-400 pt-2">
                    <span>
                      Page <strong className="text-slate-800 dark:text-slate-200">{historyPage + 1}</strong> of{' '}
                      <strong className="text-slate-800 dark:text-slate-200">{transactions.totalPages}</strong>
                    </span>
                    <div className="flex items-center gap-2">
                      <button
                        onClick={() => setHistoryPage((p) => Math.max(0, p - 1))}
                        disabled={historyPage === 0}
                        className="p-1.5 rounded-lg bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-300 disabled:opacity-40"
                      >
                        <ChevronLeft className="w-4 h-4" />
                      </button>
                      <button
                        onClick={() => setHistoryPage((p) => p + 1)}
                        disabled={transactions.last}
                        className="p-1.5 rounded-lg bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-300 disabled:opacity-40"
                      >
                        <ChevronLeft className="w-4 h-4" />
                      </button>
                      <button
                        onClick={() => setHistoryPage((p) => p + 1)}
                        disabled={transactions.last}
                        className="p-1.5 rounded-lg bg-slate-800 border border-slate-700 text-slate-300 disabled:opacity-40"
                      >
                        <ChevronRight className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                </div>
              ) : (
                <div className="text-center py-8 text-slate-500 text-xs">
                  No transaction history recorded for this item yet.
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
