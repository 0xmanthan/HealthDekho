import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { homePathFor, useAuth } from '../auth/AuthContext.jsx';
import ThemeToggle from './ThemeToggle.jsx';
import UserAvatar from './UserAvatar.jsx';

const LINKS = [
  { to: '/dashboard', label: 'Dashboard', customersOnly: true },
  { to: '/recommendations', label: 'AI Recommendations', customersOnly: true },
  { to: '/payments', label: 'Premium Payments', customersOnly: true },
  { to: '/search', label: 'Policy Search' },
];

export default function Layout() {
  const { customer, logout } = useAuth();
  const navigate = useNavigate();

  const isStaff = customer?.role === 'STAFF';
  const links = LINKS.filter((link) => !isStaff || !link.customersOnly);

  const handleLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="shell">
      <header className="topbar">
        <div className="topbar__inner">
          <NavLink to={homePathFor(customer)} className="brand">
            <span className="brand__mark" aria-hidden="true">+</span>
            HealthDekho
          </NavLink>
          <nav className="nav" aria-label="Main">
            {links.map((link) => (
              <NavLink key={link.to} to={link.to} className={({ isActive }) => `nav__link${isActive ? ' is-active' : ''}`}>
                {link.label}
              </NavLink>
            ))}
          </nav>
          <div className="topbar__user">
            <UserAvatar name={customer?.fullName} />
            <span className="topbar__name">{customer?.fullName}</span>
            <ThemeToggle />
            <button type="button" className="btn btn--ghost btn--small" onClick={handleLogout}>
              Log out
            </button>
          </div>
        </div>
      </header>
      <main className="main">
        <Outlet />
      </main>
    </div>
  );
}
