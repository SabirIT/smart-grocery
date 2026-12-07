export type RoleName = 'ROLE_ADMIN' | 'ROLE_STAFF';

export type ProductUnit =
  | 'PCS'
  | 'PACK'
  | 'BOTTLE'
  | 'BOX'
  | 'POUCH'
  | 'CAN'
  | 'JAR'
  | 'CARTON';

export type OcrStatus = 'EXTRACTED' | 'VERIFIED' | 'REJECTED' | 'FAILED';

export type PurchaseStatus = 'DRAFT' | 'CONFIRMED' | 'CANCELLED';

export type SaleStatus =
  | 'COMPLETED'
  | 'PARTIALLY_RETURNED'
  | 'RETURNED'
  | 'CANCELLED';

export type StockMovementType =
  | 'PURCHASE'
  | 'SALE'
  | 'RETURN_RESELLABLE'
  | 'RETURN_DAMAGED'
  | 'RETURN_EXPIRED'
  | 'DAMAGE'
  | 'EXPIRY_WRITE_OFF'
  | 'ADJUSTMENT';

export type StockAdjustmentType =
  | 'DAMAGE'
  | 'EXPIRY_WRITE_OFF'
  | 'STOCK_IN'
  | 'STOCK_OUT';

export type ReturnCondition = 'RESELLABLE' | 'DAMAGED' | 'EXPIRED';

export type ReturnStatus = 'COMPLETED' | 'CANCELLED';

export type PartyType = 'CUSTOMER' | 'SUPPLIER';

export type PaymentDirection = 'INBOUND' | 'OUTBOUND';

export type PaymentMethod = 'CASH' | 'UPI' | 'BANK_TRANSFER' | 'CREDIT_ADJUSTMENT';

export type ReportType =
  | 'SALES_SUMMARY'
  | 'PURCHASE_SUMMARY'
  | 'INVENTORY_VALUATION'
  | 'LOW_STOCK_ALERTS'
  | 'NEAR_EXPIRY_ALERTS'
  | 'EXPIRED_STOCK'
  | 'PROFIT_LOSS'
  | 'CUSTOMER_DUES'
  | 'SUPPLIER_PAYABLES';

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
  first: boolean;
  last: boolean;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  code: string;
  message: string;
  path: string;
  fieldErrors?: Record<string, string>;
}

export interface SystemHealthResponse {
  application: string;
  status: string;
  database: string;
  timestamp: string;
}

export interface SetupStatusResponse {
  adminSetupRequired: boolean;
}

export interface UserResponse {
  id: number;
  fullName: string;
  username: string;
  email: string;
  phone: string | null;
  active: boolean;
  roles: string[];
  createdAt: string;
}

export interface AuthResponse {
  user: UserResponse;
  message: string;
}

export interface CategoryResponse {
  id: number;
  name: string;
  description: string | null;
  defaultTaxRate: number;
  active: boolean;
  createdAt: string;
}

export interface ProductResponse {
  id: number;
  categoryId: number;
  categoryName: string;
  name: string;
  brand: string;
  barcode: string;
  description: string | null;
  unit: ProductUnit;
  taxRate: number | null;
  minStockThreshold: number;
  imagePath: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ProductBatchResponse {
  id: number;
  productId: number;
  productName: string;
  brand: string;
  barcode: string;
  lotNumber: string;
  manufacturingDate: string | null;
  expiryDate: string;
  mrp: number;
  sellingPrice: number;
  purchaseCost: number;
  receivedQuantity: number;
  availableQuantity: number;
  damagedQuantity: number;
  expiredQuantity: number;
  returnedQuantity: number;
  qrToken: string;
  active: boolean;
  expired: boolean;
  nearExpiry: boolean;
  createdAt: string;
}

export interface OcrRecordResponse {
  id: number;
  uploadedByUsername: string;
  imagePath: string;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  rawOcrText: string | null;
  extractedProductName: string | null;
  extractedBrand: string | null;
  extractedMfgDate: string | null;
  extractedExpiryDate: string | null;
  extractedMrp: number | null;
  extractedLotNumber: string | null;
  extractedBarcode: string | null;
  confidenceScore: number | null;
  status: OcrStatus;
  errorMessage: string | null;
  linkedProductId: number | null;
  linkedBatchId: number | null;
  createdAt: string;
  verifiedAt: string | null;
}

export interface SupplierResponse {
  id: number;
  name: string;
  contactNumber: string;
  email: string | null;
  address: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PurchaseItemResponse {
  id: number;
  productBatchId: number;
  productId: number;
  productName: string;
  productBarcode: string;
  lotNumber: string;
  expiryDate: string;
  mrp: number;
  sellingPrice: number;
  quantity: number;
  unitCost: number;
  lineTotal: number;
}

export interface PurchaseResponse {
  id: number;
  purchaseNumber: string;
  supplierId: number;
  supplierName: string;
  supplierInvoiceNo: string | null;
  purchaseDate: string;
  totalAmount: number;
  status: PurchaseStatus;
  notes: string | null;
  createdById: number;
  createdByUsername: string;
  createdAt: string;
  items: PurchaseItemResponse[];
}

export interface ProductStockSummaryResponse {
  productId: number;
  productName: string;
  brand: string;
  barcode: string;
  categoryId: number;
  categoryName: string;
  unit: ProductUnit;
  minStockThreshold: number;
  totalAvailableQuantity: number;
  expiredStockQuantity: number;
  activeBatchCount: number;
  lowStock: boolean;
  outOfStock: boolean;
  stockValuationAtCost: number;
}

export interface StockMovementResponse {
  id: number;
  batchId: number;
  productId: number;
  productName: string;
  productBarcode: string;
  lotNumber: string;
  movementType: StockMovementType;
  quantityDelta: number;
  balanceAfter: number;
  referenceType: string | null;
  referenceId: number | null;
  remarks: string | null;
  performedById: number | null;
  performedByUsername: string | null;
  createdAt: string;
}

export interface CustomerResponse {
  id: number;
  name: string;
  phone: string;
  address: string | null;
  registrationDate: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SaleItemResponse {
  id: number;
  productBatchId: number;
  productId: number;
  productName: string;
  productBarcode: string;
  lotNumber: string;
  expiryDate: string;
  quantity: number;
  unitMrp: number;
  unitSellingPrice: number;
  taxRateSnapshot: number;
  discountAmount: number;
  taxAmount: number;
  lineTotal: number;
}

export interface SaleResponse {
  id: number;
  invoiceNumber: string;
  idempotencyKey: string;
  customerId: number | null;
  customerName: string;
  customerPhone: string | null;
  cashierId: number;
  cashierUsername: string;
  subtotal: number;
  discountAmount: number;
  taxAmount: number;
  grandTotal: number;
  paidAmount: number;
  dueAmount: number;
  saleStatus: SaleStatus;
  saleDate: string;
  items: SaleItemResponse[];
}

export interface ReturnItemResponse {
  id: number;
  saleItemId: number;
  productBatchId: number;
  productId: number;
  productName: string;
  lotNumber: string;
  quantity: number;
  itemCondition: ReturnCondition;
  refundAmount: number;
}

export interface ProductReturnResponse {
  id: number;
  returnNumber: string;
  saleId: number;
  invoiceNumber: string;
  customerId: number | null;
  customerName: string;
  processedById: number;
  processedByUsername: string;
  totalRefundAmount: number;
  reason: string;
  status: ReturnStatus;
  returnDate: string;
  items: ReturnItemResponse[];
}

export interface PaymentAllocationResponse {
  id: number;
  saleId: number | null;
  invoiceNumber: string | null;
  purchaseId: number | null;
  purchaseNumber: string | null;
  allocatedAmount: number;
}

export interface PaymentResponse {
  id: number;
  partyType: PartyType;
  direction: PaymentDirection;
  customerId: number | null;
  customerName: string | null;
  supplierId: number | null;
  supplierName: string | null;
  amount: number;
  paymentMethod: PaymentMethod;
  transactionReference: string | null;
  notes: string | null;
  paymentDate: string;
  recordedById: number;
  recordedByUsername: string;
  allocations: PaymentAllocationResponse[];
}

export interface OpenSaleDueResponse {
  saleId: number;
  invoiceNumber: string;
  saleDate: string;
  grandTotal: number;
  returnedAmount: number;
  paidAmount: number;
  dueAmount: number;
}

export interface CustomerDueSummaryResponse {
  customerId: number;
  customerName: string;
  customerPhone: string;
  totalSalesAmount: number;
  totalReturnsAmount: number;
  netBilledAmount: number;
  totalPaidAmount: number;
  outstandingDue: number;
  openInvoices: OpenSaleDueResponse[];
}

export interface OpenPurchaseDueResponse {
  purchaseId: number;
  purchaseNumber: string;
  supplierInvoiceNo: string | null;
  purchaseDate: string;
  totalAmount: number;
  paidAmount: number;
  dueAmount: number;
}

export interface SupplierDueSummaryResponse {
  supplierId: number;
  supplierName: string;
  contactNumber: string;
  totalConfirmedPurchases: number;
  totalPaidAmount: number;
  outstandingPayable: number;
  openPurchases: OpenPurchaseDueResponse[];
}

export interface StoreSettingResponse {
  id: number;
  storeName: string;
  address: string | null;
  phone: string | null;
  gstin: string | null;
  nearExpiryDays: number;
  defaultTaxPercent: number;
  updatedAt: string;
}

export interface TopProductMetricResponse {
  productId: number;
  productName: string;
  barcode: string;
  quantitySold: number;
  revenueGenerated: number;
}

export interface DailyProfitPointResponse {
  date: string;
  salesCount: number;
  grossSales: number;
  returnsAmount: number;
  netRevenue: number;
  estimatedCogs: number;
  grossProfit: number;
}

export interface DashboardSummaryResponse {
  fromDate: string;
  toDate: string;
  totalSalesCount: number;
  totalSalesRevenue: number;
  totalTaxCollected: number;
  totalReturnsAmount: number;
  netRevenue: number;
  estimatedCogs: number | null;
  grossProfit: number | null;
  lowStockProductCount: number;
  nearExpiryBatchCount: number;
  expiredBatchCount: number;
  totalCustomerReceivables: number;
  totalSupplierPayables: number | null;
  topSellingProducts: TopProductMetricResponse[];
}

export interface ProfitReportResponse {
  fromDate: string;
  toDate: string;
  totalSalesCount: number;
  grossSales: number;
  totalDiscounts: number;
  totalTaxCollected: number;
  totalReturnsAmount: number;
  netRevenue: number;
  estimatedCogs: number;
  grossProfit: number;
  dailyBreakdown: DailyProfitPointResponse[];
}

export interface ReportTypeInfoResponse {
  type: ReportType;
  title: string;
  description: string;
  supportsDateRange: boolean;
  supportsDaysParam: boolean;
}
