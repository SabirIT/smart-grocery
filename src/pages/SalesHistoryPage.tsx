import { useEffect, useState } from 'react';
import { Eye, Printer } from 'lucide-react';
import { salesApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type { SaleResponse, SaleStatus } from '../types/api';
import { formatCurrency, formatDate, formatDateTime } from '../utils/format';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

export default function SalesHistoryPage() {
  const [sales, setSales] = useState<SaleResponse[]>([]);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [detail, setDetail] = useState<SaleResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function loadSales() {
    setLoading(true);
    setError(null);
    try {
      const res = await salesApi.list({
        search: search.trim() || undefined,
        status: statusFilter ? (statusFilter as SaleStatus) : undefined,
        fromDate: fromDate || undefined,
        toDate: toDate || undefined,
        page,
        size: 15,
      });
      setSales(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load sales invoices.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadSales();
  }, [page, statusFilter]);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Sales Invoices & Receipts"
        subtitle="Inspect completed bills, customer dues status, embedded GST totals, and regenerate PDF receipts."
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}

      <div className="bg-white border border-slate-200 rounded-xl p-4 flex flex-wrap items-center gap-3">
        <input
          type="text"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              setPage(0);
              void loadSales();
            }
          }}
          placeholder="Search invoice no or customer..."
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
          <option value="COMPLETED">Completed</option>
          <option value="PARTIALLY_RETURNED">Partially Returned</option>
          <option value="RETURNED">Returned</option>
        </select>
        <input
          type="date"
          value={fromDate}
          onChange={(e) => setFromDate(e.target.value)}
          className="px-2.5 py-2 text-xs border border-slate-300 rounded-lg"
        />
        <input
          type="date"
          value={toDate}
          onChange={(e) => setToDate(e.target.value)}
          className="px-2.5 py-2 text-xs border border-slate-300 rounded-lg"
        />
        <button
          type="button"
          onClick={() => {
            setPage(0);
            void loadSales();
          }}
          className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
        >
          Filter
        </button>
      </div>

      {sales.length === 0 && !loading ? (
        <EmptyState title="No sales invoices found" description="Completed POS sales appear here." />
      ) : (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Invoice No</th>
                  <th className="text-left px-4 py-2.5 font-medium">Date</th>
                  <th className="text-left px-4 py-2.5 font-medium">Customer</th>
                  <th className="text-right px-4 py-2.5 font-medium">Grand Total</th>
                  <th className="text-right px-4 py-2.5 font-medium">Due</th>
                  <th className="text-left px-4 py-2.5 font-medium">Status</th>
                  <th className="text-right px-4 py-2.5 font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {sales.map((s) => (
                  <tr key={s.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-slate-900">
                      {s.invoiceNumber}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">
                      {formatDateTime(s.saleDate)}
                    </td>
                    <td className="px-4 py-3 font-medium text-slate-900">{s.customerName}</td>
                    <td className="px-4 py-3 text-right font-mono tabular-nums font-semibold">
                      {formatCurrency(s.grandTotal)}
                    </td>
                    <td
                      className={`px-4 py-3 text-right font-mono tabular-nums ${
                        s.dueAmount > 0 ? 'text-amber-700 font-semibold' : 'text-slate-500'
                      }`}
                    >
                      {formatCurrency(s.dueAmount)}
                    </td>
                    <td className="px-4 py-3">
                      <StatusText
                        label={s.saleStatus}
                        tone={
                          s.saleStatus === 'COMPLETED'
                            ? 'success'
                            : s.saleStatus === 'PARTIALLY_RETURNED'
                              ? 'warning'
                              : 'danger'
                        }
                      />
                    </td>
                    <td className="px-4 py-3 text-right whitespace-nowrap space-x-2">
                      <button
                        type="button"
                        onClick={() => setDetail(s)}
                        className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        Details
                      </button>
                      <button
                        type="button"
                        onClick={() => void salesApi.downloadReceiptPdf(s.id, s.invoiceNumber)}
                        className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-800 cursor-pointer"
                      >
                        <Printer className="w-3.5 h-3.5" />
                        PDF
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
        open={Boolean(detail)}
        onClose={() => setDetail(null)}
        title={detail ? `Invoice ${detail.invoiceNumber}` : 'Invoice Details'}
        maxWidth="max-w-3xl"
      >
        {detail && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs bg-slate-50 border border-slate-200 rounded-lg p-3">
              <div>
                <div className="text-slate-500">Customer</div>
                <div className="font-semibold text-slate-900 mt-0.5">{detail.customerName}</div>
              </div>
              <div>
                <div className="text-slate-500">Cashier</div>
                <div className="font-mono mt-0.5">{detail.cashierUsername}</div>
              </div>
              <div>
                <div className="text-slate-500">Embedded GST</div>
                <div className="font-mono mt-0.5">{formatCurrency(detail.taxAmount)}</div>
              </div>
              <div>
                <div className="text-slate-500">Paid / Due</div>
                <div className="font-mono font-semibold mt-0.5">
                  {formatCurrency(detail.paidAmount)} / {formatCurrency(detail.dueAmount)}
                </div>
              </div>
            </div>

            <div className="overflow-x-auto border border-slate-200 rounded-lg">
              <table className="w-full text-xs">
                <thead className="bg-slate-50 uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-3 py-2">Product</th>
                    <th className="text-left px-3 py-2">Lot / Exp</th>
                    <th className="text-right px-3 py-2">Qty</th>
                    <th className="text-right px-3 py-2">Unit Sell</th>
                    <th className="text-right px-3 py-2">GST</th>
                    <th className="text-right px-3 py-2">Line Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {detail.items.map((item) => (
                    <tr key={item.id}>
                      <td className="px-3 py-2 font-medium">{item.productName}</td>
                      <td className="px-3 py-2 font-mono">
                        {item.lotNumber} · {formatDate(item.expiryDate)}
                      </td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums">{item.quantity}</td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums">
                        {formatCurrency(item.unitSellingPrice)}
                      </td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums">
                        {formatCurrency(item.taxAmount)} ({item.taxRateSnapshot}%)
                      </td>
                      <td className="px-3 py-2 text-right font-mono tabular-nums font-semibold">
                        {formatCurrency(item.lineTotal)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="flex justify-end">
              <button
                type="button"
                onClick={() => void salesApi.downloadReceiptPdf(detail.id, detail.invoiceNumber)}
                className="inline-flex items-center gap-1.5 px-4 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
              >
                <Printer className="w-4 h-4" />
                Download Receipt PDF
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
