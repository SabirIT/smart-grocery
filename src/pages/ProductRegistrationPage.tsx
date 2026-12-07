import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import { Camera, Upload, CheckCircle2, XCircle, Sparkles } from 'lucide-react';
import { catalogApi, ocrApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type {
  CategoryResponse,
  OcrRecordResponse,
  ProductResponse,
  ProductUnit,
} from '../types/api';
import { formatDateTime } from '../utils/format';
import { AlertBanner, PageHeader, StatusText } from '../components/UiPrimitives';

const PRODUCT_UNITS: ProductUnit[] = [
  'PCS',
  'PACK',
  'BOTTLE',
  'BOX',
  'POUCH',
  'CAN',
  'JAR',
  'CARTON',
];

export default function ProductRegistrationPage() {
  const [categories, setCategories] = useState<CategoryResponse[]>([]);
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [recentRecords, setRecentRecords] = useState<OcrRecordResponse[]>([]);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [extracting, setExtracting] = useState(false);
  const [activeRecord, setActiveRecord] = useState<OcrRecordResponse | null>(null);

  // Verification mode: new product vs existing product batch
  const [linkMode, setLinkMode] = useState<'new' | 'existing'>('new');
  const [existingProductId, setExistingProductId] = useState<string>('');
  const [categoryId, setCategoryId] = useState<string>('');
  const [productName, setProductName] = useState('');
  const [brand, setBrand] = useState('');
  const [barcode, setBarcode] = useState('');
  const [unit, setUnit] = useState<ProductUnit>('PCS');
  const [minStockThreshold, setMinStockThreshold] = useState('10');

  const [lotNumber, setLotNumber] = useState('');
  const [manufacturingDate, setManufacturingDate] = useState('');
  const [expiryDate, setExpiryDate] = useState('');
  const [mrp, setMrp] = useState('');
  const [sellingPrice, setSellingPrice] = useState('');
  const [purchaseCost, setPurchaseCost] = useState('');
  const [receivedQuantity, setReceivedQuantity] = useState('1');
  const [remarks, setRemarks] = useState('');

  // Webcam state
  const [webcamOpen, setWebcamOpen] = useState(false);
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);

  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  async function loadLookups() {
    try {
      const [cats, prods, recs] = await Promise.all([
        catalogApi.listCategories({ active: true, size: 100 }),
        catalogApi.listProducts({ active: true, size: 200 }),
        ocrApi.list({ page: 0, size: 10 }),
      ]);
      setCategories(cats.content);
      setProducts(prods.content);
      setRecentRecords(recs.content);
      if (cats.content.length > 0 && !categoryId) {
        setCategoryId(String(cats.content[0].id));
      }
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load OCR registration lookups.'));
    }
  }

  useEffect(() => {
    void loadLookups();
    return () => {
      stopWebcam();
    };
  }, []);

  function populateFromOcr(record: OcrRecordResponse) {
    setActiveRecord(record);
    setProductName(record.extractedProductName ?? '');
    setBrand(record.extractedBrand ?? '');
    setBarcode(record.extractedBarcode ?? '');
    setLotNumber(record.extractedLotNumber ?? `LOT-${Date.now().toString().slice(-6)}`);
    setManufacturingDate(record.extractedMfgDate ?? '');
    setExpiryDate(record.extractedExpiryDate ?? '');
    setMrp(record.extractedMrp !== null ? String(record.extractedMrp) : '');
    setSellingPrice(record.extractedMrp !== null ? String(record.extractedMrp) : '');
    setPurchaseCost('');
    setReceivedQuantity('1');

    if (record.extractedBarcode) {
      const match = products.find((p) => p.barcode === record.extractedBarcode);
      if (match) {
        setLinkMode('existing');
        setExistingProductId(String(match.id));
        return;
      }
    }
    setLinkMode('new');
  }

  function handleFileSelected(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (previewUrl) URL.revokeObjectURL(previewUrl);
    setSelectedFile(file);
    setPreviewUrl(URL.createObjectURL(file));
    setError(null);
  }

  async function startWebcam() {
    setError(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment' },
      });
      streamRef.current = stream;
      setWebcamOpen(true);
      setTimeout(() => {
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
        }
      }, 50);
    } catch {
      setError('Camera permission denied or unavailable. Upload an image file instead.');
    }
  }

  function stopWebcam() {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setWebcamOpen(false);
  }

  function captureWebcamFrame() {
    const video = videoRef.current;
    if (!video) return;
    const canvas = document.createElement('canvas');
    canvas.width = video.videoWidth || 1280;
    canvas.height = video.videoHeight || 720;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    canvas.toBlob(
      (blob) => {
        if (!blob) return;
        const file = new File([blob], `package-${Date.now()}.jpg`, { type: 'image/jpeg' });
        if (previewUrl) URL.revokeObjectURL(previewUrl);
        setSelectedFile(file);
        setPreviewUrl(URL.createObjectURL(file));
        stopWebcam();
      },
      'image/jpeg',
      0.92
    );
  }

  async function handleRunOcr() {
    if (!selectedFile) return;
    setExtracting(true);
    setError(null);
    setNotice(null);
    try {
      const res = await ocrApi.extract(selectedFile);
      populateFromOcr(res);
      setNotice('OCR extraction finished. Review and verify fields before saving stock.');
      await loadLookups();
    } catch (err) {
      setError(getApiErrorMessage(err, 'OCR extraction failed.'));
    } finally {
      setExtracting(false);
    }
  }

  async function handleVerifyAndSave(e: FormEvent) {
    e.preventDefault();
    if (!activeRecord) return;
    setSaving(true);
    setError(null);
    try {
      const res = await ocrApi.verify(activeRecord.id, {
        existingProductId: linkMode === 'existing' ? Number(existingProductId) : null,
        categoryId: linkMode === 'new' ? Number(categoryId) : null,
        productName: linkMode === 'new' ? productName.trim() : undefined,
        brand: linkMode === 'new' ? brand.trim() : undefined,
        barcode: linkMode === 'new' ? barcode.trim() || undefined : undefined,
        unit: linkMode === 'new' ? unit : undefined,
        minStockThreshold: linkMode === 'new' ? Number(minStockThreshold || 10) : undefined,
        lotNumber: lotNumber.trim(),
        manufacturingDate: manufacturingDate || null,
        expiryDate,
        mrp: Number(mrp),
        sellingPrice: sellingPrice !== '' ? Number(sellingPrice) : null,
        purchaseCost: Number(purchaseCost),
        receivedQuantity: Number(receivedQuantity),
        remarks: remarks.trim() || undefined,
      });
      setActiveRecord(res);
      setNotice(
        `Verified and stocked Batch #${res.linkedBatchId} (Product #${res.linkedProductId}). QR token generated automatically.`
      );
      await loadLookups();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Verification failed. Check pricing and date constraints.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleRejectOcr() {
    if (!activeRecord) return;
    setSaving(true);
    setError(null);
    try {
      const res = await ocrApi.reject(activeRecord.id, 'Rejected during manual review');
      setActiveRecord(res);
      setNotice(`OCR record #${res.id} marked as rejected.`);
      await loadLookups();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to reject OCR record.'));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="OCR Product & Batch Registration"
        subtitle="Capture packaging labels via camera or image upload, inspect Tess4J extraction, and verify into batch stock."
      />

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <section className="lg:col-span-5 bg-white border border-slate-200 rounded-xl p-5 space-y-4">
          <h3 className="text-sm font-semibold text-slate-900">1. Capture or Upload Packaging</h3>

          <div className="flex flex-wrap gap-2">
            <label className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer">
              <Upload className="w-4 h-4" />
              Upload / Phone Camera
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                capture="environment"
                onChange={handleFileSelected}
                className="sr-only"
              />
            </label>

            {!webcamOpen ? (
              <button
                type="button"
                onClick={() => void startWebcam()}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg cursor-pointer"
              >
                <Camera className="w-4 h-4" />
                Use Desktop Webcam
              </button>
            ) : (
              <button
                type="button"
                onClick={stopWebcam}
                className="px-3.5 py-2 text-xs font-medium text-red-700 bg-red-50 rounded-lg cursor-pointer"
              >
                Close Camera
              </button>
            )}
          </div>

          {webcamOpen && (
            <div className="space-y-2">
              <video
                ref={videoRef}
                autoPlay
                playsInline
                className="w-full rounded-lg border border-slate-200 bg-slate-900"
              />
              <button
                type="button"
                onClick={captureWebcamFrame}
                className="w-full py-2 text-xs font-semibold text-white bg-slate-900 hover:bg-slate-800 rounded-lg cursor-pointer"
              >
                Capture Frame
              </button>
            </div>
          )}

          {previewUrl && (
            <div className="space-y-3">
              <img
                src={previewUrl}
                alt="Packaging preview"
                className="w-full max-h-64 object-contain rounded-lg border border-slate-200 bg-slate-50"
              />
              <button
                type="button"
                onClick={() => void handleRunOcr()}
                disabled={extracting}
                className="w-full inline-flex items-center justify-center gap-2 py-2.5 px-4 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
              >
                <Sparkles className="w-4 h-4" />
                {extracting ? 'Running Tess4J OCR...' : 'Extract Text & Packaging Fields'}
              </button>
            </div>
          )}

          {activeRecord && (
            <div className="pt-3 border-t border-slate-200 space-y-2">
              <div className="flex items-center justify-between text-xs">
                <span className="font-medium text-slate-700">
                  OCR Record #{activeRecord.id}
                </span>
                <StatusText
                  label={activeRecord.status}
                  tone={
                    activeRecord.status === 'VERIFIED'
                      ? 'success'
                      : activeRecord.status === 'REJECTED' || activeRecord.status === 'FAILED'
                        ? 'danger'
                        : 'info'
                  }
                />
              </div>
              {activeRecord.confidenceScore !== null && (
                <div className="text-xs text-slate-500">
                  Confidence: <span className="font-mono">{activeRecord.confidenceScore}%</span>
                </div>
              )}
              <pre className="p-3 text-xs font-mono bg-slate-50 border border-slate-200 rounded-lg max-h-40 overflow-y-auto whitespace-pre-wrap text-slate-700">
                {activeRecord.rawOcrText || activeRecord.errorMessage || 'No text detected.'}
              </pre>
            </div>
          )}
        </section>

        <section className="lg:col-span-7 bg-white border border-slate-200 rounded-xl p-5">
          <h3 className="text-sm font-semibold text-slate-900 mb-4">
            2. Manual Verification & Batch Intake
          </h3>

          {!activeRecord ? (
            <p className="text-sm text-slate-500 py-8 text-center">
              Upload a label image or select an extracted OCR record below to verify details.
            </p>
          ) : (
            <form onSubmit={handleVerifyAndSave} className="space-y-4">
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => setLinkMode('new')}
                  className={`flex-1 py-2 text-xs font-semibold rounded-lg border cursor-pointer ${
                    linkMode === 'new'
                      ? 'bg-slate-900 text-white border-slate-900'
                      : 'bg-white text-slate-700 border-slate-300'
                  }`}
                >
                  Create New Product + Batch
                </button>
                <button
                  type="button"
                  onClick={() => setLinkMode('existing')}
                  className={`flex-1 py-2 text-xs font-semibold rounded-lg border cursor-pointer ${
                    linkMode === 'existing'
                      ? 'bg-slate-900 text-white border-slate-900'
                      : 'bg-white text-slate-700 border-slate-300'
                  }`}
                >
                  Attach Batch to Existing Product
                </button>
              </div>

              {linkMode === 'existing' ? (
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Existing Product *
                  </label>
                  <select
                    required
                    value={existingProductId}
                    onChange={(e) => setExistingProductId(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
                  >
                    <option value="">Select product...</option>
                    {products.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.name} ({p.brand}) · {p.barcode}
                      </option>
                    ))}
                  </select>
                </div>
              ) : (
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Category *
                    </label>
                    <select
                      required
                      value={categoryId}
                      onChange={(e) => setCategoryId(e.target.value)}
                      className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
                    >
                      {categories.map((c) => (
                        <option key={c.id} value={c.id}>
                          {c.name}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">Unit *</label>
                    <select
                      required
                      value={unit}
                      onChange={(e) => setUnit(e.target.value as ProductUnit)}
                      className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
                    >
                      {PRODUCT_UNITS.map((u) => (
                        <option key={u} value={u}>
                          {u}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Product Name *
                    </label>
                    <input
                      type="text"
                      required
                      minLength={2}
                      value={productName}
                      onChange={(e) => setProductName(e.target.value)}
                      className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Brand *
                    </label>
                    <input
                      type="text"
                      required
                      value={brand}
                      onChange={(e) => setBrand(e.target.value)}
                      className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Barcode (Optional — auto-generated if blank)
                    </label>
                    <input
                      type="text"
                      value={barcode}
                      onChange={(e) => setBarcode(e.target.value)}
                      className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">
                      Min Stock Threshold
                    </label>
                    <input
                      type="number"
                      min="0"
                      value={minStockThreshold}
                      onChange={(e) => setMinStockThreshold(e.target.value)}
                      className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                    />
                  </div>
                </div>
              )}

              <div className="pt-2 border-t border-slate-200 grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Lot / Batch No *
                  </label>
                  <input
                    type="text"
                    required
                    value={lotNumber}
                    onChange={(e) => setLotNumber(e.target.value)}
                    className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Mfg Date
                  </label>
                  <input
                    type="date"
                    value={manufacturingDate}
                    onChange={(e) => setManufacturingDate(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Expiry Date *
                  </label>
                  <input
                    type="date"
                    required
                    value={expiryDate}
                    onChange={(e) => setExpiryDate(e.target.value)}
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
                    value={mrp}
                    onChange={(e) => setMrp(e.target.value)}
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
                    value={sellingPrice}
                    onChange={(e) => setSellingPrice(e.target.value)}
                    placeholder="Defaults to MRP"
                    className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Purchase Cost (₹) *
                  </label>
                  <input
                    type="number"
                    required
                    step="0.01"
                    min="0"
                    value={purchaseCost}
                    onChange={(e) => setPurchaseCost(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">
                    Quantity *
                  </label>
                  <input
                    type="number"
                    required
                    min="1"
                    value={receivedQuantity}
                    onChange={(e) => setReceivedQuantity(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">Remarks</label>
                <input
                  type="text"
                  value={remarks}
                  onChange={(e) => setRemarks(e.target.value)}
                  placeholder="Optional intake notes"
                  className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
                />
              </div>

              <div className="flex flex-wrap justify-between gap-2 pt-2">
                {activeRecord.status === 'EXTRACTED' || activeRecord.status === 'FAILED' ? (
                  <button
                    type="button"
                    disabled={saving}
                    onClick={() => void handleRejectOcr()}
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-medium text-red-700 bg-red-50 hover:bg-red-100 rounded-lg cursor-pointer disabled:opacity-50"
                  >
                    <XCircle className="w-4 h-4" />
                    Reject Scan
                  </button>
                ) : (
                  <div />
                )}

                {activeRecord.status !== 'VERIFIED' && (
                  <button
                    type="submit"
                    disabled={saving}
                    className="inline-flex items-center gap-1.5 px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
                  >
                    <CheckCircle2 className="w-4 h-4" />
                    {saving ? 'Verifying...' : 'Verify & Add to Stock'}
                  </button>
                )}
              </div>
            </form>
          )}
        </section>
      </div>

      <section className="bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="px-5 py-3.5 border-b border-slate-200">
          <h3 className="text-sm font-semibold text-slate-900">Recent OCR Captures</h3>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
              <tr>
                <th className="text-left px-4 py-2.5 font-medium">ID</th>
                <th className="text-left px-4 py-2.5 font-medium">File</th>
                <th className="text-left px-4 py-2.5 font-medium">Extracted Product</th>
                <th className="text-left px-4 py-2.5 font-medium">Expiry</th>
                <th className="text-left px-4 py-2.5 font-medium">Status</th>
                <th className="text-left px-4 py-2.5 font-medium">Uploaded</th>
                <th className="text-right px-4 py-2.5 font-medium">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200">
              {recentRecords.map((r) => (
                <tr key={r.id} className="hover:bg-slate-50">
                  <td className="px-4 py-2.5 font-mono text-xs">#{r.id}</td>
                  <td className="px-4 py-2.5 text-xs text-slate-700 truncate max-w-[160px]">
                    {r.originalFilename}
                  </td>
                  <td className="px-4 py-2.5 font-medium text-slate-900">
                    {r.extractedProductName || '—'}
                  </td>
                  <td className="px-4 py-2.5 font-mono text-xs">{r.extractedExpiryDate || '—'}</td>
                  <td className="px-4 py-2.5">
                    <StatusText
                      label={r.status}
                      tone={
                        r.status === 'VERIFIED'
                          ? 'success'
                          : r.status === 'REJECTED' || r.status === 'FAILED'
                            ? 'danger'
                            : 'info'
                      }
                    />
                  </td>
                  <td className="px-4 py-2.5 text-xs text-slate-500">
                    {formatDateTime(r.createdAt)}
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    <button
                      type="button"
                      onClick={() => populateFromOcr(r)}
                      className="text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
                    >
                      Open
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
