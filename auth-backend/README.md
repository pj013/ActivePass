# Auth + RBAC backend (Spring Boot 3, session-based)

Run: `mvn spring-boot:run`  (Java 17+)

## Database configuration

Set `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` in the environment before starting the backend. For example, in PowerShell:

```powershell
$env:DB_URL = "jdbc:postgresql://<your-host>:5432/postgres?sslmode=require"
$env:DB_USERNAME = "<your-database-username>"
$env:DB_PASSWORD = "<your-database-password>"
mvn spring-boot:run
```

Replace the placeholders with your database connection values. Do not commit credentials or put them in frontend `VITE_` variables.

Password recovery requires an SMTP server. Set `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and optionally `MAIL_FROM` and `MAIL_SMTP_AUTH` / `MAIL_SMTP_STARTTLS`. Set `FRONTEND_URL` to the public frontend origin so reset links point to the correct app. Reset tokens expire after 15 minutes, are stored only as SHA-256 hashes, and can be used once.

For Gmail delivery, the SMTP sender account needs 2-Step Verification and a Google App Password; a normal Gmail sign-in password will not work. Set these variables in the same PowerShell window used to start Maven, then restart the backend:

```powershell
$env:MAIL_HOST = "smtp.gmail.com"
$env:MAIL_PORT = "587"
$env:MAIL_USERNAME = "<sender Gmail address>"
$env:MAIL_PASSWORD = "<Google App Password>"
$env:MAIL_FROM = "<sender Gmail address>"
$env:MAIL_SMTP_AUTH = "true"
$env:MAIL_SMTP_STARTTLS = "true"
mvn spring-boot:run
```

`MAIL_USERNAME` and `MAIL_PASSWORD` authenticate the sender. The reset email is delivered to the Gmail address stored on the matching ActivePass user account. The forgot-password response intentionally does not reveal whether an account exists or whether mail delivery succeeded; inspect the backend console for SMTP errors.

Test accounts (DEV seeder): student@test.com / Student123!, organizer@test.com / Organizer123!, admin@test.com / Admin123!

## Endpoints
| Method | Path | Access |
|---|---|---|
| GET  | /api/auth/csrf | public (sets XSRF-TOKEN cookie) |
| POST | /api/auth/login | public, body `{email, password}` |
| GET  | /api/auth/me | any logged-in user |
| PUT  | /api/auth/profile | any logged-in user; updates only the current user |
| POST | /api/auth/change-password | any logged-in user; requires current password |
| POST | /api/auth/forgot-password | public; body `{email}` |
| POST | /api/auth/reset-password | public; body `{token, newPassword, confirmPassword}` |
| POST | /api/auth/logout | any logged-in user |
| GET  | /api/student/dashboard | STUDENT |
| GET  | /api/organizer/dashboard | ORGANIZER |
| GET  | /api/admin/dashboard | ADMINISTRATOR |
| GET  | /api/events | any logged-in user; approved events, optional `keyword`, `category`, `date` (YYYY-MM-DD), and `organizer` filters |
| POST | /api/organizer/events | ORGANIZER; submits an event for admin approval |
| GET  | /api/organizer/events | ORGANIZER; lists own submitted events |
| PUT  | /api/organizer/events/{eventId} | ORGANIZER; updates details of an owned, approved event |
| GET  | /api/admin/events/pending | ADMINISTRATOR |
| PUT  | /api/admin/events/{eventId}/decision | ADMINISTRATOR; body `{status: "APPROVED"}` or `{status: "REJECTED"}` |
| DELETE | /api/admin/events/{eventId} | ADMINISTRATOR; archives an approved event and retains registration history |
| GET  | /api/student/registrations | STUDENT |
| GET  | /api/student/calendar/status | STUDENT; reports whether Calendar is configured and connected |
| GET  | /api/student/calendar/connect | STUDENT; starts Google OAuth consent |
| GET  | /api/calendar/google/callback | Google OAuth callback |
| POST | /api/student/events/{eventId}/registrations | STUDENT; reserves one seat |
| DELETE | /api/student/events/{eventId}/registrations | STUDENT; cancels own registration |
| POST | /api/organizer/events/{eventId}/attendance | ORGANIZER; body `{ticketCode}`; checks in a valid ticket once |
| GET  | /api/organizer/events/{eventId}/attendance | ORGANIZER; lists registrants and attendance status for own event |

Events store a title, description, category, location, start/end time, capacity,
activity credits, and an optional poster image URL. Organizer submissions remain
pending until an administrator approves them. Registration rejects duplicate
entries and full events. Each registration receives a unique ticket code, which
the student registrations response uses to generate a QR ticket in the frontend.
Organizers can check in tickets for their own approved events; invalid tickets,
tickets for another event, and duplicate check-ins are rejected. Students cannot
cancel a registration after it has been checked in.
An organizer cannot submit an event again when the title, venue, and start/end
times match an existing pending or approved event. Rejected events can be
resubmitted. Archived events are removed from event browsing, while their
registrations and history are retained.

## Google Calendar reminders

The Calendar integration uses per-student Google OAuth. Each student connects
their own Google account from **My Registrations**. After that, new registrations
are queued for Google Calendar with the event title, description, venue, and
local start/end times; the student is invited by email and receives popup
reminders one day and one hour before the event. Cancelling a registration or
archiving an event queues its calendar entry for deletion. Calendar failures do
not block registration; jobs retry automatically up to five times, and jobs
without a connected account wait until the student connects. Organizers can edit
approved event details from the attendance page; registered students' calendar
entries are queued for update.

The **My Registrations** page also shows the scheduled reminder times and an
in-app alert when an upcoming event is within one day or one hour. These alerts
are visible while the student is on that page; they are not browser push
notifications and will not appear while ActivePass is closed.

1. In Google Cloud Console, enable the Google Calendar API and configure the
   OAuth consent screen. Add student Google accounts as test users while the app
   is in testing mode.
2. Create an OAuth client ID of type **Web application**. Add this exact
   authorized redirect URI:
   `http://localhost:5173/api/calendar/google/callback`
   For HTTPS/tunnel use, add and configure the exact frontend origin the student
   will use, followed by `/api/calendar/google/callback`.
3. Generate a 32-byte encryption key once:

   ```powershell
   python -c "import base64,secrets; print(base64.b64encode(secrets.token_bytes(32)).decode())"
   ```

   Save the output in a password manager. Keep using the same key; changing it
   makes previously stored Google refresh tokens unreadable.
4. Set the OAuth client values and saved encryption key in the same PowerShell
   window used to start the backend, then restart it:

   ```powershell
   $env:GOOGLE_CLIENT_ID = "<OAuth client ID>"
   $env:GOOGLE_CLIENT_SECRET = "<OAuth client secret>"
   $env:GOOGLE_REDIRECT_URI = "http://localhost:5173/api/calendar/google/callback"
   $env:GOOGLE_TOKEN_ENCRYPTION_KEY = "<saved base64 encryption key>"
   $env:APP_TIME_ZONE = "Asia/Manila"
   mvn spring-boot:run
   ```

   `GOOGLE_REDIRECT_URI` must exactly match the URI registered with Google.
   Never put these values in the frontend or commit them. The backend stores
   refresh tokens encrypted with AES-GCM. OAuth state is single-use and expires
   after ten minutes.

## Quick curl test
```
curl -i -c jar -b jar http://localhost:8080/api/auth/csrf
TOKEN=$(grep XSRF-TOKEN jar | awk '{print $7}')
curl -i -c jar -b jar -H "X-XSRF-TOKEN: $TOKEN" -H "Content-Type: application/json" \
  -d '{"email":"student@test.com","password":"Student123!"}' http://localhost:8080/api/auth/login
curl -i -b jar http://localhost:8080/api/student/dashboard   # 200
curl -i -b jar http://localhost:8080/api/admin/dashboard     # 403
```
