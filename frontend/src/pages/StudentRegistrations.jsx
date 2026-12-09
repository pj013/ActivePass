import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { QRCodeSVG } from "qrcode.react";
import { api } from "../api";
import { useAuth } from "../auth-context";

function displayDate(value) {
  return value ? value.replace("T", " ") : "";
}

const DAY_MS = 24 * 60 * 60 * 1000;
const HOUR_MS = 60 * 60 * 1000;

function formatReminderDate(value) {
  return new Date(value).toLocaleString(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
  });
}

function getDueReminderKinds(registration, now) {
  const startAt = new Date(registration.startAt);
  const timeUntilStart = startAt.getTime() - now;
  if (!Number.isFinite(timeUntilStart) || timeUntilStart <= 0) return [];

  return [
    ...(timeUntilStart <= DAY_MS ? ["1-day"] : []),
    ...(timeUntilStart <= HOUR_MS ? ["1-hour"] : []),
  ];
}

function getUpcomingRegistrations(registrations, now) {
  return registrations.filter((registration) => (
    new Date(registration.startAt).getTime() > now
  ));
}

export default function StudentRegistrations() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [registrations, setRegistrations] = useState([]);
  const [currentTime, setCurrentTime] = useState(() => Date.now());
  const [calendarStatus, setCalendarStatus] = useState(null);
  const [calendarError, setCalendarError] = useState("");
  const [loading, setLoading] = useState(true);
  const [busyEventId, setBusyEventId] = useState(null);
  const [emailingEventId, setEmailingEventId] = useState(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    const intervalId = window.setInterval(() => setCurrentTime(Date.now()), 30_000);
    return () => window.clearInterval(intervalId);
  }, []);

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

  useEffect(() => {
    let ignore = false;
    api("/api/student/calendar/status")
      .then((status) => {
        if (!ignore) setCalendarStatus(status);
      })
      .catch((err) => {
        if (!ignore) setCalendarError(err.message);
      });
    return () => { ignore = true; };
  }, []);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const cancelRegistration = async (eventId) => {
    if (!window.confirm("Cancel your registration for this event? Your ticket will stop working.")) return;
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
  const emailTicket = async (eventId) => {
    setEmailingEventId(eventId);
    setError("");
    setNotice("");
    try {
      const result = await api(`/api/student/events/${eventId}/registrations/ticket-email`, { method: "POST" });
      setNotice(result?.message || "Your ticket is on its way to your email.");
    } catch (err) {
      setError(err.message);
    } finally {
      setEmailingEventId(null);
    }
  };
  const calendarResult = new URLSearchParams(window.location.search).get("calendar");
  const upcomingRegistrations = getUpcomingRegistrations(registrations, currentTime);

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
        {calendarResult === "connected" && (
          <p className="notice notice-success" role="status">Google Calendar is connected. Your event reminders will sync shortly.</p>
        )}
        {calendarResult === "denied" && (
          <p className="notice notice-error" role="alert">Google Calendar was not connected. You can try again whenever you are ready.</p>
        )}
        {calendarResult === "error" && (
          <p className="notice notice-error" role="alert">Google Calendar could not be connected. Try again, and contact the administrator if the problem continues.</p>
        )}
        <section className="dashboard-card events-section">
          <div className="events-section-heading">
            <div>
              <h2>Google Calendar reminders</h2>
              <p>Connect Google Calendar to add events there. ActivePass also shows reminders here.</p>
            </div>
            {calendarStatus?.configured && !calendarStatus.connected && (
              <a className="primary-button calendar-connect-button" href="/api/student/calendar/connect">
                Connect Google Calendar
              </a>
            )}
            {calendarStatus?.configured && calendarStatus.connected && (
              <a className="secondary-button calendar-connect-button" href="/api/student/calendar/connect">
                Reconnect Google Calendar
              </a>
            )}
          </div>
          {calendarError && <p className="notice notice-error" role="alert">{calendarError}</p>}
          {!calendarStatus
            ? <p className="events-empty">Checking calendar connection...</p>
            : !calendarStatus.configured
              ? <p className="events-empty">Google Calendar is not configured yet. Ask the administrator to finish the Google Cloud setup.</p>
              : calendarStatus.connected
                ? <p className="notice notice-success" role="status">
                  Connected. Registered events will be added with reminders one day and one hour before they start.
                </p>
                : <p className="events-empty">Connect once to enable automatic calendar reminders for your registrations.</p>}
          {upcomingRegistrations.length > 0 && (
            <div className="calendar-reminder-schedule">
              <h3>Upcoming reminder times</h3>
              <ul aria-live="polite">
              {upcomingRegistrations.map((registration) => {
                const startAt = new Date(registration.startAt);
                const dueKinds = getDueReminderKinds(registration, currentTime);
                return (
                  <li
                    className={dueKinds.length > 0 ? "reminder-schedule-item-due" : undefined}
                    key={registration.id}
                  >
                    <strong>{registration.eventTitle}</strong>
                    <span>
                      1 day before: {formatReminderDate(new Date(startAt.getTime() - DAY_MS))}
                      {dueKinds.includes("1-day") && <span className="reminder-due-badge" role="status">Due</span>}
                      {" · "}
                      1 hour before: {formatReminderDate(new Date(startAt.getTime() - HOUR_MS))}
                      {dueKinds.includes("1-hour") && <span className="reminder-due-badge" role="status">Due</span>}
                    </span>
                  </li>
                );
              })}
              </ul>
            </div>
          )}
          {upcomingRegistrations.length === 0 && (
            <p className="events-empty">
              No upcoming event reminders. Reminder times appear here for future registered events.
            </p>
          )}
        </section>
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
                    <p>{registration.attendedAt
                      ? `Attendance checked in ${displayDate(registration.attendedAt)}`
                      : "Attendance not recorded yet"}</p>
                  </div>
                  <div className="registration-ticket">
                    <QRCodeSVG
                      value={registration.ticketCode}
                      size={160}
                      level="M"
                      title={`Ticket QR code for ${registration.eventTitle}`}
                    />
                    <span>Show this ticket at the event</span>
                    <code className="registration-ticket-code">{registration.ticketCode}</code>
                    {!registration.attendedAt && (
                      <button
                        className="secondary-button"
                        type="button"
                        onClick={() => emailTicket(registration.eventId)}
                        disabled={emailingEventId === registration.eventId}
                      >
                        {emailingEventId === registration.eventId ? "Sending..." : "Email my ticket"}
                      </button>
                    )}
                  </div>
                  {registration.attendedAt
                    ? <span className="event-status event-status-approved">Checked in</span>
                    : <button
                      className="secondary-button"
                      onClick={() => cancelRegistration(registration.eventId)}
                      disabled={busyEventId === registration.eventId}
                    >
                      {busyEventId === registration.eventId ? "Cancelling..." : "Cancel registration"}
                    </button>}
                </article>
              ))}</div>}
        </section>
      </main>
    </div>
  );
}
