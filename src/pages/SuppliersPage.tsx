import { useEffect, useState, type FormEvent } from 'react';
import { Plus, Pencil } from 'lucide-react';
import { paymentsApi, suppliersApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type { SupplierResponse } from '../types/api';
import { formatCurrency } from '../utils/format';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

export default function SuppliersPage() {
  const [suppliers, setSuppliers] = useState<SupplierResponse[]>([]);
  const [payableMap, setPayableMap] = useState<Record<number, number>>({});
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [totalElements, setTotalElements] = useState(0);

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<SupplierResponse | null>(null);
  const [form, setForm] = useState({ name: '', contactNumber: '', email: '', address: '' });

  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadSuppliers() {
    setLoading(true);
    setError(null);
    try {
      const [supRes, duesRes] = await Promise.all([
        suppliersApi.list({ search: search.trim() || undefined, page, size: 15 }),
        paymentsApi.listSuppliersWithDues(),
      ]);
      setSuppliers(supRes.content);
      setTotalPages(supRes.totalPages);
      setTotalElements(supRes.totalElements);
      const map: Record<number, number> = {};
      for (const d of duesRes) {
        map[d.supplierId] = d.outstandingPayable;
      }
      setPayableMap(map);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load suppliers.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadSuppliers();
  }, [page]);

  function openNew() {
    setEditing(null);
    setForm({ name: '', contactNumber: '', email: '', address: '' });
    setModalOpen(true);
  }

  function openEdit(s: SupplierResponse) {
    setEditing(s);
    setForm({
      name: s.name,
      contactNumber: s.contactNumber,
      email: s.email ?? '',
      address: s.address ?? '',
    });
    setModalOpen(true);
  }

  async function handleSave(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const payload = {
        name: form.name.trim(),
        contactNumber: form.contactNumber.trim(),
        email: form.email.trim() || undefined,
        address: form.address.trim() || undefined,
      };
      if (editing) {
        await suppliersApi.update(editing.id, payload);
        setNotice(`Supplier "${payload.name}" updated.`);
      } else {
        await suppliersApi.create(payload);
        setNotice(`Supplier "${payload.name}" added.`);
      }
      setModalOpen(false);
      await loadSuppliers();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save supplier.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleToggle(s: SupplierResponse) {
    setError(null);
    try {
      await suppliersApi.updateStatus(s.id, !s.active);
      setNotice(`Supplier "${s.name}" ${!s.active ? 'activated' : 'deactivated'}.`);
      await loadSuppliers();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to update supplier status.'));
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Suppliers & Payables"
        subtitle="Manage wholesale distributors, contact details, and open payable balances."
        actions={
          <button
            type="button"
            onClick={openNew}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            Add Supplier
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
              void loadSuppliers();
            }
          }}
          placeholder="Search supplier name, phone, or email..."
          className="flex-1 px-3 py-2 text-sm border border-slate-300 rounded-lg"
        />
        <button
          type="button"
          onClick={() => {
            setPage(0);
            void loadSuppliers();
          }}
          className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
        >
          Search
        </button>
      </div>

      {suppliers.length === 0 && !loading ? (
        <EmptyState title="No suppliers found" description="Add your first wholesale distributor." />
      ) : (
        <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                <tr>
                  <th className="text-left px-4 py-2.5 font-medium">Supplier</th>
                  <th className="text-left px-4 py-2.5 font-medium">Contact</th>
                  <th className="text-left px-4 py-2.5 font-medium">Email</th>
                  <th className="text-right px-4 py-2.5 font-medium">Open Payable</th>
                  <th className="text-left px-4 py-2.5 font-medium">Status</th>
                  <th className="text-right px-4 py-2.5 font-medium">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {suppliers.map((s) => (
                  <tr key={s.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{s.name}</div>
                      <div className="text-xs text-slate-500">{s.address || '—'}</div>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">{s.contactNumber}</td>
                    <td className="px-4 py-3 text-xs text-slate-600">{s.email || '—'}</td>
                    <td className="px-4 py-3 text-right font-mono tabular-nums font-semibold">
                      {formatCurrency(payableMap[s.id] ?? 0)}
                    </td>
                    <td className="px-4 py-3">
                      <StatusText
                        label={s.active ? 'Active' : 'Inactive'}
                        tone={s.active ? 'success' : 'neutral'}
                      />
                    </td>
                    <td className="px-4 py-3 text-right whitespace-nowrap space-x-2">
                      <button
                        type="button"
                        onClick={() => openEdit(s)}
                        className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                      >
                        <Pencil className="w-3.5 h-3.5" />
                        Edit
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleToggle(s)}
                        className="text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
                      >
                        {s.active ? 'Deactivate' : 'Activate'}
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
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editing ? `Edit Supplier · ${editing.name}` : 'Add Supplier'}
        maxWidth="max-w-md"
      >
        <form onSubmit={handleSave} className="space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Supplier Name *
            </label>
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
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Contact Number *
            </label>
            <input
              type="tel"
              required
              value={form.contactNumber}
              onChange={(e) => setForm((f) => ({ ...f, contactNumber: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Email</label>
            <input
              type="email"
              value={form.email}
              onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))}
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
              {saving ? 'Saving...' : 'Save Supplier'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
