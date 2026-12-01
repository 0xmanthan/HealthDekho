import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { homePathFor, useAuth } from './AuthContext.jsx';

/**
 * Renders child routes only for logged-in users; otherwise sends them to the login page.
 * With {@code customersOnly}, staff logins are sent to their home page (Policy Search) instead.
 */
export default function ProtectedRoute({ customersOnly = false }) {
  const { isAuthenticated, customer } = useAuth();
  const location = useLocation();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  if (customersOnly && customer?.role === 'STAFF') {
    return <Navigate to={homePathFor(customer)} replace />;
  }
  return <Outlet />;
}

/** "/" opens the dashboard for customers and Policy Search for staff. */
export function HomeRedirect() {
  const { customer } = useAuth();
  return <Navigate to={homePathFor(customer)} replace />;
}
