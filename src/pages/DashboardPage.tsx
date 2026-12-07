import { useEffect, useState } from 'react';
import { RefreshCw, AlertTriangle, ArrowRight } from 'lucide-react';
import { dashboardApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type { DashboardSummaryResponse, ProfitReportResponse } from '../types/api';
import { daysAgoIsoDate, formatCurrency, formatDate, formatNumber, todayIsoDate } from '../utils/format';
import { AlertBanner, MetricCard, PageHeader } from '../components/UiPrimitives';

interface DashboardPageProps {
  isAdmin: boolean;
  onNavigate: (tab: 'inventory' | 'billing' | 'payments' | 'reports') => void;
}

export default function DashboardPage({ isAdmin, onNavigate }: DashboardPageProps) {
  const [fromDate, setFromDate] = useState(() => daysAgoIsoDate(29));
  const [toDate, setToDate] = useState(() => todayIsoDate());
  const [summary, setSummary] = useState<DashboardSummaryResponse | null>(null);
  const [profit, setProfit] = useState<ProfitReportResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  async function loadDashboard() {
    setLoading(true);
    setError(null);
    try {
      const summaryPromise = dashboardApi.getSummary({ fromDate, toDate });
      const profitPromise = isAdmin
        ? dashboardApi.getProfitReport({ fromDate, toDate })
        : Promise.resolve(null);
      const [sumRes, profitRes] = await Promise.all([summaryPromise, profitPromise]);
      setSummary(sumRes);
      setProfit(profitRes);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load dashboard metrics.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadDashboard();
  }, [fromDate, toDate, isAdmin]);

  const maxDailyRev = profit?.dailyBreakdown.reduce(
    (max, pt) => Math.max(max, Math.abs(pt.netRevenue), Math.abs(pt.grossProfit)),
    1
  ) ?? 1;

  return (
    <div className="space-y-6">
      <PageHeader
        title="Store Operations Dashboard"
        subtitle="Real-time sales revenue, inventory expiry risk, credit balances, and product velocity."
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <input
              type="date"
              value={fromDate}
              onChange={(e) => setFromDate(e.target.value)}
              aria-label="From date"
              className="px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
            />
            <span className="text-xs text-slate-400">to</span>
            <input
              type="date"
              value={toDate}
              onChange={(e) => setToDate(e.target.value)}
              aria-label="To date"
              className="px-2.5 py-1.5 text-xs border border-slate-300 rounded-lg bg-white"
            />
            <button
              type="button"
              onClick={() => void loadDashboard()}
              disabled={loading}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-white border border-slate-300 hover:bg-slate-50 rounded-lg cursor-pointer disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        }
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}

      {loading && !summary ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {[0, 1, 2, 3].map((idx) => (
            <div key={idx} className="h-28 bg-white border border-slate-200 rounded-xl animate-pulse" />
          ))}
        </div>
      ) : summary ? (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
            <MetricCard
              label="Net Revenue"
              value={formatCurrency(summary.netRevenue)}
              subtext={`${formatNumber(summary.totalSalesCount)} sales · Returns ${formatCurrency(summary.totalReturnsAmount)}`}
              tone="positive"
            />
            <MetricCard
              label="Gross Sales (Incl. GST)"
              value={formatCurrency(summary.totalSalesRevenue)}
              subtext={`Embedded GST: ${formatCurrency(summary.totalTaxCollected)}`}
            />
            {isAdmin ? (
              <MetricCard
                label="Gross Profit"
                value={formatCurrency(summary.grossProfit)}
                subtext={`Est. COGS: ${formatCurrency(summary.estimatedCogs)}`}
                tone={
                  (summary.grossProfit ?? 0) >= 0 ? 'positive' : 'danger'
                }
              />
            ) : (
              <MetricCard
                label="Customer Receivables"
                value={formatCurrency(summary.totalCustomerReceivables)}
                subtext="Open credit dues across customers"
                tone={summary.totalCustomerReceivables > 0 ? 'warning' : 'neutral'}
              />
            )}
            <MetricCard
              label="Inventory Attention"
              value={`${summary.lowStockProductCount + summary.nearExpiryBatchCount + summary.expiredBatchCount} flags`}
              subtext={`${summary.lowStockProductCount} low stock · ${summary.nearExpiryBatchCount} near expiry · ${summary.expiredBatchCount} expired`}
              tone={
                summary.expiredBatchCount > 0
                  ? 'danger'
                  : summary.lowStockProductCount + summary.nearExpiryBatchCount > 0
                    ? 'warning'
                    : 'positive'
              }
            />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <section className="bg-white border border-slate-200 rounded-xl p-5 space-y-4">
              <div className="flex items-center justify-between">
                <h3 className="text-sm font-semibold text-slate-900">Action Queues</h3>
                <button
                  type="button"
                  onClick={() => onNavigate('inventory')}
                  className="inline-flex items-center gap-1 text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
                >
                  Open Inventory <ArrowRight className="w-3.5 h-3.5" />
                </button>
              </div>
              <div className="divide-y divide-slate-200 text-sm">
                <div className="py-2.5 flex items-center justify-between">
                  <span className="text-slate-600">Low-Stock Products</span>
                  <span className="font-mono font-semibold tabular-nums text-amber-700">
                    {summary.lowStockProductCount}
                  </span>
                </div>
                <div className="py-2.5 flex items-center justify-between">
                  <span className="text-slate-600">Near-Expiry Batches</span>
                  <span className="font-mono font-semibold tabular-nums text-amber-700">
                    {summary.nearExpiryBatchCount}
                  </span>
                </div>
                <div className="py-2.5 flex items-center justify-between">
                  <span className="text-slate-600 flex items-center gap-1.5">
                    {summary.expiredBatchCount > 0 && (
                      <AlertTriangle className="w-3.5 h-3.5 text-red-600" />
                    )}
                    Expired Stock Awaiting Write-Off
                  </span>
                  <span className="font-mono font-semibold tabular-nums text-red-700">
                    {summary.expiredBatchCount}
                  </span>
                </div>
                <div className="py-2.5 flex items-center justify-between">
                  <span className="text-slate-600">Customer Receivables</span>
                  <span className="font-mono font-semibold tabular-nums text-slate-900">
                    {formatCurrency(summary.totalCustomerReceivables)}
                  </span>
                </div>
                {isAdmin && (
                  <div className="py-2.5 flex items-center justify-between">
                    <span className="text-slate-600">Supplier Payables</span>
                    <span className="font-mono font-semibold tabular-nums text-slate-900">
                      {formatCurrency(summary.totalSupplierPayables)}
                    </span>
                  </div>
                )}
              </div>
              <div className="pt-2 flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => onNavigate('billing')}
                  className="px-3 py-1.5 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
                >
                  New POS Sale
                </button>
                <button
                  type="button"
                  onClick={() => onNavigate('payments')}
                  className="px-3 py-1.5 text-xs font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg cursor-pointer"
                >
                  Collect Dues
                </button>
                {isAdmin && (
                  <button
                    type="button"
                    onClick={() => onNavigate('reports')}
                    className="px-3 py-1.5 text-xs font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg cursor-pointer"
                  >
                    Export PDF Reports
                  </button>
                )}
              </div>
            </section>

            <section className="lg:col-span-2 bg-white border border-slate-200 rounded-xl overflow-hidden">
              <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between">
                <h3 className="text-sm font-semibold text-slate-900">
                  Top-Selling Products ({formatDate(summary.fromDate)} – {formatDate(summary.toDate)})
                </h3>
              </div>
              {summary.topSellingProducts.length === 0 ? (
                <div className="p-8 text-center text-sm text-slate-500">
                  No sales recorded in the selected date window.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                      <tr>
                        <th className="text-left px-4 py-2.5 font-medium">Product</th>
                        <th className="text-left px-4 py-2.5 font-medium">Barcode</th>
                        <th className="text-right px-4 py-2.5 font-medium">Units Sold</th>
                        <th className="text-right px-4 py-2.5 font-medium">Revenue</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200">
                      {summary.topSellingProducts.map((item) => (
                        <tr key={item.productId} className="hover:bg-slate-50">
                          <td className="px-4 py-2.5 font-medium text-slate-900">
                            {item.productName}
                          </td>
                          <td className="px-4 py-2.5 font-mono text-xs text-slate-600">
                            {item.barcode}
                          </td>
                          <td className="px-4 py-2.5 text-right font-mono tabular-nums text-slate-800">
                            {formatNumber(item.quantitySold)}
                          </td>
                          <td className="px-4 py-2.5 text-right font-mono tabular-nums font-semibold text-slate-900">
                            {formatCurrency(item.revenueGenerated)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          </div>

          {isAdmin && profit && (
            <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
              <div className="px-5 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h3 className="text-sm font-semibold text-slate-900">
                    Daily Revenue vs. Gross Profit Breakdown
                  </h3>
                  <p className="text-xs text-slate-500 mt-0.5">
                    Discounts: {formatCurrency(profit.totalDiscounts)} · Net Revenue:{' '}
                    {formatCurrency(profit.netRevenue)} · COGS:{' '}
                    {formatCurrency(profit.estimatedCogs)}
                  </p>
                </div>
              </div>
              {profit.dailyBreakdown.length === 0 ? (
                <div className="p-8 text-center text-sm text-slate-500">
                  No daily transaction breakdown available for this range.
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-sm">
                    <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                      <tr>
                        <th className="text-left px-4 py-2.5 font-medium">Date</th>
                        <th className="text-right px-4 py-2.5 font-medium">Invoices</th>
                        <th className="text-right px-4 py-2.5 font-medium">Net Revenue</th>
                        <th className="text-right px-4 py-2.5 font-medium">COGS</th>
                        <th className="text-right px-4 py-2.5 font-medium">Gross Profit</th>
                        <th className="text-left px-4 py-2.5 font-medium w-44">Margin Bar</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200">
                      {profit.dailyBreakdown.map((day) => {
                        const revPct = Math.min(100, Math.round((day.netRevenue / maxDailyRev) * 100));
                        const profitPct = Math.min(
                          100,
                          Math.max(0, Math.round((day.grossProfit / maxDailyRev) * 100))
                        );
                        return (
                          <tr key={day.date} className="hover:bg-slate-50">
                            <td className="px-4 py-2.5 font-mono text-xs text-slate-700">
                              {formatDate(day.date)}
                            </td>
                            <td className="px-4 py-2.5 text-right font-mono tabular-nums">
                              {day.salesCount}
                            </td>
                            <td className="px-4 py-2.5 text-right font-mono tabular-nums">
                              {formatCurrency(day.netRevenue)}
                            </td>
                            <td className="px-4 py-2.5 text-right font-mono tabular-nums text-slate-600">
                              {formatCurrency(day.estimatedCogs)}
                            </td>
                            <td
                              className={`px-4 py-2.5 text-right font-mono tabular-nums font-semibold ${
                                day.grossProfit >= 0 ? 'text-emerald-700' : 'text-red-700'
                              }`}
                            >
                              {formatCurrency(day.grossProfit)}
                            </td>
                            <td className="px-4 py-2.5">
                              <div className="space-y-1">
                                <div className="h-1.5 w-full bg-slate-100 rounded overflow-hidden">
                                  <div
                                    className="h-full bg-slate-400"
                                    style={{ width: `${revPct}%` }}
                                    title={`Net Revenue: ${formatCurrency(day.netRevenue)}`}
                                  />
                                </div>
                                <div className="h-1.5 w-full bg-slate-100 rounded overflow-hidden">
                                  <div
                                    className="h-full bg-emerald-600"
                                    style={{ width: `${profitPct}%` }}
                                    title={`Gross Profit: ${formatCurrency(day.grossProfit)}`}
                                  />
                                </div>
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          )}
        </>
      ) : null}
    </div>
  );
}
