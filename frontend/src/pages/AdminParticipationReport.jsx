import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";
import { downloadCsv } from "../utils/reportExports";

const emptyFilters = { student: "", event: "", organizer: "", from: "", to: "" };

function displayDate(value) {
  return value ? value.replace("T", " ") : "";
}

export default function AdminParticipationReport() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [filters, setFilters] = useState(emptyFilters);
  const [appliedFilters, setAppliedFilters] = useState("");
  const [refreshKey, setRefreshKey] = useState(0);
  const [records, setRecords] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const queryString = useMemo(() => {
    const params = new URLSearchParams(appliedFilters);
    return params.toString();
  }, [appliedFilters]);

  useEffect(() => {
    let ignore = false;
    api(`/api/admin/reports/participation${queryString ? `?${queryString}` : ""}`)
      .then((data) => {
        if (!ignore) setRecords(data);
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => { ignore = true; };
  }, [queryString, refreshKey]);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const attendedCount = records.filter((record) => record.status === "ATTENDED").length;
  const totalCredits = records.reduce(
    (total, record) => total + (record.creditsAwarded ?? 0),
    0,
  );
  const exportCsv = () => downloadCsv(
    "participation-report.csv",
    ["Student", "Email", "Event", "Organizer", "Event date", "Registered at", "Status", "Attended at", "Credits awarded"],
    records.map((record) => [
      record.studentName,
      record.studentEmail,
      record.eventTitle,
      record.organizerName,
      displayDate(record.eventStartAt),
      displayDate(record.registeredAt),
      record.status,
      displayDate(record.attendedAt),
      record.creditsAwarded,
    ]),
  );

  const updateFilter = (event) => {
    setFilters((current) => ({ ...current, [event.target.name]: event.target.value }));
  };

  const applyFilters = (event) => {
    event.preventDefault();
    const params = new URLSearchParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params.set(key, value);
    });
    setLoading(true);
    setError("");
    setAppliedFilters(params.toString());
    setRefreshKey((current) => current + 1);
  };

  const clearFilters = () => {
    setFilters(emptyFilters);
    setLoading(true);
    setError("");
    setAppliedFilters("");
    setRefreshKey((current) => current + 1);
  };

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
            <p className="dashboard-eyebrow">ADMINISTRATOR REPORT</p>
            <h1>Participation Reports</h1>
          </div>
          <div className="events-header-actions no-print">
            <Link className="secondary-button events-back-link" to={user.dashboardPath}>Dashboard</Link>
            <button className="secondary-button" onClick={handleLogout}>Logout</button>
          </div>
        </div>
        {error && <p className="notice notice-error" role="alert">{error}</p>}
        <section className="dashboard-card events-section no-print">
          <form className="event-filter-form report-filter-form" onSubmit={applyFilters}>
            <div className="form-field">
              <label htmlFor="report-student">Student name or email</label>
              <input id="report-student" name="student" value={filters.student} onChange={updateFilter} />
            </div>
            <div className="form-field">
              <label htmlFor="report-event">Event</label>
              <input id="report-event" name="event" value={filters.event} onChange={updateFilter} />
            </div>
            <div className="form-field">
              <label htmlFor="report-organizer">Organizer</label>
              <input id="report-organizer" name="organizer" value={filters.organizer} onChange={updateFilter} />
            </div>
            <div className="form-field">
              <label htmlFor="report-from">Event date from</label>
              <input id="report-from" name="from" type="date" value={filters.from} onChange={updateFilter} />
            </div>
            <div className="form-field">
              <label htmlFor="report-to">Event date to</label>
              <input id="report-to" name="to" type="date" value={filters.to} onChange={updateFilter} />
            </div>
            <div className="report-filter-actions">
              <button className="primary-button" type="submit">Apply filters</button>
              <button className="secondary-button" type="button" onClick={clearFilters}>Clear</button>
            </div>
          </form>
        </section>
        <section className="dashboard-card events-section">
          <div className="events-section-heading">
            <div>
              <h2>Student participation</h2>
              <p>Registrations and attendance across events. Dates filter on the event start date.</p>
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
            <div><span>Registrations</span><strong>{records.length}</strong></div>
            <div><span>Attended</span><strong>{attendedCount}</strong></div>
            <div><span>Credits awarded</span><strong>{totalCredits}</strong></div>
          </div>
          {loading
            ? <p className="events-empty">Loading participation report...</p>
            : records.length === 0
              ? <p className="events-empty">No participation records match these filters.</p>
              : <div className="report-table-wrap">
                <table className="report-table">
                  <thead><tr>
                    <th>Student</th><th>Email</th><th>Event</th><th>Organizer</th><th>Event date</th>
                    <th>Status</th><th>Attended at</th><th>Credits</th>
                  </tr></thead>
                  <tbody>{records.map((record) => (
                    <tr key={record.registrationId}>
                      <td>{record.studentName}</td>
                      <td>{record.studentEmail}</td>
                      <td>{record.eventTitle}</td>
                      <td>{record.organizerName}</td>
                      <td>{displayDate(record.eventStartAt)}</td>
                      <td>{record.status === "ATTENDED" ? "Attended" : "Registered"}</td>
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
