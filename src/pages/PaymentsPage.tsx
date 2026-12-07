import { useEffect, useState, type FormEvent } from 'react';
import { CreditCard } from 'lucide-react';
import { paymentsApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type {
  CustomerDueSummaryResponse,
  PaymentMethod,
  PaymentResponse,
  SupplierDueSummaryResponse,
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

type PaymentsTab = 'customers' | 'suppliers' | 'ledger';

export default function PaymentsPage({ isAdmin }: { isAdmin: boolean }) {
  const [tab, setTab] = useState<PaymentsTab>('customers');
  const [customerDues, setCustomerDues] = useState<CustomerDueSummaryResponse[]>([]);
  const [supplierDues, setSupplierDues] = useState<SupplierDueSummaryResponse[]>([]);
  const [ledger, setLedger] = useState<PaymentResponse[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  // Payment modal
  const [collectCustomer, setCollectCustomer] = useState<CustomerDueSummaryResponse | null>(null);
  const [paySupplier, setPaySupplier] = useState<SupplierDueSummaryResponse | null>(null);
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState<PaymentMethod>('CASH');
  const [reference, setReference] = useState('');
  const [notes, setNotes] = useState('');
  const [manualMode, setManualMode] = useState(false);
  const [allocInputs, setAllocInputs] = useState<Record<number, string>>({});

  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadCurrent() {
    setLoading(true);
    setError(null);
    try {
      if (tab === 'customers') {
        setCustomerDues(await paymentsApi.listCustomersWithDues());
      } else if (tab === 'suppliers' && isAdmin) {
        setSupplierDues(await paymentsApi.listSuppliersWithDues());
      } else if (tab === 'ledger' && isAdmin) {
        const res = await paymentsApi.listAll({ page, size: 15 });
        setLedger(res.content);
        setTotalPages(res.totalPages);
        setTotalElements(res.totalElements);
      }
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load payment records.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadCurrent();
  }, [tab, page]);

  function openCustomerModal(d: CustomerDueSummaryResponse) {
    setPaySupplier(null);
    setCollectCustomer(d);
    setAmount(String(d.outstandingDue));
    setMethod('CASH');
    setReference('');
    setNotes('');
    setManualMode(false);
    setAllocInputs({});
  }

  function openSupplierModal(d: SupplierDueSummaryResponse) {
    setCollectCustomer(null);
    setPaySupplier(d);
    setAmount(String(d.outstandingPayable));
    setMethod('BANK_TRANSFER');
    setReference('');
    setNotes('');
    setManualMode(false);
    setAllocInputs({});
  }

  async function handleSubmitPayment(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const allocations = manualMode
        ? Object.entries(allocInputs)
            .map(([id, val]) => ({ targetId: Number(id), amount: Number(val) || 0 }))
            .filter((a) => a.amount > 0)
        : undefined;

      if (collectCustomer) {
        await paymentsApi.recordCustomerPayment({
          customerId: collectCustomer.customerId,
          amount: Number(amount),
          paymentMethod: method,
          transactionReference: reference.trim() || undefined,
          notes: notes.trim() || undefined,
          allocations,
        });
        setNotice(
          `Collected ${formatCurrency(Number(amount))} from ${collectCustomer.customerName}.`
        );
        setCollectCustomer(null);
      } else if (paySupplier) {
        await paymentsApi.recordSupplierPayment({
          supplierId: paySupplier.supplierId,
          amount: Number(amount),
          paymentMethod: method,
          transactionReference: reference.trim() || undefined,
          notes: notes.trim() || undefined,
          allocations,
        });
        setNotice(
          `Paid ${formatCurrency(Number(amount))} to ${paySupplier.supplierName}.`
        );
        setPaySupplier(null);
      }
      await loadCurrent();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Payment recording failed.'));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Payments & Credit Settlement"
        subtitle="Settle customer credit balances and track supplier invoice payouts with FIFO or manual bill allocation."
      />

      <div className="flex items-center gap-2 border-b border-slate-200">
        <button
          type="button"
          onClick={() => setTab('customers')}
          className={`px-4 py-2.5 text-sm font-medium border-b-2 -mb-px cursor-pointer ${
            tab === 'customers'
              ? 'border-emerald-700 text-emerald-700'
              : 'border-transparent text-slate-600 hover:text-slate-900'
          }`}
        >
          Customer Receivables
        </button>
        {isAdmin && (
          <>
            <button
              type="button"
              onClick={() => setTab('suppliers')}
              className={`px-4 py-2.5 text-sm font-medium border-b-2 -mb-px cursor-pointer ${
                tab === 'suppliers'
                  ? 'border-emerald-700 text-emerald-700'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              Supplier Payables
            </button>
            <button
              type="button"
              onClick={() => {
                setPage(0);
                setTab('ledger');
              }}
              className={`px-4 py-2.5 text-sm font-medium border-b-2 -mb-px cursor-pointer ${
                tab === 'ledger'
                  ? 'border-emerald-700 text-emerald-700'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              Full Payment Ledger
            </button>
          </>
        )}
      </div>

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      {tab === 'customers' &&
        (customerDues.length === 0 && !loading ? (
          <EmptyState
            title="No outstanding customer dues"
            description="All registered customer bills are settled."
          />
        ) : (
          <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-4 py-2.5 font-medium">Customer</th>
                    <th className="text-left px-4 py-2.5 font-medium">Phone</th>
                    <th className="text-right px-4 py-2.5 font-medium">Net Billed</th>
                    <th className="text-right px-4 py-2.5 font-medium">Paid</th>
                    <th className="text-right px-4 py-2.5 font-medium">Open Due</th>
                    <th className="text-right px-4 py-2.5 font-medium">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {customerDues.map((d) => (
                    <tr key={d.customerId} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-medium text-slate-900">{d.customerName}</td>
                      <td className="px-4 py-3 font-mono text-xs">{d.customerPhone}</td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums">
                        {formatCurrency(d.netBilledAmount)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums text-emerald-700">
                        {formatCurrency(d.totalPaidAmount)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums font-bold text-amber-700">
                        {formatCurrency(d.outstandingDue)}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => openCustomerModal(d)}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
                        >
                          <CreditCard className="w-3.5 h-3.5" />
                          Collect
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        ))}

      {tab === 'suppliers' &&
        isAdmin &&
        (supplierDues.length === 0 && !loading ? (
          <EmptyState
            title="No outstanding supplier payables"
            description="All confirmed supplier purchase bills are settled."
          />
        ) : (
          <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-4 py-2.5 font-medium">Supplier</th>
                    <th className="text-left px-4 py-2.5 font-medium">Contact</th>
                    <th className="text-right px-4 py-2.5 font-medium">Confirmed Bills</th>
                    <th className="text-right px-4 py-2.5 font-medium">Paid</th>
                    <th className="text-right px-4 py-2.5 font-medium">Payable Due</th>
                    <th className="text-right px-4 py-2.5 font-medium">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {supplierDues.map((d) => (
                    <tr key={d.supplierId} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-medium text-slate-900">{d.supplierName}</td>
                      <td className="px-4 py-3 font-mono text-xs">{d.contactNumber}</td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums">
                        {formatCurrency(d.totalConfirmedPurchases)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums text-emerald-700">
                        {formatCurrency(d.totalPaidAmount)}
                      </td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums font-bold text-red-700">
                        {formatCurrency(d.outstandingPayable)}
                      </td>
                      <td className="px-4 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => openSupplierModal(d)}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold text-white bg-slate-900 hover:bg-slate-800 rounded-lg cursor-pointer"
                        >
                          Record Payout
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        ))}

      {tab === 'ledger' && isAdmin && (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Date</th>
                  <th className="text-left px-4 py-2.5 font-medium">Party</th>
                  <th className="text-left px-4 py-2.5 font-medium">Direction</th>
                  <th className="text-left px-4 py-2.5 font-medium">Method</th>
                  <th className="text-right px-4 py-2.5 font-medium">Amount</th>
                  <th className="text-left px-4 py-2.5 font-medium">Reference</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {ledger.map((p) => (
                  <tr key={p.id}>
                    <td className="px-4 py-3 text-xs text-slate-500">
                      {formatDateTime(p.paymentDate)}
                    </td>
                    <td className="px-4 py-3 font-medium text-slate-900">
                      {p.customerName || p.supplierName || '—'}
                      <span className="ml-1.5 text-xs text-slate-500">({p.partyType})</span>
                    </td>
                    <td className="px-4 py-3">
                      <StatusText
                        label={p.direction}
                        tone={p.direction === 'INBOUND' ? 'success' : 'warning'}
                      />
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">{p.paymentMethod}</td>
                    <td className="px-4 py-3 text-right font-mono tabular-nums font-semibold">
                      {formatCurrency(p.amount)}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-600">
                      {p.transactionReference || p.notes || '—'}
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
        open={Boolean(collectCustomer || paySupplier)}
        onClose={() => {
          setCollectCustomer(null);
          setPaySupplier(null);
        }}
        title={
          collectCustomer
            ? `Collect Payment · ${collectCustomer.customerName}`
            : paySupplier
              ? `Record Supplier Payout · ${paySupplier.supplierName}`
              : 'Payment'
        }
      >
        {(collectCustomer || paySupplier) && (
          <form onSubmit={handleSubmitPayment} className="space-y-4">
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Amount (₹) *
                </label>
                <input
                  type="number"
                  required
                  step="0.01"
                  min="0.01"
                  max={
                    collectCustomer
                      ? collectCustomer.outstandingDue
                      : paySupplier?.outstandingPayable
                  }
                  value={amount}
                  onChange={(e) => setAmount(e.target.value)}
                  className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Payment Method *
                </label>
                <select
                  value={method}
                  onChange={(e) => setMethod(e.target.value as PaymentMethod)}
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
                >
                  <option value="CASH">Cash</option>
                  <option value="UPI">UPI</option>
                  <option value="BANK_TRANSFER">Bank Transfer</option>
                </select>
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Transaction Reference
                </label>
                <input
                  type="text"
                  value={reference}
                  onChange={(e) => setReference(e.target.value)}
                  placeholder="Optional reference"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">Notes</label>
                <input
                  type="text"
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                />
              </div>
            </div>

            <div className="space-y-2 pt-2 border-t border-slate-200">
              <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700 cursor-pointer">
                <input
                  type="checkbox"
                  checked={manualMode}
                  onChange={(e) => setManualMode(e.target.checked)}
                  className="rounded border-slate-300 text-emerald-700"
                />
                Manually specify bill allocation (leave unchecked for automatic FIFO)
              </label>

              {manualMode && (
                <div className="border border-slate-200 rounded-lg overflow-hidden">
                  <table className="w-full text-xs">
                    <thead className="bg-slate-50 uppercase text-slate-500 border-b border-slate-200">
                      <tr>
                        <th className="text-left px-3 py-2">Document</th>
                        <th className="text-right px-3 py-2">Open Due</th>
                        <th className="text-right px-3 py-2">Allocate (₹)</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200">
                      {collectCustomer?.openInvoices.map((inv) => (
                        <tr key={inv.saleId}>
                          <td className="px-3 py-2 font-mono">{inv.invoiceNumber}</td>
                          <td className="px-3 py-2 text-right font-mono">
                            {formatCurrency(inv.dueAmount)}
                          </td>
                          <td className="px-3 py-2 text-right">
                            <input
                              type="number"
                              min="0"
                              max={inv.dueAmount}
                              step="0.01"
                              value={allocInputs[inv.saleId] ?? ''}
                              onChange={(e) =>
                                setAllocInputs((prev) => ({
                                  ...prev,
                                  [inv.saleId]: e.target.value,
                                }))
                              }
                              className="w-24 px-2 py-1 text-right font-mono border border-slate-300 rounded"
                            />
                          </td>
                        </tr>
                      ))}
                      {paySupplier?.openPurchases.map((pur) => (
                        <tr key={pur.purchaseId}>
                          <td className="px-3 py-2 font-mono">{pur.purchaseNumber}</td>
                          <td className="px-3 py-2 text-right font-mono">
                            {formatCurrency(pur.dueAmount)}
                          </td>
                          <td className="px-3 py-2 text-right">
                            <input
                              type="number"
                              min="0"
                              max={pur.dueAmount}
                              step="0.01"
                              value={allocInputs[pur.purchaseId] ?? ''}
                              onChange={(e) =>
                                setAllocInputs((prev) => ({
                                  ...prev,
                                  [pur.purchaseId]: e.target.value,
                                }))
                              }
                              className="w-24 px-2 py-1 text-right font-mono border border-slate-300 rounded"
                            />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => {
                  setCollectCustomer(null);
                  setPaySupplier(null);
                }}
                className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={saving}
                className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
              >
                {saving ? 'Recording...' : 'Record Payment'}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
}
