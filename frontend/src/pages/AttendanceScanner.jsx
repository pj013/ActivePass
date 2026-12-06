import { useEffect, useRef, useState } from "react";
import { Html5Qrcode } from "html5-qrcode";
import { Link, useNavigate } from "react-router-dom";
import { api } from "../api";
import { useAuth } from "../auth-context";

const readerId = "attendance-qr-reader";

export default function AttendanceScanner() {
  const { logout } = useAuth();
  const navigate = useNavigate();
  const scannerRef = useRef(null);
  const decodedRef = useRef(false);
  const [events, setEvents] = useState([]);
  const [eventId, setEventId] = useState("");
  const [cameras, setCameras] = useState([]);
  const [cameraId, setCameraId] = useState("");
  const [ticketCode, setTicketCode] = useState("");
  const [loading, setLoading] = useState(true);
  const [cameraActive, setCameraActive] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [cameraError, setCameraError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let ignore = false;
    api("/api/organizer/events")
      .then((data) => {
        if (!ignore) setEvents(data.filter((event) => event.status === "APPROVED"));
      })
      .catch((err) => {
        if (!ignore) setError(err.message);
      })
      .finally(() => {
        if (!ignore) setLoading(false);
      });

    return () => {
      ignore = true;
      const scanner = scannerRef.current;
      if (scanner?.isScanning) {
        scanner.stop()
          .then(() => scanner.clear())
          .catch((err) => console.error("Could not stop the QR scanner", err));
      }
    };
  }, []);

  const stopCamera = async () => {
    const scanner = scannerRef.current;
    if (!scanner) return;

    try {
      if (scanner.isScanning) await scanner.stop();
      scanner.clear();
    } catch (err) {
      setCameraError(err.message || "Unable to stop the camera.");
    } finally {
      scannerRef.current = null;
      setCameraActive(false);
    }
  };

  const startCamera = async (preferredCameraId = cameraId) => {
    setError("");
    setCameraError("");
    setNotice("");
    if (!eventId) {
      setError("Choose an event before starting the scanner.");
      return;
    }
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
      setCameraError("Camera access requires HTTPS or localhost. You can enter the ticket code manually.");
      return;
    }

    decodedRef.current = false;
    let scanner;
    try {
      const availableCameras = await Html5Qrcode.getCameras();
      if (availableCameras.length === 0) {
        throw new Error("No camera was found. Check that the laptop webcam is connected and enabled.");
      }
      setCameras(availableCameras);
      const selectedCamera = availableCameras.find((camera) => camera.id === preferredCameraId) || availableCameras[0];
      setCameraId(selectedCamera.id);
      scanner = new Html5Qrcode(readerId);
      scannerRef.current = scanner;
      await scanner.start(
        selectedCamera.id,
        { fps: 10, qrbox: { width: 240, height: 240 } },
        (decodedText) => {
          if (decodedRef.current) return;
          decodedRef.current = true;
          setTicketCode(decodedText);
          setNotice("QR code read. Confirm the check-in below.");
          void stopCamera();
        },
        () => {},
      );
      setCameraActive(true);
    } catch (err) {
      if (scanner) {
        scannerRef.current = null;
        scanner.clear();
      }
      setCameraError(`Unable to start camera: ${err.message || "Check browser permissions."} You can enter the ticket code manually.`);
    }
  };

  const changeCamera = async (nextCameraId) => {
    if (cameraActive) await stopCamera();
    setCameraId(nextCameraId);
    if (cameraActive) await startCamera(nextCameraId);
  };

  const handleLogout = async () => {
    await logout();
    navigate("/login", { replace: true });
  };

  const checkIn = async (event) => {
    event.preventDefault();
    setError("");
    setNotice("");
    setBusy(true);
    await stopCamera();
    try {
      const result = await api(`/api/organizer/events/${eventId}/attendance`, {
        method: "POST",
        body: { ticketCode: ticketCode.trim() },
      });
      setNotice(`Checked in ${result.studentName} for ${result.eventTitle}.`);
      setTicketCode("");
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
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
            <p className="dashboard-eyebrow">ORGANIZER</p>
            <h1>Scan attendance</h1>
          </div>
          <div className="events-header-actions">
            <Link className="secondary-button events-back-link" to="/organizer/dashboard">Dashboard</Link>
            <button className="secondary-button" onClick={handleLogout}>Logout</button>
          </div>
        </div>
        <section className="dashboard-card attendance-scanner">
          <h2>Check in a student</h2>
          <p>Choose your event, scan the student’s QR ticket, then confirm check-in.</p>
          {error && <p className="notice notice-error" role="alert">{error}</p>}
          {notice && <p className="notice notice-success" role="status">{notice}</p>}
          {cameraError && <p className="notice notice-error" role="alert">{cameraError}</p>}
          <div className="form-field attendance-event-select">
            <label htmlFor="attendance-event">Event</label>
            <select
              id="attendance-event"
              value={eventId}
              onChange={(event) => setEventId(event.target.value)}
              disabled={loading}
              required
            >
              <option value="">{loading ? "Loading events..." : "Choose an approved event"}</option>
              {events.map((event) => (
                <option key={event.id} value={event.id}>{event.title}</option>
              ))}
            </select>
          </div>
          {!loading && events.length === 0 && (
            <p className="events-empty">You need an approved event before checking in students.</p>
          )}
          {cameras.length > 1 && (
            <div className="form-field attendance-camera-select">
              <label htmlFor="attendance-camera">Camera</label>
              <select
                id="attendance-camera"
                value={cameraId}
                onChange={(event) => changeCamera(event.target.value)}
              >
                {cameras.map((camera, index) => (
                  <option key={camera.id} value={camera.id}>
                    {camera.label || `Camera ${index + 1}`}
                  </option>
                ))}
              </select>
              {cameraActive && <span className="field-optional">Changing this selection restarts the scanner.</span>}
            </div>
          )}
          <div className="attendance-camera-actions">
            <button
              className="primary-button"
              type="button"
              onClick={startCamera}
              disabled={!eventId || cameraActive}
            >
              {cameraActive ? "Camera is on" : "Start camera"}
            </button>
            {cameraActive && (
              <button className="secondary-button" type="button" onClick={stopCamera}>Stop camera</button>
            )}
          </div>
          <div id={readerId} className="attendance-camera" />
          <form className="attendance-code-form" onSubmit={checkIn}>
            <div className="form-field">
              <label htmlFor="ticket-code">Ticket code</label>
              <input
                id="ticket-code"
                value={ticketCode}
                onChange={(event) => setTicketCode(event.target.value)}
                placeholder="Scan a ticket or enter its code"
                maxLength={36}
                required
              />
            </div>
            <button className="primary-button" type="submit" disabled={!eventId || busy || !ticketCode.trim()}>
              {busy ? "Checking in..." : "Confirm check-in"}
            </button>
          </form>
        </section>
      </main>
    </div>
  );
}
