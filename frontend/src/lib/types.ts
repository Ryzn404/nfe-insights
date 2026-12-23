export type ImportStatus = "QUEUED" | "RUNNING" | "COMPLETED" | "FAILED";

export type ImportJob = {
  id: string;
  status: ImportStatus;
  origin: "UPLOAD" | "SAMPLE";
  totalFiles: number;
  processedFiles: number;
  importedCount: number;
  duplicateCount: number;
  invalidCount: number;
  createdAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  failureMessage: string | null;
};

export type ImportOutcome = "IMPORTED" | "DUPLICATE" | "INVALID";

export type ImportFileResult = {
  index: number;
  fileName: string;
  outcome: ImportOutcome;
  message: string | null;
  accessKey: string | null;
  invoiceId: number | null;
};

export type TaxAmounts = {
  icmsCents: number;
  icmsStCents: number;
  ipiCents: number;
  pisCents: number;
  cofinsCents: number;
  approximateTaxesCents: number;
};

export type DashboardResponse = {
  /** Importação em andamento, se houver: até ela acabar, os números são parciais. */
  runningImportId: string | null;
  summary: {
    invoiceCount: number;
    supplierCount: number;
    totalCents: number;
    taxes: TaxAmounts;
    taxCents: number;
    taxBurdenBasisPoints: number;
  };
  monthly: { month: string; totalCents: number; invoiceCount: number }[];
  topSuppliers: { document: string; name: string; uf: string; totalCents: number; invoiceCount: number }[];
  topProducts: { description: string; ncm: string; totalCents: number; itemCount: number }[];
  topNcm: { ncm: string; sampleDescription: string; totalCents: number; itemCount: number }[];
  cfops: { cfop: string; description: string | null; totalCents: number; itemCount: number }[];
};

export type FilterOptions = {
  suppliers: { document: string; name: string }[];
  ufs: string[];
  minDate: string | null;
  maxDate: string | null;
};

export type InvoicePage = {
  /** Importação em andamento, se houver: até ela acabar, a lista está incompleta. */
  runningImportId: string | null;
  content: InvoiceSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type InvoiceSummary = {
  id: number;
  accessKey: string;
  number: number;
  series: number;
  issueDate: string;
  issuerDocument: string;
  issuerName: string;
  issuerUf: string;
  itemCount: number;
  totalCents: number;
};

export type InvoiceItem = {
  itemNumber: number;
  productCode: string;
  description: string;
  ncm: string;
  cfop: string;
  unit: string;
  /** Decimal em texto, ex.: "12.5000". */
  quantity: string;
  /** Decimal em texto, ex.: "3.1234567890". */
  unitPrice: string;
  totalCents: number;
  taxes: TaxAmounts;
};

export type InvoiceDetail = {
  id: number;
  accessKey: string;
  number: number;
  series: number;
  issuedAt: string;
  issueDate: string;
  issuerDocument: string;
  issuerName: string;
  issuerUf: string;
  recipientDocument: string | null;
  recipientName: string | null;
  recipientUf: string | null;
  totalCents: number;
  taxes: TaxAmounts;
  items: InvoiceItem[];
};
