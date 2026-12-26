// One place that talks to the backend. Every error becomes an ApiError.

export class ApiError extends Error {
  constructor(status, code, retryAfter, fields) {
    super(code);
    this.status = status;          // 400, 401, 404, 422, 429 ...
    this.code = code;              // e.g. "rate_limited", "message_blocked"
    this.retryAfter = retryAfter;  // seconds, from the Retry-After header (or null)
    this.fields = fields;          // validation messages per field (or undefined)
  }
}

export async function api(path, { method = "GET", body, token } = {}) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;

  const res = await fetch(path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });

  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }
  if (!res.ok) {
    throw new ApiError(res.status, data?.error ?? "error", res.headers.get("Retry-After"), data?.fields);
  }
  return data;
}