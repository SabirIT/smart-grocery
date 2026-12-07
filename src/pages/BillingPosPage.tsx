import { useEffect, useState, type FormEvent } from 'react';
import { ScanBarcode, Trash2, Printer, UserPlus, CheckCircle2 } from 'lucide-react';
import { catalogApi, customersApi, inventoryApi, salesApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type {
  CustomerResponse,
  PaymentMethod,
  ProductBatchResponse,
  ProductResponse,
  SaleResponse,
} from '../types/api';
import { formatCurrency, formatDate, generateUuidV4 } from '../utils/format';
import { AlertBanner, Modal, PageHeader } from '../components/UiPrimitives';

interface CartLine {
  key: string;
  product: ProductResponse;
  batchId?: number;
  qrToken?: string;
  lotLabel: string;
  unitPrice: number;
  availableMax: number;
  taxRate: number;
  quantity: number;
  itemDiscount: number;
}

export default function BillingPosPage() {
  const [scanInput, setScanInput] = useState('');
  const [catalogSearch, setCatalogSearch] = useState('');
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [cart, setCart] = useState<CartLine[]>([]);

  // Customer selection
  const [customerPhone, setCustomerPhone] = useState('');
  const [selectedCustomer, setSelectedCustomer] = useState<CustomerResponse | null>(null);
  const [quickCustOpen, setQuickCustOpen] = useState(false);
  const [quickCustForm, setQuickCustForm] = useState({ name: '', phone: '', address: '' });

  // Checkout controls
  const [invoiceDiscount, setInvoiceDiscount] = useState('0');
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('CASH');
  const [paymentReference, setPaymentReference] = useState('');
  const [payFull, setPayFull] = useState(true);
  const [paidAmountInput, setPaidAmountInput] = useState('');
  const [idempotencyKey, setIdempotencyKey] = useState(() => generateUuidV4());

  const [completedSale, setCompletedSale] = useState<SaleResponse | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    catalogApi
      .listProducts({ active: true, search: catalogSearch.trim() || undefined, size: 12 })
      .then((res) => setProducts(res.content))
      .catch(() => {});
  }, [catalogSearch]);

  async function addProductByFefo(product: ProductResponse) {
    setError(null);
    try {
      const fefoBatches = await inventoryApi.getFefoBatches(product.id);
      if (fefoBatches.length === 0) {
        setError(`No sellable non-expired stock available for ${product.name}.`);
        return;
      }
      const firstBatch = fefoBatches[0];
      const totalAvail = fefoBatches.reduce((sum, b) => sum + b.availableQuantity, 0);
      const effectiveTax = product.taxRate ?? 0;

      setCart((prev) => {
        const idx = prev.findIndex((item) => item.product.id === product.id && !item.batchId);
        if (idx >= 0) {
          const existing = prev[idx];
          if (existing.quantity + 1 > existing.availableMax) {
            setError(`Only ${existing.availableMax} units available for ${product.name}.`);
            return prev;
          }
          return prev.map((it, i) =>
            i === idx ? { ...it, quantity: it.quantity + 1 } : it
          );
        }
        return [
          ...prev,
          {
            key: `prod-${product.id}`,
            product,
            lotLabel: `FEFO · Next: ${firstBatch.lotNumber} (Exp ${formatDate(firstBatch.expiryDate)})`,
            unitPrice: firstBatch.sellingPrice,
            availableMax: totalAvail,
            taxRate: effectiveTax,
            quantity: 1,
            itemDiscount: 0,
          },
        ];
      });
    } catch (err) {
      setError(getApiErrorMessage(err, `Failed to look up FEFO stock for ${product.name}.`));
    }
  }

  async function addSpecificBatch(batch: ProductBatchResponse) {
    setError(null);
    try {
      const product = await catalogApi.getProductByBarcode(batch.barcode);
      if (batch.expired || batch.availableQuantity <= 0 || !batch.active) {
        setError(`Batch ${batch.lotNumber} is unavailable or expired.`);
        return;
      }
      setCart((prev) => {
        const idx = prev.findIndex((item) => item.batchId === batch.id);
        if (idx >= 0) {
          const existing = prev[idx];
          if (existing.quantity + 1 > batch.availableQuantity) {
            setError(`Only ${batch.availableQuantity} units available in batch ${batch.lotNumber}.`);
            return prev;
          }
          return prev.map((it, i) =>
            i === idx ? { ...it, quantity: it.quantity + 1 } : it
          );
        }
        return [
          ...prev,
          {
            key: `batch-${batch.id}`,
            product,
            batchId: batch.id,
            qrToken: batch.qrToken,
            lotLabel: `QR Batch ${batch.lotNumber} (Exp ${formatDate(batch.expiryDate)})`,
            unitPrice: batch.sellingPrice,
            availableMax: batch.availableQuantity,
            taxRate: product.taxRate ?? 0,
            quantity: 1,
            itemDiscount: 0,
          },
        ];
      });
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load batch product details.'));
    }
  }

  async function handleScanSubmit(e: FormEvent) {
    e.preventDefault();
    const code = scanInput.trim();
    if (!code) return;
    setError(null);
    try {
      // Try product barcode first, fallback to QR token
      try {
        const prod = await catalogApi.getProductByBarcode(code);
        await addProductByFefo(prod);
        setScanInput('');
        return;
      } catch {
        const batch = await inventoryApi.getBatchByQr(code);
        await addSpecificBatch(batch);
        setScanInput('');
      }
    } catch (err) {
      setError(getApiErrorMessage(err, `No product barcode or batch QR matches "${code}".`));
    }
  }

  async function handleLookupCustomer(e: FormEvent) {
    e.preventDefault();
    if (!customerPhone.trim()) return;
    setError(null);
    try {
      const cust = await customersApi.getByPhone(customerPhone.trim());
      setSelectedCustomer(cust);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Customer not found for that phone number.'));
    }
  }

  async function handleQuickCreateCustomer(e: FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      const created = await customersApi.create({
        name: quickCustForm.name.trim(),
        phone: quickCustForm.phone.trim(),
        address: quickCustForm.address.trim() || undefined,
      });
      setSelectedCustomer(created);
      setCustomerPhone(created.phone);
      setQuickCustOpen(false);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to register customer.'));
    }
  }

  const lineSubtotal = cart.reduce(
    (sum, item) => sum + Math.max(0, item.unitPrice * item.quantity - item.itemDiscount),
    0
  );
  const disc = Math.max(0, Number(invoiceDiscount) || 0);
  const estGrandTotal = Math.max(0, lineSubtotal - disc);

  async function handleCompleteSale() {
    if (cart.length === 0) return;
    setSubmitting(true);
    setError(null);
    try {
      const paidAmt =
        selectedCustomer && !payFull
          ? Math.max(0, Number(paidAmountInput) || 0)
          : undefined;

      const created = await salesApi.create({
        idempotencyKey,
        customerId: selectedCustomer ? selectedCustomer.id : null,
        discountAmount: disc,
        paidAmount: paidAmt,
        paymentMethod,
        paymentReference: paymentReference.trim() || undefined,
        items: cart.map((c) => ({
          productId: c.batchId ? undefined : c.product.id,
          batchId: c.batchId,
          quantity: c.quantity,
          discountAmount: c.itemDiscount,
        })),
      });

      setCompletedSale(created);
      setCart([]);
      setInvoiceDiscount('0');
      setPaymentReference('');
      setPayFull(true);
      setPaidAmountInput('');
      setIdempotencyKey(generateUuidV4());
    } catch (err) {
      setError(getApiErrorMessage(err, 'Checkout failed. Review stock and payment figures.'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Point of Sale Billing"
        subtitle="Scan product barcodes or batch QR labels for FEFO stock deduction, GST invoice calculation, and credit tracking."
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <div className="lg:col-span-7 space-y-4">
          <form
            onSubmit={handleScanSubmit}
            className="bg-white border border-slate-200 rounded-xl p-4 flex gap-2"
          >
            <div className="relative flex-1">
              <ScanBarcode className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                autoFocus
                value={scanInput}
                onChange={(e) => setScanInput(e.target.value)}
                placeholder="Scan or enter product barcode or batch QR token..."
                className="w-full pl-9 pr-3 py-2 text-sm font-mono border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>
            <button
              type="submit"
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
            >
              Add Item
            </button>
          </form>

          <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
            <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between">
              <h3 className="text-sm font-semibold text-slate-900">
                Active Cart ({cart.length} lines)
              </h3>
              {cart.length > 0 && (
                <button
                  type="button"
                  onClick={() => setCart([])}
                  className="text-xs font-medium text-red-700 hover:text-red-800 cursor-pointer"
                >
                  Clear Cart
                </button>
              )}
            </div>

            {cart.length === 0 ? (
              <div className="p-8 text-center text-sm text-slate-500">
                Scan a barcode or pick a product below to begin billing.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                    <tr>
                      <th className="text-left px-3 py-2">Item & FEFO Lot</th>
                      <th className="text-right px-3 py-2">Price</th>
                      <th className="text-center px-3 py-2">Qty</th>
                      <th className="text-right px-3 py-2">Disc (₹)</th>
                      <th className="text-right px-3 py-2">Line Total</th>
                      <th className="px-2 py-2" />
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {cart.map((line) => {
                      const total = Math.max(
                        0,
                        line.unitPrice * line.quantity - line.itemDiscount
                      );
                      return (
                        <tr key={line.key}>
                          <td className="px-3 py-2.5">
                            <div className="font-medium text-slate-900">{line.product.name}</div>
                            <div className="text-xs text-slate-500">{line.lotLabel}</div>
                          </td>
                          <td className="px-3 py-2.5 text-right font-mono tabular-nums">
                            {formatCurrency(line.unitPrice)}
                          </td>
                          <td className="px-3 py-2.5 text-center">
                            <input
                              type="number"
                              min={1}
                              max={line.availableMax}
                              value={line.quantity}
                              onChange={(e) => {
                                const q = Math.max(1, Math.min(line.availableMax, Number(e.target.value) || 1));
                                setCart((prev) =>
                                  prev.map((c) => (c.key === line.key ? { ...c, quantity: q } : c))
                                );
                              }}
                              className="w-16 px-2 py-1 text-center font-mono text-xs border border-slate-300 rounded"
                            />
                          </td>
                          <td className="px-3 py-2.5 text-right">
                            <input
                              type="number"
                              min={0}
                              step="0.50"
                              value={line.itemDiscount}
                              onChange={(e) => {
                                const d = Math.max(0, Number(e.target.value) || 0);
                                setCart((prev) =>
                                  prev.map((c) =>
                                    c.key === line.key ? { ...c, itemDiscount: d } : c
                                  )
                                );
                              }}
                              className="w-16 px-2 py-1 text-right font-mono text-xs border border-slate-300 rounded"
                            />
                          </td>
                          <td className="px-3 py-2.5 text-right font-mono tabular-nums font-semibold">
                            {formatCurrency(total)}
                          </td>
                          <td className="px-2 py-2.5 text-right">
                            <button
                              type="button"
                              onClick={() =>
                                setCart((prev) => prev.filter((c) => c.key !== line.key))
                              }
                              className="p-1 text-slate-400 hover:text-red-700 cursor-pointer"
                              aria-label="Remove item"
                            >
                              <Trash2 className="w-4 h-4" />
                            </button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-4 space-y-3">
            <div className="flex items-center justify-between gap-3">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                Quick Product Lookup
              </span>
              <input
                type="text"
                value={catalogSearch}
                onChange={(e) => setCatalogSearch(e.target.value)}
                placeholder="Filter products..."
                className="px-3 py-1.5 text-xs border border-slate-300 rounded-lg"
              />
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
              {products.map((p) => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => void addProductByFefo(p)}
                  className="text-left p-2.5 border border-slate-200 hover:border-emerald-600 hover:bg-emerald-50/40 rounded-lg transition-colors cursor-pointer"
                >
                  <div className="text-xs font-semibold text-slate-900 truncate">{p.name}</div>
                  <div className="text-[11px] font-mono text-slate-500 mt-0.5">
                    {p.brand} · {p.barcode}
                  </div>
                </button>
              ))}
            </div>
          </div>
        </div>

        <div className="lg:col-span-5 space-y-4">
          <div className="bg-white border border-slate-200 rounded-xl p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-semibold text-slate-900">Customer</h3>
              <button
                type="button"
                onClick={() => {
                  setQuickCustForm({ name: '', phone: customerPhone, address: '' });
                  setQuickCustOpen(true);
                }}
                className="inline-flex items-center gap-1 text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
              >
                <UserPlus className="w-3.5 h-3.5" />
                Quick Register
              </button>
            </div>

            {selectedCustomer ? (
              <div className="p-3 bg-slate-50 border border-slate-200 rounded-lg flex items-center justify-between gap-2 text-xs">
                <div>
                  <div className="font-semibold text-slate-900">{selectedCustomer.name}</div>
                  <div className="font-mono text-slate-600">{selectedCustomer.phone}</div>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setSelectedCustomer(null);
                    setPayFull(true);
                  }}
                  className="text-xs font-medium text-red-700 hover:text-red-800 cursor-pointer"
                >
                  Switch to Walk-in
                </button>
              </div>
            ) : (
              <form onSubmit={handleLookupCustomer} className="flex gap-2">
                <input
                  type="text"
                  value={customerPhone}
                  onChange={(e) => setCustomerPhone(e.target.value)}
                  placeholder="Lookup customer phone (optional — defaults Walk-in)"
                  className="flex-1 px-3 py-2 text-xs border border-slate-300 rounded-lg"
                />
                <button
                  type="submit"
                  className="px-3 py-2 text-xs font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
                >
                  Find
                </button>
              </form>
            )}
          </div>

          <div className="bg-white border border-slate-200 rounded-xl p-5 space-y-4">
            <h3 className="text-sm font-semibold text-slate-900">Checkout & Payment</h3>

            <div className="space-y-2 text-sm">
              <div className="flex justify-between text-slate-600">
                <span>Cart Subtotal (MRP-incl. GST)</span>
                <span className="font-mono tabular-nums">{formatCurrency(lineSubtotal)}</span>
              </div>
              <div className="flex items-center justify-between gap-3">
                <label className="text-slate-600">Bill Discount (₹)</label>
                <input
                  type="number"
                  min={0}
                  step="1"
                  value={invoiceDiscount}
                  onChange={(e) => setInvoiceDiscount(e.target.value)}
                  className="w-28 px-2.5 py-1 text-right font-mono text-sm border border-slate-300 rounded-lg"
                />
              </div>
              <div className="pt-2 border-t border-slate-200 flex justify-between text-base font-bold text-slate-900">
                <span>Estimated Payable</span>
                <span className="font-mono tabular-nums">{formatCurrency(estGrandTotal)}</span>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Payment Method
                </label>
                <select
                  value={paymentMethod}
                  onChange={(e) => setPaymentMethod(e.target.value as PaymentMethod)}
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
                >
                  <option value="CASH">Cash</option>
                  <option value="UPI">UPI</option>
                  <option value="BANK_TRANSFER">Bank Transfer</option>
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Reference (Optional)
                </label>
                <input
                  type="text"
                  value={paymentReference}
                  onChange={(e) => setPaymentReference(e.target.value)}
                  placeholder="UPI / Txn Ref"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                />
              </div>
            </div>

            {selectedCustomer && (
              <div className="space-y-2 pt-2 border-t border-slate-200">
                <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={payFull}
                    onChange={(e) => setPayFull(e.target.checked)}
                    className="rounded border-slate-300 text-emerald-700"
                  />
                  Collect full amount ({formatCurrency(estGrandTotal)})
                </label>
                {!payFull && (
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Amount Paid Now (₹) — Remainder tracked as Customer Due
                    </label>
                    <input
                      type="number"
                      min={0}
                      max={estGrandTotal}
                      step="0.01"
                      value={paidAmountInput}
                      onChange={(e) => setPaidAmountInput(e.target.value)}
                      className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
                    />
                  </div>
                )}
              </div>
            )}

            <button
              type="button"
              disabled={cart.length === 0 || submitting}
              onClick={() => void handleCompleteSale()}
              className="w-full py-3 px-4 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
            >
              {submitting ? 'Processing Checkout...' : `Complete Sale · ${formatCurrency(estGrandTotal)}`}
            </button>
          </div>
        </div>
      </div>

      <Modal
        open={Boolean(completedSale)}
        onClose={() => setCompletedSale(null)}
        title={completedSale ? `Invoice Generated · ${completedSale.invoiceNumber}` : 'Invoice'}
      >
        {completedSale && (
          <div className="space-y-4">
            <div className="flex items-center gap-2 text-emerald-700 text-sm font-semibold">
              <CheckCircle2 className="w-5 h-5" />
              Sale completed and FEFO inventory updated.
            </div>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs bg-slate-50 border border-slate-200 rounded-lg p-3">
              <div>
                <div className="text-slate-500">Customer</div>
                <div className="font-semibold text-slate-900 mt-0.5">{completedSale.customerName}</div>
              </div>
              <div>
                <div className="text-slate-500">Grand Total</div>
                <div className="font-mono font-bold mt-0.5">{formatCurrency(completedSale.grandTotal)}</div>
              </div>
              <div>
                <div className="text-slate-500">Paid</div>
                <div className="font-mono text-emerald-700 font-semibold mt-0.5">
                  {formatCurrency(completedSale.paidAmount)}
                </div>
              </div>
              <div>
                <div className="text-slate-500">Due Balance</div>
                <div className="font-mono text-amber-700 font-semibold mt-0.5">
                  {formatCurrency(completedSale.dueAmount)}
                </div>
              </div>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() =>
                  void salesApi.downloadReceiptPdf(completedSale.id, completedSale.invoiceNumber)
                }
                className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
              >
                <Printer className="w-4 h-4" />
                Download PDF Receipt
              </button>
              <button
                type="button"
                onClick={() => setCompletedSale(null)}
                className="px-4 py-2 text-xs font-medium text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
              >
                Next Customer
              </button>
            </div>
          </div>
        )}
      </Modal>

      <Modal
        open={quickCustOpen}
        onClose={() => setQuickCustOpen(false)}
        title="Quick Register Customer"
        maxWidth="max-w-md"
      >
        <form onSubmit={handleQuickCreateCustomer} className="space-y-3">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Full Name *</label>
            <input
              type="text"
              required
              minLength={2}
              value={quickCustForm.name}
              onChange={(e) => setQuickCustForm((f) => ({ ...f, name: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Phone *</label>
            <input
              type="tel"
              required
              value={quickCustForm.phone}
              onChange={(e) => setQuickCustForm((f) => ({ ...f, phone: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Address</label>
            <input
              type="text"
              value={quickCustForm.address}
              onChange={(e) => setQuickCustForm((f) => ({ ...f, address: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setQuickCustOpen(false)}
              className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 rounded-lg cursor-pointer"
            >
              Register & Select
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
