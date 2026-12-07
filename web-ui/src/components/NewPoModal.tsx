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
import { Plus, Trash2 } from 'lucide-react';
import { Modal } from './ui/Modal';
import { Supplier } from '../api/types';
import { createPurchaseOrder } from '../api/purchaseOrders';
import { getSuppliers } from '../api/suppliers';
import { getInventory } from '../api/inventory';
import { normalizeError, createIdempotencyKey } from '../api/client';

export interface NewPoModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
}

interface LineItemState {
  sku: string;
  quantity: number | '';
  unitCost: number | '';
}

export const NewPoModal: React.FC<NewPoModalProps> = ({ isOpen, onClose, onSuccess }) => {
  const [orderNumber, setOrderNumber] = useState('');
  const [supplierCode, setSupplierCode] = useState('');
  const [suppliers, setSuppliers] = useState<Supplier[]>([]);
  const [availableSkus, setAvailableSkus] = useState<string[]>([]);
  const [lineItems, setLineItems] = useState<LineItemState[]>([
    { sku: '', quantity: 10, unitCost: 0 },
  ]);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [generalError, setGeneralError] = useState<string | null>(null);

  const poKeyRef = useRef<string>(createIdempotencyKey());

  useEffect(() => {
    if (isOpen) {
      setOrderNumber(`PO-${Date.now().toString().slice(-6)}`);
      setSupplierCode('');
      setLineItems([{ sku: '', quantity: 10, unitCost: 0 }]);
      setFieldErrors({});
      setGeneralError(null);
      poKeyRef.current = createIdempotencyKey();
      fetchSuppliersAndInventory();
    }
  }, [isOpen]);

  const fetchSuppliersAndInventory = async () => {
    try {
      const [supps, invRes] = await Promise.all([getSuppliers(), getInventory({ size: 200 })]);
      setSuppliers(supps);
      if (supps.length > 0) {
        setSupplierCode(supps[0].code);
      }
      if (invRes && invRes.content) {
        setAvailableSkus(invRes.content.map((i) => i.sku));
        if (invRes.content.length > 0) {
          setLineItems([{ sku: invRes.content[0].sku, quantity: 10, unitCost: 0 }]);
        }
      }
    } catch {
      // Fallback defaults
      setSuppliers([{ code: 'SUPP-DEFAULT', name: 'Default Supplier', contactEmail: '', leadTimeDays: 5 }]);
      setSupplierCode('SUPP-DEFAULT');
    }
  };

  const handleAddLineItem = () => {
    const defaultSku = availableSkus.length > 0 ? availableSkus[0] : '';
    setLineItems((prev) => [...prev, { sku: defaultSku, quantity: 10, unitCost: 0 }]);
  };

  const handleRemoveLineItem = (index: number) => {
    if (lineItems.length <= 1) return;
    setLineItems((prev) => prev.filter((_, i) => i !== index));
  };

  const handleLineItemChange = (index: number, field: keyof LineItemState, value: unknown) => {
    setLineItems((prev) => {
      const copy = [...prev];
      copy[index] = { ...copy[index], [field]: value };
      return copy;
    });
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFieldErrors({});
    setGeneralError(null);

    const errors: Record<string, string> = {};
    if (!orderNumber.trim()) errors.orderNumber = 'Order number is mandatory';
    if (!supplierCode.trim()) errors.supplierCode = 'Supplier is mandatory';

    if (lineItems.length === 0) {
      setGeneralError('At least one line item is required');
      return;
    }

    for (let i = 0; i < lineItems.length; i++) {
      const item = lineItems[i];
      if (!item.sku.trim()) {
        errors[`item_${i}_sku`] = `Line ${i + 1}: SKU is mandatory`;
      }
      if (item.quantity === '' || Number(item.quantity) <= 0) {
        errors[`item_${i}_qty`] = `Line ${i + 1}: Quantity must be > 0`;
      }
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setIsSubmitting(true);
    try {
      await createPurchaseOrder(
        {
          orderNumber: orderNumber.trim(),
          supplierCode: supplierCode.trim(),
          items: lineItems.map((item) => ({
            sku: item.sku.trim(),
            orderedQuantity: Number(item.quantity),
            unitCost: Number(item.unitCost) || 0,
          })),
        },
        poKeyRef.current
      );
      poKeyRef.current = createIdempotencyKey();
      onSuccess();
      onClose();
    } catch (err) {
      const normalized = normalizeError(err);
      if (normalized.fieldErrors) {
        setFieldErrors(normalized.fieldErrors);
      } else {
        setGeneralError(normalized.message);
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <Modal isOpen={isOpen} onClose={onClose} title="Create Purchase Order" maxWidth="max-w-2xl">
      <form onSubmit={handleSubmit} className="space-y-4">
        {generalError && (
          <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs font-medium">
            {generalError}
          </div>
        )}

        <div className="grid grid-cols-2 gap-4">
          <div>
            <label htmlFor="po-number" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Order Number <span className="text-rose-500">*</span>
            </label>
            <input
              id="po-number"
              type="text"
              value={orderNumber}
              onChange={(e) => setOrderNumber(e.target.value)}
              className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 font-mono focus:outline-none ${
                fieldErrors.orderNumber ? 'border-rose-500' : 'border-slate-300 dark:border-slate-800 focus:border-sky-500'
              }`}
            />
            {fieldErrors.orderNumber && (
              <p className="mt-1 text-[11px] text-rose-500 dark:text-rose-400 font-medium">{fieldErrors.orderNumber}</p>
            )}
          </div>

          <div>
            <label htmlFor="po-supplier" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Select Supplier <span className="text-rose-500">*</span>
            </label>
            <select
              id="po-supplier"
              value={supplierCode}
              onChange={(e) => setSupplierCode(e.target.value)}
              className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
                fieldErrors.supplierCode ? 'border-rose-500' : 'border-slate-300 dark:border-slate-800 focus:border-sky-500'
              }`}
            >
              {suppliers.map((s) => (
                <option key={s.code} value={s.code}>
                  {s.name || s.code} ({s.code})
                </option>
              ))}
            </select>
            {fieldErrors.supplierCode && (
              <p className="mt-1 text-[11px] text-rose-500 dark:text-rose-400 font-medium">{fieldErrors.supplierCode}</p>
            )}
          </div>
        </div>

        {/* Line Items Section */}
        <div className="space-y-3 pt-2">
          <div className="flex items-center justify-between">
            <h4 className="text-xs font-bold text-slate-800 dark:text-slate-200 uppercase tracking-wider">
              Purchase Order Line Items ({lineItems.length})
            </h4>
            <button
              type="button"
              onClick={handleAddLineItem}
              className="text-xs font-bold text-sky-600 dark:text-sky-400 hover:text-sky-500 flex items-center gap-1"
            >
              <Plus className="w-3.5 h-3.5" /> Add Line Item
            </button>
          </div>

          <div className="space-y-2 max-h-56 overflow-y-auto pr-1">
            {lineItems.map((item, index) => (
              <div key={index} className="p-3 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 flex items-center gap-3">
                <div className="flex-1">
                  <label className="block text-[10px] font-semibold text-slate-600 dark:text-slate-400 mb-1">SKU</label>
                  {availableSkus.length > 0 ? (
                    <select
                      value={item.sku}
                      onChange={(e) => handleLineItemChange(index, 'sku', e.target.value)}
                      className="w-full px-2.5 py-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
                    >
                      {availableSkus.map((skuOption) => (
                        <option key={skuOption} value={skuOption}>
                          {skuOption}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <input
                      type="text"
                      placeholder="SKU"
                      value={item.sku}
                      onChange={(e) => handleLineItemChange(index, 'sku', e.target.value)}
                      className="w-full px-2.5 py-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
                    />
                  )}
                  {fieldErrors[`item_${index}_sku`] && (
                    <p className="text-[10px] text-rose-500 dark:text-rose-400 mt-0.5">{fieldErrors[`item_${index}_sku`]}</p>
                  )}
                </div>

                <div className="w-28">
                  <label className="block text-[10px] font-semibold text-slate-600 dark:text-slate-400 mb-1">Quantity</label>
                  <input
                    type="number"
                    min={1}
                    value={item.quantity}
                    onChange={(e) =>
                      handleLineItemChange(
                        index,
                        'quantity',
                        e.target.value === '' ? '' : parseInt(e.target.value, 10)
                      )
                    }
                    className="w-full px-2.5 py-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
                  />
                  {fieldErrors[`item_${index}_qty`] && (
                    <p className="text-[10px] text-rose-500 dark:text-rose-400 mt-0.5">{fieldErrors[`item_${index}_qty`]}</p>
                  )}
                </div>

                <div className="w-28">
                  <label className="block text-[10px] font-semibold text-slate-600 dark:text-slate-400 mb-1">Unit Cost ($)</label>
                  <input
                    type="number"
                    min={0}
                    step="0.01"
                    value={item.unitCost}
                    onChange={(e) =>
                      handleLineItemChange(
                        index,
                        'unitCost',
                        e.target.value === '' ? '' : parseFloat(e.target.value)
                      )
                    }
                    className="w-full px-2.5 py-1.5 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-700 text-xs text-slate-900 dark:text-slate-100 focus:outline-none"
                  />
                </div>

                {lineItems.length > 1 && (
                  <button
                    type="button"
                    onClick={() => handleRemoveLineItem(index)}
                    aria-label={`Remove line ${index + 1}`}
                    className="p-1.5 rounded-lg text-slate-500 hover:text-rose-500 dark:hover:text-rose-400 hover:bg-slate-200 dark:hover:bg-slate-900 transition-colors mt-5"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                )}
              </div>
            ))}
          </div>
        </div>

        <div className="flex items-center justify-end gap-3 pt-4 border-t border-slate-200 dark:border-slate-800">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 rounded-xl bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={isSubmitting}
            className="px-5 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white text-xs font-bold shadow-lg shadow-sky-500/20 disabled:opacity-50"
          >
            {isSubmitting ? 'Submitting...' : 'Submit Purchase Order'}
          </button>
        </div>
      </form>
    </Modal>
  );
};
