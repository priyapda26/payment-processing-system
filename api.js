const BASE = "/api";

async function request(path, options = {}) {
  const res = await fetch(`${BASE}${path}`, {
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    const detail = data?.details && Object.keys(data.details).length
      ? ": " + Object.entries(data.details).map(([k, v]) => `${k} ${v}`).join(", ")
      : "";
    const err = new Error((data?.message || `Request failed (${res.status})`) + detail);
    err.status = res.status;
    err.body = data;
    throw err;
  }
  return data;
}

export const api = {
  listAccounts: () => request("/accounts"),
  createAccount: (body) => request("/accounts", { method: "POST", body: JSON.stringify(body) }),
  deposit: (id, amount) =>
    request(`/accounts/${id}/deposit`, { method: "POST", body: JSON.stringify({ amount }) }),

  listPayments: ({ status, page = 0, size = 8 }) => {
    const params = new URLSearchParams({ page, size });
    if (status) params.set("status", status);
    return request(`/payments?${params}`);
  },
  createPayment: (body, idempotencyKey) =>
    request("/payments", {
      method: "POST",
      headers: { "Idempotency-Key": idempotencyKey },
      body: JSON.stringify(body),
    }),
  refund: (id) => request(`/payments/${id}/refund`, { method: "POST" }),
};

export const money = (value, currency = "USD") =>
  new Intl.NumberFormat("en-US", { style: "currency", currency }).format(value);
