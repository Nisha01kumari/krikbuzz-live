import { useState } from "react";

function describe(err) {
  if (err.fields) return Object.values(err.fields).join(". ");
  if (err.status === 401) return "Wrong email or password.";
  if (err.status === 409) return "That email is already registered.";
  if (err.status === 429) return "Too many tries. Please wait a few seconds.";
  return "Something went wrong. Please try again.";
}

export default function LoginScreen({ auth }) {
  const [mode, setMode] = useState("login"); // login | signup
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setError("");
    setBusy(true);
    try {
      if (mode === "login") await auth.login(email, password);
      else await auth.signup(name, email, password);
    } catch (err) {
      setError(describe(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1 className="brand">
          Krikbuzz <span className="accent">Live</span>
        </h1>
      </header>
      <main className="screen">
        <form className="card" onSubmit={submit}>
          <h2 style={{ marginBottom: 16 }}>{mode === "login" ? "Log in" : "Create account"}</h2>
          {error && (
            <div className="error" role="alert">
              {error}
            </div>
          )}
          {mode === "signup" && (
            <div className="field">
              <label htmlFor="name">Name</label>
              <input id="name" value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" required />
            </div>
          )}
          <div className="field">
            <label htmlFor="email">Email</label>
            <input id="email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required />
          </div>
          <div className="field">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete={mode === "login" ? "current-password" : "new-password"}
              required
            />
          </div>
          <button className="btn btn-primary" disabled={busy}>
            {busy ? "Please wait..." : mode === "login" ? "Log in" : "Sign up"}
          </button>
          <button
            type="button"
            className="btn-link"
            onClick={() => {
              setError("");
              setMode(mode === "login" ? "signup" : "login");
            }}
          >
            {mode === "login" ? "New here? Create an account" : "Have an account? Log in"}
          </button>
        </form>
      </main>
    </div>
  );
}