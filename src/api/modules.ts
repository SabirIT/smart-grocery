import { apiClient, downloadPdfFile, fetchBlobUrl } from './client';
import type {
  AuthResponse,
  CategoryResponse,
  CustomerDueSummaryResponse,
  CustomerResponse,
  DashboardSummaryResponse,
  OcrRecordResponse,
  OcrStatus,
  PageResponse,
  PartyType,
  PaymentDirection,
  PaymentMethod,
  PaymentResponse,
  ProductBatchResponse,
  ProductResponse,
  ProductReturnResponse,
  ProductStockSummaryResponse,
  ProductUnit,
  ProfitReportResponse,
  PurchaseResponse,
  PurchaseStatus,
  ReportType,
  ReportTypeInfoResponse,
  ReturnCondition,
  ReturnStatus,
  RoleName,
  SaleResponse,
  SaleStatus,
  SetupStatusResponse,
  StockAdjustmentType,
  StockMovementResponse,
  StockMovementType,
  StoreSettingResponse,
  SupplierDueSummaryResponse,
  SupplierResponse,
  UserResponse,
} from '../types/api';

export const authApi = {
  getSetupStatus: async () => {
    const { data } = await apiClient.get<SetupStatusResponse>('/auth/setup-status');
    return data;
  },
  setupAdmin: async (payload: {
    fullName: string;
    username: string;
    email: string;
    phone?: string;
    password: string;
  }) => {
    const { data } = await apiClient.post<AuthResponse>('/auth/setup-admin', payload);
    return data;
  },
  login: async (payload: { username: string; password: string }) => {
    const { data } = await apiClient.post<AuthResponse>('/auth/login', payload);
    return data;
  },
  logout: async () => {
    await apiClient.post('/auth/logout');
  },
  me: async () => {
    const { data } = await apiClient.get<UserResponse>('/auth/me');
    return data;
  },
};

export const usersApi = {
  list: async (params?: { search?: string; page?: number; size?: number }) => {
    const { data } = await apiClient.get<PageResponse<UserResponse>>('/users', { params });
    return data;
  },
  create: async (payload: {
    fullName: string;
    username: string;
    email: string;
    phone?: string;
    password: string;
    role: RoleName;
  }) => {
    const { data } = await apiClient.post<UserResponse>('/users', payload);
    return data;
  },
  updateStatus: async (id: number, active: boolean) => {
    const { data } = await apiClient.patch<UserResponse>(`/users/${id}/status`, { active });
    return data;
  },
};

export const catalogApi = {
  listCategories: async (params?: {
    search?: string;
    active?: boolean;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<CategoryResponse>>('/categories', { params });
    return data;
  },
  createCategory: async (payload: {
    name: string;
    description?: string;
    defaultTaxRate: number;
  }) => {
    const { data } = await apiClient.post<CategoryResponse>('/categories', payload);
    return data;
  },
  updateCategory: async (
    id: number,
    payload: { name: string; description?: string; defaultTaxRate: number }
  ) => {
    const { data } = await apiClient.put<CategoryResponse>(`/categories/${id}`, payload);
    return data;
  },
  updateCategoryStatus: async (id: number, active: boolean) => {
    const { data } = await apiClient.patch<CategoryResponse>(`/categories/${id}/status`, { active });
    return data;
  },
  listProducts: async (params?: {
    search?: string;
    categoryId?: number;
    active?: boolean;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<ProductResponse>>('/products', { params });
    return data;
  },
  getProductByBarcode: async (barcode: string) => {
    const { data } = await apiClient.get<ProductResponse>(
      `/products/barcode/${encodeURIComponent(barcode)}`
    );
    return data;
  },
  createProduct: async (payload: {
    categoryId: number;
    name: string;
    brand: string;
    barcode: string;
    description?: string;
    unit: ProductUnit;
    taxRate?: number | null;
    minStockThreshold?: number;
  }) => {
    const { data } = await apiClient.post<ProductResponse>('/products', payload);
    return data;
  },
  updateProduct: async (
    id: number,
    payload: {
      categoryId: number;
      name: string;
      brand: string;
      barcode: string;
      description?: string;
      unit: ProductUnit;
      taxRate?: number | null;
      minStockThreshold?: number;
    }
  ) => {
    const { data } = await apiClient.put<ProductResponse>(`/products/${id}`, payload);
    return data;
  },
  updateProductStatus: async (id: number, active: boolean) => {
    const { data } = await apiClient.patch<ProductResponse>(`/products/${id}/status`, { active });
    return data;
  },
};

export const ocrApi = {
  extract: async (file: File) => {
    const formData = new FormData();
    formData.append('file', file);
    const { data } = await apiClient.post<OcrRecordResponse>('/ocr/extract', formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
      timeout: 45000,
    });
    return data;
  },
  verify: async (
    id: number,
    payload: {
      existingProductId?: number | null;
      categoryId?: number | null;
      productName?: string;
      brand?: string;
      barcode?: string;
      description?: string;
      unit?: ProductUnit;
      taxRate?: number | null;
      minStockThreshold?: number;
      lotNumber: string;
      manufacturingDate?: string | null;
      expiryDate: string;
      mrp: number;
      sellingPrice?: number | null;
      purchaseCost: number;
      receivedQuantity: number;
      remarks?: string;
    }
  ) => {
    const { data } = await apiClient.post<OcrRecordResponse>(`/ocr/${id}/verify`, payload);
    return data;
  },
  reject: async (id: number, reason?: string) => {
    const { data } = await apiClient.patch<OcrRecordResponse>(`/ocr/${id}/reject`, null, {
      params: reason ? { reason } : undefined,
    });
    return data;
  },
  list: async (params?: { status?: OcrStatus; page?: number; size?: number }) => {
    const { data } = await apiClient.get<PageResponse<OcrRecordResponse>>('/ocr', { params });
    return data;
  },
};

export const inventoryApi = {
  getSummary: async (params?: {
    search?: string;
    categoryId?: number;
    activeOnly?: boolean;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<ProductStockSummaryResponse>>(
      '/inventory/summary',
      { params }
    );
    return data;
  },
  getLowStockAlerts: async () => {
    const { data } = await apiClient.get<ProductStockSummaryResponse[]>(
      '/inventory/alerts/low-stock'
    );
    return data;
  },
  getNearExpiryAlerts: async (days?: number) => {
    const { data } = await apiClient.get<ProductBatchResponse[]>(
      '/inventory/alerts/near-expiry',
      { params: days ? { days } : undefined }
    );
    return data;
  },
  getExpiredAlerts: async () => {
    const { data } = await apiClient.get<ProductBatchResponse[]>('/inventory/alerts/expired');
    return data;
  },
  listBatches: async (params?: {
    productId?: number;
    expiringDays?: number;
    active?: boolean;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<ProductBatchResponse>>('/batches', {
      params,
    });
    return data;
  },
  createBatch: async (payload: {
    productId: number;
    lotNumber: string;
    manufacturingDate?: string | null;
    expiryDate: string;
    mrp: number;
    sellingPrice?: number | null;
    purchaseCost: number;
    receivedQuantity: number;
    remarks?: string;
  }) => {
    const { data } = await apiClient.post<ProductBatchResponse>('/batches', payload);
    return data;
  },
  getBatchByQr: async (qrToken: string) => {
    const { data } = await apiClient.get<ProductBatchResponse>(
      `/batches/qr/${encodeURIComponent(qrToken)}`
    );
    return data;
  },
  getFefoBatches: async (productId: number) => {
    const { data } = await apiClient.get<ProductBatchResponse[]>(
      `/batches/product/${productId}/fefo`
    );
    return data;
  },
  updateBatchStatus: async (id: number, active: boolean) => {
    const { data } = await apiClient.patch<ProductBatchResponse>(`/batches/${id}/status`, {
      active,
    });
    return data;
  },
  regenerateQr: async (id: number) => {
    const { data } = await apiClient.post<ProductBatchResponse>(`/batches/${id}/qr-regenerate`);
    return data;
  },
  getBatchQrImageUrl: (id: number, size = 240) =>
    fetchBlobUrl(`/batches/${id}/qr-image`, { size }),
  downloadBatchQrLabel: (id: number) =>
    downloadPdfFile(`/batches/${id}/qr-label`, `batch-${id}-qr-label.pdf`),
  adjustStock: async (payload: {
    batchId: number;
    adjustmentType: StockAdjustmentType;
    quantity: number;
    remarks: string;
  }) => {
    const { data } = await apiClient.post<StockMovementResponse>(
      '/inventory/adjustments',
      payload
    );
    return data;
  },
  listMovements: async (params?: {
    batchId?: number;
    productId?: number;
    movementType?: StockMovementType;
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<StockMovementResponse>>(
      '/inventory/movements',
      { params }
    );
    return data;
  },
};

export const suppliersApi = {
  list: async (params?: { search?: string; active?: boolean; page?: number; size?: number }) => {
    const { data } = await apiClient.get<PageResponse<SupplierResponse>>('/suppliers', { params });
    return data;
  },
  create: async (payload: {
    name: string;
    contactNumber: string;
    email?: string;
    address?: string;
  }) => {
    const { data } = await apiClient.post<SupplierResponse>('/suppliers', payload);
    return data;
  },
  update: async (
    id: number,
    payload: { name: string; contactNumber: string; email?: string; address?: string }
  ) => {
    const { data } = await apiClient.put<SupplierResponse>(`/suppliers/${id}`, payload);
    return data;
  },
  updateStatus: async (id: number, active: boolean) => {
    const { data } = await apiClient.patch<SupplierResponse>(`/suppliers/${id}/status`, { active });
    return data;
  },
};

export const purchasesApi = {
  list: async (params?: {
    supplierId?: number;
    status?: PurchaseStatus;
    fromDate?: string;
    toDate?: string;
    search?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<PurchaseResponse>>('/purchases', { params });
    return data;
  },
  create: async (payload: {
    supplierId: number;
    supplierInvoiceNo?: string;
    purchaseDate: string;
    notes?: string;
    confirmImmediately: boolean;
    items: Array<{
      existingBatchId?: number;
      productId?: number;
      lotNumber?: string;
      manufacturingDate?: string | null;
      expiryDate?: string;
      mrp?: number;
      sellingPrice?: number;
      quantity: number;
      unitCost: number;
    }>;
  }) => {
    const { data } = await apiClient.post<PurchaseResponse>('/purchases', payload);
    return data;
  },
  confirm: async (id: number) => {
    const { data } = await apiClient.post<PurchaseResponse>(`/purchases/${id}/confirm`);
    return data;
  },
  cancel: async (id: number) => {
    const { data } = await apiClient.post<PurchaseResponse>(`/purchases/${id}/cancel`);
    return data;
  },
};

export const customersApi = {
  list: async (params?: { search?: string; active?: boolean; page?: number; size?: number }) => {
    const { data } = await apiClient.get<PageResponse<CustomerResponse>>('/customers', { params });
    return data;
  },
  getByPhone: async (phone: string) => {
    const { data } = await apiClient.get<CustomerResponse>(
      `/customers/phone/${encodeURIComponent(phone)}`
    );
    return data;
  },
  create: async (payload: {
    name: string;
    phone: string;
    address?: string;
    registrationDate?: string;
  }) => {
    const { data } = await apiClient.post<CustomerResponse>('/customers', payload);
    return data;
  },
  update: async (
    id: number,
    payload: { name: string; phone: string; address?: string; registrationDate?: string }
  ) => {
    const { data } = await apiClient.put<CustomerResponse>(`/customers/${id}`, payload);
    return data;
  },
  updateStatus: async (id: number, active: boolean) => {
    const { data } = await apiClient.patch<CustomerResponse>(`/customers/${id}/status`, { active });
    return data;
  },
};

export const salesApi = {
  list: async (params?: {
    customerId?: number;
    cashierId?: number;
    status?: SaleStatus;
    fromDate?: string;
    toDate?: string;
    search?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<SaleResponse>>('/sales', { params });
    return data;
  },
  getById: async (id: number) => {
    const { data } = await apiClient.get<SaleResponse>(`/sales/${id}`);
    return data;
  },
  getByInvoiceNumber: async (invoiceNumber: string) => {
    const { data } = await apiClient.get<SaleResponse>(
      `/sales/invoice/${encodeURIComponent(invoiceNumber)}`
    );
    return data;
  },
  create: async (payload: {
    idempotencyKey: string;
    customerId?: number | null;
    discountAmount?: number;
    paidAmount?: number;
    paymentMethod?: PaymentMethod;
    paymentReference?: string;
    items: Array<{
      productId?: number;
      barcode?: string;
      qrToken?: string;
      batchId?: number;
      quantity: number;
      discountAmount?: number;
    }>;
  }) => {
    const { data } = await apiClient.post<SaleResponse>('/sales', payload);
    return data;
  },
  downloadReceiptPdf: (id: number, invoiceNumber: string) =>
    downloadPdfFile(`/sales/${id}/receipt`, `${invoiceNumber}.pdf`),
};

export const returnsApi = {
  list: async (params?: {
    saleId?: number;
    customerId?: number;
    status?: ReturnStatus;
    fromDate?: string;
    toDate?: string;
    search?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<ProductReturnResponse>>('/returns', {
      params,
    });
    return data;
  },
  create: async (payload: {
    saleId: number;
    reason: string;
    issueCashRefund: boolean;
    refundMethod?: PaymentMethod;
    refundReference?: string;
    items: Array<{
      saleItemId: number;
      quantity: number;
      condition: ReturnCondition;
    }>;
  }) => {
    const { data } = await apiClient.post<ProductReturnResponse>('/returns', payload);
    return data;
  },
};

export const paymentsApi = {
  listCustomersWithDues: async () => {
    const { data } = await apiClient.get<CustomerDueSummaryResponse[]>(
      '/payments/customers/dues'
    );
    return data;
  },
  getCustomerDueSummary: async (customerId: number) => {
    const { data } = await apiClient.get<CustomerDueSummaryResponse>(
      `/payments/customers/${customerId}/dues`
    );
    return data;
  },
  getCustomerHistory: async (customerId: number) => {
    const { data } = await apiClient.get<PaymentResponse[]>(
      `/payments/customers/${customerId}/history`
    );
    return data;
  },
  recordCustomerPayment: async (payload: {
    customerId: number;
    amount: number;
    paymentMethod: PaymentMethod;
    transactionReference?: string;
    notes?: string;
    allocations?: Array<{ targetId: number; amount: number }>;
  }) => {
    const { data } = await apiClient.post<PaymentResponse>('/payments/customer', payload);
    return data;
  },
  listSuppliersWithDues: async () => {
    const { data } = await apiClient.get<SupplierDueSummaryResponse[]>(
      '/payments/suppliers/dues'
    );
    return data;
  },
  getSupplierDueSummary: async (supplierId: number) => {
    const { data } = await apiClient.get<SupplierDueSummaryResponse>(
      `/payments/suppliers/${supplierId}/dues`
    );
    return data;
  },
  recordSupplierPayment: async (payload: {
    supplierId: number;
    amount: number;
    paymentMethod: PaymentMethod;
    transactionReference?: string;
    notes?: string;
    allocations?: Array<{ targetId: number; amount: number }>;
  }) => {
    const { data } = await apiClient.post<PaymentResponse>('/payments/supplier', payload);
    return data;
  },
  listAll: async (params?: {
    partyType?: PartyType;
    direction?: PaymentDirection;
    customerId?: number;
    supplierId?: number;
    paymentMethod?: PaymentMethod;
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
  }) => {
    const { data } = await apiClient.get<PageResponse<PaymentResponse>>('/payments', { params });
    return data;
  },
};

export const dashboardApi = {
  getSummary: async (params?: { fromDate?: string; toDate?: string }) => {
    const { data } = await apiClient.get<DashboardSummaryResponse>('/dashboard/summary', {
      params,
    });
    return data;
  },
  getProfitReport: async (params?: { fromDate?: string; toDate?: string }) => {
    const { data } = await apiClient.get<ProfitReportResponse>('/dashboard/profit', { params });
    return data;
  },
};

export const reportsApi = {
  listTypes: async () => {
    const { data } = await apiClient.get<ReportTypeInfoResponse[]>('/reports/types');
    return data;
  },
  downloadPdf: (
    reportType: ReportType,
    params?: { fromDate?: string; toDate?: string; days?: number }
  ) =>
    downloadPdfFile(
      `/reports/${reportType}/pdf`,
      `${reportType.toLowerCase()}.pdf`,
      params
    ),
};

export const settingsApi = {
  get: async () => {
    const { data } = await apiClient.get<StoreSettingResponse>('/settings');
    return data;
  },
  update: async (payload: {
    storeName: string;
    address?: string;
    phone?: string;
    gstin?: string;
    nearExpiryDays: number;
    defaultTaxPercent: number;
  }) => {
    const { data } = await apiClient.put<StoreSettingResponse>('/settings', payload);
    return data;
  },
};
