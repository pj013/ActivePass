import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../auth-context";

export default function Dashboard() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  return (
    <div className="dashboard-page">
      <header className="dashboard-topbar">
        <Link className="brand-lockup dashboard-home-link" to={user.dashboardPath} aria-label="ActivePass dashboard">
          <span className="brand-mark" aria-hidden="true">A</span>
          <span>ActivePass</span>
        </Link>
        <button className="secondary-button" onClick={handleLogout}>Logout</button>
      </header>
      <main className="dashboard-main">
        <div className="dashboard-heading">
          <div>
            <p className="dashboard-eyebrow">{user?.role}</p>
            <h1>{user.fullName}</h1>
          </div>
        </div>
        <section className="dashboard-card dashboard-menu">
          {user?.role === "STUDENT" && (
            <>
              <Link className="primary-button" to="/events">Browse events</Link>
              <Link className="secondary-button" to="/student/registrations">My registrations</Link>
              <Link className="secondary-button" to="/student/participation">My participation</Link>
              <Link className="secondary-button" to="/profile">Profile</Link>
            </>
          )}
          {user?.role === "ORGANIZER" && (
            <>
              <Link className="primary-button" to="/organizer/events/new">Create event</Link>
              <Link className="secondary-button" to="/organizer/events">My events</Link>
              <Link className="secondary-button" to="/organizer/attendance">Scan attendance</Link>
              <Link className="secondary-button" to="/profile">Profile</Link>
            </>
          )}
          {user?.role === "ADMINISTRATOR" && (
            <>
              <Link className="primary-button" to="/admin/events/manage">Approve events</Link>
              <Link className="secondary-button" to="/admin/reports/participation">Participation reports</Link>
              <Link className="secondary-button" to="/events">Open events</Link>
              <Link className="secondary-button" to="/profile">Profile</Link>
            </>
          )}
        </section>
      </main>
    </div>
  );
}
