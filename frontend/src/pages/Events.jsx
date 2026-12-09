import { useCallback, useEffect, useMemo, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";

const emptyEvent = {
  title: "",
  description: "",
  category: "",
  location: "",
  startAt: "",
  endAt: "",
  capacity: "",
  activityCredits: "",
  posterUrl: "",
};

const PAGE_SIZE = 10;

function displayDate(value) {
  return value ? value.replace("T", " ") : "";
}

function EventCard({ event, children, detailsPath }) {
  const content = (
    <>
      {event.posterUrl && (
        <img className="event-poster" src={event.posterUrl} alt={`${event.title} poster`} />
      )}
      <div className="event-card-content">
        <div className="event-card-heading">
          <div>
            <p className="event-category">{event.category}</p>
            <h3>{event.title}</h3>
          </div>
          {event.status && <span className={`event-status event-status-${event.status.toLowerCase()}`}>
            {event.status.replaceAll("_", " ")}
          </span>}
        </div>
        <p className="event-description">{event.description}</p>
        <dl className="event-facts">
          <div><dt>When</dt><dd>{displayDate(event.startAt)} – {displayDate(event.endAt)}</dd></div>
          <div><dt>Where</dt><dd>{event.location}</dd></div>
          <div><dt>Organizer</dt><dd>{event.organizerName}</dd></div>
          <div><dt>Spaces</dt><dd>{event.registeredCount} / {event.capacity} registered</dd></div>
          <div><dt>Activity credits</dt><dd>{event.activityCredits}</dd></div>
        </dl>
        {children && <div className="event-card-actions">{children}</div>}
      </div>
    </>
  );
  return detailsPath
    ? <Link className="event-card event-card-clickable" to={detailsPath} aria-label={`View details and attendees for ${event.title}`}>{content}</Link>
    : <article className="event-card">{content}</article>;
}

export default function Events({ view = "all" }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [events, setEvents] = useState([]);
  const [myEvents, setMyEvents] = useState([]);
  const [registrations, setRegistrations] = useState([]);
  const [filters, setFilters] = useState({ keyword: "", category: "", date: "", organizer: "" });
  const [appliedFilters, setAppliedFilters] = useState("");
  const [page, setPage] = useState(0);
  const [pageInfo, setPageInfo] = useState({ totalElements: 0, totalPages: 0 });
  const [knownCategories, setKnownCategories] = useState([]);
  const [form, setForm] = useState(emptyEvent);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const queryString = useMemo(() => {
    const params = new URLSearchParams(appliedFilters);
    params.set("page", String(page));
    params.set("size", String(PAGE_SIZE));
    return `?${params}`;
  }, [appliedFilters, page]);

  const loadWorkspace = useCallback(async () => {
    const requests = [api(`/api/events${queryString}`)];
    if (user.role === "STUDENT") requests.push(api("/api/student/registrations"));
    if (user.role === "ORGANIZER") requests.push(api("/api/organizer/events"));
    if (user.role === "ADMINISTRATOR" && view === "manage") {
      requests.push(api("/api/admin/events/pending"));
    }

    const results = await Promise.all(requests);
    return {
      events: results[0],
      registrations: user.role === "STUDENT" ? results[1] : [],
      myEvents: user.role === "ORGANIZER" || (user.role === "ADMINISTRATOR" && view === "manage")
        ? results[1]
        : [],
    };
  }, [queryString, user.role, view]);

  const applyWorkspace = (workspace) => {
    setEvents(workspace.events.content);
    setPageInfo({
      totalElements: workspace.events.totalElements,
      totalPages: workspace.events.totalPages,
    });
    setKnownCategories((current) => [
      ...new Set([...current, ...workspace.events.content.map((event) => event.category)]),
    ]);
    setRegistrations(workspace.registrations);
    setMyEvents(workspace.myEvents);
  };

  const refresh = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      applyWorkspace(await loadWorkspace());
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [loadWorkspace]);

  useEffect(() => {
    let ignore = false;
    loadWorkspace()
      .then((workspace) => {
        if (ignore) return;
        applyWorkspace(workspace);
        setLoading(false);
      })
      .catch((err) => {
        if (ignore) return;
        setError(err.message);
        setLoading(false);
      });
    return () => { ignore = true; };
  }, [loadWorkspace]);

  const registeredIds = useMemo(
    () => new Set(registrations.map((registration) => registration.eventId)),
    [registrations],
  );
  const checkedInIds = useMemo(
    () => new Set(registrations.filter((registration) => registration.attendedAt).map((registration) => registration.eventId)),
    [registrations],
  );
  const categories = useMemo(
    () => [...knownCategories].sort(),
    [knownCategories],
  );

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const updateForm = (event) => {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  };

  const applyFilters = (event) => {
    event.preventDefault();
    const params = new URLSearchParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params.set(key, value);
    });
    setPage(0);
    setAppliedFilters(params.toString());
  };

  const submitEvent = async (event) => {
    event.preventDefault();
    setBusy("create");
    setError("");
    setNotice("");
    try {
      await api("/api/organizer/events", {
        method: "POST",
        body: {
          ...form,
          capacity: Number(form.capacity),
          activityCredits: Number(form.activityCredits),
        },
      });
      setForm(emptyEvent);
      setNotice("Event submitted for administrator approval.");
      await refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy("");
    }
  };

  const register = async (eventId) => {
    setBusy(String(eventId));
    setError("");
    setNotice("");
    try {
      await api(`/api/student/events/${eventId}/registrations`, { method: "POST" });
      setNotice("You are registered for this event.");
      await refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy("");
    }
  };

  const cancel = async (eventId) => {
    if (!window.confirm("Cancel your registration for this event? Your ticket will stop working.")) return;
    setBusy(String(eventId));
    setError("");
    setNotice("");
    try {
      await api(`/api/student/events/${eventId}/registrations`, { method: "DELETE" });
      setNotice("Your registration has been cancelled.");
      await refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy("");
    }
  };

  const decide = async (eventId, status) => {
    if (status === "REJECTED" && !window.confirm("Reject this event? This decision cannot be changed.")) return;
    setBusy(String(eventId));
    setError("");
    setNotice("");
    try {
      await api(`/api/admin/events/${eventId}/decision`, {
        method: "PUT",
        body: { status },
      });
      setNotice(`Event ${status === "APPROVED" ? "approved" : "rejected"}.`);
      await refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy("");
    }
  };

  const archive = async (eventId) => {
    const confirmed = window.confirm(
      "Remove this event from Open Events? Existing registrations and history will be retained.",
    );
    if (!confirmed) return;

    setBusy(String(eventId));
    setError("");
    setNotice("");
    try {
      await api(`/api/admin/events/${eventId}`, { method: "DELETE" });
      setEvents((current) => current.filter((event) => event.id !== eventId));
      setNotice("Event removed from Open Events. Registration history was retained.");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy("");
    }
  };

  const roleTitle = view === "my"
    ? "My Events"
    : view === "create"
      ? "Create Event"
      : view === "manage"
        ? "Manage Events"
      : view === "browse"
        ? user.role === "STUDENT" ? "Browse events" : "Open Events"
        : user.role === "STUDENT"
          ? "Browse events"
          : user.role === "ORGANIZER" ? "Manage your events" : "Review event submissions";
  const organizerEvents = view === "my"
    ? myEvents.filter((event) => event.status === "APPROVED")
    : myEvents;

  return (
    <div className="dashboard-page">
      <header className="dashboard-topbar">
        <div className="brand-lockup">
          <span className="brand-mark" aria-hidden="true">A</span>
          <span>ActivePass</span>
        </div>
      </header>
      <main className="dashboard-main events-main">
        <div className="dashboard-heading">
          <div>
            <p className="dashboard-eyebrow">EVENTS</p>
            <h1>{roleTitle}</h1>
          </div>
          <div className="events-header-actions">
            <Link className="secondary-button events-back-link" to={user.dashboardPath}>Dashboard</Link>
            <button className="secondary-button" onClick={handleLogout}>Logout</button>
          </div>
        </div>

        {error && <p className="notice notice-error" role="alert">{error}</p>}
        {notice && <p className="notice notice-success" role="status">{notice}</p>}

        {user.role === "ORGANIZER" && view === "create" && (
          <section className="dashboard-card events-section">
            <div className="events-section-heading">
              <div>
                <h2>Create an event</h2>
                <p>New events are listed after an administrator approves them.</p>
              </div>
            </div>
            <form className="event-form" onSubmit={submitEvent}>
              <div className="form-field">
                <label htmlFor="title">Event title</label>
                <input id="title" name="title" value={form.title} onChange={updateForm} maxLength="120" required />
              </div>
              <div className="form-field">
                <label htmlFor="category">Category</label>
                <input id="category" name="category" value={form.category} onChange={updateForm} maxLength="80" placeholder="Workshop, sports, volunteering..." required />
              </div>
              <div className="form-field event-form-wide">
                <label htmlFor="description">Description</label>
                <textarea id="description" name="description" value={form.description} onChange={updateForm} maxLength="2000" rows="4" required />
              </div>
              <div className="form-field">
                <label htmlFor="location">Location</label>
                <input id="location" name="location" value={form.location} onChange={updateForm} maxLength="180" required />
              </div>
              <div className="form-field">
                <label htmlFor="capacity">Capacity</label>
                <input id="capacity" name="capacity" type="number" min="1" step="1" value={form.capacity} onChange={updateForm} required />
              </div>
              <div className="form-field">
                <label htmlFor="startAt">Starts</label>
                <input id="startAt" name="startAt" type="datetime-local" value={form.startAt} onChange={updateForm} required />
              </div>
              <div className="form-field">
                <label htmlFor="endAt">Ends</label>
                <input id="endAt" name="endAt" type="datetime-local" value={form.endAt} onChange={updateForm} required />
              </div>
              <div className="form-field">
                <label htmlFor="activityCredits">Activity credits</label>
                <input id="activityCredits" name="activityCredits" type="number" min="0" step="0.5" value={form.activityCredits} onChange={updateForm} required />
              </div>
              <div className="form-field">
                <label htmlFor="posterUrl">Poster image URL <span className="field-optional">(optional)</span></label>
                <input id="posterUrl" name="posterUrl" type="url" value={form.posterUrl} onChange={updateForm} maxLength="1000" placeholder="https://..." />
              </div>
              <div className="event-form-wide">
                <button className="primary-button" type="submit" disabled={busy === "create"}>
                  {busy === "create" ? "Submitting..." : "Submit for approval"}
                </button>
              </div>
            </form>
          </section>
        )}

        {user.role === "ADMINISTRATOR" && view === "manage" && (
          <section className="dashboard-card events-section">
            <div className="events-section-heading">
              <div>
                <h2>Pending approval</h2>
                <p>Approve events to make them visible to students, or reject them.</p>
              </div>
              <span className="event-count">{myEvents.length} pending</span>
            </div>
            {myEvents.length === 0
              ? <p className="events-empty">There are no events waiting for review.</p>
              : <div className="event-list">{myEvents.map((event) => (
                <EventCard key={event.id} event={event}>
                  <button className="primary-button" onClick={() => decide(event.id, "APPROVED")} disabled={busy === String(event.id)}>
                    Approve
                  </button>
                  <button className="secondary-button" onClick={() => decide(event.id, "REJECTED")} disabled={busy === String(event.id)}>
                    Reject
                  </button>
                </EventCard>
                ))}</div>}
          </section>
        )}

        {user.role === "ORGANIZER" && view !== "create" && view !== "browse" && (
          <section className="dashboard-card events-section">
            <div className="events-section-heading">
              <div>
                <h2>{view === "my" ? "Approved events" : "Your submissions"}</h2>
                <p>{view === "my" ? "Events approved and ready for students." : "Track approval status and current registration counts."}</p>
              </div>
              <span className="event-count">{organizerEvents.length} events</span>
            </div>
            {organizerEvents.length === 0
              ? <p className="events-empty">{view === "my" ? "You do not have any approved events yet." : "You have not submitted any events yet."}</p>
              : <div className="event-list">{organizerEvents.map((event) => (
                <EventCard
                  key={event.id}
                  event={event}
                  detailsPath={view === "my" ? `/organizer/events/${event.id}/attendance` : undefined}
                />
              ))}</div>}
          </section>
        )}

        {user.role === "STUDENT" && (
          <section className="dashboard-card events-section">
            <div className="events-section-heading">
              <div>
                <h2>Your registrations</h2>
                <p>Cancel a registration if your plans change.</p>
              </div>
              <span className="event-count">{registrations.length} registered</span>
            </div>
            {registrations.length === 0
              ? <p className="events-empty">You have not registered for an event yet.</p>
              : <div className="registration-list">{registrations.map((registration) => (
                <article className="registration-item" key={registration.id}>
                  <div>
                    <h3>{registration.eventTitle}</h3>
                    <p>{registration.eventLocation} · {displayDate(registration.startAt)}</p>
                  </div>
                  {registration.attendedAt
                    ? <span className="event-status event-status-approved">Checked in</span>
                    : <button className="secondary-button" onClick={() => cancel(registration.eventId)} disabled={busy === String(registration.eventId)}>
                      Cancel registration
                    </button>}
                </article>
              ))}</div>}
          </section>
        )}

        {(view === "all" || view === "browse") && <section className="dashboard-card events-section">
          <div className="events-section-heading">
            <div>
              <h2>Upcoming approved events</h2>
              <p>Search by keyword, category, date, or organizer.</p>
            </div>
            <span className="event-count">{pageInfo.totalElements} events</span>
          </div>
          <form className="event-filter-form" onSubmit={applyFilters}>
            <div className="form-field">
              <label htmlFor="search-keyword">Keyword</label>
              <input id="search-keyword" value={filters.keyword} onChange={(event) => setFilters({ ...filters, keyword: event.target.value })} placeholder="Title, details, or location" />
            </div>
            <div className="form-field">
              <label htmlFor="search-category">Category</label>
              <select id="search-category" value={filters.category} onChange={(event) => setFilters({ ...filters, category: event.target.value })}>
                <option value="">All categories</option>
                {categories.map((category) => <option key={category} value={category}>{category}</option>)}
              </select>
            </div>
            <div className="form-field">
              <label htmlFor="search-date">Date</label>
              <input id="search-date" type="date" value={filters.date} onChange={(event) => setFilters({ ...filters, date: event.target.value })} />
            </div>
            <div className="form-field">
              <label htmlFor="search-organizer">Organizer</label>
              <input id="search-organizer" value={filters.organizer} onChange={(event) => setFilters({ ...filters, organizer: event.target.value })} placeholder="Organizer name" />
            </div>
            <button className="primary-button" type="submit">Search</button>
          </form>
          {loading
            ? <p className="events-empty">Loading events...</p>
            : events.length === 0
              ? <p className="events-empty">No approved events match your search.</p>
              : <div className="event-list">{events.map((event) => (
                <EventCard key={event.id} event={event}>
                  {user.role === "STUDENT" && (registeredIds.has(event.id)
                    ? checkedInIds.has(event.id)
                      ? <span className="event-status event-status-approved">Checked in</span>
                      : <button className="secondary-button" onClick={() => cancel(event.id)} disabled={busy === String(event.id)}>Cancel registration</button>
                    : <button className="primary-button" onClick={() => register(event.id)} disabled={busy === String(event.id) || event.registeredCount >= event.capacity}>
                      {event.registeredCount >= event.capacity ? "Full" : "Register"}
                    </button>)}
                  {user.role === "ADMINISTRATOR" && (
                    <button className="danger-button" onClick={() => archive(event.id)} disabled={busy === String(event.id)}>
                      Delete
                    </button>
                  )}
                </EventCard>
              ))}</div>}
          {!loading && pageInfo.totalPages > 1 && (
            <nav className="event-pager" aria-label="Event pages">
              <button className="secondary-button" type="button" onClick={() => setPage((current) => current - 1)} disabled={page === 0}>
                Previous
              </button>
              <span>Page {page + 1} of {pageInfo.totalPages}</span>
              <button className="secondary-button" type="button" onClick={() => setPage((current) => current + 1)} disabled={page + 1 >= pageInfo.totalPages}>
                Next
              </button>
            </nav>
          )}
        </section>}
      </main>
    </div>
  );
}
