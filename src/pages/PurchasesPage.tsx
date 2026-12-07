import { useEffect, useState, type FormEvent } from 'react';
import { Plus, Check, XCircle, Eye, Trash2 } from 'lucide-react';
import { catalogApi, inventoryApi, purchasesApi, suppliersApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type {
  ProductBatchResponse,
  ProductResponse,
  PurchaseResponse,
  PurchaseStatus,
  SupplierResponse,
} from '../types/api';
import { formatCurrency, formatDate, todayIsoDate } from '../utils/format';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

interface DraftLine {
  mode: 'new' | 'existing';
  existingBatchId: string;
  productId: string;
  lotNumber: string;
  manufacturingDate: string;
  expiryDate: string;
  mrp: string;
  sellingPrice: string;
  quantity: string;
  unitCost: string;
}

export default function PurchasesPage() {
  const [purchases, setPurchases] = useState<PurchaseResponse[]>([]);
  const [suppliers, setSuppliers] = useState<SupplierResponse[]>([]);
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [batches, setBatches] = useState<ProductBatchResponse[]>([]);

  const [statusFilter, setStatusFilter] = useState<string>('');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [detailPurchase, setDetailPurchase] = useState<PurchaseResponse | null>(null);
  const [createOpen, setCreateOpen] = useState(false);

  const [supplierId, setSupplierId] = useState('');
  const [supplierInvoiceNo, setSupplierInvoiceNo] = useState('');
  const [purchaseDate, setPurchaseDate] = useState(() => todayIsoDate());
  const [notes, setNotes] = useState('');
  const [confirmImmediately, setConfirmImmediately] = useState(true);
  const [lines, setLines] = useState<DraftLine[]>([]);

  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadPurchases() {
    setLoading(true);
    setError(null);
    try {
      const res = await purchasesApi.list({
        status: statusFilter ? (statusFilter as PurchaseStatus) : undefined,
        search: search.trim() || undefined,
        page,
        size: 15,
      });
      setPurchases(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load purchases.'));
    } finally {
      setLoading(false);
    }
  }

  async function loadLookups() {
    try {
      const [supRes, prodRes, batchRes] = await Promise.all([
        suppliersApi.list({ active: true, size: 100 }),
        catalogApi.listProducts({ active: true, size: 200 }),
        inventoryApi.listBatches({ active: true, size: 200 }),
      ]);
      setSuppliers(supRes.content);
      setProducts(prodRes.content);
      setBatches(batchRes.content);
    } catch {
      // handled cleanly on modal open if needed
    }
  }

  useEffect(() => {
    void loadPurchases();
  }, [page, statusFilter]);

  useEffect(() => {
    void loadLookups();
  }, []);

  function makeEmptyLine(): DraftLine {
    return {
      mode: 'new',
      existingBatchId: batches[0]?.id ? String(batches[0].id) : '',
      productId: products[0]?.id ? String(products[0].id) : '',
      lotNumber: '',
      manufacturingDate: '',
      expiryDate: '',
      mrp: '',
      sellingPrice: '',
      quantity: '1',
      unitCost: '',
    };
  }

  function openCreateModal() {
    setSupplierId(suppliers[0]?.id ? String(suppliers[0].id) : '');
    setSupplierInvoiceNo('');
    setPurchaseDate(todayIsoDate());
    setNotes('');
    setConfirmImmediately(true);
    setLines([makeEmptyLine()]);
    setCreateOpen(true);
  }

  function updateLine(index: number, patch: Partial<DraftLine>) {
    setLines((prev) => prev.map((line, idx) => (idx === index ? { ...line, ...patch } : line)));
  }

  async function handleCreatePurchase(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const created = await purchasesApi.create({
        supplierId: Number(supplierId),
        supplierInvoiceNo: supplierInvoiceNo.trim() || undefined,
        purchaseDate,
        notes: notes.trim() || undefined,
        confirmImmediately,
        items: lines.map((l) =>
          l.mode === 'existing'
            ? {
                existingBatchId: Number(l.existingBatchId),
                quantity: Number(l.quantity),
                unitCost: Number(l.unitCost),
              }
            : {
                productId: Number(l.productId),
                lotNumber: l.lotNumber.trim(),
                manufacturingDate: l.manufacturingDate || null,
                expiryDate: l.expiryDate,
                mrp: Number(l.mrp),
                sellingPrice: l.sellingPrice ? Number(l.sellingPrice) : undefined,
                quantity: Number(l.quantity),
                unitCost: Number(l.unitCost),
              }
        ),
      });
      setCreateOpen(false);
      setNotice(`Purchase ${created.purchaseNumber} created (${created.status}).`);
      await Promise.all([loadPurchases(), loadLookups()]);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save purchase invoice.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleConfirm(id: number) {
    setError(null);
    try {
      const updated = await purchasesApi.confirm(id);
      setNotice(`Purchase ${updated.purchaseNumber} confirmed and stock updated.`);
      setDetailPurchase(updated);
      await loadPurchases();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to confirm purchase.'));
    }
  }

  async function handleCancel(id: number) {
    setError(null);
    try {
      const updated = await purchasesApi.cancel(id);
      setNotice(`Purchase ${updated.purchaseNumber} cancelled.`);
      setDetailPurchase(updated);
      await loadPurchases();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to cancel purchase.'));
    }
  }

  const draftTotal = lines.reduce(
    (sum, l) => sum + (Number(l.quantity) || 0) * (Number(l.unitCost) || 0),
    0
  );

  return (
    <div className="space-y-6">
      <PageHeader
        title="Supplier Purchases & Stock Intake"
        subtitle="Record supplier bills, replenish existing lots, or register new product batches upon delivery."
        actions={
          <button
            type="button"
            onClick={openCreateModal}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            New Purchase Entry
          </button>
        }
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      <div className="bg-white border border-slate-200 rounded-xl p-4 flex flex-wrap items-center gap-3">
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              setPage(0);
              void loadPurchases();
            }
          }}
          placeholder="Search purchase no or supplier invoice..."
          className="flex-1 min-w-[200px] px-3 py-2 text-sm border border-slate-300 rounded-lg"
        />
        <select
          value={statusFilter}
          onChange={(e) => {
            setStatusFilter(e.target.value);
            setPage(0);
          }}
          className="px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
        >
          <option value="">All Statuses</option>
          <option value="DRAFT">Draft</option>
          <option value="CONFIRMED">Confirmed</option>
          <option value="CANCELLED">Cancelled</option>
        </select>
        <button
          type="button"
          onClick={() => {
            setPage(0);
            void loadPurchases();
          }}
          className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
        >
          Filter
        </button>
      </div>

      {purchases.length === 0 && !loading ? (
        <EmptyState
          title="No purchase records"
          description="Create a new supplier purchase invoice to stock incoming merchandise."
        />
      ) : (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Purchase No</th>
                  <th className="text-left px-4 py-2.5 font-medium">Supplier</th>
                  <th className="text-left px-4 py-2.5 font-medium">Supplier Inv</th>
                  <th className="text-left px-4 py-2.5 font-medium">Date</th>
                  <th className="text-right px-4 py-2.5 font-medium">Total</th>
                  <th className="text-left px-4 py-2.5 font-medium">Status</th>
                  <th className="text-right px-4 py-2.5 font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {purchases.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-slate-900">
                      {p.purchaseNumber}
                    </td>
                    <td className="px-4 py-3 font-medium text-slate-900">{p.supplierName}</td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600">
                      {p.supplierInvoiceNo || '—'}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">{formatDate(p.purchaseDate)}</td>
                    <td className="px-4 py-3 text-right font-mono tabular-nums font-semibold">
                      {formatCurrency(p.totalAmount)}
                    </td>
                    <td className="px-4 py-3">
                      <StatusText
                        label={p.status}
                        tone={
                          p.status === 'CONFIRMED'
                            ? 'success'
                            : p.status === 'DRAFT'
                              ? 'warning'
                              : 'danger'
                        }
                      />
                    </td>
                    <td className="px-4 py-3 text-right whitespace-nowrap space-x-2">
                      <button
                        type="button"
                        onClick={() => setDetailPurchase(p)}
                        className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        View
                      </button>
                      {p.status === 'DRAFT' && (
                        <>
                          <button
                            type="button"
                            onClick={() => void handleConfirm(p.id)}
                            className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-800 cursor-pointer"
                          >
                            <Check className="w-3.5 h-3.5" />
                            Confirm
                          </button>
                          <button
                            type="button"
                            onClick={() => void handleCancel(p.id)}
                            className="inline-flex items-center gap-1 text-xs font-medium text-red-700 hover:text-red-800 cursor-pointer"
                          >
                            <XCircle className="w-3.5 h-3.5" />
                            Cancel
                          </button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <PaginationBar
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setPage}
          />
        </div>
      )}

      <Modal
        open={Boolean(detailPurchase)}
        onClose={() => setDetailPurchase(null)}
        title={detailPurchase ? `Purchase ${detailPurchase.purchaseNumber}` : 'Purchase Details'}
        maxWidth="max-w-3xl"
      >
        {detailPurchase && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs bg-slate-50 border border-slate-200 rounded-lg p-3">
              <div>
                <div className="text-slate-500">Supplier</div>
                <div className="font-semibold text-slate-900 mt-0.5">{detailPurchase.supplierName}</div>
              </div>
              <div>
                <div className="text-slate-500">Supplier Invoice</div>
                <div className="font-mono mt-0.5">{detailPurchase.supplierInvoiceNo || '—'}</div>
              </div>
              <div>
                <div className="text-slate-500">Date</div>
                <div className="font-mono mt-0.5">{formatDate(detailPurchase.purchaseDate)}</div>
              </div>
              <div>
                <div className="text-slate-500">Total Amount</div>
                <div className="font-mono font-bold text-slate-900 mt-0.5">
                  {formatCurrency(detailPurchase.totalAmount)}
                </div>
              </div>
            </div>

            <div className="overflow-x-auto border border-slate-200 rounded-lg">
              <table className="w-full text-xs">
                <thead className="bg-slate-50 uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-3 py-2">Product</th>
                    <th className="text-left px-3 py-2">Lot</th>
                    <th className="text-left px-3 py-2">Expiry</th>
                    <th className="text-right px-3 py-2">Qty</th>
                    <th className="text-right px-3 py-2">Unit Cost</th>
                    <th className="text-right px-3 py-2">Line Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {detailPurchase.items.map((item) => (
                    <tr key={item.id}>
                      <td className="px-3 py-2 font-medium">{item.productName}</td>
                      <td className="px-3 py-2 font-mono">{item.lotNumber}</td>
                      <td className="px-3 py-2 font-mono">{formatDate(item.expiryDate)}</td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums">{item.quantity}</td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums">
                        {formatCurrency(item.unitCost)}
                      </td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums font-semibold">
                        {formatCurrency(item.lineTotal)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </Modal>

      <Modal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title="New Supplier Purchase"
        maxWidth="max-w-4xl"
      >
        <form onSubmit={handleCreatePurchase} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Supplier *</label>
              <select
                required
                value={supplierId}
                onChange={(e) => setSupplierId(e.target.value)}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
              >
                <option value="">Select supplier</option>
                {suppliers.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Supplier Invoice No
              </label>
              <input
                type="text"
                value={supplierInvoiceNo}
                onChange={(e) => setSupplierInvoiceNo(e.target.value)}
                placeholder="e.g. SUP-2026-019"
                className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Purchase Date *
              </label>
              <input
                type="date"
                required
                value={purchaseDate}
                onChange={(e) => setPurchaseDate(e.target.value)}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                Purchase Line Items
              </span>
              <button
                type="button"
                onClick={() => setLines((prev) => [...prev, makeEmptyLine()])}
                className="text-xs font-semibold text-emerald-700 hover:text-emerald-800 cursor-pointer"
              >
                + Add Line Item
              </button>
            </div>

            {lines.map((line, idx) => (
              <div
                key={idx}
                className="border border-slate-200 rounded-lg p-3 bg-slate-50 space-y-3"
              >
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex gap-2">
                    <button
                      type="button"
                      onClick={() => updateLine(idx, { mode: 'new' })}
                      className={`px-2.5 py-1 text-xs font-medium rounded border cursor-pointer ${
                        line.mode === 'new'
                          ? 'bg-slate-900 text-white border-slate-900'
                          : 'bg-white text-slate-700 border-slate-300'
                      }`}
                    >
                      New Batch
                    </button>
                    <button
                      type="button"
                      onClick={() => updateLine(idx, { mode: 'existing' })}
                      className={`px-2.5 py-1 text-xs font-medium rounded border cursor-pointer ${
                        line.mode === 'existing'
                          ? 'bg-slate-900 text-white border-slate-900'
                          : 'bg-white text-slate-700 border-slate-300'
                      }`}
                    >
                      Existing Batch
                    </button>
                  </div>
                  {lines.length > 1 && (
                    <button
                      type="button"
                      onClick={() => setLines((prev) => prev.filter((_, i) => i !== idx))}
                      className="text-xs text-red-700 hover:text-red-800 inline-flex items-center gap-1 cursor-pointer"
                    >
                      <Trash2 className="w-3.5 h-3.5" />
                      Remove
                    </button>
                  )}
                </div>

                {line.mode === 'existing' ? (
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    <div className="sm:col-span-1">
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Batch *
                      </label>
                      <select
                        required
                        value={line.existingBatchId}
                        onChange={(e) => updateLine(idx, { existingBatchId: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      >
                        <option value="">Select batch</option>
                        {batches.map((b) => (
                          <option key={b.id} value={b.id}>
                            {b.productName} · {b.lotNumber} (Exp {b.expiryDate})
                          </option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">Qty *</label>
                      <input
                        type="number"
                        required
                        min="1"
                        value={line.quantity}
                        onChange={(e) => updateLine(idx, { quantity: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Unit Cost (₹) *
                      </label>
                      <input
                        type="number"
                        required
                        step="0.01"
                        min="0"
                        value={line.unitCost}
                        onChange={(e) => updateLine(idx, { unitCost: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                  </div>
                ) : (
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
                    <div className="col-span-2">
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Product *
                      </label>
                      <select
                        required
                        value={line.productId}
                        onChange={(e) => updateLine(idx, { productId: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      >
                        <option value="">Select product</option>
                        {products.map((p) => (
                          <option key={p.id} value={p.id}>
                            {p.name} ({p.brand})
                          </option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Lot No *
                      </label>
                      <input
                        type="text"
                        required
                        value={line.lotNumber}
                        onChange={(e) => updateLine(idx, { lotNumber: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs font-mono border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Expiry *
                      </label>
                      <input
                        type="date"
                        required
                        value={line.expiryDate}
                        onChange={(e) => updateLine(idx, { expiryDate: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        MRP (₹) *
                      </label>
                      <input
                        type="number"
                        required
                        step="0.01"
                        min="0"
                        value={line.mrp}
                        onChange={(e) => updateLine(idx, { mrp: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Sell Price (₹)
                      </label>
                      <input
                        type="number"
                        step="0.01"
                        min="0"
                        value={line.sellingPrice}
                        onChange={(e) => updateLine(idx, { sellingPrice: e.target.value })}
                        placeholder="Default MRP"
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Qty *
                      </label>
                      <input
                        type="number"
                        required
                        min="1"
                        value={line.quantity}
                        onChange={(e) => updateLine(idx, { quantity: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700 mb-1">
                        Unit Cost (₹) *
                      </label>
                      <input
                        type="number"
                        required
                        step="0.01"
                        min="0"
                        value={line.unitCost}
                        onChange={(e) => updateLine(idx, { unitCost: e.target.value })}
                        className="w-full px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
                      />
                    </div>
                  </div>
                )}
              </div>
            ))}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-4 pt-2 border-t border-slate-200">
            <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
              <input
                type="checkbox"
                checked={confirmImmediately}
                onChange={(e) => setConfirmImmediately(e.target.checked)}
                className="rounded border-slate-300 text-emerald-700"
              />
              Confirm immediately and add units to inventory
            </label>

            <div className="text-sm font-mono font-bold text-slate-900">
              Total: {formatCurrency(draftTotal)}
            </div>
          </div>

          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCreateOpen(false)}
              className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
            >
              {saving ? 'Saving...' : 'Save Purchase'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
