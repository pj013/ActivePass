const BASE = "";

export const SESSION_EXPIRED_EVENT = "activepass:session-expired";

// A 401 from these endpoints means "wrong credentials" or "not logged in yet",
// not "your session just expired".
const AUTH_ENDPOINTS = ["/api/auth/login", "/api/auth/me", "/api/auth/csrf"];

// Spring needs a fresh CSRF token for every POST/PUT/DELETE
async function getCsrf() {
  const res = await fetch(`${BASE}/api/auth/csrf`, { credentials: "include" });
  return res.json(); // { headerName, token }
}

export async function api(path, { method = "GET", body } = {}) {
  const headers = {};
  if (body) headers["Content-Type"] = "application/json";
  if (method !== "GET") {
    const csrf = await getCsrf();
    headers[csrf.headerName] = csrf.token;
  }

  let res;
  try {
    res = await fetch(BASE + path, {
      method,
      headers,
      credentials: "include", // sends/receives the session cookie
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error("Cannot reach the ActivePass server. Check your connection and try again.");
  }

  let data = null;
  try { data = await res.json(); } catch { /* empty body */ }

  if (!res.ok) {
    if (res.status === 401 && !AUTH_ENDPOINTS.some((endpoint) => path.startsWith(endpoint))) {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
    }
    const err = new Error(data?.error || "Something went wrong");
    err.status = res.status;
    throw err;
  }
  return data;
}
