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

import React, { useState, useRef } from 'react';
import * as XLSX from 'xlsx';
import { Upload, Download, FileText, CheckCircle2, XCircle, RefreshCw } from 'lucide-react';
import { Modal } from './ui/Modal';
import { apiClient, normalizeError, createIdempotencyKey } from '../api/client';
import { useCan } from '../hooks/useCan';

export interface BulkImportResult {
  success: boolean;
  totalRecords: number;
  importedRecords: number;
  failedRecords: number;
  durationMs: number;
  message: string;
  errors: string[];
}

export interface CsvImportWizardProps {
  isOpen: boolean;
  onClose: () => void;
  onSuccess: () => void;
}

export const CsvImportWizard: React.FC<CsvImportWizardProps> = ({ isOpen, onClose, onSuccess }) => {
  const [step, setStep] = useState<1 | 2 | 3>(1);
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [previewRows, setPreviewRows] = useState<Record<string, unknown>[]>([]);
  const [totalRows, setTotalRows] = useState(0);
  const [headerError, setHeaderError] = useState<string | null>(null);

  const [isUploading, setIsUploading] = useState(false);
  const [importResult, setImportResult] = useState<BulkImportResult | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);

  const canImport = useCan('inventory:import');

  const handleFileSelect = (file: File) => {
    setSelectedFile(file);
    setHeaderError(null);
    setUploadError(null);

    const reader = new FileReader();
    reader.onload = (e) => {
      try {
        const buffer = e.target?.result;
        const workbook = XLSX.read(buffer, { type: 'array' });
        const sheetName = workbook.SheetNames[0];
        const sheet = workbook.Sheets[sheetName];
        const rows = XLSX.utils.sheet_to_json<Record<string, unknown>>(sheet, { defval: '' });

        if (rows.length === 0) {
          setHeaderError('File is empty or contains no readable data.');
          return;
        }

        const headers = Object.keys(rows[0]).map((h) => h.toLowerCase().trim());
        const hasSku = headers.some((h) => h === 'sku');

        if (!hasSku) {
          setHeaderError("CSV Header missing required 'sku' column.");
          return;
        }

        setPreviewRows(rows.slice(0, 20));
        setTotalRows(rows.length);
        setStep(2);
      } catch (err) {
        setHeaderError('Failed to parse file. Please ensure it is a valid CSV or Excel file.');
      }
    };
    reader.readAsArrayBuffer(file);
  };

  const importKeyRef = useRef<string>(createIdempotencyKey());

  const handleUpload = async () => {
    if (!selectedFile) return;
    setIsUploading(true);
    setUploadError(null);

    const formData = new FormData();
    formData.append('file', selectedFile);

    try {
      const response = await apiClient.post<BulkImportResult>('/api/v1/inventory/import/file', formData, {
        headers: {
          'Content-Type': 'multipart/form-data',
          'Idempotency-Key': importKeyRef.current,
        },
      });
      importKeyRef.current = createIdempotencyKey();
      setImportResult(response.data);
      setStep(3);
      onSuccess();
    } catch (err) {
      const normalized = normalizeError(err);
      setUploadError(normalized.message);
    } finally {
      setIsUploading(false);
    }
  };

  const handleDownloadErrors = () => {
    if (!importResult || !importResult.errors || importResult.errors.length === 0) return;
    const blob = new Blob([importResult.errors.join('\n')], { type: 'text/plain' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `import_errors_${Date.now()}.txt`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleReset = () => {
    setStep(1);
    setSelectedFile(null);
    setPreviewRows([]);
    setTotalRows(0);
    setHeaderError(null);
    setImportResult(null);
    setUploadError(null);
  };

  if (!isOpen) return null;

  if (!canImport) {
    return (
      <Modal isOpen={isOpen} onClose={onClose} title="CSV Bulk Import Wizard">
        <div className="p-4 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-300 text-xs font-semibold">
          Access Denied: You do not have permission to import inventory.
        </div>
      </Modal>
    );
  }

  return (
    <Modal isOpen={isOpen} onClose={onClose} title="CSV Bulk Import Wizard" maxWidth="max-w-2xl">
      <div className="space-y-6">
        {/* Delta Import Note */}
        <div className="p-3.5 rounded-xl bg-sky-500/10 border border-sky-500/30 text-sky-200 text-xs flex items-center gap-2">
          <FileText className="w-4 h-4 shrink-0 text-sky-400" />
          <span>
            <strong>Delta Import:</strong> Sets each SKU to the target quantity using an{' '}
            <code className="font-mono text-[11px]">IMPORT_ADJUSTMENT</code> ledger delta (unchanged rows write no ledger entry).
          </span>
        </div>

        {/* Wizard Steps Indicator */}
        <div className="flex items-center justify-between px-4 py-2 rounded-xl bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 text-xs font-semibold">
          <span className={step === 1 ? 'text-sky-600 dark:text-sky-400' : 'text-slate-600 dark:text-slate-500'}>1. Select File</span>
          <span className="text-slate-400 dark:text-slate-700">&rarr;</span>
          <span className={step === 2 ? 'text-sky-600 dark:text-sky-400' : 'text-slate-600 dark:text-slate-500'}>2. Preview &amp; Validate</span>
          <span className="text-slate-400 dark:text-slate-700">&rarr;</span>
          <span className={step === 3 ? 'text-sky-600 dark:text-sky-400' : 'text-slate-600 dark:text-slate-500'}>3. Results</span>
        </div>

        {/* STEP 1: SELECT FILE */}
        {step === 1 && (
          <div className="space-y-4">
            <div className="border-2 border-dashed border-slate-300 dark:border-slate-800 rounded-2xl p-8 text-center bg-slate-50 dark:bg-slate-950/50 hover:border-sky-500/50 transition-colors">
              <Upload className="w-10 h-10 text-sky-600 dark:text-sky-400 mx-auto mb-3" />
              <p className="text-xs text-slate-800 dark:text-slate-200 font-semibold mb-1">
                Drag and drop your CSV or Excel file here, or click to browse
              </p>
              <p className="text-[11px] text-slate-600 dark:text-slate-500 mb-4">Supported formats: .csv, .xlsx (Max 5MB)</p>

              <input
                type="file"
                accept=".csv, .xlsx, .xls"
                onChange={(e) => {
                  if (e.target.files && e.target.files[0]) {
                    handleFileSelect(e.target.files[0]);
                  }
                }}
                className="hidden"
                id="csv-file-input"
              />
              <label
                htmlFor="csv-file-input"
                className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-bold text-xs cursor-pointer transition-all shadow-md shadow-sky-500/20"
              >
                Choose File
              </label>
            </div>

            {headerError && (
              <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs font-semibold">
                {headerError}
              </div>
            )}

            <div className="flex items-center justify-between text-xs pt-2">
              <a
                href="/templates/inventory_import_template.csv"
                download
                className="text-sky-600 dark:text-sky-400 hover:text-sky-500 font-semibold flex items-center gap-1.5"
              >
                <Download className="w-3.5 h-3.5" /> Download CSV Template
              </a>
              <button onClick={onClose} className="px-4 py-1.5 rounded-xl bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold">
                Cancel
              </button>
            </div>
          </div>
        )}

        {/* STEP 2: PREVIEW */}
        {step === 2 && (
          <div className="space-y-4">
            <div className="flex items-center justify-between text-xs text-slate-700 dark:text-slate-300">
              <span>
                Selected File: <strong className="text-sky-600 dark:text-sky-400">{selectedFile?.name}</strong>
              </span>
              <span>
                Total Rows Parsed: <strong className="text-slate-900 dark:text-slate-100">{totalRows}</strong>
              </span>
            </div>

            {uploadError && (
              <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/30 text-rose-600 dark:text-rose-300 text-xs font-semibold">
                {uploadError}
              </div>
            )}

            <div className="rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 overflow-x-auto max-h-60">
              <table className="w-full text-left border-collapse text-xs">
                <thead>
                  <tr className="bg-slate-100 dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 text-[11px] font-bold">
                    {previewRows.length > 0 &&
                      Object.keys(previewRows[0]).map((key) => (
                        <th key={key} className="px-3 py-2 uppercase">
                          {key}
                        </th>
                      ))}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 dark:divide-slate-800/60 text-slate-700 dark:text-slate-300">
                  {previewRows.map((row, i) => (
                    <tr key={i} className="hover:bg-slate-100 dark:hover:bg-slate-900/50">
                      {Object.values(row).map((val, j) => (
                        <td key={j} className="px-3 py-2 font-mono text-[11px]">
                          {String(val)}
                        </td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <p className="text-[11px] text-slate-600 dark:text-slate-500 italic">Showing preview of first 20 rows.</p>

            <div className="flex items-center justify-end gap-3 pt-3 border-t border-slate-200 dark:border-slate-800">
              <button onClick={handleReset} className="px-4 py-2 rounded-xl bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold">
                Back
              </button>
              <button
                onClick={handleUpload}
                disabled={isUploading}
                className="px-5 py-2 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 hover:from-sky-400 hover:to-blue-500 text-white font-bold text-xs shadow-lg shadow-sky-500/20 disabled:opacity-50"
              >
                {isUploading ? 'Uploading...' : 'Confirm & Upload'}
              </button>
            </div>
          </div>
        )}

        {/* STEP 3: RESULTS */}
        {step === 3 && importResult && (
          <div className="space-y-4">
            <div
              className={`p-4 rounded-xl border flex items-start gap-3 ${
                importResult.success
                  ? 'bg-emerald-500/10 border-emerald-500/40 text-emerald-800 dark:text-emerald-200'
                  : 'bg-rose-500/10 border-rose-500/40 text-rose-800 dark:text-rose-200'
              }`}
            >
              {importResult.success ? (
                <CheckCircle2 className="w-5 h-5 text-emerald-600 dark:text-emerald-400 shrink-0 mt-0.5" />
              ) : (
                <XCircle className="w-5 h-5 text-rose-600 dark:text-rose-400 shrink-0 mt-0.5" />
              )}
              <div>
                <h4 className="font-bold text-sm mb-1">{importResult.message}</h4>
                <div className="grid grid-cols-3 gap-4 text-xs mt-2 font-semibold">
                  <div>Imported: <strong className="text-slate-900 dark:text-white">{importResult.importedRecords}</strong></div>
                  <div>Failed: <strong className="text-slate-900 dark:text-white">{importResult.failedRecords}</strong></div>
                  <div>Duration: <strong className="text-slate-900 dark:text-white">{importResult.durationMs} ms</strong></div>
                </div>
              </div>
            </div>

            {importResult.errors && importResult.errors.length > 0 && (
              <div className="space-y-2">
                <div className="flex items-center justify-between text-xs font-bold text-slate-700 dark:text-slate-300">
                  <span>Row-Level Errors ({importResult.errors.length})</span>
                  <button
                    onClick={handleDownloadErrors}
                    className="text-sky-600 dark:text-sky-400 hover:text-sky-500 text-[11px] font-semibold flex items-center gap-1"
                  >
                    <Download className="w-3.5 h-3.5" /> Download Error Log
                  </button>
                </div>
                <div className="p-3 rounded-xl bg-slate-50 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 font-mono text-[11px] text-rose-600 dark:text-rose-400 max-h-40 overflow-y-auto space-y-1">
                  {importResult.errors.map((err, idx) => (
                    <div key={idx}>{err}</div>
                  ))}
                </div>
              </div>
            )}

            <div className="flex items-center justify-end gap-3 pt-3 border-t border-slate-200 dark:border-slate-800">
              <button
                onClick={handleReset}
                className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-slate-200 hover:bg-slate-300 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-700 dark:text-slate-300 text-xs font-semibold"
              >
                <RefreshCw className="w-3.5 h-3.5" /> Import Another File
              </button>
              <button
                onClick={onClose}
                className="px-5 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 font-bold text-xs"
              >
                Done
              </button>
            </div>
          </div>
        )}
      </div>
    </Modal>
  );
};
