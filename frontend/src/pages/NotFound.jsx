import { Link } from "react-router-dom";
import { useAuth } from "../auth-context";

export default function NotFound() {
  const { user } = useAuth();
  return (
    <main className="auth-page">
      <section className="auth-card">
        <div className="brand-lockup">
          <span className="brand-mark" aria-hidden="true">A</span>
          <span>ActivePass</span>
        </div>
        <p className="auth-eyebrow">ERROR 404</p>
        <h1>Page not found</h1>
        <p>The page you are looking for does not exist or may have been moved.</p>
        <Link className="primary-button" to={user ? user.dashboardPath : "/login"}>
          {user ? "Back to my dashboard" : "Go to login"}
        </Link>
      </section>
    </main>
  );
}
