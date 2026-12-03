import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";

function displayDate(value) {
  return value ? value.replace("T", " ") : "";
}

export default function StudentRegistrations() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [registrations, setRegistrations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyEventId, setBusyEventId] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let ignore = false;
    api("/api/student/registrations")
      .then((data) => {
        if (!ignore) setRegistrations(data);
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => { ignore = true; };
  }, []);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const cancelRegistration = async (eventId) => {
    setBusyEventId(eventId);
    setError("");
    setNotice("");
    try {
      await api(`/api/student/events/${eventId}/registrations`, { method: "DELETE" });
      setRegistrations((current) => current.filter((registration) => registration.eventId !== eventId));
      setNotice("Your registration has been cancelled.");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyEventId(null);
    }
  };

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
            <p className="dashboard-eyebrow">STUDENT</p>
            <h1>My Registrations</h1>
          </div>
          <div className="events-header-actions">
            <Link className="secondary-button events-back-link" to={user.dashboardPath}>Dashboard</Link>
            <button className="secondary-button" onClick={handleLogout}>Logout</button>
          </div>
        </div>
        <section className="dashboard-card events-section">
          <div className="events-section-heading">
            <div>
              <h2>Registered events</h2>
              <p>Events you have signed up for.</p>
            </div>
            <span className="event-count">{registrations.length} registered</span>
          </div>
          {error && <p className="notice notice-error" role="alert">{error}</p>}
          {notice && <p className="notice notice-success" role="status">{notice}</p>}
          {loading
            ? <p className="events-empty">Loading your registrations...</p>
            : registrations.length === 0
              ? <p className="events-empty">You have not registered for any events yet.</p>
              : <div className="registration-list">{registrations.map((registration) => (
                <article className="registration-item" key={registration.id}>
                  <div>
                    <h3>{registration.eventTitle}</h3>
                    <p>{registration.eventLocation} · {displayDate(registration.startAt)} – {displayDate(registration.endAt)}</p>
                    <p>Registered {displayDate(registration.registeredAt)}</p>
                  </div>
                  <button
                    className="secondary-button"
                    onClick={() => cancelRegistration(registration.eventId)}
                    disabled={busyEventId === registration.eventId}
                  >
                    {busyEventId === registration.eventId ? "Cancelling..." : "Cancel registration"}
                  </button>
                </article>
              ))}</div>}
        </section>
      </main>
    </div>
  );
}
