import { useCallback, useState } from "react";
import { api, ApiError } from "./api";

const TOKEN_KEY = "krik_token";
const USER_KEY = "krik_user";

function read(key) {
  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}
function write(key, value) {
  try {
    if (value === null) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
  } catch {
    // storage blocked: the app still works until the tab is closed
  }
}

export function useAuth() {
  const [token, setToken] = useState(() => read(TOKEN_KEY));
  const [user, setUser] = useState(() => {
    try {
      const raw = read(USER_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  });

  function remember(data) {
    write(TOKEN_KEY, data.token);
    write(USER_KEY, JSON.stringify(data.user));
    setToken(data.token);
    setUser(data.user);
  }

  const logout = useCallback(() => {
    write(TOKEN_KEY, null);
    write(USER_KEY, null);
    setToken(null);
    setUser(null);
  }, []);

  async function login(email, password) {
    remember(await api("/api/auth/login", { method: "POST", body: { email, password } }));
  }

  async function signup(name, email, password) {
    remember(await api("/api/auth/signup", { method: "POST", body: { name, email, password } }));
  }

  // A call that adds the token and logs the fan out when the token has expired (401).
  const call = useCallback(
    async (path, options = {}) => {
      try {
        return await api(path, { ...options, token });
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) logout();
        throw err;
      }
    },
    [token, logout],
  );

  return { token, user, login, signup, logout, call };
}