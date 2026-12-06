import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";
import { downloadCsv } from "../utils/reportExports";

function displayDate(value) {
  return value ? value.replace("T", " ") : "";
}

export default function StudentParticipation() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let ignore = false;
    api("/api/student/participation")
      .then((data) => {
        if (!ignore) setReport(data);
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

  const records = report?.records ?? [];
  const exportCsv = () => downloadCsv(
    "my-participation.csv",
    ["Event", "Organizer", "Event date", "Attended at", "Credits awarded"],
    records.map((record) => [
      record.eventTitle,
      record.organizerName,
      displayDate(record.eventStartAt),
      displayDate(record.attendedAt),
      record.creditsAwarded,
    ]),
  );

  return (
    <div className="dashboard-page">
      <header className="dashboard-topbar no-print">
        <div className="brand-lockup">
          <span className="brand-mark" aria-hidden="true">A</span>
          <span>ActivePass</span>
        </div>
      </header>
      <main className="dashboard-main events-main">
        <div className="dashboard-heading">
          <div>
            <p className="dashboard-eyebrow">STUDENT REPORT</p>
            <h1>My Participation</h1>
          </div>
          <div className="events-header-actions no-print">
            <Link className="secondary-button events-back-link" to={user.dashboardPath}>Dashboard</Link>
            <Link className="secondary-button events-back-link" to="/student/registrations">My registrations</Link>
            <button className="secondary-button" onClick={handleLogout}>Logout</button>
          </div>
        </div>
        {error && <p className="notice notice-error" role="alert">{error}</p>}
        <section className="dashboard-card events-section">
          <div className="events-section-heading">
            <div>
              <h2>Attended events</h2>
              <p>Your attendance history and activity credits awarded.</p>
            </div>
            <div className="report-actions no-print">
              <button className="secondary-button" type="button" onClick={exportCsv} disabled={loading || records.length === 0}>
                Download CSV
              </button>
              <button className="secondary-button" type="button" onClick={() => window.print()} disabled={loading}>
                Print / Save PDF
              </button>
            </div>
          </div>
          <div className="report-summary">
            <div><span>Events attended</span><strong>{records.length}</strong></div>
            <div><span>Total activity credits</span><strong>{report?.totalCredits ?? 0}</strong></div>
          </div>
          {loading
            ? <p className="events-empty">Loading your participation...</p>
            : records.length === 0
              ? <p className="events-empty">Your attended events and credits will appear here after check-in.</p>
              : <div className="report-table-wrap">
                <table className="report-table">
                  <thead><tr>
                    <th>Event</th><th>Organizer</th><th>Event date</th><th>Attended at</th><th>Credits</th>
                  </tr></thead>
                  <tbody>{records.map((record) => (
                    <tr key={record.registrationId}>
                      <td>{record.eventTitle}</td>
                      <td>{record.organizerName}</td>
                      <td>{displayDate(record.eventStartAt)}</td>
                      <td>{displayDate(record.attendedAt)}</td>
                      <td>{record.creditsAwarded ?? 0}</td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>}
        </section>
      </main>
    </div>
  );
}
