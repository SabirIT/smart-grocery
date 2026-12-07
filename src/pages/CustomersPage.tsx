import { useEffect, useState, type FormEvent } from 'react';
import { Plus, Pencil, Wallet } from 'lucide-react';
import { customersApi, paymentsApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type { CustomerDueSummaryResponse, CustomerResponse } from '../types/api';
import { formatCurrency, formatDate } from '../utils/format';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

export default function CustomersPage({ isAdmin }: { isAdmin: boolean }) {
  const [customers, setCustomers] = useState<CustomerResponse[]>([]);
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<CustomerResponse | null>(null);
  const [form, setForm] = useState({ name: '', phone: '', address: '' });

  const [dueModal, setDueModal] = useState<CustomerDueSummaryResponse | null>(null);

  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadCustomers() {
    setLoading(true);
    setError(null);
    try {
      const res = await customersApi.list({
        search: search.trim() || undefined,
        page,
        size: 15,
      });
      setCustomers(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load customers.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadCustomers();
  }, [page]);

  function openNew() {
    setEditing(null);
    setForm({ name: '', phone: '', address: '' });
    setModalOpen(true);
  }

  function openEdit(c: CustomerResponse) {
    setEditing(c);
    setForm({ name: c.name, phone: c.phone, address: c.address ?? '' });
    setModalOpen(true);
  }

  async function handleSave(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const payload = {
        name: form.name.trim(),
        phone: form.phone.trim(),
        address: form.address.trim() || undefined,
      };
      if (editing) {
        await customersApi.update(editing.id, payload);
        setNotice(`Customer "${payload.name}" updated.`);
      } else {
        await customersApi.create(payload);
        setNotice(`Customer "${payload.name}" registered.`);
      }
      setModalOpen(false);
      await loadCustomers();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save customer.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleInspectDue(customerId: number) {
    setError(null);
    try {
      const dueSummary = await paymentsApi.getCustomerDueSummary(customerId);
      setDueModal(dueSummary);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load customer ledger.'));
    }
  }

  async function handleToggle(c: CustomerResponse) {
    setError(null);
    try {
      await customersApi.updateStatus(c.id, !c.active);
      setNotice(`Customer "${c.name}" ${!c.active ? 'activated' : 'deactivated'}.`);
      await loadCustomers();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to update customer status.'));
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Customers & Credit Profiles"
        subtitle="Manage registered shoppers, phone lookup, and open invoice credit balances."
        actions={
          <button
            type="button"
            onClick={openNew}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            Register Customer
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
              void loadCustomers();
            }
          }}
          placeholder="Search customer name or phone..."
          className="flex-1 px-3 py-2 text-sm border border-slate-300 rounded-lg"
        />
        <button
          type="button"
          onClick={() => {
            setPage(0);
            void loadCustomers();
          }}
          className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
        >
          Search
        </button>
      </div>

      {customers.length === 0 && !loading ? (
        <EmptyState title="No customers found" description="Register regular customers for credit billing." />
      ) : (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Customer</th>
                  <th className="text-left px-4 py-2.5 font-medium">Phone</th>
                  <th className="text-left px-4 py-2.5 font-medium">Registered</th>
                  <th className="text-left px-4 py-2.5 font-medium">Status</th>
                  <th className="text-right px-4 py-2.5 font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {customers.map((c) => (
                  <tr key={c.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{c.name}</div>
                      <div className="text-xs text-slate-500">{c.address || '—'}</div>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">{c.phone}</td>
                    <td className="px-4 py-3 font-mono text-xs">{formatDate(c.registrationDate)}</td>
                    <td className="px-4 py-3">
                      <StatusText
                        label={c.active ? 'Active' : 'Inactive'}
                        tone={c.active ? 'success' : 'neutral'}
                      />
                    </td>
                    <td className="px-4 py-3 text-right whitespace-nowrap space-x-2">
                      <button
                        type="button"
                        onClick={() => void handleInspectDue(c.id)}
                        className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-800 cursor-pointer"
                      >
                        <Wallet className="w-3.5 h-3.5" />
                        Dues
                      </button>
                      <button
                        type="button"
                        onClick={() => openEdit(c)}
                        className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                      >
                        <Pencil className="w-3.5 h-3.5" />
                        Edit
                      </button>
                      {isAdmin && (
                        <button
                          type="button"
                          onClick={() => void handleToggle(c)}
                          className="text-xs font-medium text-slate-600 hover:text-slate-900 cursor-pointer"
                        >
                          {c.active ? 'Deactivate' : 'Activate'}
                        </button>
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
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? `Edit Customer · ${editing.name}` : 'Register Customer'}
        maxWidth="max-w-md"
      >
        <form onSubmit={handleSave} className="space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Full Name *</label>
            <input
              type="text"
              required
              minLength={2}
              value={form.name}
              onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Phone *</label>
            <input
              type="tel"
              required
              value={form.phone}
              onChange={(e) => setForm((f) => ({ ...f, phone: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Address</label>
            <textarea
              rows={2}
              value={form.address}
              onChange={(e) => setForm((f) => ({ ...f, address: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setModalOpen(false)}
              className="px-4 py-2 text-sm text-slate-700 bg-slate-100 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
            >
              {saving ? 'Saving...' : 'Save Customer'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(dueModal)}
        onClose={() => setDueModal(null)}
        title={dueModal ? `Credit Summary · ${dueModal.customerName}` : 'Credit Summary'}
      >
        {dueModal && (
          <div className="space-y-4">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs bg-slate-50 border border-slate-200 rounded-lg p-3">
              <div>
                <div className="text-slate-500">Net Billed</div>
                <div className="font-mono font-semibold mt-0.5">
                  {formatCurrency(dueModal.netBilledAmount)}
                </div>
              </div>
              <div>
                <div className="text-slate-500">Total Paid</div>
                <div className="font-mono text-emerald-700 font-semibold mt-0.5">
                  {formatCurrency(dueModal.totalPaidAmount)}
                </div>
              </div>
              <div>
                <div className="text-slate-500">Returns</div>
                <div className="font-mono mt-0.5">
                  {formatCurrency(dueModal.totalReturnsAmount)}
                </div>
              </div>
              <div>
                <div className="text-slate-500">Outstanding Due</div>
                <div className="font-mono font-bold text-amber-700 mt-0.5">
                  {formatCurrency(dueModal.outstandingDue)}
                </div>
              </div>
            </div>

            {dueModal.openInvoices.length === 0 ? (
              <p className="text-sm text-slate-500 text-center py-4">
                No unpaid invoices for this customer.
              </p>
            ) : (
              <div className="border border-slate-200 rounded-lg overflow-hidden">
                <table className="w-full text-xs">
                  <thead className="bg-slate-50 uppercase text-slate-500 border-b border-slate-200">
                    <tr>
                      <th className="text-left px-3 py-2">Invoice</th>
                      <th className="text-right px-3 py-2">Total</th>
                      <th className="text-right px-3 py-2">Paid</th>
                      <th className="text-right px-3 py-2">Open Due</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {dueModal.openInvoices.map((inv) => (
                      <tr key={inv.saleId}>
                        <td className="px-3 py-2 font-mono">{inv.invoiceNumber}</td>
                        <td className="px-3 py-2 text-right font-mono">
                          {formatCurrency(inv.grandTotal)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono">
                          {formatCurrency(inv.paidAmount)}
                        </td>
                        <td className="px-3 py-2 text-right font-mono font-semibold text-amber-700">
                          {formatCurrency(inv.dueAmount)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}
      </Modal>
    </div>
  );
}
