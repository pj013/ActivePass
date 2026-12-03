import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";

// One component reused by all three roles; apiPath decides which backend endpoint it calls
export default function Dashboard({ title, apiPath }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    api(apiPath).then(setData).catch((err) => setError(err.message));
  }, [apiPath]);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const isStudent = user.role === "STUDENT";
  const isOrganizer = user.role === "ORGANIZER";
  const isAdministrator = user.role === "ADMINISTRATOR";
  const menuItems = isStudent
    ? data?.menu.filter((item) => item !== "Browse Events" && item !== "Profile" && item !== "My Registrations")
    : isOrganizer
      ? data?.menu.filter((item) => !["My Events", "Create Event", "Participants", "Profile"].includes(item))
      : isAdministrator
        ? data?.menu.filter((item) => !["Manage Users", "Approve Events", "Reports", "Profile"].includes(item))
        : data?.menu;

  return (
    <div className="dashboard-page">
      <header className="dashboard-topbar">
        <div className="brand-lockup">
          <span className="brand-mark" aria-hidden="true">A</span>
          <span>ActivePass</span>
        </div>
      </header>
      <main className="dashboard-main">
        <div className="dashboard-heading">
          <div>
            <p className="dashboard-eyebrow">YOUR WORKSPACE</p>
            <h1>{title}</h1>
          </div>
          <button className="secondary-button" onClick={handleLogout}>Logout</button>
        </div>
        <section className="dashboard-card">
          <div className="profile-card">
            {isStudent || isOrganizer || isAdministrator ? (
              <div className="profile-link">
                <span className="profile-avatar" aria-hidden="true">{user.fullName.charAt(0).toUpperCase()}</span>
                <span className="profile-details">
                  <strong>{user.fullName}</strong>
                  <span>{user.email}</span>
                </span>
              </div>
            ) : (
              <Link className="profile-link" to="/profile" aria-label={`View profile for ${user.fullName}`}>
                <span className="profile-avatar" aria-hidden="true">{user.fullName.charAt(0).toUpperCase()}</span>
                <span className="profile-details">
                  <strong>{user.fullName}</strong>
                  <span>{user.email}</span>
                </span>
              </Link>
            )}
            <span className="role-badge">{user.role}</span>
          </div>
          {error && <p className="notice notice-error" role="alert">{error}</p>}
          {data && (
            <div className="dashboard-content">
              <h2>Menu</h2>
              <ul className="dashboard-menu">
                {menuItems.map((item) => <li key={item}>{item}</li>)}
                {isStudent ? (
                  <>
                    <li><Link to="/events">Browse Events</Link></li>
                    <li><Link to="/student/registrations">My Registrations</Link></li>
                  </>
                ) : isOrganizer ? (
                  <>
                    <li><Link to="/organizer/events">My Events</Link></li>
                    <li><Link to="/organizer/events/new">Create Events</Link></li>
                    <li><Link to="/events">Open Events</Link></li>
                  </>
                ) : isAdministrator ? (
                  <>
                    <li><Link to="/events">Open Events</Link></li>
                    <li><Link to="/admin/events/manage">Manage Events</Link></li>
                  </>
                ) : <li><Link to="/events">Open Events</Link></li>}
              </ul>
              <p className="dashboard-message">{data.message}</p>
            </div>
          )}
        </section>
      </main>
    </div>
  );
}
