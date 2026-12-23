import type { Activity, User } from "../types";
const base =
  (import.meta.env.VITE_API_BASE_URL || "").replace(/\/$/, "") + "/api/v1/";
let token = "";
let renewing: Promise<User> | undefined;
type Session = { user: User; accessToken: string };
export function session(s: Session) {
  token = s.accessToken;
  return s.user;
}
export function clear() {
  token = "";
}
export function renew() {
  return (renewing ??= api<Session>("auth/refresh", {}, false)
    .then(session)
    .finally(() => {
      renewing = undefined;
    }));
}
export async function api<T = unknown>(
  path: string,
  body?: unknown,
  retry = true,
): Promise<T> {
  const response = await fetch(base + path, {
    method: body === undefined ? "GET" : "POST",
    credentials: "include",
    headers: {
      ...(body instanceof FormData
        ? {}
        : { "Content-Type": "application/json" }),
      ...(token && !/^auth\/(login|logout|register|refresh)$/.test(path)
        ? { Authorization: "Bearer " + token }
        : {}),
    },
    body: body instanceof FormData ? body : JSON.stringify(body),
  });
  if (
    response.status === 401 &&
    retry &&
    !/^auth\/(login|logout|register|refresh)$/.test(path)
  ) {
    try {
      await renew();
    } catch (e) {
      if (e instanceof Error && e.message === "Sign in again")
        window.dispatchEvent(new Event("expired"));
      throw e;
    }
    return api<T>(path, body, false);
  }
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(
      path === "auth/refresh" && response.status === 401
        ? "Sign in again"
        : error.detail ||
            error.message ||
            (
              {
                401: "Check your email and password",
                403: "Permission denied",
                409: "Already taken",
                400: "Check the form fields",
              } as Record<number, string>
            )[response.status] ||
            "Service unavailable (" + response.status + ")",
    );
  }
  return response.status === 204 || response.status === 202
    ? (undefined as T)
    : response.json();
}
export function paise(amount: string) {
  if (!/^\d+(\.\d{1,2})?$/.test(amount))
    throw new Error("Enter rupees with up to two decimals");
  const [units, fraction = ""] = amount.split(".");
  return Number(units) * 100 + Number(fraction.padEnd(2, "0"));
}
export async function feed(query: string) {
  const groups = await Promise.all(
    (["trip", "request"] as const).map(async (kind) =>
      (await api<Activity[]>(kind + "s?" + query)).map((item) => ({
        ...item,
        kind,
      })),
    ),
  );
  return groups
    .flat()
    .sort((a, b) =>
      a.distance != null && b.distance != null
        ? a.distance - b.distance
        : Date.parse(b.createdAt) - Date.parse(a.createdAt),
    );
}
export async function chat(id: string) {
  await api("auth/me");
  const url = new URL(base + "requests/chat/" + id, location.href);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  return new WebSocket(url, ["loopin", token]);
}

export async function ownFile(id: string, remove: boolean) {
  await api("auth/me");
  const response = await fetch(base + "auth/files/" + id, {
    method: remove ? "DELETE" : "GET",
    headers: { Authorization: "Bearer " + token },
  });
  if (!response.ok) throw Error("File operation failed");
  if (!remove) {
    const href = URL.createObjectURL(await response.blob());
    const link = document.createElement("a");
    link.href = href;
    link.download = "loopin.txt";
    link.click();
    setTimeout(() => URL.revokeObjectURL(href), 2000);
  }
}
