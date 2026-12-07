import { useEffect, useState, type FormEvent } from 'react';
import { RefreshCw, Save } from 'lucide-react';
import { settingsApi } from '../api/modules';
import {
  fetchSystemHealth,
  getApiErrorMessage,
  type SystemHealthResponse,
} from '../api/client';
import type { StoreSettingResponse } from '../types/api';
import { formatDateTime } from '../utils/format';
import { AlertBanner, PageHeader } from '../components/UiPrimitives';

export default function SettingsPage({ isAdmin }: { isAdmin: boolean }) {
  const [settings, setSettings] = useState<StoreSettingResponse | null>(null);
  const [form, setForm] = useState({
    storeName: '',
    address: '',
    phone: '',
    gstin: '',
    nearExpiryDays: '30',
    defaultTaxPercent: '5.00',
  });

  const [health, setHealth] = useState<SystemHealthResponse | null>(null);
  const [checkingHealth, setCheckingHealth] = useState(false);

  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  useEffect(() => {
    settingsApi
      .get()
      .then((res) => {
        setSettings(res);
        setForm({
          storeName: res.storeName,
          address: res.address ?? '',
          phone: res.phone ?? '',
          gstin: res.gstin ?? '',
          nearExpiryDays: String(res.nearExpiryDays),
          defaultTaxPercent: String(res.defaultTaxPercent),
        });
      })
      .catch((err) => setError(getApiErrorMessage(err, 'Failed to load store settings.')));
  }, []);

  async function handleSave(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const updated = await settingsApi.update({
        storeName: form.storeName.trim(),
        address: form.address.trim() || undefined,
        phone: form.phone.trim() || undefined,
        gstin: form.gstin.trim() || undefined,
        nearExpiryDays: Number(form.nearExpiryDays),
        defaultTaxPercent: Number(form.defaultTaxPercent),
      });
      setSettings(updated);
      setNotice('Store configuration updated.');
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save store settings.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleCheckHealth() {
    setCheckingHealth(true);
    setError(null);
    try {
      setHealth(await fetchSystemHealth());
    } catch (err) {
      setError(getApiErrorMessage(err, 'Health check failed.'));
    } finally {
      setCheckingHealth(false);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Store Profile & System Settings"
        subtitle="Configure receipt header details, GSTIN, near-expiry alert threshold, and verify API connectivity."
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form
          onSubmit={handleSave}
          className="lg:col-span-2 bg-white border border-slate-200 rounded-xl p-6 space-y-4"
        >
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">Store Configuration</h3>
            {settings && (
              <span className="text-xs text-slate-500">
                Updated {formatDateTime(settings.updatedAt)}
              </span>
            )}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Store Name *
              </label>
              <input
                type="text"
                required
                disabled={!isAdmin}
                value={form.storeName}
                onChange={(e) => setForm((f) => ({ ...f, storeName: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg disabled:bg-slate-50"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Phone</label>
              <input
                type="text"
                disabled={!isAdmin}
                value={form.phone}
                onChange={(e) => setForm((f) => ({ ...f, phone: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg disabled:bg-slate-50"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Address</label>
            <textarea
              rows={2}
              disabled={!isAdmin}
              value={form.address}
              onChange={(e) => setForm((f) => ({ ...f, address: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg disabled:bg-slate-50"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">GSTIN</label>
              <input
                type="text"
                disabled={!isAdmin}
                value={form.gstin}
                onChange={(e) => setForm((f) => ({ ...f, gstin: e.target.value }))}
                className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg disabled:bg-slate-50"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Near-Expiry Days *
              </label>
              <input
                type="number"
                required
                min={1}
                max={365}
                disabled={!isAdmin}
                value={form.nearExpiryDays}
                onChange={(e) => setForm((f) => ({ ...f, nearExpiryDays: e.target.value }))}
                className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg disabled:bg-slate-50"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Default Tax (%) *
              </label>
              <input
                type="number"
                required
                step="0.01"
                min={0}
                max={100}
                disabled={!isAdmin}
                value={form.defaultTaxPercent}
                onChange={(e) => setForm((f) => ({ ...f, defaultTaxPercent: e.target.value }))}
                className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg disabled:bg-slate-50"
              />
            </div>
          </div>

          {isAdmin ? (
            <div className="pt-2 flex justify-end">
              <button
                type="submit"
                disabled={saving}
                className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
              >
                <Save className="w-4 h-4" />
                {saving ? 'Saving...' : 'Save Store Settings'}
              </button>
            </div>
          ) : (
            <p className="text-xs text-slate-500">
              Only Store Owners (Admin) can modify store settings.
            </p>
          )}
        </form>

        <section className="bg-white border border-slate-200 rounded-xl p-6 space-y-4">
          <h3 className="text-sm font-semibold text-slate-900">Backend & MySQL Check</h3>
          <p className="text-xs text-slate-600 leading-relaxed">
            Verify live Spring Boot API responsiveness and MySQL InnoDB database connectivity.
          </p>
          <button
            type="button"
            disabled={checkingHealth}
            onClick={() => void handleCheckHealth()}
            className="inline-flex items-center justify-center gap-2 w-full py-2 px-4 text-xs font-semibold text-white bg-slate-900 hover:bg-slate-800 rounded-lg disabled:opacity-50 cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${checkingHealth ? 'animate-spin' : ''}`} />
            {checkingHealth ? 'Checking...' : 'Check System Health'}
          </button>

          {health && (
            <div className="pt-3 border-t border-slate-200 space-y-1.5 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-500">Application</span>
                <span className="font-semibold text-slate-900">{health.application}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500">API Status</span>
                <span className="font-semibold text-emerald-700">{health.status}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500">Database</span>
                <span className="font-mono font-semibold text-emerald-700">{health.database}</span>
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
