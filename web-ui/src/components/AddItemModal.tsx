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
import { Modal } from './ui/Modal';
import { createInventoryItem } from '../api/inventory';
import { getLocations, createLocation } from '../api/locations';
import { LocationEntity } from '../api/types';
import { normalizeError, createIdempotencyKey } from '../api/client';
import { useCan } from '../hooks/useCan';
import { Plus } from 'lucide-react';

interface AddItemModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
}

const DEFAULT_LOCATIONS: LocationEntity[] = [
  { code: 'Warehouse-North', name: 'Warehouse North' },
  { code: 'Warehouse-South', name: 'Warehouse South' },
  { code: 'Central-Hub', name: 'Central Hub' },
];

export const AddItemModal: React.FC<AddItemModalProps> = ({ isOpen, onClose, onSuccess }) => {
  const [sku, setSku] = useState('');
  const [quantity, setQuantity] = useState<number | ''>(0);
  const [reorderThreshold, setReorderThreshold] = useState<number | ''>(10);
  const [warehouseLocation, setWarehouseLocation] = useState(DEFAULT_LOCATIONS[0].code);
  const [locations, setLocations] = useState<LocationEntity[]>(DEFAULT_LOCATIONS);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [generalError, setGeneralError] = useState<string | null>(null);

  const [showAddLocation, setShowAddLocation] = useState(false);
  const [newLocCode, setNewLocCode] = useState('');
  const [newLocName, setNewLocName] = useState('');
  const [isCreatingLoc, setIsCreatingLoc] = useState(false);

  const idempotencyKeyRef = useRef<string>(createIdempotencyKey());
  const canCreateLocation = useCan('inventory:import');

  useEffect(() => {
    if (isOpen) {
      setSku('');
      setQuantity(0);
      setReorderThreshold(10);
      setWarehouseLocation(DEFAULT_LOCATIONS[0].code);
      setFieldErrors({});
      setGeneralError(null);
      setShowAddLocation(false);
      idempotencyKeyRef.current = createIdempotencyKey();
      fetchLocations();
    }
  }, [isOpen]);

  const fetchLocations = async () => {
    try {
      const locs = await getLocations();
      const resolved = locs.length > 0 ? locs : DEFAULT_LOCATIONS;
      setLocations(resolved);
      setWarehouseLocation((prev) =>
        prev && resolved.some((l) => l.code === prev) ? prev : resolved[0].code
      );
    } catch {
      setLocations(DEFAULT_LOCATIONS);
      setWarehouseLocation((prev) =>
        prev && DEFAULT_LOCATIONS.some((l) => l.code === prev) ? prev : DEFAULT_LOCATIONS[0].code
      );
    }
  };

  const handleCreateLocation = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newLocCode.trim() || !newLocName.trim()) return;
    setIsCreatingLoc(true);
    try {
      const created = await createLocation({ code: newLocCode.trim(), name: newLocName.trim() });
      setLocations((prev) => [...prev, created]);
      setWarehouseLocation(created.code);
      setNewLocCode('');
      setNewLocName('');
      setShowAddLocation(false);
    } catch (err) {
      const normalized = normalizeError(err);
      setGeneralError(normalized.message);
    } finally {
      setIsCreatingLoc(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFieldErrors({});
    setGeneralError(null);

    const errors: Record<string, string> = {};
    if (!sku.trim()) errors.sku = 'SKU is mandatory';
    else if (sku.length > 100) errors.sku = 'SKU must not exceed 100 characters';

    if (quantity === '' || quantity < 0) errors.quantity = 'Quantity cannot be negative';
    if (reorderThreshold === '' || reorderThreshold < 0) errors.reorderThreshold = 'Reorder threshold cannot be negative';
    if (!warehouseLocation.trim()) errors.warehouseLocation = 'Warehouse location is mandatory';

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setIsSubmitting(true);
    try {
      await createInventoryItem(
        {
          sku: sku.trim(),
          quantity: Number(quantity),
          reorderThreshold: Number(reorderThreshold),
          warehouseLocation: warehouseLocation.trim(),
        },
        idempotencyKeyRef.current
      );
      idempotencyKeyRef.current = createIdempotencyKey();
      onSuccess();
      onClose();
    } catch (err) {
      const normalized = normalizeError(err);
      if (normalized.fieldErrors && Object.keys(normalized.fieldErrors).length > 0) {
        setFieldErrors(normalized.fieldErrors);
      } else {
        setGeneralError(normalized.message);
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <Modal isOpen={isOpen} onClose={onClose} title="Add New Inventory Item">
      <form onSubmit={handleSubmit} className="space-y-4">
        {generalError && (
          <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs font-medium">
            {generalError}
          </div>
        )}

        <div>
          <label htmlFor="sku-input" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
            SKU Code <span className="text-rose-500">*</span>
          </label>
          <input
            id="sku-input"
            type="text"
            value={sku}
            onChange={(e) => setSku(e.target.value)}
            placeholder="e.g. LAPTOP-PRO-15"
            maxLength={100}
            className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
              fieldErrors.sku ? 'border-rose-500 focus:border-rose-400' : 'border-slate-300 dark:border-slate-800 focus:border-sky-500'
            }`}
          />
          {fieldErrors.sku && <p className="mt-1 text-[11px] text-rose-500 font-medium">{fieldErrors.sku}</p>}
        </div>

        <div className="grid grid-cols-2 gap-4">
          <div>
            <label htmlFor="qty-input" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Initial Quantity <span className="text-rose-500">*</span>
            </label>
            <input
              id="qty-input"
              type="number"
              min={0}
              value={quantity}
              onChange={(e) => setQuantity(e.target.value === '' ? '' : parseInt(e.target.value, 10))}
              className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
                fieldErrors.quantity ? 'border-rose-500' : 'border-slate-300 dark:border-slate-800 focus:border-sky-500'
              }`}
            />
            {fieldErrors.quantity && <p className="mt-1 text-[11px] text-rose-500 font-medium">{fieldErrors.quantity}</p>}
          </div>

          <div>
            <label htmlFor="reorder-input" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Reorder Threshold <span className="text-rose-500">*</span>
            </label>
            <input
              id="reorder-input"
              type="number"
              min={0}
              value={reorderThreshold}
              onChange={(e) => setReorderThreshold(e.target.value === '' ? '' : parseInt(e.target.value, 10))}
              className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
                fieldErrors.reorderThreshold ? 'border-rose-500' : 'border-slate-300 dark:border-slate-800 focus:border-sky-500'
              }`}
            />
            {fieldErrors.reorderThreshold && (
              <p className="mt-1 text-[11px] text-rose-500 font-medium">{fieldErrors.reorderThreshold}</p>
            )}
          </div>
        </div>

        <div>
          <div className="flex items-center justify-between mb-1">
            <label htmlFor="location-select" className="block text-xs font-semibold text-slate-700 dark:text-slate-300">
              Warehouse Location <span className="text-rose-500">*</span>
            </label>
            {canCreateLocation && !showAddLocation && (
              <button
                type="button"
                onClick={() => setShowAddLocation(true)}
                className="text-[11px] text-sky-600 dark:text-sky-400 hover:underline font-semibold flex items-center gap-1"
              >
                <Plus className="w-3 h-3" /> Add Location
              </button>
            )}
          </div>

          {showAddLocation ? (
            <div className="p-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-300 dark:border-slate-800 space-y-2 mb-2">
              <input
                type="text"
                placeholder="Location Code (e.g. WH-EAST)"
                value={newLocCode}
                onChange={(e) => setNewLocCode(e.target.value)}
                className="w-full px-3 py-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
              />
              <input
                type="text"
                placeholder="Location Name"
                value={newLocName}
                onChange={(e) => setNewLocName(e.target.value)}
                className="w-full px-3 py-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
              />
              <div className="flex items-center justify-end gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => setShowAddLocation(false)}
                  className="px-2.5 py-1 text-xs text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  onClick={handleCreateLocation}
                  disabled={isCreatingLoc}
                  className="px-3 py-1 rounded-lg bg-sky-500 hover:bg-sky-400 text-white font-bold text-xs"
                >
                  Save Location
                </button>
              </div>
            </div>
          ) : (
            <select
              id="location-select"
              value={warehouseLocation}
              onChange={(e) => setWarehouseLocation(e.target.value)}
              className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
                fieldErrors.warehouseLocation ? 'border-rose-500' : 'border-slate-300 dark:border-slate-800 focus:border-sky-500'
              }`}
            >
              {locations.map((loc) => (
                <option key={loc.code} value={loc.code}>
                  {loc.name || loc.code} ({loc.code})
                </option>
              ))}
            </select>
          )}
          {fieldErrors.warehouseLocation && (
            <p className="mt-1 text-[11px] text-rose-500 font-medium">{fieldErrors.warehouseLocation}</p>
          )}
        </div>

        <div className="flex items-center justify-end gap-3 pt-4 border-t border-slate-200 dark:border-slate-800">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 rounded-xl bg-slate-200 dark:bg-slate-800 hover:bg-slate-300 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={isSubmitting}
            className="px-5 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white text-xs font-bold shadow-lg shadow-sky-500/20 disabled:opacity-50"
          >
            {isSubmitting ? 'Creating...' : 'Create Item'}
          </button>
        </div>
      </form>
    </Modal>
  );
};
