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

## Email (Mailjet SMTP)

ActivePass sends all of its emails (password-reset links, QR tickets, and event notifications) through **Mailjet over SMTP**. Any other SMTP provider (for example Gmail) also works, and the Brevo HTTP API is supported as an alternative (see below).

### Emails sent

| When | Recipient | Contents |
|---|---|---|
| A user requests a password reset (`/forgot-password`) | that user | one-time reset link (expires in 15 minutes) |
| A student registers for an event | the student | event details, QR ticket, and ticket code |
| The student clicks **Email my ticket** on My Registrations | the student | the QR ticket again |
| A student cancels a registration | the student | cancellation notice |
| An administrator approves or rejects an event | the organizer | decision and event details |
| An organizer edits an approved event | every registered student | updated event details |
| An administrator cancels (archives) an event | every registered student | cancellation notice |

Emails go to the address stored on the ActivePass account. The seeded `@test.com` accounts have no real inbox, so test with an account registered with a real email address.

The QR code in the email encodes the same ticket code shown on My Registrations, so organizers can scan it with the attendance scanner. Over SMTP the QR code is shown inline in the email body.

### Mailjet setup

1. Create a Mailjet account. In **API → API Key Management**, copy the **API Key** and the **Secret Key** (use the copy buttons; both are 32 characters).
2. In **Account settings → Senders and Domains → Add a domain or sender address**, add the address you will send from and click the confirmation link Mailjet emails to it. It must show as **Active**.
3. Add the settings to `auth-backend/.env` (ignored by Git):

```env
MAIL_HOST=in-v3.mailjet.com
MAIL_PORT=587
MAIL_USERNAME=<Mailjet API Key>
MAIL_PASSWORD=<Mailjet Secret Key>
MAIL_FROM=<verified Mailjet sender address>
MAIL_FROM_NAME=ActivePass
```

`MAIL_SMTP_AUTH` and `MAIL_SMTP_STARTTLS` default to `true`. Set `FRONTEND_URL` to the public frontend origin so links in emails point to the correct app (default `http://localhost:5173`).

4. Restart the backend. The startup log shows `Emails will be sent through SMTP server in-v3.mailjet.com`.

### How sending works

- **Password reset** is sent during the request. Reset tokens are stored only as SHA-256 hashes, expire after 15 minutes, and can be used once. If sending fails, the new token is discarded. The forgot-password response never reveals whether an account exists or whether delivery succeeded.
- **Tickets and notifications** are sent in the background after the database change commits, so a mail failure never blocks or undoes a registration or event change.

### Troubleshooting

Check the backend console after triggering an email:

| Console message | Meaning / fix |
|---|---|
| `Password reset email sent to ... via SMTP` / `Sent "..." to ... via SMTP` | Mailjet accepted the email. If it does not arrive, check the spam folder and the message status in Mailjet **Stats**. |
| `Password reset requested for ..., but no active account uses that email` | No account has that email; nothing was sent. |
| `MailAuthenticationException: Authentication failed` | Wrong Mailjet credentials: recopy the API Key (`MAIL_USERNAME`) and Secret Key (`MAIL_PASSWORD`), then restart. |
| `No email provider configured` (at startup) | Neither `MAIL_HOST` nor `BREVO_API_KEY` is set; emails are only logged. |

If Mailjet shows a message as **blocked**, the sender address is usually not verified, or a new account is still under review.

### Alternative providers

**Gmail SMTP:** set `MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, your Gmail address as `MAIL_USERNAME` and `MAIL_FROM`, and a Google App Password (requires 2-Step Verification) as `MAIL_PASSWORD`.

**Brevo API:** if `BREVO_API_KEY` is set, all emails are sent through the Brevo transactional email API instead of SMTP. Create the key in Brevo under **SMTP & API → API Keys** (it starts with `xkeysib-`), verify a sender, and set:

```env
BREVO_API_KEY=<Brevo API key>
BREVO_SENDER_EMAIL=<verified Brevo sender address>   # optional; defaults to MAIL_FROM
```

With Brevo, the QR code is attached as `activepass-ticket.png` instead of being shown inline.

## Error responses

Every API error uses the same JSON shape (see `GlobalExceptionHandler`):

```json
{"timestamp": "2026-12-09T10:15:30Z", "status": 400, "error": "Page size must be between 1 and 100", "path": "/api/events"}
```

Validation errors add `"fields": {"title": "title must not be blank"}`. Status codes: 400 invalid input, 401 not logged in or session expired, 403 wrong role / not your record / missing CSRF token, 404 not found, 409 conflict (duplicate registration, full event, already checked in), 500 unexpected error (details are logged, never returned).

## Running tests

```powershell
./mvnw test      # or: mvn test
```

Controller tests use MockMvc with the real security configuration; the event search query runs against an in-memory H2 database, so no PostgreSQL is needed for tests.

## Test accounts

DEV seeder: student@test.com / Student123!, organizer@test.com / Organizer123!, admin@test.com / Admin123!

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
| GET  | /api/events | any logged-in user; approved events, optional `keyword`, `category`, `date` (YYYY-MM-DD), and `organizer` filters; paged with `page` (0-based, default 0) and `size` (1-100, default 20); returns `{content, page, size, totalElements, totalPages}` |
| POST | /api/organizer/events | ORGANIZER; submits an event for admin approval |
| GET  | /api/organizer/events | ORGANIZER; lists own submitted events |
| PUT  | /api/organizer/events/{eventId} | ORGANIZER; updates details of an owned, approved event |
| GET  | /api/admin/events/pending | ADMINISTRATOR |
| PUT  | /api/admin/events/{eventId}/decision | ADMINISTRATOR; body `{status: "APPROVED"}` or `{status: "REJECTED"}` |
| DELETE | /api/admin/events/{eventId} | ADMINISTRATOR; archives an approved event and retains registration history |
| GET  | /api/student/registrations | STUDENT |
| POST | /api/student/events/{eventId}/registrations/ticket-email | STUDENT; re-sends the QR ticket email (202 Accepted) |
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
