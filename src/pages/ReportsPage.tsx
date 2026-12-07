import { useEffect, useState } from 'react';
import { FileDown } from 'lucide-react';
import { reportsApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type { ReportType, ReportTypeInfoResponse } from '../types/api';
import { daysAgoIsoDate, todayIsoDate } from '../utils/format';
import { AlertBanner, PageHeader } from '../components/UiPrimitives';

export default function ReportsPage() {
  const [types, setTypes] = useState<ReportTypeInfoResponse[]>([]);
  const [fromDate, setFromDate] = useState(() => daysAgoIsoDate(29));
  const [toDate, setToDate] = useState(() => todayIsoDate());
  const [days, setDays] = useState('30');
  const [downloading, setDownloading] = useState<ReportType | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    reportsApi
      .listTypes()
      .then(setTypes)
      .catch((err) => setError(getApiErrorMessage(err, 'Failed to load report types.')));
  }, []);

  async function handleDownload(info: ReportTypeInfoResponse) {
    setDownloading(info.type);
    setError(null);
    try {
      await reportsApi.downloadPdf(info.type, {
        fromDate: info.supportsDateRange ? fromDate : undefined,
        toDate: info.supportsDateRange ? toDate : undefined,
        days: info.supportsDaysParam ? Number(days) || 30 : undefined,
      });
    } catch (err) {
      setError(getApiErrorMessage(err, `Failed to generate ${info.title} PDF.`));
    } finally {
      setDownloading(null);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Printable PDF Reports"
        subtitle="Generate official OpenPDF store statements for sales, procurement, valuation, expiry risk, P&L, and party dues."
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}

      <div className="bg-white border border-slate-200 rounded-xl p-4 flex flex-wrap items-end gap-4">
        <div>
          <label className="block text-xs font-medium text-slate-700 mb-1">From Date</label>
          <input
            type="date"
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
            className="px-3 py-2 text-sm border border-slate-300 rounded-lg"
          />
        </div>
        <div>
          <label className="block text-xs font-medium text-slate-700 mb-1">To Date</label>
          <input
            type="date"
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
            className="px-3 py-2 text-sm border border-slate-300 rounded-lg"
          />
        </div>
        <div>
          <label className="block text-xs font-medium text-slate-700 mb-1">
            Near-Expiry Window (Days)
          </label>
          <input
            type="number"
            min={1}
            max={365}
            value={days}
            onChange={(e) => setDays(e.target.value)}
            className="w-32 px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
          />
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
        {types.map((item) => (
          <div
            key={item.type}
            className="bg-white border border-slate-200 rounded-xl p-5 flex flex-col justify-between gap-4"
          >
            <div>
              <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
              <p className="text-xs text-slate-600 mt-1.5 leading-relaxed">{item.description}</p>
              <div className="mt-2 text-[11px] font-mono text-slate-500">
                {item.supportsDateRange
                  ? 'Uses date range filter'
                  : item.supportsDaysParam
                    ? 'Uses near-expiry days window'
                    : 'Live point-in-time snapshot'}
              </div>
            </div>
            <button
              type="button"
              disabled={downloading === item.type}
              onClick={() => void handleDownload(item)}
              className="inline-flex items-center justify-center gap-2 w-full py-2 px-3 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
            >
              <FileDown className="w-4 h-4" />
              {downloading === item.type ? 'Generating PDF...' : 'Download PDF'}
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
