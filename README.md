# ActivePass

ActivePass is an event management and attendance web application. Organizers
submit and manage events, administrators review them, and students register,
receive QR tickets, and track attendance and activity credits.

## System overview

| Role | Main capabilities |
|---|---|
| Student | Browse approved events, register or cancel before check-in, display a QR ticket, view participation and activity credits, and optionally connect Google Calendar |
| Organizer | Submit events for approval, edit approved events, scan or manually verify tickets, and review event attendance |
| Administrator | Approve or reject event submissions, archive approved events, and filter or export participation reports |

### Event and attendance flow

1. An organizer submits an event.
2. An administrator approves or rejects it.
3. Students register for approved events. Registration reserves a seat and creates a unique QR ticket.
4. An organizer checks in a ticket for their event. Duplicate check-ins and invalid tickets are rejected.
5. Students can review attendance and awarded activity credits; administrators can review participation reports.

### Google Calendar and reminders

Students can connect their own Google account from **My Registrations**. ActivePass
queues registered events for Google Calendar and sets popup reminders one day and
one hour before each event. Calendar changes are processed in the background.

My Registrations also displays reminder times and marks reminders as **Due** as
their reminder windows begin. This in-app indicator updates while the page is
open; it is not a browser push notification and does not appear while ActivePass
is closed. Calendar connection is optional.

## Architecture

- **Frontend:** React 19, React Router, and Vite. The development server runs on
  port `5173` and proxies `/api` requests to the backend.
- **Backend:** Java 17, Spring Boot 3.3, Spring Security, Spring Data JPA, and
  Spring Mail. The development server runs on port `8080`.
- **Database:** PostgreSQL. Hibernate updates the development schema using
  `spring.jpa.hibernate.ddl-auto=update`.
- **Authentication:** Server-side sessions with role-based authorization and
  CSRF protection.
- **External services:** SMTP is optional for password recovery. Google Calendar
  is an optional per-student OAuth integration.

## Project layout

```text
ActivePass/
├── auth-backend/    Spring Boot API, persistence, security, and integrations
└── frontend/        React web application
```

For detailed backend routes and implementation notes, see
[auth-backend/README.md](./auth-backend/README.md). Frontend and phone-camera
instructions are in [frontend/README.md](./frontend/README.md).

## Requirements

- Java 17 or newer
- Apache Maven
- Node.js and npm
- A PostgreSQL database

## Local setup

### 1. Configure PostgreSQL

Create a database for ActivePass, then provide its connection settings to the
backend. For local PostgreSQL, the connection URL is typically:

```text
jdbc:postgresql://localhost:5432/activepass
```

### 2. Configure and run the backend

Create `auth-backend\.env` (the file is ignored by Git) with the required database
settings:

```env
DB_URL=jdbc:postgresql://localhost:5432/activepass
DB_USERNAME=your-postgres-username
DB_PASSWORD=your-postgres-password
```

Optional email settings for password recovery:

```env
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your-sender@gmail.com
MAIL_PASSWORD=your-google-app-password
MAIL_FROM=your-sender@gmail.com
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
```

For Gmail, use a Google App Password, not your normal account password. Email
settings configure the sender; reset messages go to the email address on the
matching ActivePass account.

Run Maven from the `auth-backend` directory so Spring Boot loads its `.env`:

```powershell
cd auth-backend
mvn spring-boot:run
```

The API is available at `http://localhost:8080`.

### 3. Configure and run the frontend

In another terminal:

```powershell
cd frontend
npm install
npm run dev
```

Open the Vite URL, normally `http://localhost:5173`. The development proxy
forwards API requests to the backend. Both servers must be running.

## Google Calendar setup

Google Calendar requires additional OAuth credentials; SMTP settings or a Gmail
App Password do not enable it.

1. In Google Cloud Console, select a project and enable the **Google Calendar
   API**.
2. Configure the OAuth consent screen. Use **External** for regular Google
   accounts, and add testing accounts as test users while the app is in Testing.
3. Create a **Web application** OAuth client. For local development, set the
   authorized JavaScript origin to `http://localhost:5173` and the authorized
   redirect URI to:

   ```text
   http://localhost:5173/api/calendar/google/callback
   ```

4. Add the OAuth values to `auth-backend\.env`:

   ```env
   GOOGLE_CLIENT_ID=your-oauth-client-id
   GOOGLE_CLIENT_SECRET=your-oauth-client-secret
   GOOGLE_REDIRECT_URI=http://localhost:5173/api/calendar/google/callback
   GOOGLE_TOKEN_ENCRYPTION_KEY=your-base64-encoded-32-byte-key
   APP_TIME_ZONE=Asia/Manila
   ```

   Generate the encryption key locally; keep it private and stable. Changing it
   prevents the backend from decrypting refresh tokens already saved in the
   database. Restart the backend after changing configuration.

5. Sign in as a student and connect Google Calendar from **My Registrations**.

Use the exact redirect URI configured in Google Cloud. For phone testing or
deployment, update the frontend origin, redirect URI, CORS configuration, and
OAuth client settings to match the HTTPS address in use. See the backend README
for the full Google setup and key-generation instructions.

## Testing and quality checks

Run backend tests:

```powershell
cd auth-backend
mvn clean test
```

Run frontend lint and production build:

```powershell
cd frontend
npm run lint
npm run build
```

The backend development seeder provides these local test accounts:

| Role | Email | Password |
|---|---|---|
| Student | `student@test.com` | `Student123!` |
| Organizer | `organizer@test.com` | `Organizer123!` |
| Administrator | `admin@test.com` | `Admin123!` |

Use seeded accounts only for local development; never use these credentials in
production.

## Security notes

- Never commit `.env` files, passwords, OAuth client secrets, database
  credentials, or encryption keys.
- Do not expose backend secrets through frontend `VITE_` variables.
- Use HTTPS for production and phone-camera access. See the frontend README for
  local HTTPS camera testing.
- Keep the Google token encryption key backed up securely and unchanged for the
  lifetime of encrypted Calendar connections.
