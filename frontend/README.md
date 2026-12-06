# React + Vite

This template provides a minimal setup to get React working in Vite with HMR and some ESLint rules.

## Testing on a phone

Start the backend on port `8080`, then run `npm run dev` from this directory. Open the
network URL printed by Vite on a phone connected to the same Wi-Fi. The Vite dev server
forwards `/api` requests to the backend on the computer, so the phone does not need to
connect to `localhost:8080` directly. The proxy uses the backend's allowed development
origin, so phone login works through the network URL.

## QR tickets

After registering for an event, students can open **My Registrations** to display
their QR ticket. The QR contains a unique ticket code. Organizer scanning and
attendance verification are available from the organizer dashboard. Camera
access on phones requires HTTPS; ticket codes can also be entered manually.
From **My Events**, organizers can open an approved event card to view its details
and participation report, including registered and checked-in students. Students
can view their attended events and awarded activity credits from **My Participation**.
Administrators can filter participation records by student, event, organizer, and
event date. Reports can be downloaded as CSV; use **Print / Save PDF** and choose
Save as PDF in the browser's print dialog. To scan on a laptop, show the QR on
another screen or paper; the laptop cannot scan a QR displayed on its own screen.

Students can connect Google Calendar from **My Registrations** to receive
automatic event entries and reminders. The page also shows each reminder time
and in-app alerts for events starting within one day or one hour while the page
is open. These are not browser push notifications. The Google Cloud OAuth setup
and backend environment variables are documented in
[the backend README](../auth-backend/README.md#google-calendar-reminders).

### Enable camera access on a phone

Phone browsers require a trusted HTTPS origin to use the camera. From this folder, download the official Windows mkcert binary to your temporary
directory, install its local certificate authority, and generate the HTTPS files:

```powershell
$mkcert = "$env:TEMP\mkcert.exe"
curl.exe -fL "https://dl.filippo.io/mkcert/latest?for=windows/amd64" -o $mkcert
& $mkcert -install
& $mkcert -key-file dev-key.pem -cert-file dev-cert.pem 192.168.1.16 localhost 127.0.0.1
$env:DEV_HTTPS_KEY = "$PWD\dev-key.pem"
$env:DEV_HTTPS_CERT = "$PWD\dev-cert.pem"
npm run dev
```

Replace `192.168.1.16` with the laptop's current Wi-Fi IPv4 address if it changes.
Open the `https://` network URL printed by Vite on the phone. Find `rootCA.pem`
in the folder printed by `& $mkcert -CAROOT`, transfer that certificate to the
phone, and install it. On iPhone, install the downloaded profile, then enable
full trust under **Settings > General > About > Certificate Trust Settings**.
Never copy or share `rootCA-key.pem` or `dev-key.pem`.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the ESLint configuration

If you are developing a production application, we recommend using TypeScript with type-aware lint rules enabled. Check out the [TS template](https://github.com/vitejs/vite/tree/main/packages/create-vite/template-react-ts) for information on how to integrate TypeScript and [`typescript-eslint`](https://typescript-eslint.io) in your project.
