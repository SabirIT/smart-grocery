import { useState, type FormEvent } from 'react';
import { Store, ShieldCheck, LogIn, RefreshCw } from 'lucide-react';
import { authApi } from '../api/modules';
import {
  API_BASE_URL,
  fetchSystemHealth,
  getApiErrorMessage,
  type SystemHealthResponse,
} from '../api/client';
import type { UserResponse } from '../types/api';
import { AlertBanner } from '../components/UiPrimitives';

interface AuthGateProps {
  adminSetupRequired: boolean;
  onAuthenticated: (user: UserResponse) => void;
  onSetupStatusReload: () => Promise<void>;
}

export default function AuthGate({
  adminSetupRequired,
  onAuthenticated,
  onSetupStatusReload,
}: AuthGateProps) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [health, setHealth] = useState<SystemHealthResponse | null>(null);
  const [checkingHealth, setCheckingHealth] = useState(false);

  async function handleLogin(e: FormEvent) {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const res = await authApi.login({ username: username.trim(), password });
      onAuthenticated(res.user);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Invalid username or password.'));
    } finally {
      setSubmitting(false);
    }
  }

  async function handleSetupAdmin(e: FormEvent) {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const res = await authApi.setupAdmin({
        fullName: fullName.trim(),
        username: username.trim(),
        email: email.trim(),
        phone: phone.trim() || undefined,
        password,
      });
      onAuthenticated(res.user);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to create initial owner account.'));
      await onSetupStatusReload();
    } finally {
      setSubmitting(false);
    }
  }

  async function handleHealthCheck() {
    setCheckingHealth(true);
    setError(null);
    try {
      const res = await fetchSystemHealth();
      setHealth(res);
    } catch (err) {
      setHealth(null);
      setError(getApiErrorMessage(err, `Cannot connect to ${API_BASE_URL}`));
    } finally {
      setCheckingHealth(false);
    }
  }

  return (
    <div className="min-h-screen bg-slate-50 flex flex-col items-center justify-center p-4">
      <div className="w-full max-w-md bg-white border border-slate-200 rounded-xl p-6 sm:p-8 space-y-6">
        <div className="flex items-start justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-lg bg-emerald-700 text-white flex items-center justify-center shrink-0">
              {adminSetupRequired ? (
                <ShieldCheck className="w-5 h-5" />
              ) : (
                <Store className="w-5 h-5" />
              )}
            </div>
            <div>
              <h1 className="text-lg font-bold tracking-tight text-slate-900">
                Smart Grocery
              </h1>
              <p className="text-xs text-slate-500">
                {adminSetupRequired
                  ? 'Initial Store Owner Setup'
                  : 'Inventory, Billing & Business Management'}
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={handleHealthCheck}
            disabled={checkingHealth}
            className="inline-flex items-center gap-1.5 px-2.5 py-1.5 text-xs font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md cursor-pointer disabled:opacity-50"
            title="Verify backend & database connectivity"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${checkingHealth ? 'animate-spin' : ''}`} />
            API Status
          </button>
        </div>

        {health && (
          <div className="px-3 py-2 bg-emerald-50 border border-emerald-200 rounded-lg text-xs text-emerald-800 flex items-center justify-between">
            <span>Backend: {health.status}</span>
            <span className="font-mono">DB: {health.database}</span>
          </div>
        )}

        {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}

        {adminSetupRequired ? (
          <form onSubmit={handleSetupAdmin} className="space-y-4">
            <p className="text-xs text-slate-600 leading-relaxed">
              No administrator account exists yet. Create the store owner account to initialize
              catalog, purchasing, POS billing, and staff access.
            </p>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Owner Full Name
              </label>
              <input
                type="text"
                required
                minLength={2}
                maxLength={100}
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="e.g. Rajesh Sharma"
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Username
                </label>
                <input
                  type="text"
                  required
                  minLength={3}
                  maxLength={50}
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="owner"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">
                  Phone (Optional)
                </label>
                <input
                  type="tel"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="9876543210"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Email Address
              </label>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="owner@store.local"
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Password (min 8 characters)
              </label>
              <input
                type="password"
                required
                minLength={8}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full py-2.5 px-4 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-60 cursor-pointer"
            >
              {submitting ? 'Creating Owner Account...' : 'Create Owner Account & Enter'}
            </button>
          </form>
        ) : (
          <form onSubmit={handleLogin} className="space-y-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Username
              </label>
              <input
                type="text"
                required
                autoComplete="username"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="Enter your username"
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Password
              </label>
              <input
                type="password"
                required
                minLength={6}
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Enter your password"
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full inline-flex items-center justify-center gap-2 py-2.5 px-4 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-60 cursor-pointer"
            >
              <LogIn className="w-4 h-4" />
              {submitting ? 'Signing In...' : 'Sign In'}
            </button>
          </form>
        )}
      </div>

      <p className="mt-4 text-xs text-slate-500 text-center">
        API Endpoint: <code className="font-mono text-slate-700">{API_BASE_URL}</code>
      </p>
    </div>
  );
}
