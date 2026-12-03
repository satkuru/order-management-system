import { NavLink, Outlet, useLocation } from 'react-router-dom';

interface NavItem {
  to: string;
  label: string;
  isActive: (path: string) => boolean;
}

const links: NavItem[] = [
  { to: '/', label: 'Dashboard', isActive: (p) => p === '/' },
  { to: '/orders', label: 'Orders', isActive: (p) => p.startsWith('/orders') && !p.startsWith('/orders/new') },
  { to: '/orders/new', label: 'New order', isActive: (p) => p.startsWith('/orders/new') },
  { to: '/products', label: 'Products', isActive: (p) => p.startsWith('/products') },
  { to: '/customers', label: 'Customers', isActive: (p) => p.startsWith('/customers') },
];

export function Layout() {
  const { pathname } = useLocation();
  return (
    <div className="app">
      <header className="topbar">
        <div className="topbar-inner">
          <NavLink to="/" className="brand">
            <span className="brand-mark" aria-hidden="true">
              OMS
            </span>
            <span className="brand-name">Order Management</span>
          </NavLink>
          <nav className="nav" aria-label="Main">
            {links.map((l) => {
              const active = l.isActive(pathname);
              return (
                <NavLink
                  key={l.to}
                  to={l.to}
                  className={`nav-link${active ? ' active' : ''}`}
                  aria-current={active ? 'page' : undefined}
                >
                  {l.label}
                </NavLink>
              );
            })}
          </nav>
        </div>
      </header>
      <main className="container">
        <Outlet />
      </main>
    </div>
  );
}
