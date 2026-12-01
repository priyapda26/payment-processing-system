import { useCallback, useEffect, useMemo, useState } from "react";
import { api, money } from "./api.js";

const STATUSES = ["", "COMPLETED", "FAILED", "REFUNDED"];

export default function App() {
  const [accounts, setAccounts] = useState([]);
  const [payments, setPayments] = useState({ content: [], page: 0, totalPages: 0, totalElements: 0 });
  const [statusFilter, setStatusFilter] = useState("");
  const [page, setPage] = useState(0);
  const [notice, setNotice] = useState(null);

  const nameById = useMemo(
    () => Object.fromEntries(accounts.map((a) => [a.id, a.holderName])),
    [accounts]
  );

  const say = (type, text) => setNotice({ type, text });

  const loadAccounts = useCallback(async () => {
    try {
      setAccounts(await api.listAccounts());
    } catch (e) {
      say("error", `Could not load accounts. ${e.message}`);
    }
  }, []);

  const loadPayments = useCallback(async () => {
    try {
      setPayments(await api.listPayments({ status: statusFilter, page }));
    } catch (e) {
      say("error", `Could not load transactions. ${e.message}`);
    }
  }, [statusFilter, page]);

  useEffect(() => { loadAccounts(); }, [loadAccounts]);
  useEffect(() => { loadPayments(); }, [loadPayments]);

  const refreshAll = () => { loadAccounts(); loadPayments(); };

  return (
    <div className="shell">
      <header className="top">
        <h1>Payment ledger</h1>
        <p>Spring Boot API, PostgreSQL, idempotent transfers.</p>
      </header>

      {notice && (
        <div className={`notice ${notice.type}`} role="status">
          <span>{notice.text}</span>
          <button className="link" onClick={() => setNotice(null)}>Dismiss</button>
        </div>
      )}

      <main className="grid">
        <section className="col">
          <AccountsPanel accounts={accounts} onChanged={refreshAll} say={say} />
          <PaymentForm accounts={accounts} onPaid={refreshAll} say={say} />
        </section>

        <section className="col wide">
          <div className="panel">
            <div className="panel-head">
              <h2>Transactions</h2>
              <label className="inline">
                Status
                <select value={statusFilter} onChange={(e) => { setPage(0); setStatusFilter(e.target.value); }}>
                  {STATUSES.map((s) => <option key={s} value={s}>{s || "All"}</option>)}
                </select>
              </label>
            </div>

            {payments.content.length === 0 ? (
              <p className="empty">No transactions yet. Create two accounts, then send a payment.</p>
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Date</th><th>From</th><th>To</th>
                      <th className="num">Amount</th><th>Status</th><th></th>
                    </tr>
                  </thead>
                  <tbody>
                    {payments.content.map((p) => (
                      <tr key={p.id}>
                        <td>{new Date(p.createdAt).toLocaleString()}</td>
                        <td>{nameById[p.sourceAccountId] || p.sourceAccountId.slice(0, 8)}</td>
                        <td>{nameById[p.destinationAccountId] || p.destinationAccountId.slice(0, 8)}</td>
                        <td className="num mono">{money(p.amount, p.currency)}</td>
                        <td>
                          <span className={`badge ${p.status.toLowerCase()}`} title={p.failureReason || ""}>
                            {p.status.toLowerCase()}
                          </span>
                        </td>
                        <td className="actions">
                          {p.status === "COMPLETED" && (
                            <RefundButton id={p.id} onDone={refreshAll} say={say} />
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <div className="pager">
              <span>{payments.totalElements} total</span>
              <div>
                <button disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
                <button disabled={page + 1 >= payments.totalPages} onClick={() => setPage(page + 1)}>Next</button>
              </div>
            </div>
          </div>
        </section>
      </main>
    </div>
  );
}

function AccountsPanel({ accounts, onChanged, say }) {
  const [form, setForm] = useState({ holderName: "", email: "", currency: "USD", openingBalance: "100.00" });

  const submit = async (e) => {
    e.preventDefault();
    try {
      await api.createAccount({ ...form, openingBalance: Number(form.openingBalance) });
      setForm({ ...form, holderName: "", email: "" });
      say("ok", "Account created.");
      onChanged();
    } catch (err) {
      say("error", err.message);
    }
  };

  const topUp = async (id) => {
    const value = window.prompt("Deposit amount");
    if (!value) return;
    try {
      await api.deposit(id, Number(value));
      say("ok", "Deposit added.");
      onChanged();
    } catch (err) {
      say("error", err.message);
    }
  };

  return (
    <div className="panel">
      <h2>Accounts</h2>
      <ul className="accounts">
        {accounts.map((a) => (
          <li key={a.id}>
            <div>
              <strong>{a.holderName}</strong>
              <span className="muted">{a.email}</span>
            </div>
            <div className="bal">
              <span className="mono">{money(a.balance, a.currency)}</span>
              <button className="link" onClick={() => topUp(a.id)}>Deposit</button>
            </div>
          </li>
        ))}
        {accounts.length === 0 && <li className="empty">No accounts yet.</li>}
      </ul>

      <form onSubmit={submit} className="form">
        <label>Name<input required value={form.holderName} onChange={(e) => setForm({ ...form, holderName: e.target.value })} /></label>
        <label>Email<input required type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></label>
        <div className="row">
          <label>Currency<input required maxLength={3} value={form.currency} onChange={(e) => setForm({ ...form, currency: e.target.value.toUpperCase() })} /></label>
          <label>Opening balance<input required type="number" min="0" step="0.01" value={form.openingBalance} onChange={(e) => setForm({ ...form, openingBalance: e.target.value })} /></label>
        </div>
        <button className="primary" type="submit">Create account</button>
      </form>
    </div>
  );
}

function PaymentForm({ accounts, onPaid, say }) {
  const [form, setForm] = useState({ sourceAccountId: "", destinationAccountId: "", amount: "", description: "" });
  // One key per attempt: retrying the same submission can never charge twice.
  const [key, setKey] = useState(() => crypto.randomUUID());

  const source = accounts.find((a) => a.id === form.sourceAccountId);

  const submit = async (e) => {
    e.preventDefault();
    try {
      const result = await api.createPayment(
        { ...form, amount: Number(form.amount), currency: source?.currency || "USD" },
        key
      );
      say("ok", `Payment ${result.status.toLowerCase()}.`);
      setForm({ ...form, amount: "", description: "" });
      setKey(crypto.randomUUID());
      onPaid();
    } catch (err) {
      if (err.status === 422) {
        say("error", `Payment failed: ${err.body?.failureReason || "Insufficient funds"}. Check the balance and try again.`);
        setKey(crypto.randomUUID());
        onPaid();
      } else {
        say("error", err.message);
      }
    }
  };

  return (
    <div className="panel">
      <h2>Send payment</h2>
      <form onSubmit={submit} className="form">
        <label>From
          <select required value={form.sourceAccountId} onChange={(e) => setForm({ ...form, sourceAccountId: e.target.value })}>
            <option value="">Select account</option>
            {accounts.map((a) => <option key={a.id} value={a.id}>{a.holderName} ({money(a.balance, a.currency)})</option>)}
          </select>
        </label>
        <label>To
          <select required value={form.destinationAccountId} onChange={(e) => setForm({ ...form, destinationAccountId: e.target.value })}>
            <option value="">Select account</option>
            {accounts.filter((a) => a.id !== form.sourceAccountId).map((a) => <option key={a.id} value={a.id}>{a.holderName}</option>)}
          </select>
        </label>
        <label>Amount<input required type="number" min="0.01" step="0.01" value={form.amount} onChange={(e) => setForm({ ...form, amount: e.target.value })} /></label>
        <label>Note<input maxLength={255} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} /></label>
        <button className="primary" type="submit">Send payment</button>
      </form>
    </div>
  );
}

function RefundButton({ id, onDone, say }) {
  const [busy, setBusy] = useState(false);
  const run = async () => {
    if (!window.confirm("Refund this payment?")) return;
    setBusy(true);
    try {
      await api.refund(id);
      say("ok", "Payment refunded.");
      onDone();
    } catch (err) {
      say("error", err.message);
    } finally {
      setBusy(false);
    }
  };
  return <button className="link" disabled={busy} onClick={run}>Refund</button>;
}
