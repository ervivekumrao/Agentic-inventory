# ADR 0015: Export Library Code-Splitting and ExcelJS Security Migration

## Status
Proposed (GATE - Awaiting Approval)

## Context
The Web UI package includes document export libraries (`xlsx@^0.18.5`, `docx@^9.2.0`, `html2pdf.js@^0.10.2`) directly in the main bundle, producing a 2.0 MB main JavaScript chunk warning during Vite builds. Furthermore, `xlsx` version 0.18.5 has unpatched security advisories on public registries and is no longer actively maintained by its original vendor on NPM.

## Proposed Changes

### 1. Code-Splitting via Dynamic `import()`
Refactor export functions in `AgenticWorkspace.tsx` to dynamically load export modules only when the user clicks the corresponding export button:
```typescript
const exportExcel = async (text: string) => {
  const XLSX = await import('xlsx');
  // ...
};
```
This reduces the initial bundle size from 2.0 MB down to < 400 KB.

### 2. Migration to `exceljs`
Migrate spreadsheet generation dependency from legacy `xlsx` to modern, actively maintained `exceljs` to eliminate security vulnerabilities and support styled cell formatting.

## Migration & Rollback Plan
- **Migration**: Update `package.json` replacing `xlsx` with `exceljs`. Refactor export handlers to use dynamic `import()`.
- **Rollback**: Revert `package.json` to `xlsx@^0.18.5` if spreadsheet formatting compatibility issues arise.
