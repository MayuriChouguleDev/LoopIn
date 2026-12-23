import { useRef, useEffect, useState, type FormEvent } from "react";
import { createRoot } from "react-dom/client";
import {
  PanelLeft,
  Home,
  Compass,
  History,
  UserRound,
  Search,
  Plus,
  ChevronRight,
  X,
  MapPin,
  ArrowUpRight,
  HandHeart,
  Sun,
  Moon,
} from "lucide-react";
import { chat, api, feed, session, renew, clear, paise } from "./lib/api";
import {
  areas,
  categories,
  type User,
  type Activity,
  type Kind,
} from "./types";
import "./styles.css";
import "./live.css";

import {
  place,
  Advanced,
  Explore,
  EditProfile,
  NavigationRow,
  LocationBar,
  Interaction,
  MiniMap,
  Recovery,
  extras,
  sandbox,
  query,
} from "./Advanced";
const preset = new URLSearchParams(location.search).get("demo");
function initialArea() {
  try {
    const [area, lat, lon] = JSON.parse(
      localStorage.getItem("loopinPlace") || "[]",
    );
    if (
      area &&
      !(area in Object.prototype) &&
      Number.isFinite(lat) &&
      Number.isFinite(lon)
    ) {
      areas[area] = [lat, lon];
      return area;
    }
  } catch {}
  return "Baner";
}
const brand = (
  <div className="brand">
    <span className="brand-mark">↻</span> LoopIn
  </div>
);
const tabs = [
  { name: "Home", Icon: Home },
  { name: "For you", Icon: Compass },
  { name: "History", Icon: History },
  { name: "Profile", Icon: UserRound },
];
const message = (e: unknown) =>
  e instanceof Error ? e.message : "Please try again";
const date = (value: string) =>
  new Date(value).toLocaleString("en-IN", {
    day: "numeric",
    month: "short",
    hour: "numeric",
    minute: "2-digit",
  });
function Login({
  onUser,
  initial,
}: {
  onUser: (user: User) => void;
  initial: string;
}) {
  const [register, toggle] = useState(false),
    [error, setError] = useState(initial),
    [pending, setPending] = useState(false);
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const body = Object.fromEntries(new FormData(e.currentTarget));
    setPending(true);
    setError("");
    try {
      if (register) {
        await api("auth/register", body);
        toggle(false);
      }
      onUser(session(await api("auth/login", body)));
    } catch (e) {
      setError(message(e));
    } finally {
      setPending(false);
    }
  }
  return (
    <main className="welcome">
      <section>
        {brand}
        <div className="hero">
          <h1>
            Going somewhere?
            <br />
            <em>Be someone’s MVP.</em>
          </h1>
          <p>Pick up a coffee. Share a trip. Make a neighbour’s day.</p>
        </div>
        <div className="eyebrow">LOOPIN / LOCAL NETWORK</div>
        <Explore />
      </section>
      {sandbox ? (
        <div className="box">
          <h2>Demo sandbox</h2>
          <p>{error || "Choose a role to enter the isolated workspace."}</p>
        </div>
      ) : (
        <div>
          <form className="composer" onSubmit={submit}>
            <h2>{register ? "Join the loop" : "Welcome back"}</h2>
            {register && (
              <label>
                Display name
                <input name="displayName" maxLength={50} required />
              </label>
            )}
            <label>
              Email
              <input name="email" type="email" autoComplete="email" required />
            </label>
            <label>
              Password · 12–72 characters
              <input
                name="password"
                type="password"
                minLength={12}
                maxLength={72}
                required
                autoComplete={register ? "new-password" : "current-password"}
              />
            </label>
            {error && <p role="alert">{error}</p>}
            <button disabled={pending} className="create-button">
              {pending
                ? "Please wait…"
                : register
                  ? "Create account"
                  : "Sign in"}{" "}
              <ArrowUpRight size={18} />
            </button>
            <button
              type="button"
              className="link-button"
              onClick={() => {
                toggle(!register);
                setError("");
              }}
            >
              {register
                ? "Already a member? Sign in"
                : "New here? Create an account"}
            </button>
          </form>
          <Recovery />
        </div>
      )}
    </main>
  );
}

function Composer({
  area,
  close,
  done,
}: {
  area: string;
  close: () => void;
  done: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const d = dialog.current!;
    d.showModal();
    return () => d.close();
  }, []);
  const [kind, setKind] = useState<Kind>("trip"),
    [error, setError] = useState(""),
    [saving, setSaving] = useState(false);
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const f = Object.fromEntries(new FormData(e.currentTarget)) as Record<
      string,
      string
    >;
    const [lat, lon] = areas[f.area];
    setSaving(true);
    try {
      const fields =
        kind === "trip"
          ? {
              capacity: Number(f.capacity),
              departureAt: new Date(f.time).toISOString(),
            }
          : {
              budgetPaise: paise(f.budget),
              deadlineAt: f.time ? new Date(f.time).toISOString() : null,
            };
      await api(kind + "s", {
        ...fields,
        title: f.title,
        category: f.category,
        area: f.area,
        detail: f.detail,
        lat,
        lon,
      });
      done();
    } catch (e) {
      setError(message(e));
      setSaving(false);
    }
  }
  return (
    <dialog ref={dialog} aria-label="Create a loop" onCancel={close}>
      <form
        className="composer"

        aria-label="Create a loop"
        onSubmit={submit}
      >
        <div className="modal-head">
          <h2>Start a loop</h2>
          <button type="button" aria-label="Close" onClick={close}>
            <X />
          </button>
        </div>
        <div className="segmented">
          {(["trip", "request"] as const).map((k) => (
            <button
              key={k}
              type="button"
              aria-pressed={kind === k}
              className={kind === k ? "selected" : ""}
              onClick={() => setKind(k)}
            >
              {k === "trip" ? "I’m going somewhere" : "I need something"}
            </button>
          ))}
        </div>
        <label>
          Title
          <input
            name="title"
            placeholder="Coffee run to Baner"
            required
            maxLength={120}
          />
        </label>
        <label>
          Public description · keep handover details private
          <textarea name="detail" maxLength={240} />
        </label>
        <div className="pair">
          <label>
            Category
            <select name="category">
              {categories.map((c) => (
                <option key={c}>{c}</option>
              ))}
            </select>
          </label>
          <label>
            Approximate area
            <select name="area" defaultValue={area}>
              {Object.keys(areas).map((c) => (
                <option key={c}>{c}</option>
              ))}
            </select>
          </label>
        </div>
        <label>
          {kind === "trip" ? "Departure" : "Deadline (optional)"}
          <input
            type="datetime-local"
            name="time"
            min={new Date(Date.now() - new Date().getTimezoneOffset() * 60000)
              .toISOString()
              .slice(0, 16)}
            required={kind === "trip"}
          />
        </label>
        {kind === "trip" ? (
          <label>
            Spots
            <input
              name="capacity"
              type="number"
              min={1}
              max={100}
              defaultValue={2}
              required
            />
          </label>
        ) : (
          <label>
            Budget (₹)
            <input
              name="budget"
              type="number"
              step=".01"
              min={0}
              max={1000000}
              required
            />
          </label>
        )}
        {error && <p role="alert">{error}</p>}
        <button disabled={saving} className="create-button">
          {saving ? "Publishing…" : "Publish " + kind}
        </button>
      </form>
    </dialog>
  );
}

type Circle = {
  mine?: boolean;
  pending?: boolean;
  restricted?: boolean;
  id: string;
  name: string;
  members: number;
  joined: boolean;
};
type RecordItem = {
  id: string;
  title: string;
  price: number;
  points: number;
  message: string;
};
function Chat({ id }: { id: string }) {
  const [socket, setSocket] = useState<WebSocket>();
  const [messages, setMessages] = useState<string[]>([]);
  const [open, toggle] = useState(false);
  useEffect(() => {
    if (!open) return;
    let ws: WebSocket | undefined,
      active = true;
    setMessages([]);
    chat(id)
      .then((s) => {
        if (!active) {
          s.close();
          return;
        }
        ws = s;
        s.onopen = () => setSocket(s);
        s.onmessage = (e) =>
          setMessages((m) => [...m.slice(-99), String(e.data)]);
        s.onclose = () => {
          if (active) {
            setSocket(undefined);
            setMessages((m) => [...m, "Disconnected. Reopen to try again."]);
          }
        };
      })
      .catch((e) => setMessages([message(e)]));
    return () => {
      active = false;
      ws?.close();
      setSocket(undefined);
    };
  }, [open, id]);
  return (
    <div className="box">
      <button className="link-button" onClick={() => toggle(!open)}>
        {open ? "Close chat" : "Private live chat"}
      </button>
      {open && (
        <>
          <p>
            Private to the two participants. The latest 100 messages load here.
          </p>
          <div aria-live="polite">
            {messages.map((m, i) => (
              <p key={i}>{m}</p>
            ))}
          </div>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              if (socket?.readyState === 1) {
                socket.send(String(new FormData(e.currentTarget).get("text")));
                e.currentTarget.reset();
              }
            }}
          >
            <input
              name="text"
              placeholder="Message your neighbour"
              required
              maxLength={240}
            />
            <button disabled={!socket}>Send</button>
          </form>
        </>
      )}
    </div>
  );
}
function Avatar() {
  const [src, show] = useState(""),
    [error, fail] = useState("");
  const read = () =>
    api<{ image: string }>("auth/avatar")
      .then((data) => show(data.image))
      .catch((e) => fail(message(e)));
  useEffect(() => {
    read();
  }, []);
  return (
    <div className="box photo">
      <h2>Profile photo</h2>
      {src && <img width={100} height={100} alt="Your avatar" src={src} />}
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          try {
            await api("auth/avatar", new FormData(e.currentTarget));
            fail("");
            await read();
          } catch (e) {
            fail(message(e));
          }
        }}
      >
        <label>
          Private profile photo · PNG/JPEG up to 1 MB
          <input
            name="image"
            type="file"
            required
            accept="image/png,image/jpeg"
          />
        </label>
        <button>Save photo</button>
      </form>
      {error && <p role="alert">{error}</p>}
    </div>
  );
}
function Hub({
  user,
  version,
  area,
  km,
}: {
  user: User;
  version: number;
  area: string;
  km: number;
}) {
  const [circles, setCircles] = useState<Circle[]>([]),
    [deals, setDeals] = useState<RecordItem[]>([]);
  const [inbox, setInbox] = useState<{
    unread?: number;
    notifications: RecordItem[];
    credits: RecordItem[];
  }>();
  const [stats, setStats] = useState<{ total: number; completed: number }>();
  const [error, fail] = useState(""),
    [tick, update] = useState(0);
  const admin = user.roles.split(",").includes("ADMIN");
  const vendor = admin || user.roles.split(",").includes("VENDOR");
  useEffect(() => {
    let active = true;
    const sync = () =>
      api<{ notifications: RecordItem[]; credits: RecordItem[] }>(
        "requests/inbox",
      )
        .then((data) => {
          if (active) setInbox(data);
        })
        .catch((e) => fail(message(e)));
    sync();
    let channel: WebSocket | undefined;
    chat("alerts")
      .then((ws) => {
        if (!active) {
          ws.close();
          return;
        }
        channel = ws;
        ws.onmessage = sync;
      })
      .catch(() => {});
    const timer = setInterval(sync, 12000);
    api<Circle[]>("auth/circles?" + query(area, km))
      .then(setCircles)
      .catch((e) => fail(message(e)));
    api<RecordItem[]>("requests/listings?" + query(area, km))
      .then(setDeals)
      .catch((e) => fail(message(e)));
    if (admin)
      api<{ total: number; completed: number }>("requests/admin/stats")
        .then(setStats)
        .catch((e) => fail(message(e)));
    return () => {
      active = false;
      channel?.close();
      clearInterval(timer);
    };
  }, [version, tick, admin, area, km]);
  const points = inbox?.credits.reduce((n, c) => n + c.points, 0) || 0;
  async function send(path: string, data: object = {}, form?: HTMLFormElement) {
    try {
      await api(path, data);
      form?.reset();
      fail("");
      update((i) => i + 1);
    } catch (e) {
      fail(message(e));
    }
  }
  return (
    <>
      {error && <p role="alert">{error}</p>}
      {inbox && (
        <>
          <div className="reward-card">
            <div className="reward-top">
              <span className="coin">L</span> COMMUNITY POINTS
            </div>
            <strong>{inbox.credits.reduce((v, c) => v + c.points, 0)}</strong>
            <b>
              Level {1 + Math.floor(points / 50)} ·{" "}
              {points >= 100
                ? "Local hero"
                : points >= 50
                  ? "Neighbourhood star"
                  : points >= 10
                    ? "Helping hand"
                    : "New neighbour"}
            </b>
            <p>Earn 10 points for every confirmed favour. No cash value.</p>
            {inbox.credits.map((c) => (
              <p key={c.id}>
                +{c.points} · {c.title}
              </p>
            ))}
          </div>
          <details className="box">
            <summary>Notifications ({inbox.notifications.length})</summary>
            <p>{inbox.unread || 0} unread chat messages / Open History</p>
            {inbox.notifications.map((n) => (
              <p key={n.id}>{n.message}</p>
            ))}
          </details>
        </>
      )}
      <details className="box">
        <summary>Community circles</summary>
        {circles.map((c) => (
          <p key={c.id}>
            {c.name} ({c.members}){" "}
            {!c.mine && (
              <>
                <button
                  className="link-button"
                  onClick={() =>
                    send(
                      "auth/circles/" +
                        c.id +
                        (c.joined || c.pending ? "/leave" : "/join"),
                    )
                  }
                >
                  {c.joined
                    ? "Leave"
                    : c.pending
                      ? "Withdraw"
                      : c.restricted
                        ? "Request access"
                        : "Join"}
                </button>
              </>
            )}
          </p>
        ))}
        <form
          onSubmit={(e) => {
            e.preventDefault();
            send(
              "auth/circles",
              {
                ...place(area),
                name: new FormData(e.currentTarget).get("name"),
              },
              e.currentTarget,
            );
          }}
        >
          <input
            placeholder="Public circle name"
            name="name"
            required
            maxLength={60}
          />
          <button>Create circle</button>
        </form>
      </details>
      <details className="box">
        <summary>Local listings ({deals.length})</summary>
        {deals.map((d) => (
          <p key={d.id}>
            {d.title} · ₹{(d.price / 100).toFixed(2)}{" "}
            {admin && (
              <button
                onClick={() =>
                  send("requests/admin/listings/" + d.id + "/hide")
                }
              >
                Hide
              </button>
            )}
          </p>
        ))}
        {vendor && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              const data = new FormData(e.currentTarget);
              send(
                "requests/vendor/listings",
                {
                  ...place(area),
                  title: data.get("title"),
                  pricePaise: paise(String(data.get("price"))),
                },
                e.currentTarget,
              );
            }}
          >
            <input
              aria-label="Listing title"
              placeholder="Listing title"
              name="title"
              required
              maxLength={100}
            />
            <input
              placeholder="Price ₹"
              name="price"
              type="number"
              min="0"
              max="1000000"
              step=".01"
              required
            />
            <button>Publish listing</button>
          </form>
        )}
      </details>
      {stats && (
        <div className="box">
          <h3>Admin dashboard</h3>
          Admin · {stats.completed} of {stats.total} requests completed
        </div>
      )}
    </>
  );
}
type Plan = {
  active: boolean;
  testCheckout: boolean;
  plan: { source: string; expires: string };
};
function PlanPanel({
  plan,
  change,
}: {
  plan: Plan;
  change: (p: Plan) => void;
}) {
  const [error, fail] = useState(""),
    [busy, wait] = useState(false);
  async function update(action: string, body: object = {}) {
    wait(true);
    fail("");
    try {
      change(await api<Plan>("auth/plan/" + action, body));
    } catch (e) {
      fail(message(e));
    } finally {
      wait(false);
    }
  }
  async function testCheckout() {
    wait(true);
    fail("");
    try {
      const options = await api<object>("auth/plan/order", {});
      const script = document.createElement("script");
      script.src = "https://checkout.razorpay.com/v1/checkout.js";
      await new Promise((resolve, reject) => {
        script.onload = resolve;
        script.onerror = () => reject(new Error("Checkout could not load"));
        document.head.appendChild(script);
      });
      const Checkout = (
        window as unknown as {
          Razorpay: new (o: object) => { open: () => void };
        }
      ).Razorpay;
      new Checkout({
        ...options,
        name: "LoopIn TEST",
        description: "30-day demo · no real charge",
        handler: (r: object) => update("verify", r),
        modal: { ondismiss: () => wait(false) },
      }).open();
    } catch (e) {
      fail(message(e));
      wait(false);
    }
  }
  return (
    <section className="box">
      <h2>LoopIn Plus · demo</h2>
      <p>
        Choose a 2–20 km recommendation radius for 30 days. No automatic renewal
        or real charges.
      </p>
      {plan.active ? (
        <>
          <p>
            {plan.plan.source} · ends {date(plan.plan.expires)}
          </p>
          <button
            disabled={busy}
            className="create-button"
            onClick={() => update("cancel")}
          >
            Cancel demo
          </button>
        </>
      ) : (
        <>
          <button
            disabled={busy}
            className="create-button"
            onClick={() => update("demo")}
          >
            Activate free demo
          </button>
          {plan.testCheckout && (
            <button disabled={busy} onClick={testCheckout}>
              Razorpay TEST · ₹99 simulated
            </button>
          )}
        </>
      )}
      {error && <p role="alert">{error}</p>}
    </section>
  );
}
function App() {
  const [plan, setPlan] = useState<Plan>(),
    [km, radius] = useState(8);
  const [user, setUser] = useState<User | null>(null),
    [ready, setReady] = useState(false),
    [page, go] = useState("Home");
  const main = useRef<HTMLElement>(null);
  const [expanded, expand] = useState(false);
  useEffect(() => {
    window.scrollTo(0, 0);
    main.current?.scrollTo(0, 0);
  }, [page, user]);
  const [dark, theme] = useState(
      () =>
        localStorage.getItem("loopinTheme") === "dark" ||
        (!localStorage.getItem("loopinTheme") &&
          matchMedia("(prefers-color-scheme: dark)").matches),
    ),
    [show, compose] = useState(false),
    [area, locate] = useState(initialArea);
  const [map, displayMap] = useState(false);
  const [items, list] = useState<Activity[]>([]),
    [cat, filter] = useState("All"),
    [q, search] = useState(""),
    [version, reload] = useState(0);
  const [busy, wait] = useState(false),
    [loading, load] = useState(true),
    [error, fail] = useState(""),
    [notice, say] = useState("");
  function reset() {
    clear();
    setPlan(undefined);
    radius(8);
    setUser(null);
    list([]);
    compose(false);
    go("Home");
    search("");
    filter("All");
    say("");
  }
  useEffect(() => {
    const role =
      sandbox && preset && ["admin", "user", "vendor"].includes(preset)
        ? preset
        : null;
    if (role) window.history.replaceState(null, "", "/");
    const login = role
      ? api<Parameters<typeof session>[0]>("auth/demo/" + role, {}, false).then(
          session,
        )
      : renew();
    login
      .then((u) => {
        setUser(u);
        if (role && role !== "user") go(role === "admin" ? "Admin" : "Vendor");
      })
      .catch((e) => {
        if (message(e) !== "Sign in again") fail(message(e));
      })
      .finally(() => setReady(true));
    window.addEventListener("expired", reset);
    return () => window.removeEventListener("expired", reset);
  }, []);
  useEffect(() => {
    if (user)
      api<Plan>("auth/plan")
        .then(setPlan)
        .catch((e) => fail(message(e)));
  }, [user]);
  useEffect(() => {
    if (plan && !plan.active) radius(8);
  }, [plan]);
  useEffect(() => {
    if (!user || page === "Profile" || extras.includes(page)) return;
    let active = true;
    load(true);
    fail("");
    const timer = setTimeout(async () => {
      const params = new URLSearchParams({
        category: cat === "All" ? "" : cat,
      });
      try {
        let data: Activity[];
        if (page === "For you") {
          const [lat, lon] = areas[area];
          data = await api<Activity[]>(
            "matches?destination=" +
              encodeURIComponent(area) +
              "&" +
              params +
              "&km=" +
              km +
              "&lat=" +
              lat +
              "&lon=" +
              lon,
          );
          data = data.filter((i) =>
            [i.title, i.area, i.detail]
              .join(" ")
              .toLowerCase()
              .includes(q.toLowerCase()),
          );
        } else {
          params.set("q", q);
          params.set("history", String(page === "History"));
          data = await feed(
            params.toString() +
              (page === "History" ? "" : "&" + query(area, km)),
          );
        }
        if (active) list(data);
      } catch (e) {
        if (active) {
          list([]);
          fail(message(e));
        }
      } finally {
        if (active) load(false);
      }
    }, 200);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [user, cat, q, page, area, version, km]);
  async function act(i: Activity, action: string) {
    wait(true);
    fail("");
    say("");
    try {
      await api(i.kind + "s/" + i.id + "/" + action, {});
      say(
        action === "complete"
          ? "Help confirmed"
          : action === "accept"
            ? "Request accepted"
            : action === "cancel"
              ? "Trip cancelled"
              : "Trip joined",
      );
      reload((v) => v + 1);
    } catch (e) {
      fail(message(e));
    } finally {
      wait(false);
    }
  }
  const switchTheme = (
    <button
      className="theme"
      aria-label="Toggle theme"
      onClick={() => {
        theme(!dark);
        localStorage.setItem("loopinTheme", dark ? "light" : "dark");
      }}
    >
      {dark ? <Sun /> : <Moon />}
    </button>
  );
  if (!ready) return <p>Opening LoopIn…</p>;
  if (!user)
    return (
      <div className={dark ? "dark" : ""}>
        <div className="login-theme">{switchTheme}</div>
        <Login
          initial={error}
          onUser={(u) => {
            fail("");
            setUser(u);
          }}
        />
      </div>
    );
  const nav = tabs.map(({ name, Icon }) => (
    <button
      key={name}
      title={name}
      aria-label={name}
      aria-current={page === name ? "page" : undefined}
      className={"nav-item " + (page === name ? "active" : "")}
      onClick={() => {
        go(name);
        say("");
        fail("");
        search("");
        filter("All");
        reload((v) => v + 1);
      }}
    >
      <Icon size={18} />
      <span>{name}</span>
    </button>
  ));
  return (
    <div className={"app " + (dark ? "dark" : "")}>
      <aside className={"sidebar" + (expanded ? " expanded" : "")}>
        <button
          className="rail-toggle"
          aria-label="Toggle sidebar"
          aria-expanded={expanded}
          onClick={() => expand(!expanded)}
        >
          <PanelLeft />
        </button>
        {brand}
        <p className="tagline">
          Good deeds.
          <br />
          <b>Great vibes.</b>
        </p>
        <nav aria-label="Main">{nav}</nav>
        <button
          aria-label="Account details"
          className="profile-mini sidebar-bottom"
          onClick={() => go("Profile")}
        >
          <span className="avatar">{user.name.slice(0, 2).toUpperCase()}</span>
          <span>{user.name}</span>
        </button>
      </aside>
      <main ref={main} className="main">
        <header className="topbar">
          <span className="mobile-brand" aria-label="LoopIn">
            &#8635;
          </span>
          <div className="search">
            <Search size={18} />
            <input
              aria-label="Search loops and places"
              placeholder="Search loops"
              type="search"
              value={q}
              onChange={(e) => {
                if (page === "Profile") go("Home");
                search(e.target.value);
              }}
            />
          </div>
          <div className="top-actions">
            {switchTheme}
            <button
              aria-label="Open profile"
              className="avatar"
              onClick={() => go("Profile")}
            >
              {user.name.slice(0, 2).toUpperCase()}
            </button>
          </div>
        </header>
        <div className="content">
          <section className="feed">
            <div className="eyebrow">
              {sandbox
                ? "ISOLATED DEMO / SAMPLE DATA"
                : "LOOPIN / LOCAL NETWORK"}
            </div>
            <LocationBar
              area={area}
              locate={(a) => {
                locate(a);
                reload((x) => x + 1);
              }}
              km={km}
              radius={radius}
            />
            <NavigationRow
              user={user}
              page={page}
              go={(v) => {
                go(v);
                search("");
                fail("");
                say("");
              }}
            />
            <div className="hero">
              <div>
                <h1>
                  {page === "Home" ? (
                    <>
                      Going somewhere?
                      <br />
                      <em>Be someone’s MVP.</em>
                    </>
                  ) : (
                    page
                  )}
                </h1>
                <p>
                  {page === "Profile"
                    ? "Your account, photo and plan."
                    : page === "History"
                      ? "Loops you created, joined or accepted."
                      : page === "For you"
                        ? "Within " +
                          km +
                          " km · ranked by proximity and time when available."
                        : page === "Admin"
                          ? "Oversee accounts, communities and transactions."
                          : page === "Circles"
                            ? "Find your community and share updates."
                            : page === "Market"
                              ? "Buy, sell and borrow close to home."
                              : page === "Vendor"
                                ? "Manage your local business, products and orders."
                                : "Tiny detours. Big community energy."}
                </p>
              </div>
              <div aria-hidden="true" className="hero-sticker">
                ✦
                <small>
                  LOOP
                  <br />
                  LOCAL
                </small>
              </div>
            </div>
            {error && (
              <p role="alert">
                {error}{" "}
                <button onClick={() => reload((v) => v + 1)}>Retry</button>
              </p>
            )}
            {notice && <p role="status">{notice} ✓</p>}
            {extras.includes(page) ? (
              <Advanced user={user} area={area} km={km} q={q} page={page} />
            ) : page === "Profile" ? (
              <article className="profile">
                <section className="identity">
                  <span className="avatar">
                    {user.name.slice(0, 2).toUpperCase()}
                  </span>
                  <div>
                    <h2>{user.name}</h2>
                    <p>{user.email}</p>
                    <div className="badges">
                      {user.roles.split(",").map((role) => (
                        <span key={role}>{role}</span>
                      ))}
                    </div>
                  </div>
                </section>
                <Avatar />
                {!sandbox && <EditProfile user={user} />}
                {plan && <PlanPanel plan={plan} change={setPlan} />}
                <button
                  className="outline-button"
                  onClick={async () => {
                    try {
                      await api("auth/logout", {});
                      reset();
                    } catch (e) {
                      fail(message(e));
                    }
                  }}
                >
                  Log out
                </button>
              </article>
            ) : (
              <>
                <div className="toolbar">
                  <div className="filters">
                    {["All", ...categories].map((c) => (
                      <button
                        key={c}
                        aria-pressed={cat === c}
                        className={"filter " + (cat === c ? "active" : "")}
                        onClick={() => filter(c)}
                      >
                        {c}
                      </button>
                    ))}
                  </div>
                  <button
                    className="create-button"
                    onClick={() => compose(true)}
                  >
                    <Plus size={18} />
                    Create a loop
                  </button>
                </div>
                <div className="feed-heading">
                  <h2>
                    {page === "Home"
                      ? "Open in " + (area === "Baner" ? "Pune" : area)
                      : page === "History"
                        ? "My activity"
                        : "Nearby picks"}
                  </h2>
                  {page === "For you" && (
                    <select
                      aria-label="Neighbourhood"
                      value={area}
                      onChange={(e) => locate(e.target.value)}
                    >
                      {Object.keys(areas).map((a) => (
                        <option key={a}>{a}</option>
                      ))}
                    </select>
                  )}
                  {page === "For you" && plan?.active && (
                    <select
                      value={km}
                      aria-label="Radius"
                      onChange={(e) => radius(Number(e.target.value))}
                    >
                      {[2, 5, 8, 12, 20].map((k) => (
                        <option key={k} value={k}>
                          {k} km
                        </option>
                      ))}
                    </select>
                  )}
                  <button
                    className="link-button"
                    onClick={() => reload((v) => v + 1)}
                  >
                    Refresh
                  </button>
                </div>
                {page !== "History" && (
                  <button className="action" onClick={() => displayMap(!map)}>
                    {map ? "List only" : "Show map"}
                  </button>
                )}
                {page !== "History" && map && (
                  <MiniMap area={area} items={items} />
                )}
                <div className="activity-list">
                  {loading ? (
                    <p className="shimmer" role="status">
                      Loading loops…
                    </p>
                  ) : items.length === 0 && !error ? (
                    <div className="empty">
                      <HandHeart />
                      <b>No loops here yet</b>Try another filter or start a
                      loop.
                    </div>
                  ) : (
                    items.map((i) => {
                      const trip = i.kind === "trip",
                        action = i.mine ? "cancel" : trip ? "join" : "accept";
                      return (
                        <article
                          key={i.id}
                          className={
                            "activity-card " + (trip ? "purple" : "peach")
                          }
                        >
                          <div className="card-icon">
                            {trip ? <ArrowUpRight /> : <HandHeart />}
                          </div>
                          <div className="activity-body">
                            <span className="pill">
                              {trip ? "TRIP" : "REQUEST"} · {i.category}{" "}
                              {i.mine ? "· YOURS" : i.joined ? "· JOINED" : ""}
                            </span>
                            <h3>{i.title}</h3>
                            <p>{i.detail}</p>
                            <p>
                              <MapPin size={13} />{" "}
                              {i.area || "Unspecified area"} ·{" "}
                              {trip
                                ? date(i.departureAt!) +
                                  " · " +
                                  (i.capacity - i.acceptedCount) +
                                  " spots"
                                : "₹" + (i.budgetPaise / 100).toFixed(2)}
                            </p>
                            {i.explanation && (
                              <p>
                                <b>{i.score}/100</b> · {i.explanation}
                              </p>
                            )}
                            {!trip &&
                              i.status === "ACCEPTED" &&
                              (i.mine || i.joined) && <Chat id={i.id} />}
                            <Interaction item={i} />
                            <div className="activity-meta">
                              <span>
                                {i.status} · {date(i.createdAt)}
                              </span>
                              {i.mine && i.status === "ACCEPTED" && (
                                <button
                                  disabled={busy}
                                  className="join-button"
                                  onClick={() => act(i, "complete")}
                                >
                                  Confirm help received
                                </button>
                              )}
                              {i.status === "OPEN" &&
                                !i.joined &&
                                (!i.mine || trip) && (
                                  <button
                                    className="join-button"
                                    disabled={busy}
                                    onClick={() => act(i, action)}
                                  >
                                    {i.mine
                                      ? "Cancel trip"
                                      : trip
                                        ? "Join trip"
                                        : "I can help"}
                                    <ChevronRight size={15} />
                                  </button>
                                )}
                            </div>
                          </div>
                        </article>
                      );
                    })
                  )}
                </div>
              </>
            )}
          </section>
          <aside className="right-rail">
            <div className="community-card">
              <div className="card-label">YOUR NEIGHBOURHOOD</div>
              <h3>
                {area}
                <br />
                <span>Within {km} km</span>
              </h3>
              <button className="outline-button" onClick={() => go("For you")}>
                Nearby picks <ChevronRight size={15} />
              </button>
            </div>
            <Hub user={user} version={version} area={area} km={km} />
            <div className="trust-card">
              <HandHeart />
              <div>
                <b>Community first</b>
                <p>
                  Share only your area publicly. Keep addresses and handover
                  instructions private.
                </p>
              </div>
            </div>
          </aside>
        </div>
      </main>
      <nav aria-label="Main" className="mobile-nav">
        {nav}
      </nav>
      {show && (
        <Composer
          area={area}
          close={() => compose(false)}
          done={() => {
            compose(false);
            go("Home");
            filter("All");
            search("");
            say("Loop published");
            reload((v) => v + 1);
          }}
        />
      )}
    </div>
  );
}
createRoot(document.getElementById("root")!).render(<App />);
