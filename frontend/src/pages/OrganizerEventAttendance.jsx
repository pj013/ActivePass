import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";
import { downloadCsv } from "../utils/reportExports";

function displayDate(value) {
  return value ? value.replace("T", " ") : "";
}

function editValues(event) {
  return {
    title: event.title,
    description: event.description,
    category: event.category,
    location: event.location,
    startAt: event.startAt.slice(0, 16),
    endAt: event.endAt.slice(0, 16),
    capacity: String(event.capacity),
    activityCredits: String(event.activityCredits),
    posterUrl: event.posterUrl ?? "",
  };
}

export default function OrganizerEventAttendance() {
  const { eventId } = useParams();
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [attendance, setAttendance] = useState(null);
  const [editForm, setEditForm] = useState(null);
  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let ignore = false;
    api(`/api/organizer/events/${eventId}/attendance`)
      .then((data) => {
        if (!ignore) {
          setAttendance(data);
          setEditForm(editValues(data.event));
        }
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });
    return () => { ignore = true; };
  }, [eventId]);

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const event = attendance?.event;
  const attendees = attendance?.attendees ?? [];
  const checkedInAttendees = attendees.filter((attendee) => attendee.attendedAt);
  const updateEditForm = (inputEvent) => {
    setEditForm((current) => ({ ...current, [inputEvent.target.name]: inputEvent.target.value }));
  };
  const saveEvent = async (inputEvent) => {
    inputEvent.preventDefault();
    setSaving(true);
    setError("");
    setNotice("");
    try {
      const updatedEvent = await api(`/api/organizer/events/${eventId}`, {
        method: "PUT",
        body: {
          ...editForm,
          capacity: Number(editForm.capacity),
          activityCredits: Number(editForm.activityCredits),
        },
      });
      setAttendance((current) => ({ ...current, event: updatedEvent }));
      setEditing(false);
      setNotice("Event details saved. Google Calendar entries will update shortly.");
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  };
  const exportCsv = () => downloadCsv(
    `event-${eventId}-attendance.csv`,
    ["Student", "Email", "Registered at", "Attendance status", "Checked in at", "Credits awarded"],
    attendees.map((attendee) => [
      attendee.studentName,
      attendee.studentEmail,
      displayDate(attendee.registeredAt),
      attendee.attendedAt ? "Attended" : "Registered",
      displayDate(attendee.attendedAt),
      attendee.creditsAwarded,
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
            <p className="dashboard-eyebrow">EVENT DETAILS</p>
            <h1>{event?.title || "Event attendance"}</h1>
          </div>
          <div className="events-header-actions no-print">
            <Link className="secondary-button events-back-link" to="/organizer/events">My events</Link>
            <button className="secondary-button" onClick={handleLogout}>Logout</button>
          </div>
        </div>
        {error && <p className="notice notice-error" role="alert">{error}</p>}
        {notice && <p className="notice notice-success" role="status">{notice}</p>}
        {loading
          ? <p className="events-empty">Loading event details...</p>
          : event && (
            <>
              <section className="dashboard-card events-section">
                <div className="events-section-heading">
                  <div>
                    <p className="event-category">{event.category}</p>
                    <h2>{event.title}</h2>
                  </div>
                  <span className="event-status event-status-approved">APPROVED</span>
                </div>
                <p className="event-description">{event.description}</p>
                <dl className="event-facts">
                  <div><dt>When</dt><dd>{displayDate(event.startAt)} – {displayDate(event.endAt)}</dd></div>
                  <div><dt>Where</dt><dd>{event.location}</dd></div>
                  <div><dt>Registered</dt><dd>{event.registeredCount} / {event.capacity}</dd></div>
                  <div><dt>Attended</dt><dd>{checkedInAttendees.length}</dd></div>
                  <div><dt>Activity credits</dt><dd>{event.activityCredits}</dd></div>
                </dl>
                <div className="event-card-actions no-print">
                  <Link className="primary-button" to="/organizer/attendance">Scan attendance</Link>
                  {!editing && (
                    <button className="secondary-button" type="button" onClick={() => setEditing(true)}>
                      Edit event details
                    </button>
                  )}
                </div>
                {editing && editForm && (
                  <form className="event-form no-print" onSubmit={saveEvent}>
                    <div className="form-field">
                      <label htmlFor="edit-title">Event title</label>
                      <input id="edit-title" name="title" value={editForm.title} onChange={updateEditForm} maxLength="120" required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-category">Category</label>
                      <input id="edit-category" name="category" value={editForm.category} onChange={updateEditForm} maxLength="80" required />
                    </div>
                    <div className="form-field event-form-wide">
                      <label htmlFor="edit-description">Description</label>
                      <textarea id="edit-description" name="description" value={editForm.description} onChange={updateEditForm} maxLength="2000" rows="4" required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-location">Location</label>
                      <input id="edit-location" name="location" value={editForm.location} onChange={updateEditForm} maxLength="180" required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-capacity">Capacity</label>
                      <input id="edit-capacity" name="capacity" type="number" min={Math.max(1, event.registeredCount)} step="1" value={editForm.capacity} onChange={updateEditForm} required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-startAt">Starts</label>
                      <input id="edit-startAt" name="startAt" type="datetime-local" value={editForm.startAt} onChange={updateEditForm} required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-endAt">Ends</label>
                      <input id="edit-endAt" name="endAt" type="datetime-local" value={editForm.endAt} onChange={updateEditForm} required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-activityCredits">Activity credits</label>
                      <input id="edit-activityCredits" name="activityCredits" type="number" min="0" step="0.01" value={editForm.activityCredits} onChange={updateEditForm} required />
                    </div>
                    <div className="form-field">
                      <label htmlFor="edit-posterUrl">Poster image URL <span className="field-optional">(optional)</span></label>
                      <input id="edit-posterUrl" name="posterUrl" type="url" value={editForm.posterUrl} onChange={updateEditForm} maxLength="1000" />
                    </div>
                    <div className="event-form-wide event-card-actions">
                      <button className="primary-button" type="submit" disabled={saving}>
                        {saving ? "Saving..." : "Save changes"}
                      </button>
                      <button className="secondary-button" type="button" onClick={() => {
                        setEditForm(editValues(event));
                        setEditing(false);
                      }} disabled={saving}>
                        Cancel
                      </button>
                    </div>
                  </form>
                )}
              </section>
              <section className="dashboard-card events-section">
                <div className="events-section-heading">
                  <div>
                    <h2>Participation report</h2>
                    <p>{checkedInAttendees.length} attended out of {attendees.length} registered.</p>
                  </div>
                  <div className="report-actions no-print">
                    <button className="secondary-button" type="button" onClick={exportCsv} disabled={attendees.length === 0}>
                      Download CSV
                    </button>
                    <button className="secondary-button" type="button" onClick={() => window.print()}>
                      Print / Save PDF
                    </button>
                  </div>
                </div>
                {attendees.length === 0
                  ? <p className="events-empty">No students have registered for this event yet.</p>
                  : <div className="registration-list">{attendees.map((attendee) => (
                    <article className="registration-item" key={attendee.registrationId}>
                      <div>
                        <h3>{attendee.studentName}</h3>
                        <p>{attendee.studentEmail}</p>
                        <p>Registered {displayDate(attendee.registeredAt)}</p>
                        <p>{attendee.attendedAt
                          ? `Checked in ${displayDate(attendee.attendedAt)} · ${attendee.creditsAwarded ?? 0} credits`
                          : "Not checked in"}</p>
                      </div>
                      <span className={`event-status ${attendee.attendedAt ? "event-status-approved" : ""}`}>
                        {attendee.attendedAt ? "Attended" : "Registered"}
                      </span>
                    </article>
                  ))}</div>}
              </section>
            </>
          )}
      </main>
    </div>
  );
}
