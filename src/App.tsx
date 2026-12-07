import { useCallback, useEffect, useState } from 'react';
import {
  LayoutDashboard,
  Package,
  Camera,
  Boxes,
  ShoppingBag,
  Truck,
  ScanBarcode,
  Receipt,
  Users,
  RotateCcw,
  CreditCard,
  FileText,
  UserCog,
  Settings,
  Menu,
  X,
  LogOut,
  Store,
} from 'lucide-react';
import { authApi } from './api/modules';
import { registerUnauthorizedHandler } from './api/client';
import type { UserResponse } from './types/api';
import AuthGate from './pages/AuthGate';
import DashboardPage from './pages/DashboardPage';
import ProductsCatalogPage from './pages/ProductsCatalogPage';
import ProductRegistrationPage from './pages/ProductRegistrationPage';
import InventoryPage from './pages/InventoryPage';
import PurchasesPage from './pages/PurchasesPage';
import SuppliersPage from './pages/SuppliersPage';
import BillingPosPage from './pages/BillingPosPage';
import SalesHistoryPage from './pages/SalesHistoryPage';
import CustomersPage from './pages/CustomersPage';
import ReturnsPage from './pages/ReturnsPage';
import PaymentsPage from './pages/PaymentsPage';
import ReportsPage from './pages/ReportsPage';
import UsersPage from './pages/UsersPage';
import SettingsPage from './pages/SettingsPage';

type NavKey =
  | 'dashboard'
  | 'billing'
  | 'sales'
  | 'products'
  | 'register'
  | 'inventory'
  | 'purchases'
  | 'suppliers'
  | 'customers'
  | 'returns'
  | 'payments'
  | 'reports'
  | 'users'
  | 'settings';

interface NavItem {
  key: NavKey;
  label: string;
  icon: typeof LayoutDashboard;
  adminOnly?: boolean;
}

const NAV_ITEMS: NavItem[] = [
  { key: 'dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { key: 'billing', label: 'POS Billing', icon: ScanBarcode },
  { key: 'sales', label: 'Sales History', icon: Receipt },
  { key: 'products', label: 'Products & Categories', icon: Package },
  { key: 'register', label: 'OCR Registration', icon: Camera },
  { key: 'inventory', label: 'Inventory & QR', icon: Boxes },
  { key: 'purchases', label: 'Purchases', icon: ShoppingBag, adminOnly: true },
  { key: 'suppliers', label: 'Suppliers', icon: Truck, adminOnly: true },
  { key: 'customers', label: 'Customers', icon: Users },
  { key: 'returns', label: 'Returns', icon: RotateCcw, adminOnly: true },
  { key: 'payments', label: 'Payments & Dues', icon: CreditCard },
  { key: 'reports', label: 'PDF Reports', icon: FileText, adminOnly: true },
  { key: 'users', label: 'User Management', icon: UserCog, adminOnly: true },
  { key: 'settings', label: 'Store Settings', icon: Settings },
];

export default function App() {
  const [booting, setBooting] = useState(true);
  const [adminSetupRequired, setAdminSetupRequired] = useState(false);
  const [currentUser, setCurrentUser] = useState<UserResponse | null>(null);

  const [activeKey, setActiveKey] = useState<NavKey>('dashboard');
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  const loadBootstrap = useCallback(async () => {
    setBooting(true);
    try {
      const status = await authApi.getSetupStatus();
      setAdminSetupRequired(status.adminSetupRequired);
      if (status.adminSetupRequired) {
        setCurrentUser(null);
        return;
      }
      try {
        const me = await authApi.me();
        setCurrentUser(me);
      } catch {
        setCurrentUser(null);
      }
    } catch {
      setAdminSetupRequired(false);
      setCurrentUser(null);
    } finally {
      setBooting(false);
    }
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      setCurrentUser(null);
    });
    void loadBootstrap();
  }, [loadBootstrap]);

  async function handleLogout() {
    try {
      await authApi.logout();
    } catch {
      // Clear local session regardless
    }
    setCurrentUser(null);
    setActiveKey('dashboard');
  }

  if (booting) {
    return (
      <div className="min-h-screen bg-slate-50 flex items-center justify-center p-4">
        <div className="text-sm font-medium text-slate-600">Loading Smart Grocery...</div>
      </div>
    );
  }

  if (!currentUser) {
    return (
      <AuthGate
        adminSetupRequired={adminSetupRequired}
        onAuthenticated={(user) => {
          setAdminSetupRequired(false);
          setCurrentUser(user);
          setActiveKey('dashboard');
        }}
        onSetupStatusReload={loadBootstrap}
      />
    );
  }

  const isAdmin = currentUser.roles.includes('ROLE_ADMIN');
  const visibleNav = NAV_ITEMS.filter((item) => !item.adminOnly || isAdmin);
  const activeNav = visibleNav.find((item) => item.key === activeKey) ?? visibleNav[0];

  function renderView() {
    switch (activeNav.key) {
      case 'dashboard':
        return (
          <DashboardPage
            isAdmin={isAdmin}
            onNavigate={(tab) => setActiveKey(tab)}
          />
        );
      case 'billing':
        return <BillingPosPage />;
      case 'sales':
        return <SalesHistoryPage />;
      case 'products':
        return <ProductsCatalogPage isAdmin={isAdmin} />;
      case 'register':
        return <ProductRegistrationPage />;
      case 'inventory':
        return <InventoryPage isAdmin={isAdmin} />;
      case 'purchases':
        return isAdmin ? <PurchasesPage /> : null;
      case 'suppliers':
        return isAdmin ? <SuppliersPage /> : null;
      case 'customers':
        return <CustomersPage isAdmin={isAdmin} />;
      case 'returns':
        return isAdmin ? <ReturnsPage /> : null;
      case 'payments':
        return <PaymentsPage isAdmin={isAdmin} />;
      case 'reports':
        return isAdmin ? <ReportsPage /> : null;
      case 'users':
        return isAdmin ? <UsersPage currentUserId={currentUser!.id} /> : null;
      case 'settings':
        return <SettingsPage isAdmin={isAdmin} />;
    }
  }

  return (
    <div className="min-h-screen flex bg-slate-50 text-slate-900">
      {mobileMenuOpen && (
        <div
          className="fixed inset-0 z-30 bg-slate-900/40 lg:hidden"
          onClick={() => setMobileMenuOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-40 w-64 bg-white border-r border-slate-200 flex flex-col transition-transform duration-200 lg:static lg:translate-x-0 ${
          mobileMenuOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="h-16 px-5 flex items-center justify-between border-b border-slate-200 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="w-8 h-8 rounded-lg bg-emerald-700 text-white flex items-center justify-center shrink-0">
              <Store className="w-4 h-4" />
            </div>
            <span className="text-base font-bold tracking-tight text-slate-900 truncate">
              Smart Grocery
            </span>
          </div>
          <button
            type="button"
            onClick={() => setMobileMenuOpen(false)}
            className="p-2 text-slate-500 hover:text-slate-900 lg:hidden"
            aria-label="Close navigation menu"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-1" aria-label="Main navigation">
          {visibleNav.map((item) => {
            const Icon = item.icon;
            const isActive = item.key === activeNav.key;
            return (
              <button
                key={item.key}
                type="button"
                onClick={() => {
                  setActiveKey(item.key);
                  setMobileMenuOpen(false);
                }}
                className={`w-full flex items-center gap-3 px-3 py-2 text-sm font-medium rounded-lg transition-colors whitespace-nowrap cursor-pointer ${
                  isActive
                    ? 'bg-slate-900 text-white'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span className="truncate">{item.label}</span>
              </button>
            );
          })}
        </nav>

        <div className="p-4 border-t border-slate-200 space-y-2 text-xs">
          <div className="font-semibold text-slate-900 truncate">{currentUser.fullName}</div>
          <div className="text-slate-500 font-mono truncate">
            @{currentUser.username} · {isAdmin ? 'Admin' : 'Staff'}
          </div>
          <button
            type="button"
            onClick={() => void handleLogout()}
            className="w-full inline-flex items-center justify-center gap-1.5 px-3 py-1.5 text-xs font-medium text-slate-700 bg-slate-100 hover:bg-slate-200 rounded-md cursor-pointer"
          >
            <LogOut className="w-3.5 h-3.5" />
            Sign Out
          </button>
        </div>
      </aside>

      <div className="flex-1 flex flex-col min-w-0">
        <header className="h-16 bg-white border-b border-slate-200 px-4 sm:px-8 flex items-center justify-between gap-4 shrink-0">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              className="p-2 -ml-2 text-slate-600 hover:text-slate-900 lg:hidden"
              aria-label="Open navigation menu"
            >
              <Menu className="w-5 h-5" />
            </button>
            <h1 className="text-base sm:text-lg font-semibold text-slate-900 truncate">
              {activeNav.label}
            </h1>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {activeNav.key !== 'billing' && (
              <button
                type="button"
                onClick={() => setActiveKey('billing')}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 text-xs font-semibold text-white bg-emerald-700 hover:bg-emerald-800 rounded-lg cursor-pointer"
              >
                <ScanBarcode className="w-4 h-4" />
                Open POS Billing
              </button>
            )}
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-8 max-w-7xl w-full mx-auto">
          {renderView()}
        </main>
      </div>
    </div>
  );
}
