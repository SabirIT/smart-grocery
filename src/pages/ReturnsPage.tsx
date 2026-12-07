import { useEffect, useState, type FormEvent } from 'react';
import { RotateCcw, Search, Eye } from 'lucide-react';
import { returnsApi, salesApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type {
  PaymentMethod,
  ProductReturnResponse,
  ReturnCondition,
  SaleResponse,
} from '../types/api';
import { formatCurrency, formatDateTime } from '../utils/format';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

interface ReturnDraftRow {
  saleItemId: number;
  productName: string;
  lotNumber: string;
  maxQty: number;
  unitPrice: number;
  selectedQty: number;
  condition: ReturnCondition;
}

export default function ReturnsPage() {
  const [returns, setReturns] = useState<ProductReturnResponse[]>([]);
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  // Process return modal
  const [processOpen, setProcessOpen] = useState(false);
  const [invoiceQuery, setInvoiceQuery] = useState('');
  const [loadedSale, setLoadedSale] = useState<SaleResponse | null>(null);
  const [draftRows, setDraftRows] = useState<ReturnDraftRow[]>([]);
  const [reason, setReason] = useState('');
  const [issueCashRefund, setIssueCashRefund] = useState(false);
  const [refundMethod, setRefundMethod] = useState<PaymentMethod>('CASH');
  const [refundReference, setRefundReference] = useState('');

  const [detail, setDetail] = useState<ProductReturnResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadReturns() {
    setLoading(true);
    setError(null);
    try {
      const res = await returnsApi.list({
        search: search.trim() || undefined,
        page,
        size: 15,
      });
      setReturns(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load returns history.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadReturns();
  }, [page]);

  async function handleLookupInvoice(e: FormEvent) {
    e.preventDefault();
    if (!invoiceQuery.trim()) return;
    setError(null);
    try {
      const sale = await salesApi.getByInvoiceNumber(invoiceQuery.trim());
      setLoadedSale(sale);
      setDraftRows(
        sale.items.map((item) => ({
          saleItemId: item.id,
          productName: item.productName,
          lotNumber: item.lotNumber,
          maxQty: item.quantity,
          unitPrice: item.lineTotal / Math.max(1, item.quantity),
          selectedQty: 0,
          condition: 'RESELLABLE',
        }))
      );
    } catch (err) {
      setLoadedSale(null);
      setDraftRows([]);
      setError(getApiErrorMessage(err, 'Invoice not found.'));
    }
  }

  async function handleSubmitReturn(e: FormEvent) {
    e.preventDefault();
    if (!loadedSale) return;
    const chosen = draftRows.filter((r) => r.selectedQty > 0);
    if (chosen.length === 0) {
      setError('Select a return quantity of at least 1 for one or more items.');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const created = await returnsApi.create({
        saleId: loadedSale.id,
        reason: reason.trim(),
        issueCashRefund,
        refundMethod: issueCashRefund ? refundMethod : undefined,
        refundReference: issueCashRefund ? refundReference.trim() || undefined : undefined,
        items: chosen.map((c) => ({
          saleItemId: c.saleItemId,
          quantity: c.selectedQty,
          condition: c.condition,
        })),
      });
      setProcessOpen(false);
      setLoadedSale(null);
      setDraftRows([]);
      setReason('');
      setNotice(
        `Return ${created.returnNumber} processed (${formatCurrency(created.totalRefundAmount)}).`
      );
      await loadReturns();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to process return.'));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Product Returns & Refunds"
        subtitle="Process invoice-linked returns as Resellable, Damaged, or Expired stock with automatic ledger adjustment."
        actions={
          <button
            type="button"
            onClick={() => {
              setLoadedSale(null);
              setDraftRows([]);
              setInvoiceQuery('');
              setReason('');
              setIssueCashRefund(false);
              setProcessOpen(true);
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
          >
            <RotateCcw className="w-4 h-4" />
            Process Return
          </button>
        }
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      <div className="bg-white border border-slate-200 rounded-xl p-4 flex items-center gap-3">
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              setPage(0);
              void loadReturns();
            }
          }}
          placeholder="Search return number or invoice..."
          className="flex-1 px-3 py-2 text-sm border border-slate-300 rounded-lg"
        />
        <button
          type="button"
          onClick={() => {
            setPage(0);
            void loadReturns();
          }}
          className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
        >
          Search
        </button>
      </div>

      {returns.length === 0 && !loading ? (
        <EmptyState
          title="No returns recorded"
          description="Processed customer product returns will appear here."
        />
      ) : (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Return No</th>
                  <th className="text-left px-4 py-2.5 font-medium">Invoice No</th>
                  <th className="text-left px-4 py-2.5 font-medium">Customer</th>
                  <th className="text-left px-4 py-2.5 font-medium">Reason</th>
                  <th className="text-right px-4 py-2.5 font-medium">Refund Value</th>
                  <th className="text-left px-4 py-2.5 font-medium">Date</th>
                  <th className="text-right px-4 py-2.5 font-medium">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {returns.map((r) => (
                  <tr key={r.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-mono text-xs font-semibold">{r.returnNumber}</td>
                    <td className="px-4 py-3 font-mono text-xs">{r.invoiceNumber}</td>
                    <td className="px-4 py-3 font-medium text-slate-900">{r.customerName}</td>
                    <td className="px-4 py-3 text-xs text-slate-600 max-w-xs truncate">
                      {r.reason}
                    </td>
                    <td className="px-4 py-3 text-right font-mono tabular-nums font-semibold">
                      {formatCurrency(r.totalRefundAmount)}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500">
                      {formatDateTime(r.returnDate)}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <button
                        type="button"
                        onClick={() => setDetail(r)}
                        className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        View
                      </button>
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
        open={processOpen}
        onClose={() => setProcessOpen(false)}
        title="Process Invoice Return"
        maxWidth="max-w-3xl"
      >
        <div className="space-y-4">
          <form onSubmit={handleLookupInvoice} className="flex gap-2">
            <div className="relative flex-1">
              <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                required
                value={invoiceQuery}
                onChange={(e) => setInvoiceQuery(e.target.value)}
                placeholder="Enter exact Invoice Number (e.g. INV-20261204-...)"
                className="w-full pl-9 pr-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
              />
            </div>
            <button
              type="submit"
              className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
            >
              Load Invoice
            </button>
          </form>

          {loadedSale && (
            <form onSubmit={handleSubmitReturn} className="space-y-4">
              <div className="p-3 bg-slate-50 border border-slate-200 rounded-lg text-xs flex flex-wrap justify-between gap-2">
                <span>
                  Customer: <strong>{loadedSale.customerName}</strong>
                </span>
                <span>
                  Grand Total: <strong className="font-mono">{formatCurrency(loadedSale.grandTotal)}</strong> · Paid:{' '}
                  <strong className="font-mono">{formatCurrency(loadedSale.paidAmount)}</strong>
                </span>
              </div>

              <div className="border border-slate-200 rounded-lg overflow-hidden">
                <table className="w-full text-xs">
                  <thead className="bg-slate-50 uppercase text-slate-500 border-b border-slate-200">
                    <tr>
                      <th className="text-left px-3 py-2">Product & Lot</th>
                      <th className="text-right px-3 py-2">Sold Qty</th>
                      <th className="text-center px-3 py-2">Return Qty</th>
                      <th className="text-left px-3 py-2">Condition</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {draftRows.map((row, idx) => (
                      <tr key={row.saleItemId}>
                        <td className="px-3 py-2">
                          <div className="font-medium text-slate-900">{row.productName}</div>
                          <div className="font-mono text-slate-500">{row.lotNumber}</div>
                        </td>
                        <td className="px-3 py-2 text-right font-mono">{row.maxQty}</td>
                        <td className="px-3 py-2 text-center">
                          <input
                            type="number"
                            min={0}
                            max={row.maxQty}
                            value={row.selectedQty}
                            onChange={(e) => {
                              const val = Math.max(
                                0,
                                Math.min(row.maxQty, Number(e.target.value) || 0)
                              );
                              setDraftRows((prev) =>
                                prev.map((r, i) => (i === idx ? { ...r, selectedQty: val } : r))
                              );
                            }}
                            className="w-16 px-2 py-1 text-center font-mono border border-slate-300 rounded"
                          />
                        </td>
                        <td className="px-3 py-2">
                          <select
                            value={row.condition}
                            onChange={(e) =>
                              setDraftRows((prev) =>
                                prev.map((r, i) =>
                                  i === idx
                                    ? { ...r, condition: e.target.value as ReturnCondition }
                                    : r
                                )
                              )
                            }
                            className="px-2 py-1 border border-slate-300 rounded bg-white"
                          >
                            <option value="RESELLABLE">Resellable (Restock)</option>
                            <option value="DAMAGED">Damaged</option>
                            <option value="EXPIRED">Expired</option>
                          </select>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Return Reason *
                </label>
                <input
                  type="text"
                  required
                  minLength={3}
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                  placeholder="e.g. Damaged seal or customer exchange"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                />
              </div>

              <div className="space-y-2">
                <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={issueCashRefund}
                    onChange={(e) => setIssueCashRefund(e.target.checked)}
                    className="rounded border-slate-300 text-emerald-700"
                  />
                  Issue outbound monetary refund (for paid invoices)
                </label>
                {issueCashRefund && (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <select
                      value={refundMethod}
                      onChange={(e) => setRefundMethod(e.target.value as PaymentMethod)}
                      className="px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
                    >
                      <option value="CASH">Cash Refund</option>
                      <option value="UPI">UPI Refund</option>
                      <option value="BANK_TRANSFER">Bank Transfer</option>
                    </select>
                    <input
                      type="text"
                      value={refundReference}
                      onChange={(e) => setRefundReference(e.target.value)}
                      placeholder="Refund reference (optional)"
                      className="px-3 py-2 text-sm border border-slate-300 rounded-lg"
                    />
                  </div>
                )}
              </div>

              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setProcessOpen(false)}
                  className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={saving}
                  className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
                >
                  {saving ? 'Processing...' : 'Confirm Return'}
                </button>
              </div>
            </form>
          )}
        </div>
      </Modal>

      <Modal
        open={Boolean(detail)}
        onClose={() => setDetail(null)}
        title={detail ? `Return ${detail.returnNumber}` : 'Return Details'}
      >
        {detail && (
          <div className="space-y-4">
            <div className="text-xs text-slate-600 flex justify-between">
              <span>Invoice: <strong className="font-mono">{detail.invoiceNumber}</strong></span>
              <span>Refund Total: <strong className="font-mono">{formatCurrency(detail.totalRefundAmount)}</strong></span>
            </div>
            <div className="border border-slate-200 rounded-lg overflow-hidden">
              <table className="w-full text-xs">
                <thead className="bg-slate-50 uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-3 py-2">Product</th>
                    <th className="text-left px-3 py-2">Lot</th>
                    <th className="text-left px-3 py-2">Condition</th>
                    <th className="text-right px-3 py-2">Qty</th>
                    <th className="text-right px-3 py-2">Refund</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {detail.items.map((it) => (
                    <tr key={it.id}>
                      <td className="px-3 py-2 font-medium">{it.productName}</td>
                      <td className="px-3 py-2 font-mono">{it.lotNumber}</td>
                      <td className="px-3 py-2">
                        <StatusText
                          label={it.itemCondition}
                          tone={
                            it.itemCondition === 'RESELLABLE'
                              ? 'success'
                              : it.itemCondition === 'DAMAGED'
                                ? 'warning'
                                : 'danger'
                          }
                        />
                      </td>
                      <td className="px-3 py-2 text-right font-mono">{it.quantity}</td>
                      <td className="px-3 py-2 text-right font-mono font-semibold">
                        {formatCurrency(it.refundAmount)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
