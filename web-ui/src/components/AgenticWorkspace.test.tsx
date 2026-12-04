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

import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import React from 'react';
import { AgenticWorkspace } from './AgenticWorkspace';
import { apiClient } from '../api/client';
import * as XLSX from 'xlsx';
import html2pdf from 'html2pdf.js';

vi.mock('../api/client', () => ({
  apiClient: {
    get: vi.fn(),
    post: vi.fn(),
  },
}));

vi.mock('xlsx', () => ({
  utils: {
    table_to_book: vi.fn(() => ({ SheetNames: ['Sheet1'], Sheets: {} })),
  },
  writeFile: vi.fn(),
}));

vi.mock('docx', () => ({
  Document: class MockDocument {},
  Paragraph: class MockParagraph {},
  TextRun: class MockTextRun {},
  Packer: {
    toBlob: vi.fn().mockResolvedValue(new Blob(['docx-content'])),
  },
}));

const mockSave = vi.fn();
const mockFrom = vi.fn(() => ({ save: mockSave }));
vi.mock('html2pdf.js', () => ({
  default: vi.fn(() => ({ from: mockFrom })),
}));

describe('AgenticWorkspace', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('submits a query, renders sanitized markdown table, metadata, and handles feedback/exports', async () => {
    vi.mocked(apiClient.post).mockImplementation((url: string) => {
      if (url === '/api/v1/ai/query') {
        return Promise.resolve({
          data: {
            answer: '| SKU | Qty |\n| --- | --- |\n| LAPTOP-1 | 5 |<script>alert(1)</script>',
            riskLevel: 'HIGH',
            recommendations: ['Reorder LAPTOP-1 immediately'],
            dataScope: { scope: 'LOW_STOCK', rowCount: 1 },
            toolCalls: [{ name: 'get_low_stock', arguments: { threshold: 10 } }],
            unverified: true,
          },
        });
      }
      return Promise.resolve({ data: { status: 'ok' } });
    });

    render(<AgenticWorkspace />);

    expect(screen.getByText(/Agentic AI Inventory Operations Manager/i)).toBeInTheDocument();

    const input = screen.getByPlaceholderText(/Ask the Agentic AI Assistant/i);
    fireEvent.change(input, { target: { value: 'Check low stock items' } });
    fireEvent.submit(input.closest('form')!);

    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/api/v1/ai/query', {
        query: 'Check low stock items',
      });
      expect(screen.getByText(/DATA SCOPE: LOW_STOCK \(1 records\)/i)).toBeInTheDocument();
      expect(screen.getByText(/RISK: HIGH/i)).toBeInTheDocument();
      expect(screen.getByText(/UNVERIFIED NUMERICAL CLAIMS/i)).toBeInTheDocument();
      expect(screen.getByText(/Executed MCP Tools \(1\)/i)).toBeInTheDocument();
      expect(screen.getByText('get_low_stock')).toBeInTheDocument();
      expect(screen.getByText('Reorder LAPTOP-1 immediately')).toBeInTheDocument();
      expect(screen.getByText('LAPTOP-1')).toBeInTheDocument();
    });

    expect(document.querySelector('script')).toBeNull();

    // Test Excel, Word, PDF export actions
    fireEvent.click(screen.getByRole('button', { name: /Excel/i }));
    expect(XLSX.utils.table_to_book).toHaveBeenCalledTimes(1);
    expect(XLSX.writeFile).toHaveBeenCalledWith(expect.anything(), 'Inventory_AI_Report.xlsx');

    fireEvent.click(screen.getByRole('button', { name: /PDF/i }));
    expect(html2pdf).toHaveBeenCalledTimes(1);
    expect(mockFrom).toHaveBeenCalledTimes(1);
    expect(mockSave).toHaveBeenCalledWith('Inventory_AI_Report.pdf');

    fireEvent.click(screen.getByRole('button', { name: /Word/i }));

    // Test feedback button
    fireEvent.click(screen.getByRole('button', { name: /^Helpful$/i }));
    await waitFor(() => {
      expect(apiClient.post).toHaveBeenCalledWith('/api/v1/ai/feedback', {
        originalQuery: 'Check low stock items',
        rating: 'THUMBS_UP',
        correctedIntent: 'CUSTOM_SORT_FILTER',
      });
      expect(screen.getByText('Feedback Received')).toBeInTheDocument();
    });
  });

  it('handles quick prompt click and API error fallback', async () => {
    vi.mocked(apiClient.post).mockRejectedValueOnce({
      response: { data: { message: 'LLM gateway timeout' } },
    });

    render(<AgenticWorkspace />);

    fireEvent.click(screen.getByRole('button', { name: /Which items are low in stock\?/i }));

    await waitFor(() => {
      expect(screen.getByText(/LLM gateway timeout/i)).toBeInTheDocument();
    });
  });
});
