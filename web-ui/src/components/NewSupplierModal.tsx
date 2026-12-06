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
import { Modal } from './ui/Modal';
import { createSupplier } from '../api/suppliers';
import { normalizeError } from '../api/client';

interface NewSupplierModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
}

export const NewSupplierModal: React.FC<NewSupplierModalProps> = ({ isOpen, onClose, onSuccess }) => {
  const [code, setCode] = useState('');
  const [name, setName] = useState('');
  const [contactEmail, setContactEmail] = useState('');
  const [leadTimeDays, setLeadTimeDays] = useState<number | ''>(5);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [generalError, setGeneralError] = useState<string | null>(null);

  useEffect(() => {
    if (isOpen) {
      setCode('');
      setName('');
      setContactEmail('');
      setLeadTimeDays(5);
      setFieldErrors({});
      setGeneralError(null);
    }
  }, [isOpen]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFieldErrors({});
    setGeneralError(null);

    const errors: Record<string, string> = {};
    if (!code.trim()) errors.code = 'Supplier code is mandatory';
    if (!name.trim()) errors.name = 'Supplier name is mandatory';
    if (leadTimeDays === '' || Number(leadTimeDays) < 1) {
      errors.leadTimeDays = 'Lead time days must be positive (>= 1)';
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setIsSubmitting(true);
    try {
      await createSupplier({
        code: code.trim(),
        name: name.trim(),
        contactEmail: contactEmail.trim(),
        leadTimeDays: Number(leadTimeDays),
      });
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
    <Modal isOpen={isOpen} onClose={onClose} title="Add New Supplier">
      <form onSubmit={handleSubmit} className="space-y-4">
        {generalError && (
          <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs font-medium">
            {generalError}
          </div>
        )}

        <div>
          <label htmlFor="supplier-code" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
            Supplier Code <span className="text-rose-500 dark:text-rose-400">*</span>
          </label>
          <input
            id="supplier-code"
            type="text"
            value={code}
            onChange={(e) => setCode(e.target.value)}
            placeholder="e.g. SUPP-GLOBAL-01"
            className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
              fieldErrors.code ? 'border-rose-500' : 'border-slate-200 dark:border-slate-800 focus:border-sky-500'
            }`}
          />
          {fieldErrors.code && <p className="mt-1 text-[11px] text-rose-500 dark:text-rose-400 font-medium">{fieldErrors.code}</p>}
        </div>

        <div>
          <label htmlFor="supplier-name" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
            Supplier Name <span className="text-rose-500 dark:text-rose-400">*</span>
          </label>
          <input
            id="supplier-name"
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Global Tech Logistics Inc."
            className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
              fieldErrors.name ? 'border-rose-500' : 'border-slate-200 dark:border-slate-800 focus:border-sky-500'
            }`}
          />
          {fieldErrors.name && <p className="mt-1 text-[11px] text-rose-500 dark:text-rose-400 font-medium">{fieldErrors.name}</p>}
        </div>

        <div className="grid grid-cols-2 gap-4">
          <div>
            <label htmlFor="supplier-email" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Contact Email
            </label>
            <input
              id="supplier-email"
              type="email"
              value={contactEmail}
              onChange={(e) => setContactEmail(e.target.value)}
              placeholder="orders@supplier.com"
              className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs text-slate-900 dark:text-slate-100 focus:outline-none focus:border-sky-500"
            />
          </div>

          <div>
            <label htmlFor="supplier-leadtime" className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
              Lead Time (Days) <span className="text-rose-500 dark:text-rose-400">*</span>
            </label>
            <input
              id="supplier-leadtime"
              type="number"
              min={1}
              value={leadTimeDays}
              onChange={(e) => setLeadTimeDays(e.target.value === '' ? '' : parseInt(e.target.value, 10))}
              className={`w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-950 border text-xs text-slate-900 dark:text-slate-100 focus:outline-none ${
                fieldErrors.leadTimeDays ? 'border-rose-500' : 'border-slate-200 dark:border-slate-800 focus:border-sky-500'
              }`}
            />
            {fieldErrors.leadTimeDays && (
              <p className="mt-1 text-[11px] text-rose-500 dark:text-rose-400 font-medium">{fieldErrors.leadTimeDays}</p>
            )}
          </div>
        </div>

        <div className="flex items-center justify-end gap-3 pt-4 border-t border-slate-200 dark:border-slate-800">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 rounded-xl bg-slate-100 hover:bg-slate-200 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={isSubmitting}
            className="px-5 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-indigo-600 hover:from-sky-400 hover:to-indigo-500 text-white text-xs font-bold shadow-lg shadow-sky-500/20 disabled:opacity-50"
          >
            {isSubmitting ? 'Saving...' : 'Create Supplier'}
          </button>
        </div>
      </form>
    </Modal>
  );
};
