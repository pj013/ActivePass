import { Navigate } from "react-router-dom";
import { useAuth } from "../auth-context";

// roles = array of allowed roles, e.g. ["STUDENT"]
export default function ProtectedRoute({ roles, children }) {
  const { user, loading, sessionExpired } = useAuth();

  if (loading) return <p>Loading...</p>;
  if (!user) {
    const state = sessionExpired
      ? { message: "Your session has expired. Please log in again." }
      : undefined;
    return <Navigate to="/login" replace state={state} />;
  }
  if (roles && !roles.includes(user.role)) {
    return <Navigate to={user.dashboardPath} replace />; // wrong role -> send to own dashboard
  }
  return children;
}
