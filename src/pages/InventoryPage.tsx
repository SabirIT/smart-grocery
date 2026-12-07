import { useEffect, useState, type FormEvent } from 'react';
import { QrCode, Printer, SlidersHorizontal, Plus, Search } from 'lucide-react';
import { catalogApi, inventoryApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type {
  ProductBatchResponse,
  ProductResponse,
  ProductStockSummaryResponse,
  StockAdjustmentType,
  StockMovementResponse,
} from '../types/api';
import { formatCurrency, formatDate, formatDateTime, formatNumber } from '../utils/format';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

type InventoryTab = 'summary' | 'low-stock' | 'near-expiry' | 'expired' | 'batches' | 'movements';

export default function InventoryPage({ isAdmin }: { isAdmin: boolean }) {
  const [tab, setTab] = useState<InventoryTab>('summary');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);

  const [summaryRows, setSummaryRows] = useState<ProductStockSummaryResponse[]>([]);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [lowStock, setLowStock] = useState<ProductStockSummaryResponse[]>([]);
  const [nearExpiry, setNearExpiry] = useState<ProductBatchResponse[]>([]);
  const [expired, setExpired] = useState<ProductBatchResponse[]>([]);
  const [batches, setBatches] = useState<ProductBatchResponse[]>([]);
  const [movements, setMovements] = useState<StockMovementResponse[]>([]);
  const [allProducts, setAllProducts] = useState<ProductResponse[]>([]);

  // QR lookup & QR modal
  const [qrInput, setQrInput] = useState('');
  const [qrModalBatch, setQrModalBatch] = useState<ProductBatchResponse | null>(null);
  const [qrImgUrl, setQrImgUrl] = useState<string | null>(null);

  // Stock adjustment modal (Admin)
  const [adjustBatch, setAdjustBatch] = useState<ProductBatchResponse | null>(null);
  const [adjType, setAdjType] = useState<StockAdjustmentType>('DAMAGE');
  const [adjQty, setAdjQty] = useState('1');
  const [adjRemarks, setAdjRemarks] = useState('');

  // Create direct batch modal
  const [batchModalOpen, setBatchModalOpen] = useState(false);
  const [batchForm, setBatchForm] = useState({
    productId: '',
    lotNumber: '',
    manufacturingDate: '',
    expiryDate: '',
    mrp: '',
    sellingPrice: '',
    purchaseCost: '',
    receivedQuantity: '1',
    remarks: '',
  });

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadCurrentTab() {
    setLoading(true);
    setError(null);
    try {
      if (tab === 'summary') {
        const res = await inventoryApi.getSummary({
          search: search.trim() || undefined,
          page,
          size: 15,
        });
        setSummaryRows(res.content);
        setTotalPages(res.totalPages);
        setTotalElements(res.totalElements);
      } else if (tab === 'low-stock') {
        setLowStock(await inventoryApi.getLowStockAlerts());
      } else if (tab === 'near-expiry') {
        setNearExpiry(await inventoryApi.getNearExpiryAlerts());
      } else if (tab === 'expired') {
        setExpired(await inventoryApi.getExpiredAlerts());
      } else if (tab === 'batches') {
        const res = await inventoryApi.listBatches({ page, size: 15 });
        setBatches(res.content);
        setTotalPages(res.totalPages);
        setTotalElements(res.totalElements);
      } else if (tab === 'movements') {
        const res = await inventoryApi.listMovements({ page, size: 20 });
        setMovements(res.content);
        setTotalPages(res.totalPages);
        setTotalElements(res.totalElements);
      }
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load inventory data.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadCurrentTab();
  }, [tab, page]);

  useEffect(() => {
    catalogApi.listProducts({ active: true, size: 200 }).then((r) => setAllProducts(r.content)).catch(() => {});
  }, []);

  async function openQrModal(batch: ProductBatchResponse) {
    setQrModalBatch(batch);
    if (qrImgUrl) URL.revokeObjectURL(qrImgUrl);
    try {
      const url = await inventoryApi.getBatchQrImageUrl(batch.id, 240);
      setQrImgUrl(url);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to fetch batch QR image.'));
    }
  }

  async function handleQrLookup(e: FormEvent) {
    e.preventDefault();
    if (!qrInput.trim()) return;
    setError(null);
    try {
      const batch = await inventoryApi.getBatchByQr(qrInput.trim());
      await openQrModal(batch);
    } catch (err) {
      setError(getApiErrorMessage(err, 'No batch found for that QR token.'));
    }
  }

  async function handleSubmitAdjustment(e: FormEvent) {
    e.preventDefault();
    if (!adjustBatch) return;
    setError(null);
    try {
      await inventoryApi.adjustStock({
        batchId: adjustBatch.id,
        adjustmentType: adjType,
        quantity: Number(adjQty),
        remarks: adjRemarks.trim(),
      });
      setNotice(`Stock adjustment (${adjType}) recorded for ${adjustBatch.lotNumber}.`);
      setAdjustBatch(null);
      setAdjRemarks('');
      await loadCurrentTab();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Stock adjustment failed.'));
    }
  }

  async function handleCreateBatch(e: FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      await inventoryApi.createBatch({
        productId: Number(batchForm.productId),
        lotNumber: batchForm.lotNumber.trim(),
        manufacturingDate: batchForm.manufacturingDate || null,
        expiryDate: batchForm.expiryDate,
        mrp: Number(batchForm.mrp),
        sellingPrice: batchForm.sellingPrice ? Number(batchForm.sellingPrice) : null,
        purchaseCost: Number(batchForm.purchaseCost),
        receivedQuantity: Number(batchForm.receivedQuantity),
        remarks: batchForm.remarks.trim() || undefined,
      });
      setNotice('Product batch created with QR token and stock movement entry.');
      setBatchModalOpen(false);
      await loadCurrentTab();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to create batch.'));
    }
  }

  const tabs: Array<{ key: InventoryTab; label: string }> = [
    { key: 'summary', label: 'Stock Valuation' },
    { key: 'low-stock', label: 'Low Stock' },
    { key: 'near-expiry', label: 'Near Expiry' },
    { key: 'expired', label: 'Expired Stock' },
    { key: 'batches', label: 'All Batches & QR' },
    { key: 'movements', label: 'Movement Ledger' },
  ];

  function renderBatchTable(rows: ProductBatchResponse[], emptyLabel: string) {
    if (rows.length === 0 && !loading) {
      return <EmptyState title={emptyLabel} description="No matching batches right now." />;
    }
    return (
      <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
              <tr>
                <th className="text-left px-4 py-2.5 font-medium">Product</th>
                <th className="text-left px-4 py-2.5 font-medium">Lot No</th>
                <th className="text-left px-4 py-2.5 font-medium">Expiry</th>
                <th className="text-right px-4 py-2.5 font-medium">Avail Qty</th>
                <th className="text-right px-4 py-2.5 font-medium">MRP / Sell</th>
                <th className="text-left px-4 py-2.5 font-medium">Flag</th>
                <th className="text-right px-4 py-2.5 font-medium">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {rows.map((b) => (
                <tr key={b.id} className="hover:bg-slate-50">
                  <td className="px-4 py-2.5">
                    <div className="font-medium text-slate-900">{b.productName}</div>
                    <div className="text-xs font-mono text-slate-500">{b.barcode}</div>
                  </td>
                  <td className="px-4 py-2.5 font-mono text-xs">{b.lotNumber}</td>
                  <td className="px-4 py-2.5 font-mono text-xs">{formatDate(b.expiryDate)}</td>
                  <td className="px-4 py-2.5 text-right font-mono tabular-nums font-semibold">
                    {formatNumber(b.availableQuantity)}
                  </td>
                  <td className="px-4 py-2.5 text-right font-mono tabular-nums text-xs">
                    {formatCurrency(b.mrp)} / {formatCurrency(b.sellingPrice)}
                  </td>
                  <td className="px-4 py-2.5">
                    {b.expired ? (
                      <StatusText label="Expired" tone="danger" />
                    ) : b.nearExpiry ? (
                      <StatusText label="Near Expiry" tone="warning" />
                    ) : (
                      <StatusText label={b.active ? 'Healthy' : 'Inactive'} tone={b.active ? 'success' : 'neutral'} />
                    )}
                  </td>
                  <td className="px-4 py-2.5 text-right whitespace-nowrap space-x-2">
                    <button
                      type="button"
                      onClick={() => void openQrModal(b)}
                      className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                    >
                      <QrCode className="w-3.5 h-3.5" />
                      QR
                    </button>
                    <button
                      type="button"
                      onClick={() => void inventoryApi.downloadBatchQrLabel(b.id)}
                      className="inline-flex items-center gap-1 text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
                    >
                      <Printer className="w-3.5 h-3.5" />
                      Label
                    </button>
                    {isAdmin && (
                      <button
                        type="button"
                        onClick={() => {
                          setAdjustBatch(b);
                          setAdjType(b.expired ? 'EXPIRY_WRITE_OFF' : 'DAMAGE');
                          setAdjQty('1');
                        }}
                        className="inline-flex items-center gap-1 text-xs font-medium text-amber-700 hover:text-amber-800 cursor-pointer"
                      >
                        <SlidersHorizontal className="w-3.5 h-3.5" />
                        Adjust
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {tab === 'batches' && (
          <PaginationBar
            page={page}
            totalPages={totalPages}
            totalElements={totalElements}
            onPageChange={setPage}
          />
        )}
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Inventory & Batch Control"
        subtitle="FEFO batch visibility, expiry alerts, QR batch label generation, and stock movement ledger."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <form onSubmit={handleQrLookup} className="flex items-center gap-1.5">
              <input
                type="text"
                value={qrInput}
                onChange={(e) => setQrInput(e.target.value)}
                placeholder="Scan/paste QR token..."
                className="px-3 py-1.5 text-xs font-mono border border-slate-300 rounded-lg bg-white"
              />
              <button
                type="submit"
                className="px-3 py-1.5 text-xs font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
              >
                Lookup QR
              </button>
            </form>
            <button
              type="button"
              onClick={() => {
                setBatchForm({
                  productId: allProducts[0]?.id ? String(allProducts[0].id) : '',
                  lotNumber: '',
                  manufacturingDate: '',
                  expiryDate: '',
                  mrp: '',
                  sellingPrice: '',
                  purchaseCost: '',
                  receivedQuantity: '1',
                  remarks: '',
                });
                setBatchModalOpen(true);
              }}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
            >
              <Plus className="w-4 h-4" />
              Add Batch
            </button>
          </div>
        }
      />

      <div className="flex flex-wrap items-center gap-1 border-b border-slate-200">
        {tabs.map((t) => (
          <button
            key={t.key}
            type="button"
            onClick={() => {
              setPage(0);
              setTab(t.key);
            }}
            className={`px-3.5 py-2.5 text-sm font-medium border-b-2 -mb-px cursor-pointer ${
              tab === t.key
                ? 'border-emerald-700 text-emerald-700'
                : 'border-transparent text-slate-600 hover:text-slate-900'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      {tab === 'summary' && (
        <div className="space-y-4">
          <div className="bg-white border border-slate-200 rounded-xl p-4 flex items-center gap-3">
            <div className="relative flex-1">
              <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    setPage(0);
                    void loadCurrentTab();
                  }
                }}
                placeholder="Search product or barcode..."
                className="w-full pl-9 pr-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <button
              type="button"
              onClick={() => {
                setPage(0);
                void loadCurrentTab();
              }}
              className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
            >
              Filter
            </button>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-4 py-2.5 font-medium">Product</th>
                    <th className="text-left px-4 py-2.5 font-medium">Category</th>
                    <th className="text-right px-4 py-2.5 font-medium">Sellable Qty</th>
                    <th className="text-right px-4 py-2.5 font-medium">Expired Qty</th>
                    <th className="text-right px-4 py-2.5 font-medium">Min Thr</th>
                    <th className="text-right px-4 py-2.5 font-medium">Cost Valuation</th>
                    <th className="text-left px-4 py-2.5 font-medium">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {summaryRows.map((row) => (
                    <tr key={row.productId} className="hover:bg-slate-50">
                      <td className="px-4 py-2.5">
                        <div className="font-medium text-slate-900">{row.productName}</div>
                        <div className="text-xs font-mono text-slate-500">{row.barcode}</div>
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">{row.categoryName}</td>
                      <td className="px-4 py-2.5 text-right font-mono tabular-nums font-semibold">
                        {formatNumber(row.totalAvailableQuantity)} {row.unit}
                      </td>
                      <td className="px-4 py-2.5 text-right font-mono tabular-nums text-red-700">
                        {formatNumber(row.expiredStockQuantity)}
                      </td>
                      <td className="px-4 py-2.5 text-right font-mono tabular-nums text-slate-600">
                        {row.minStockThreshold}
                      </td>
                      <td className="px-4 py-2.5 text-right font-mono tabular-nums font-medium">
                        {formatCurrency(row.stockValuationAtCost)}
                      </td>
                      <td className="px-4 py-2.5">
                        {row.outOfStock ? (
                          <StatusText label="Out of Stock" tone="danger" />
                        ) : row.lowStock ? (
                          <StatusText label="Low Stock" tone="warning" />
                        ) : (
                          <StatusText label="In Stock" tone="success" />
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
        </div>
      )}

      {tab === 'low-stock' && (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          {lowStock.length === 0 ? (
            <EmptyState title="No low-stock products" description="All active products are above threshold." />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-4 py-2.5 font-medium">Product</th>
                    <th className="text-left px-4 py-2.5 font-medium">Barcode</th>
                    <th className="text-right px-4 py-2.5 font-medium">Available</th>
                    <th className="text-right px-4 py-2.5 font-medium">Min Limit</th>
                    <th className="text-left px-4 py-2.5 font-medium">Severity</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {lowStock.map((item) => (
                    <tr key={item.productId}>
                      <td className="px-4 py-2.5 font-medium">{item.productName}</td>
                      <td className="px-4 py-2.5 font-mono text-xs">{item.barcode}</td>
                      <td className="px-4 py-2.5 text-right font-mono tabular-nums">
                        {item.totalAvailableQuantity}
                      </td>
                      <td className="px-4 py-2.5 text-right font-mono tabular-nums">
                        {item.minStockThreshold}
                      </td>
                      <td className="px-4 py-2.5">
                        <StatusText
                          label={item.outOfStock ? 'OUT OF STOCK' : 'LOW STOCK'}
                          tone={item.outOfStock ? 'danger' : 'warning'}
                        />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}

      {tab === 'near-expiry' && renderBatchTable(nearExpiry, 'No near-expiry batches')}
      {tab === 'expired' && renderBatchTable(expired, 'No expired stock awaiting write-off')}
      {tab === 'batches' && renderBatchTable(batches, 'No batches found')}

      {tab === 'movements' && (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Timestamp</th>
                  <th className="text-left px-4 py-2.5 font-medium">Product / Lot</th>
                  <th className="text-left px-4 py-2.5 font-medium">Type</th>
                  <th className="text-right px-4 py-2.5 font-medium">Delta</th>
                  <th className="text-right px-4 py-2.5 font-medium">Balance</th>
                  <th className="text-left px-4 py-2.5 font-medium">Remarks</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {movements.map((m) => (
                  <tr key={m.id}>
                    <td className="px-4 py-2.5 text-xs text-slate-500">
                      {formatDateTime(m.createdAt)}
                    </td>
                    <td className="px-4 py-2.5">
                      <div className="font-medium text-slate-900">{m.productName}</div>
                      <div className="text-xs font-mono text-slate-500">{m.lotNumber}</div>
                    </td>
                    <td className="px-4 py-2.5 font-mono text-xs">{m.movementType}</td>
                    <td
                      className={`px-4 py-2.5 text-right font-mono tabular-nums font-semibold ${
                        m.quantityDelta >= 0 ? 'text-emerald-700' : 'text-red-700'
                      }`}
                    >
                      {m.quantityDelta > 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono tabular-nums">
                      {m.balanceAfter}
                    </td>
                    <td className="px-4 py-2.5 text-xs text-slate-600">{m.remarks || '—'}</td>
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
        open={Boolean(qrModalBatch)}
        onClose={() => {
          setQrModalBatch(null);
          if (qrImgUrl) {
            URL.revokeObjectURL(qrImgUrl);
            setQrImgUrl(null);
          }
        }}
        title={qrModalBatch ? `Batch QR · ${qrModalBatch.productName}` : 'Batch QR'}
        maxWidth="max-w-md"
      >
        {qrModalBatch && (
          <div className="space-y-4 text-center">
            {qrImgUrl && (
              <img
                src={qrImgUrl}
                alt={`QR for ${qrModalBatch.lotNumber}`}
                className="mx-auto w-48 h-48 border border-slate-200 rounded-lg p-2 bg-white"
              />
            )}
            <div className="text-xs text-slate-600 space-y-1">
              <div>
                Lot: <span className="font-mono font-semibold">{qrModalBatch.lotNumber}</span> ·
                Expiry: <span className="font-mono">{formatDate(qrModalBatch.expiryDate)}</span>
              </div>
              <div>
                Token: <code className="font-mono text-slate-800">{qrModalBatch.qrToken}</code>
              </div>
              <div>
                Available: <span className="font-semibold">{qrModalBatch.availableQuantity}</span> ·
                Sell: <span className="font-semibold">{formatCurrency(qrModalBatch.sellingPrice)}</span>
              </div>
            </div>
            <div className="flex justify-center gap-2 pt-2">
              <button
                type="button"
                onClick={() => void inventoryApi.downloadBatchQrLabel(qrModalBatch.id)}
                className="px-4 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
              >
                Download PDF Shelf Label
              </button>
              {isAdmin && (
                <button
                  type="button"
                  onClick={async () => {
                    const updated = await inventoryApi.regenerateQr(qrModalBatch.id);
                    await openQrModal(updated);
                    setNotice('QR token regenerated.');
                    await loadCurrentTab();
                  }}
                  className="px-4 py-2 text-xs font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg cursor-pointer"
                >
                  Regenerate QR
                </button>
              )}
            </div>
          </div>
        )}
      </Modal>

      <Modal
        open={Boolean(adjustBatch)}
        onClose={() => setAdjustBatch(null)}
        title={adjustBatch ? `Stock Adjustment · ${adjustBatch.lotNumber}` : 'Stock Adjustment'}
        maxWidth="max-w-md"
      >
        <form onSubmit={handleSubmitAdjustment} className="space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Adjustment Type *
            </label>
            <select
              value={adjType}
              onChange={(e) => setAdjType(e.target.value as StockAdjustmentType)}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
            >
              <option value="DAMAGE">Damage Write-Off</option>
              <option value="EXPIRY_WRITE_OFF">Expiry Write-Off</option>
              <option value="STOCK_IN">Manual Stock In (+)</option>
              <option value="STOCK_OUT">Manual Stock Out (-)</option>
            </select>
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Quantity *</label>
            <input
              type="number"
              required
              min="1"
              value={adjQty}
              onChange={(e) => setAdjQty(e.target.value)}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Reason / Remarks *
            </label>
            <input
              type="text"
              required
              minLength={3}
              value={adjRemarks}
              onChange={(e) => setAdjRemarks(e.target.value)}
              placeholder="Explain stock discrepancy or write-off"
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setAdjustBatch(null)}
              className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
            >
              Apply Adjustment
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        open={batchModalOpen}
        onClose={() => setBatchModalOpen(false)}
        title="Add Direct Product Batch"
      >
        <form onSubmit={handleCreateBatch} className="space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Product *</label>
            <select
              required
              value={batchForm.productId}
              onChange={(e) => setBatchForm((f) => ({ ...f, productId: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
            >
              <option value="">Select product</option>
              {allProducts.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} ({p.brand}) · {p.barcode}
                </option>
              ))}
            </select>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Lot No *</label>
              <input
                type="text"
                required
                value={batchForm.lotNumber}
                onChange={(e) => setBatchForm((f) => ({ ...f, lotNumber: e.target.value }))}
                className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Mfg Date</label>
              <input
                type="date"
                value={batchForm.manufacturingDate}
                onChange={(e) => setBatchForm((f) => ({ ...f, manufacturingDate: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Expiry Date *</label>
              <input
                type="date"
                required
                value={batchForm.expiryDate}
                onChange={(e) => setBatchForm((f) => ({ ...f, expiryDate: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">MRP (₹) *</label>
              <input
                type="number"
                required
                step="0.01"
                min="0"
                value={batchForm.mrp}
                onChange={(e) => setBatchForm((f) => ({ ...f, mrp: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Selling Price (₹)
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                value={batchForm.sellingPrice}
                onChange={(e) => setBatchForm((f) => ({ ...f, sellingPrice: e.target.value }))}
                placeholder="Default MRP"
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Cost (₹) *</label>
              <input
                type="number"
                required
                step="0.01"
                min="0"
                value={batchForm.purchaseCost}
                onChange={(e) => setBatchForm((f) => ({ ...f, purchaseCost: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Qty *</label>
              <input
                type="number"
                required
                min="1"
                value={batchForm.receivedQuantity}
                onChange={(e) => setBatchForm((f) => ({ ...f, receivedQuantity: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setBatchModalOpen(false)}
              className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
            >
              Save Batch
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
