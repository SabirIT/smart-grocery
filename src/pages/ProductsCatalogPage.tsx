import { useEffect, useState, type FormEvent } from 'react';
import { Plus, Search, Pencil } from 'lucide-react';
import { catalogApi } from '../api/modules';
import { getApiErrorMessage } from '../api/client';
import type { CategoryResponse, ProductResponse, ProductUnit } from '../types/api';
import {
  AlertBanner,
  EmptyState,
  Modal,
  PageHeader,
  PaginationBar,
  StatusText,
} from '../components/UiPrimitives';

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

export default function ProductsCatalogPage({ isAdmin }: { isAdmin: boolean }) {
  const [tab, setTab] = useState<'products' | 'categories'>('products');

  // Categories
  const [allCategories, setAllCategories] = useState<CategoryResponse[]>([]);
  const [catSearch, setCatSearch] = useState('');
  const [catPage, setCatPage] = useState(0);
  const [catList, setCatList] = useState<CategoryResponse[]>([]);
  const [catTotalPages, setCatTotalPages] = useState(1);
  const [catTotalElements, setCatTotalElements] = useState(0);

  // Products
  const [prodSearch, setProdSearch] = useState('');
  const [filterCategoryId, setFilterCategoryId] = useState<string>('');
  const [filterActive, setFilterActive] = useState<string>('');
  const [prodPage, setProdPage] = useState(0);
  const [products, setProducts] = useState<ProductResponse[]>([]);
  const [prodTotalPages, setProdTotalPages] = useState(1);
  const [prodTotalElements, setProdTotalElements] = useState(0);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Product modal
  const [productModalOpen, setProductModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState<ProductResponse | null>(null);
  const [prodForm, setProdForm] = useState({
    categoryId: '',
    name: '',
    brand: '',
    barcode: '',
    description: '',
    unit: 'PCS' as ProductUnit,
    taxRate: '',
    minStockThreshold: '10',
  });

  // Category modal
  const [catModalOpen, setCatModalOpen] = useState(false);
  const [editingCat, setEditingCat] = useState<CategoryResponse | null>(null);
  const [catForm, setCatForm] = useState({
    name: '',
    description: '',
    defaultTaxRate: '5.00',
  });

  const [saving, setSaving] = useState(false);

  async function loadAllCategories() {
    try {
      const res = await catalogApi.listCategories({ active: true, size: 100 });
      setAllCategories(res.content);
    } catch {
      // handled in primary loads
    }
  }

  async function loadProducts() {
    setLoading(true);
    setError(null);
    try {
      const res = await catalogApi.listProducts({
        search: prodSearch.trim() || undefined,
        categoryId: filterCategoryId ? Number(filterCategoryId) : undefined,
        active: filterActive === '' ? undefined : filterActive === 'true',
        page: prodPage,
        size: 15,
      });
      setProducts(res.content);
      setProdTotalPages(res.totalPages);
      setProdTotalElements(res.totalElements);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load products.'));
    } finally {
      setLoading(false);
    }
  }

  async function loadCategories() {
    setLoading(true);
    setError(null);
    try {
      const res = await catalogApi.listCategories({
        search: catSearch.trim() || undefined,
        page: catPage,
        size: 15,
      });
      setCatList(res.content);
      setCatTotalPages(res.totalPages);
      setCatTotalElements(res.totalElements);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load categories.'));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void loadAllCategories();
  }, []);

  useEffect(() => {
    if (tab === 'products') {
      void loadProducts();
    } else {
      void loadCategories();
    }
  }, [tab, prodPage, filterCategoryId, filterActive, catPage]);

  function openNewProductModal() {
    setEditingProduct(null);
    setProdForm({
      categoryId: allCategories[0]?.id ? String(allCategories[0].id) : '',
      name: '',
      brand: '',
      barcode: '',
      description: '',
      unit: 'PCS',
      taxRate: '',
      minStockThreshold: '10',
    });
    setProductModalOpen(true);
  }

  function openEditProductModal(p: ProductResponse) {
    setEditingProduct(p);
    setProdForm({
      categoryId: String(p.categoryId),
      name: p.name,
      brand: p.brand,
      barcode: p.barcode,
      description: p.description ?? '',
      unit: p.unit,
      taxRate: p.taxRate !== null && p.taxRate !== undefined ? String(p.taxRate) : '',
      minStockThreshold: String(p.minStockThreshold),
    });
    setProductModalOpen(true);
  }

  async function handleSaveProduct(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const payload = {
        categoryId: Number(prodForm.categoryId),
        name: prodForm.name.trim(),
        brand: prodForm.brand.trim(),
        barcode: prodForm.barcode.trim(),
        description: prodForm.description.trim() || undefined,
        unit: prodForm.unit,
        taxRate: prodForm.taxRate.trim() !== '' ? Number(prodForm.taxRate) : null,
        minStockThreshold: prodForm.minStockThreshold !== '' ? Number(prodForm.minStockThreshold) : 10,
      };
      if (editingProduct) {
        await catalogApi.updateProduct(editingProduct.id, payload);
        setNotice(`Product "${payload.name}" updated.`);
      } else {
        await catalogApi.createProduct(payload);
        setNotice(`Product "${payload.name}" created.`);
      }
      setProductModalOpen(false);
      await loadProducts();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save product.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleToggleProductStatus(p: ProductResponse) {
    setError(null);
    try {
      await catalogApi.updateProductStatus(p.id, !p.active);
      setNotice(`Product "${p.name}" ${!p.active ? 'activated' : 'deactivated'}.`);
      await loadProducts();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to update product status.'));
    }
  }

  function openNewCategoryModal() {
    setEditingCat(null);
    setCatForm({ name: '', description: '', defaultTaxRate: '5.00' });
    setCatModalOpen(true);
  }

  function openEditCategoryModal(c: CategoryResponse) {
    setEditingCat(c);
    setCatForm({
      name: c.name,
      description: c.description ?? '',
      defaultTaxRate: String(c.defaultTaxRate),
    });
    setCatModalOpen(true);
  }

  async function handleSaveCategory(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      const payload = {
        name: catForm.name.trim(),
        description: catForm.description.trim() || undefined,
        defaultTaxRate: Number(catForm.defaultTaxRate),
      };
      if (editingCat) {
        await catalogApi.updateCategory(editingCat.id, payload);
        setNotice(`Category "${payload.name}" updated.`);
      } else {
        await catalogApi.createCategory(payload);
        setNotice(`Category "${payload.name}" created.`);
      }
      setCatModalOpen(false);
      await Promise.all([loadCategories(), loadAllCategories()]);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save category.'));
    } finally {
      setSaving(false);
    }
  }

  async function handleToggleCategoryStatus(c: CategoryResponse) {
    setError(null);
    try {
      await catalogApi.updateCategoryStatus(c.id, !c.active);
      setNotice(`Category "${c.name}" ${!c.active ? 'activated' : 'deactivated'}.`);
      await Promise.all([loadCategories(), loadAllCategories()]);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to update category status.'));
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Product Catalog & Categories"
        subtitle="Manage SKU definitions, EAN/UPC barcodes, packaging units, and category GST defaults."
        actions={
          <div className="flex items-center gap-2">
            {tab === 'products' ? (
              <button
                type="button"
                onClick={openNewProductModal}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
              >
                <Plus className="w-4 h-4" />
                Add Product
              </button>
            ) : (
              isAdmin && (
                <button
                  type="button"
                  onClick={openNewCategoryModal}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
                >
                  <Plus className="w-4 h-4" />
                  Add Category
                </button>
              )
            )}
          </div>
        }
      />

      <div className="flex items-center gap-2 border-b border-slate-200">
        <button
          type="button"
          onClick={() => setTab('products')}
          className={`px-4 py-2.5 text-sm font-medium border-b-2 -mb-px cursor-pointer ${
            tab === 'products'
              ? 'border-emerald-700 text-emerald-700'
              : 'border-transparent text-slate-600 hover:text-slate-900'
          }`}
        >
          Products
        </button>
        <button
          type="button"
          onClick={() => setTab('categories')}
          className={`px-4 py-2.5 text-sm font-medium border-b-2 -mb-px cursor-pointer ${
            tab === 'categories'
              ? 'border-emerald-700 text-emerald-700'
              : 'border-transparent text-slate-600 hover:text-slate-900'
          }`}
        >
          Categories
        </button>
      </div>

      {error && <AlertBanner type="error" message={error} onDismiss={() => setError(null)} />}
      {notice && <AlertBanner type="success" message={notice} onDismiss={() => setNotice(null)} />}

      {tab === 'products' ? (
        <div className="space-y-4">
          <div className="bg-white border border-slate-200 rounded-xl p-4 flex flex-wrap items-center gap-3">
            <div className="relative flex-1 min-w-[200px]">
              <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={prodSearch}
                onChange={(e) => setProdSearch(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    setProdPage(0);
                    void loadProducts();
                  }
                }}
                placeholder="Search by product name, brand, or barcode..."
                className="w-full pl-9 pr-3 py-2 text-sm border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-emerald-600"
              />
            </div>

            <select
              value={filterCategoryId}
              onChange={(e) => {
                setFilterCategoryId(e.target.value);
                setProdPage(0);
              }}
              className="px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
            >
              <option value="">All Categories</option>
              {allCategories.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>

            <select
              value={filterActive}
              onChange={(e) => {
                setFilterActive(e.target.value);
                setProdPage(0);
              }}
              className="px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
            >
              <option value="">All Statuses</option>
              <option value="true">Active Only</option>
              <option value="false">Inactive</option>
            </select>

            <button
              type="button"
              onClick={() => {
                setProdPage(0);
                void loadProducts();
              }}
              className="px-4 py-2 text-sm font-medium bg-slate-900 text-white hover:bg-slate-800 rounded-lg cursor-pointer"
            >
              Search
            </button>
          </div>

          {products.length === 0 && !loading ? (
            <EmptyState
              title="No products match your filter"
              description="Register packaged SKUs manually or via the OCR Product Registration camera flow."
            />
          ) : (
            <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
              <div className="overflow-x-auto">
                <table className="w-full text-sm">
                  <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                    <tr>
                      <th className="text-left px-4 py-2.5 font-medium">Product & Brand</th>
                      <th className="text-left px-4 py-2.5 font-medium">Barcode</th>
                      <th className="text-left px-4 py-2.5 font-medium">Category</th>
                      <th className="text-left px-4 py-2.5 font-medium">Unit</th>
                      <th className="text-right px-4 py-2.5 font-medium">GST %</th>
                      <th className="text-right px-4 py-2.5 font-medium">Min Stock</th>
                      <th className="text-left px-4 py-2.5 font-medium">Status</th>
                      {isAdmin && <th className="text-right px-4 py-2.5 font-medium">Actions</th>}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200">
                    {products.map((p) => (
                      <tr key={p.id} className="hover:bg-slate-50">
                        <td className="px-4 py-3">
                          <div className="font-medium text-slate-900">{p.name}</div>
                          <div className="text-xs text-slate-500">{p.brand}</div>
                        </td>
                        <td className="px-4 py-3 font-mono text-xs text-slate-700">
                          {p.barcode}
                        </td>
                        <td className="px-4 py-3 text-slate-700">{p.categoryName}</td>
                        <td className="px-4 py-3 font-mono text-xs text-slate-600">{p.unit}</td>
                        <td className="px-4 py-3 text-right font-mono tabular-nums">
                          {p.taxRate !== null ? `${p.taxRate}%` : 'Cat. default'}
                        </td>
                        <td className="px-4 py-3 text-right font-mono tabular-nums">
                          {p.minStockThreshold}
                        </td>
                        <td className="px-4 py-3">
                          <StatusText
                            label={p.active ? 'Active' : 'Inactive'}
                            tone={p.active ? 'success' : 'neutral'}
                          />
                        </td>
                        {isAdmin && (
                          <td className="px-4 py-3 text-right whitespace-nowrap space-x-2">
                            <button
                              type="button"
                              onClick={() => openEditProductModal(p)}
                              className="inline-flex items-center gap-1 text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                            >
                              <Pencil className="w-3.5 h-3.5" />
                              Edit
                            </button>
                            <button
                              type="button"
                              onClick={() => void handleToggleProductStatus(p)}
                              className="text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
                            >
                              {p.active ? 'Deactivate' : 'Activate'}
                            </button>
                          </td>
                        )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <PaginationBar
                page={prodPage}
                totalPages={prodTotalPages}
                totalElements={prodTotalElements}
                onPageChange={setProdPage}
              />
            </div>
          )}
        </div>
      ) : (
        <div className="space-y-4">
          <div className="bg-white border border-slate-200 rounded-xl p-4 flex flex-wrap items-center gap-3">
            <input
              type="text"
              value={catSearch}
              onChange={(e) => setCatSearch(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  setCatPage(0);
                  void loadCategories();
                }
              }}
              placeholder="Search category name..."
              className="flex-1 min-w-[200px] px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
            <button
              type="button"
              onClick={() => {
                setCatPage(0);
                void loadCategories();
              }}
              className="px-4 py-2 text-sm font-medium bg-slate-900 text-white rounded-lg cursor-pointer"
            >
              Filter
            </button>
          </div>

          <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500 border-b border-slate-200">
                  <tr>
                    <th className="text-left px-4 py-2.5 font-medium">Category</th>
                    <th className="text-left px-4 py-2.5 font-medium">Description</th>
                    <th className="text-right px-4 py-2.5 font-medium">Default GST %</th>
                    <th className="text-left px-4 py-2.5 font-medium">Status</th>
                    {isAdmin && <th className="text-right px-4 py-2.5 font-medium">Actions</th>}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {catList.map((c) => (
                    <tr key={c.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-medium text-slate-900">{c.name}</td>
                      <td className="px-4 py-3 text-slate-600">{c.description || '—'}</td>
                      <td className="px-4 py-3 text-right font-mono tabular-nums">
                        {c.defaultTaxRate}%
                      </td>
                      <td className="px-4 py-3">
                        <StatusText
                          label={c.active ? 'Active' : 'Inactive'}
                          tone={c.active ? 'success' : 'neutral'}
                        />
                      </td>
                      {isAdmin && (
                        <td className="px-4 py-3 text-right whitespace-nowrap space-x-2">
                          <button
                            type="button"
                            onClick={() => openEditCategoryModal(c)}
                            className="text-xs font-medium text-slate-700 hover:text-slate-900 cursor-pointer"
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            onClick={() => void handleToggleCategoryStatus(c)}
                            className="text-xs font-medium text-emerald-700 hover:text-emerald-800 cursor-pointer"
                          >
                            {c.active ? 'Deactivate' : 'Activate'}
                          </button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <PaginationBar
              page={catPage}
              totalPages={catTotalPages}
              totalElements={catTotalElements}
              onPageChange={setCatPage}
            />
          </div>
        </div>
      )}

      <Modal
        open={productModalOpen}
        onClose={() => setProductModalOpen(false)}
        title={editingProduct ? `Edit Product · ${editingProduct.name}` : 'Create New Product'}
      >
        <form onSubmit={handleSaveProduct} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Category *</label>
              <select
                required
                value={prodForm.categoryId}
                onChange={(e) => setProdForm((f) => ({ ...f, categoryId: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
              >
                <option value="">Select category</option>
                {allCategories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name} ({c.defaultTaxRate}% GST)
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Unit *</label>
              <select
                required
                value={prodForm.unit}
                onChange={(e) =>
                  setProdForm((f) => ({ ...f, unit: e.target.value as ProductUnit }))
                }
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg bg-white"
              >
                {PRODUCT_UNITS.map((u) => (
                  <option key={u} value={u}>
                    {u}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Product Name *
              </label>
              <input
                type="text"
                required
                minLength={2}
                value={prodForm.name}
                onChange={(e) => setProdForm((f) => ({ ...f, name: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Brand *</label>
              <input
                type="text"
                required
                value={prodForm.brand}
                onChange={(e) => setProdForm((f) => ({ ...f, brand: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Barcode *</label>
              <input
                type="text"
                required
                minLength={4}
                value={prodForm.barcode}
                onChange={(e) => setProdForm((f) => ({ ...f, barcode: e.target.value }))}
                className="w-full px-3 py-2 text-sm font-mono border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Override GST % (Optional)
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                max="100"
                value={prodForm.taxRate}
                onChange={(e) => setProdForm((f) => ({ ...f, taxRate: e.target.value }))}
                placeholder="Inherit category"
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Low-Stock Threshold
              </label>
              <input
                type="number"
                min="0"
                value={prodForm.minStockThreshold}
                onChange={(e) => setProdForm((f) => ({ ...f, minStockThreshold: e.target.value }))}
                className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Description</label>
            <textarea
              rows={2}
              value={prodForm.description}
              onChange={(e) => setProdForm((f) => ({ ...f, description: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setProductModalOpen(false)}
              className="px-4 py-2 text-sm font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
            >
              {saving ? 'Saving...' : editingProduct ? 'Save Changes' : 'Create Product'}
            </button>
          </div>
        </form>
      </Modal>

      <Modal
        open={catModalOpen}
        onClose={() => setCatModalOpen(false)}
        title={editingCat ? `Edit Category · ${editingCat.name}` : 'Create Category'}
        maxWidth="max-w-md"
      >
        <form onSubmit={handleSaveCategory} className="space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Category Name *
            </label>
            <input
              type="text"
              required
              minLength={2}
              value={catForm.name}
              onChange={(e) => setCatForm((f) => ({ ...f, name: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">
              Default GST Rate (%) *
            </label>
            <input
              type="number"
              required
              step="0.01"
              min="0"
              max="100"
              value={catForm.defaultTaxRate}
              onChange={(e) => setCatForm((f) => ({ ...f, defaultTaxRate: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700 mb-1">Description</label>
            <textarea
              rows={2}
              value={catForm.description}
              onChange={(e) => setCatForm((f) => ({ ...f, description: e.target.value }))}
              className="w-full px-3 py-2 text-sm border border-slate-300 rounded-lg"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={() => setCatModalOpen(false)}
              className="px-4 py-2 text-sm font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-lg cursor-pointer"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              className="px-4 py-2 text-sm font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg disabled:opacity-50 cursor-pointer"
            >
              {saving ? 'Saving...' : 'Save Category'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
