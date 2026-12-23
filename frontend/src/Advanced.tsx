import { useState, useEffect, useRef, type FormEvent } from "react";
import {
  MapPin,
  Navigation,
  Store,
  Users,
  ShieldCheck,
  ShoppingBag,
} from "lucide-react";
import { api, paise, ownFile } from "./lib/api";
import { areas, type User, type Activity } from "./types";
import "leaflet/dist/leaflet.css";
import "./advanced.css";

export const sandbox = location.port === "5174";
export const place = (name: string) => ({
  area: name,
  lat: areas[name][0],
  lon: areas[name][1],
});
export const query = (area: string, km: number) =>
  "lat=" + place(area).lat + "&lon=" + place(area).lon + "&km=" + km;
export const extras = ["Circles", "Market", "Vendor", "Admin"];
type Row = Record<string, any>;
type Props = { user: User; area: string; km: number; q: string };
const rupees = (n: number) => "₹" + (n / 100).toFixed(2);
const err = (e: unknown) =>
  e instanceof Error ? e.message : "Could not complete that action";
function useData<T>(path: string) {
  const [data, set] = useState<T>(),
    [error, fail] = useState(""),
    [v, version] = useState(0);
  function reload() {
    version((i) => i + 1);
  }
  useEffect(() => {
    let live = true;
    set(undefined);
    fail("");
    if (path)
      api<T>(path)
        .then((x) => {
          if (live) set(x);
        })
        .catch((e) => {
          if (live) fail(err(e));
        });
    return () => {
      live = false;
    };
  }, [path, v]);
  return {
    data,
    reload,
    state: error ? (
      <p role="alert">
        {error}
        <button onClick={reload}>Retry</button>
      </p>
    ) : !data && path ? (
      <div className="shimmer" role="status">
        Loading…
      </div>
    ) : null,
  };
}
function Action({
  path,
  label,
  body = {},
  done,
  confirmFirst = false,
}: {
  path: string;
  label: string;
  body?: object;
  done?: () => void;
  confirmFirst?: boolean;
}) {
  const [pending, wait] = useState(false),
    [error, fail] = useState("");
  return (
    <>
      <button
        className="action"
        disabled={pending}
        onClick={async () => {
          if (confirmFirst && !confirm(label + "?")) return;
          wait(true);
          fail("");
          try {
            await api(path, body);
            done?.();
          } catch (e) {
            fail(err(e));
          } finally {
            wait(false);
          }
        }}
      >
        {pending ? "Working…" : label}
      </button>
      {error && <p role="alert">{error}</p>}
    </>
  );
}
function Form({
  label,
  path,
  children,
  body,
  done,
}: {
  label: string;
  path: string;
  children?: React.ReactNode;
  body?: (f: Record<string, string>) => object;
  done?: () => void;
}) {
  const [pending, wait] = useState(false),
    [error, fail] = useState(""),
    [ok, saved] = useState(false);
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const form = e.currentTarget;
    const data = Object.fromEntries(new FormData(form)) as Record<
      string,
      string
    >;
    wait(true);
    fail("");
    saved(false);
    try {
      await api(path, body ? body(data) : data);
      form.reset();
      saved(true);
      done?.();
    } catch (e) {
      fail(err(e));
    } finally {
      wait(false);
    }
  }
  return (
    <form onSubmit={submit}>
      {children}
      <button disabled={pending}>{pending ? "Working…" : label}</button>
      {error && <p role="alert">{error}</p>}
      {ok && (
        <p role="status">
          {path === "auth/recovery" || path === "auth/verify"
            ? "Request accepted. Check the simulated mailbox for eligible accounts."
            : "Saved"}
        </p>
      )}
    </form>
  );
}

export function Explore() {
  return (
    <section className="explore">
      <h3>Explore Demo</h3>
      <p>
        Shared sandbox · sample data only. Please keep personal information out.
      </p>
      <div className="choices">
        {["User", "Vendor", "Admin"].map((role) => (
          <button
            type="button"
            className="action"
            key={role}
            onClick={() => {
              location.href =
                "http://" +
                location.hostname +
                ":5174/?demo=" +
                role.toLowerCase();
            }}
          >
            {role} demo
          </button>
        ))}
      </div>
      {sandbox && (
        <a href={"http://" + location.hostname + ":5173/"}>Return to sign in</a>
      )}
    </section>
  );
}
export function Recovery() {
  return (
    <details className="box">
      <summary>Forgot password?</summary>
      <p>
        Simulated email · use the local developer mailbox described in README.
      </p>
      <Form label="Send reset code" path="auth/recovery">
        <label>
          Account email
          <input type="email" name="emailAddress" required />
        </label>
      </Form>
      <Form label="Reset password" path="auth/redeem">
        <label>
          Reset code
          <input name="code" required />
        </label>
        <label>
          New password
          <input type="password" name="password" minLength={12} required />
        </label>
      </Form>
    </details>
  );
}
function Files() {
  const files = useData<Row[]>("auth/files");
  const [error, fail] = useState("");
  async function manage(id: string, remove: boolean) {
    if (remove && !confirm("Remove this private file?")) return;
    try {
      await ownFile(id, remove);
      fail("");
      files.reload();
    } catch (e) {
      fail(err(e));
    }
  }
  return (
    <details className="box">
      <summary>Private files</summary>
      <p>
        Only you can access these notes. Up to ten UTF-8 text files, 1 MB each.
      </p>
      {files.state}
      {files.data?.map((file) => (
        <div className="sub" key={file.id}>
          {file.label} · {file.bytes} bytes
          <div className="choices">
            <button className="action" onClick={() => manage(file.id, false)}>
              Download
            </button>
            <button className="action" onClick={() => manage(file.id, true)}>
              Remove
            </button>
          </div>
        </div>
      ))}
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          const f = e.currentTarget;
          try {
            await api("auth/files", new FormData(f));
            fail("");
            f.reset();
            files.reload();
          } catch (e) {
            fail(err(e));
          }
        }}
      >
        <input
          aria-label="Select private text file"
          name="file"
          type="file"
          accept=".txt"
          required
        />
        <button>Save private file</button>
      </form>
      {error && <p role="alert">{error}</p>}
    </details>
  );
}
export function EditProfile({ user }: { user: User }) {
  const reviews = useData<Row[]>("requests/reviews");
  return (
    <>
      <Files />
      <details className="box">
        <summary>Edit profile</summary>
        <Form
          path="auth/profile"
          label="Save name"
          done={() => location.reload()}
        >
          <label>
            Display name
            <input
              name="name"
              defaultValue={user.name}
              maxLength={50}
              required
            />
          </label>
        </Form>
        {user.verified ? (
          <p>Email verified</p>
        ) : (
          <>
            <p>Simulated email · use the local developer mailbox.</p>
            <Form path="auth/verify" label="Send verification code" />
            <Form
              path="auth/redeem"
              label="Verify email"
              done={() => location.reload()}
            >
              <input required placeholder="Verification code" name="code" />
            </Form>
          </>
        )}
      </details>
      <details className="box">
        <summary>My reviews</summary>
        {reviews.state}
        {reviews.data?.length ? (
          <>
            <b>
              Trust{" "}
              {(
                reviews.data.reduce((n, r) => n + r.stars, 0) /
                reviews.data.length
              ).toFixed(1)}{" "}
              / 5
            </b>
            {reviews.data.map((r) => (
              <p key={r.id}>
                {r.stars} ★ {r.body}
              </p>
            ))}
          </>
        ) : (
          <p>No reviews yet.</p>
        )}
      </details>
    </>
  );
}
export function LocationBar({
  area,
  locate,
  km,
  radius,
}: {
  area: string;
  km: number;
  locate: (a: string) => void;
  radius: (k: number) => void;
}) {
  const [error, fail] = useState(""),
    [waiting, wait] = useState(false);
  function save(name: string, lat: number, lon: number) {
    if (
      !name.trim() ||
      !Number.isFinite(lat) ||
      Math.abs(lat) > 90 ||
      !Number.isFinite(lon) ||
      Math.abs(lon) > 180 ||
      name in Object.prototype
    ) {
      fail("Enter an area and valid coordinates");
      return;
    }
    const coords = [Math.round(lat * 100) / 100, Math.round(lon * 100) / 100];
    const label =
      Object.hasOwn(areas, name) && String(coords) !== String(areas[name])
        ? name.slice(0, 32) + " (" + coords.join(", ") + ")"
        : name;
    areas[label] = coords;
    locate(label);
    fail("");
    localStorage.setItem("loopinPlace", JSON.stringify([label, ...coords]));
  }
  function gps() {
    if (!navigator.geolocation) {
      fail("Location unavailable. Enter coordinates below.");
      return;
    }
    wait(true);
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        wait(false);
        save("My area", coords.latitude, coords.longitude);
      },
      () => {
        wait(false);
        fail("Location unavailable. Select an area or enter coordinates.");
      },
      { timeout: 10000, maximumAge: 60000 },
    );
  }
  return (
    <details className="box location">
      <summary>
        <MapPin size={16} /> {area} · {km} km <b>Change</b>
      </summary>
      <div className="pair">
        <label>
          Choose locality
          <select
            value={area}
            onChange={(e) => {
              const n = e.target.value;
              save(n, ...(areas[n] as [number, number]));
            }}
          >
            {Object.keys(areas).map((k) => (
              <option key={k}>{k}</option>
            ))}
          </select>
        </label>
        <label>
          Search radius
          <select value={km} onChange={(e) => radius(Number(e.target.value))}>
            {[1, 2, 5, 8, 12, 20, 50, 100].map((k) => (
              <option key={k} value={k}>
                {k} km
              </option>
            ))}
          </select>
        </label>
      </div>
      <button className="action" onClick={gps} disabled={waiting}>
        <Navigation size={16} />
        {waiting ? "Locating…" : "Use my GPS"}
      </button>
      <p>
        Only approximate coordinates are used. Enter any city or locality with
        its coordinates. Do not enter your address.
      </p>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const data = new FormData(e.currentTarget);
          save(
            String(data.get("area")).trim(),
            Number(data.get("lat")),
            Number(data.get("lon")),
          );
        }}
      >
        <input
          required
          name="area"
          maxLength={50}
          aria-label="Locality name"
          placeholder="Locality name"
        />
        <div className="pair">
          <input
            name="lat"
            type="number"
            placeholder="Latitude"
            min="-90"
            max="90"
            step="any"
            required
          />
          <input
            name="lon"
            type="number"
            placeholder="Longitude"
            min="-180"
            max="180"
            step="any"
            required
          />
        </div>
        <button>Set location</button>
      </form>
      {error && <p role="alert">{error}</p>}
    </details>
  );
}
export function MiniMap({ items, area }: { items: Row[]; area: string }) {
  const root = useRef<HTMLDivElement>(null);
  const [error, fail] = useState(false);
  useEffect(() => {
    let active = true,
      dispose = () => {};
    import("leaflet")
      .then((L) => {
        if (!root.current || !active) return;
        const map = L.map(root.current, { scrollWheelZoom: false }).setView(
          areas[area] as [number, number],
          13,
        );
        dispose = () => map.remove();
        L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
          maxZoom: 18,
          attribution:
            '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
        })
          .on("tileerror", () => {
            if (active) fail(true);
          })
          .addTo(map);
        const bounds = L.latLngBounds([areas[area] as [number, number]]);
        items.forEach((i) => {
          if (i.lat == null || i.lon == null) return;
          const label = document.createElement("span");
          label.textContent = i.title || i.name;
          const point = L.latLng(i.lat, i.lon);
          bounds.extend(point);
          L.circleMarker(point, {
            color: "#5933d6",
            radius: 10,
            fillOpacity: 0.7,
          })
            .bindPopup(label)
            .addTo(map);
        });
        map.fitBounds(bounds, { maxZoom: 14, padding: [26, 26] });
      })
      .catch(() => fail(true));
    return () => {
      active = false;
      dispose();
    };
  }, [area, items]);
  return (
    <>
      <div className="map" ref={root} aria-label="Approximate locations" />
      {error && <p role="alert">Map tiles unavailable. Use the list below.</p>}
    </>
  );
}
export function NavigationRow({
  user,
  page,
  go,
}: {
  user: User;
  page: string;
  go: (v: string) => void;
}) {
  return (
    <div className="choices modules">
      {extras.map((n, i) => {
        if (n === "Admin" && !user.roles.includes("ADMIN")) return null;
        const Icon = [Users, ShoppingBag, Store, ShieldCheck][i];
        return (
          <button
            key={n}
            aria-pressed={page === n}
            className={page === n ? "active" : "action"}
            onClick={() => go(n)}
          >
            <Icon size={17} />
            {n}
          </button>
        );
      })}
    </div>
  );
}
function Report({ target }: { target: string }) {
  return (
    <details>
      <summary>Report</summary>
      <Form
        path="auth/reports"
        label="Submit report"
        body={(f) => ({ target, ...f })}
      >
        <input
          required
          name="reason"
          placeholder="What happened?"
          maxLength={500}
        />
      </Form>
    </details>
  );
}
export function Interaction({ item: i }: { item: Activity }) {
  const [done, set] = useState("");
  const history = useData<Row[]>(
    i.kind === "request" && i.status === "COMPLETED" && (i.mine || i.joined)
      ? "requests/" + i.id + "/messages"
      : "",
  );
  return (
    <>
      {i.distance != null && !i.explanation && (
        <p>{Number(i.distance).toFixed(1)} km away</p>
      )}
      {i.tripId && <p>Trip pickup · only visible to participants</p>}
      {i.kind === "trip" &&
        !i.mine &&
        !i.joined &&
        i.status === "OPEN" &&
        i.acceptedCount < i.capacity && (
          <details>
            <summary>Request items</summary>
            <Form
              label="Send item request"
              path="requests"
              body={(f) => ({
                tripId: i.id,
                area: i.area,
                category: i.category,
                lat: i.lat,
                lon: i.lon,
                title: f.title,
                budgetPaise: paise(f.price),
              })}
            >
              <label>
                Items
                <input name="title" required maxLength={120} />
              </label>
              <label>
                Limit in rupees
                <input name="price" type="number" step=".01" min="0" required />
              </label>
              <p>Follow the trip owner's decision in History.</p>
            </Form>
          </details>
        )}
      {i.kind === "request" &&
        (i.mine || i.joined) &&
        ["ACCEPTED", "COMPLETED"].includes(i.status) && (
          <>
            {i.status === "COMPLETED" && (
              <details>
                <summary>Review and message history</summary>
                {history.data?.map((m) => (
                  <p key={m.id}>
                    {m.mine ? "You" : "Neighbour"} · {m.body}
                  </p>
                ))}
                <Form
                  path={"requests/" + i.id + "/review"}
                  label="Submit review"
                  body={(f) => ({ ...f, stars: Number(f.stars) })}
                >
                  <select name="stars" aria-label="Stars">
                    {[5, 4, 3, 2, 1].map((s) => (
                      <option key={s} value={s}>
                        {s} stars
                      </option>
                    ))}
                  </select>
                  <input name="body" required placeholder="Your experience" />
                </Form>
              </details>
            )}
            <details>
              <summary>Privacy controls</summary>
              <p>
                Block direct messages and acceptance between you and this
                participant.
              </p>
              {["block", "unblock"].map((a) => (
                <Action
                  key={a}
                  path={"requests/" + i.id + "/" + a}
                  label={a}
                  done={() => set(a === "block" ? "Blocked" : "Unblocked")}
                />
              ))}
              {done && <p>{done}</p>}
            </details>
          </>
        )}
      {!i.mine && <Report target={i.ownerId || i.requesterId || i.id} />}
    </>
  );
}
function CircleDetail({ circle: c, admin }: { circle: Row; admin: boolean }) {
  const base = "auth/circles/" + c.id;
  const mod = c.moderator || admin;
  const posts = useData<Row[]>(base + "/posts"),
    members = useData<Row[]>(mod ? base + "/members" : ""),
    board = useData<Row[]>("requests/board/" + c.id);
  return (
    <div className="stack">
      <Form
        label="Share with circle"
        path={base + "/posts"}
        done={posts.reload}
        body={(f) => ({ ...f, announcement: !!f.announcement })}
      >
        <textarea
          name="body"
          placeholder="Community request or update"
          maxLength={600}
          required
        />
        {mod && (
          <label className="check">
            <input name="announcement" type="checkbox" />
            Announcement
          </label>
        )}
      </Form>
      {posts.state}
      {posts.data?.map((post) => (
        <section className="sub" key={post.id}>
          <b>
            {post.announcement ? "Announcement · " : ""}
            {post.name}
          </b>
          <p>{post.body}</p>
          <Report target={post.id} />
          {mod && (
            <Action
              label="Hide post"
              path={base + "/posts/" + post.id + "/hide"}
              done={posts.reload}
              confirmFirst
            />
          )}
        </section>
      ))}
      {mod && (
        <details>
          <summary>Manage members</summary>
          {members.state}
          {members.data?.map((m) => (
            <section className="sub" key={m.id}>
              <b>
                {m.name} · {m.status}
              </b>
              <div className="choices">
                {(m.status === "PENDING"
                  ? ["approve"]
                  : [
                      "remove",
                      ...(c.mine || admin
                        ? [m.moderator ? "demote" : "promote"]
                        : []),
                    ]
                ).map((action) => (
                  <Action
                    key={action}
                    label={action}
                    path={base + "/members/" + m.id + "/" + action}
                    done={() => {
                      members.reload();
                      board.reload();
                    }}
                    confirmFirst
                  />
                ))}
              </div>
            </section>
          ))}
        </details>
      )}
      <details>
        <summary>Circle leaderboard</summary>
        <small>Lifetime neighbour points</small>
        {board.state}
        {board.data?.map((m, i) => (
          <p key={m.id}>
            {i + 1}. {m.name} · {m.points} pts
          </p>
        ))}
      </details>
    </div>
  );
}

function Circles({ area, km, user, q }: Props) {
  const [all, toggle] = useState(false),
    [selected, open] = useState(""),
    [map, show] = useState(false);
  const groups = useData<Row[]>(
    "auth/circles?q=" +
      encodeURIComponent(q) +
      (all ? "" : "&" + query(area, km)),
  );
  const admin = user.roles.includes("ADMIN");
  return (
    <div className="stack">
      <div className="choices">
        <button className="action" onClick={() => toggle(!all)}>
          {all ? "Nearby only" : "All locations"}
        </button>
        <button className="action" onClick={() => show(!map)}>
          {map ? "List only" : "Map"}
        </button>
      </div>
      <details className="box">
        <summary>Start a community</summary>
        <Form
          label="Create community"
          path="auth/circles"
          done={groups.reload}
          body={(f) => ({ ...f, ...place(area), restricted: !!f.restricted })}
        >
          <input
            required
            placeholder="Community name"
            name="name"
            maxLength={60}
          />
          <select name="kind" aria-label="Community type">
            {[
              "Neighbourhood",
              "Corporate",
              "Office",
              "College",
              "Residential",
            ].map((k) => (
              <option key={k}>{k}</option>
            ))}
          </select>
          <label className="check">
            <input type="checkbox" name="restricted" />
            Private · require approval
          </label>
        </Form>
      </details>
      {groups.state}
      {groups.data && map && <MiniMap items={groups.data} area={area} />}
      {groups.data?.length === 0 && (
        <div className="empty">
          No circles here yet. Try a larger radius or create one.
        </div>
      )}
      {groups.data?.map((c) => (
        <article className="box" key={c.id}>
          <div className="eyebrow">
            {c.kind} · {c.restricted ? "Private" : "Public"} · {c.members}{" "}
            members
          </div>
          <h2>{c.name}</h2>
          <p>
            {c.area}{" "}
            {c.distance != null && Number(c.distance).toFixed(1) + " km"}{" "}
            {c.moderator && " · Moderator"}
          </p>
          <div className="choices">
            {!c.mine && (
              <Action
                path={
                  "auth/circles/" +
                  c.id +
                  (c.joined || c.pending ? "/leave" : "/join")
                }
                label={
                  c.pending
                    ? "Withdraw pending request"
                    : c.joined
                      ? "Leave"
                      : c.restricted
                        ? "Request access"
                        : "Join"
                }
                done={groups.reload}
              />
            )}
            {(c.joined || admin) && (
              <button
                className="create-button"
                onClick={() => open(selected === c.id ? "" : c.id)}
              >
                {selected === c.id ? "Close feed" : "Open feed"}
              </button>
            )}
          </div>
          {selected === c.id && (c.joined || admin) && (
            <CircleDetail circle={c} admin={admin} />
          )}
          <Report target={c.id} />
        </article>
      ))}
    </div>
  );
}

function Market({ area, km, user, q, vendor }: Props & { vendor: boolean }) {
  const [mode, set] = useState(vendor ? "Inventory" : "Nearby"),
    [map, show] = useState(false);
  const profile = useData<Row>("auth/business"),
    approved = user.roles.includes("VENDOR") || user.roles.includes("ADMIN");
  const stats = useData<Row>(
    vendor && approved ? "requests/vendor/analytics" : "",
  );
  const goods = useData<Row[]>(
    "requests/listings?" +
      (mode === "Inventory" ? "mine=true" : query(area, km)),
  );
  const orders = useData<Row[]>("requests/orders");
  const match = (i: Row) =>
    [i.title, i.kind, i.business]
      .join(" ")
      .toLowerCase()
      .includes(q.toLowerCase());
  function reload() {
    orders.reload();
    goods.reload();
    stats.reload();
  }
  const list = goods.data?.filter(match) || [];
  return (
    <div className="stack">
      {vendor && (
        <section className="box">
          <h2>{profile.data?.name || "Business profile"}</h2>
          {profile.state}
          <p>
            {profile.data?.status || "Apply for approval"} ·{" "}
            {profile.data?.area || area}
          </p>
          {stats.data && (
            <b>
              {stats.data.orders} orders · {rupees(stats.data.sales)} completed
              value
            </b>
          )}
          <details>
            <summary>
              {profile.data?.name ? "Edit business" : "Apply as a vendor"}
            </summary>
            <Form
              label="Save business"
              path="auth/business"
              done={profile.reload}
              body={(f) => ({
                ...place(area),
                name: f.name,
                radius: Number(f.radius),
              })}
            >
              <input
                required
                name="name"
                placeholder="Business name"
                defaultValue={profile.data?.name}
                maxLength={80}
              />
              <label>
                Service radius from {area} (km)
                <input
                  type="number"
                  name="radius"
                  min={1}
                  max={100}
                  defaultValue={profile.data?.radius || km}
                  required
                />
              </label>
            </Form>
          </details>
        </section>
      )}
      {(!vendor || approved) && (
        <details className="box">
          <summary>{vendor ? "Add a product" : "List an item"}</summary>
          <Form
            path={vendor ? "requests/vendor/listings" : "requests/sell"}
            label="Publish"
            done={reload}
            body={(f) => ({
              ...place(area),
              title: f.title,
              pricePaise: paise(f.amount),
              stock: Number(f.stock),
              discount: Number(f.discount),
              kind: f.kind,
            })}
          >
            <input
              required
              placeholder="Product name"
              name="title"
              maxLength={100}
            />
            <select name="kind" aria-label="Offer type">
              {(vendor
                ? ["Deal", "Sale", "Group buy"]
                : ["Sale", "Borrow", "Group buy"]
              ).map((k) => (
                <option key={k}>{k}</option>
              ))}
            </select>
            <label>
              Price per unit (₹)
              <input name="amount" type="number" min="0" step=".01" required />
            </label>
            <div className="pair">
              <label>
                Units
                <input
                  name="stock"
                  type="number"
                  min={1}
                  max={100000}
                  defaultValue={1}
                  required
                />
              </label>
              <label>
                Discount %
                <input
                  name="discount"
                  type="number"
                  min={0}
                  max={95}
                  defaultValue={0}
                  required
                />
              </label>
            </div>
          </Form>
        </details>
      )}
      <div className="choices">
        {["Nearby", "Inventory", "Orders"].map((item) => (
          <button
            key={item}
            className={mode === item ? "active" : "action"}
            onClick={() => {
              set(item);
              reload();
            }}
          >
            {item}
          </button>
        ))}
        {mode === "Nearby" && (
          <button className="action" onClick={() => show(!map)}>
            {map ? "List only" : "Map"}
          </button>
        )}
      </div>
      <p>
        Reserve items here. Payment and collection happen directly between
        participants. Group buys pool reservations for the available stock.
      </p>
      {mode === "Orders" ? (
        <>
          {orders.state}
          {orders.data?.filter(match).length === 0 && <p>No orders yet.</p>}
          {orders.data?.filter(match).map((o) => (
            <article className="box" key={o.id}>
              <h3>{o.title}</h3>
              <p>
                {o.seller ? "Selling" : "Buying"} · {o.status} ·{" "}
                {rupees(o.price)}{" "}
                {o.kind === "Group buy" &&
                  " · " + o.participants + " reservations"}
              </p>
              <div className="choices">
                {(o.status === "PLACED"
                  ? o.seller
                    ? ["ready", "cancel"]
                    : ["cancel"]
                  : o.status === "READY" && !o.seller
                    ? ["collect"]
                    : o.status === "BORROWED" && o.seller
                      ? ["return"]
                      : []
                ).map((a) => (
                  <Action
                    key={a}
                    path={"requests/orders/" + o.id + "/" + a}
                    label={a === "return" ? "Confirm return" : a}
                    done={reload}
                    confirmFirst
                  />
                ))}
              </div>
            </article>
          ))}
        </>
      ) : (
        <>
          {goods.state}
          {mode === "Nearby" && map && <MiniMap area={area} items={list} />}
          {goods.data && !list.length && (
            <p className="empty">No items in this view.</p>
          )}
          {list.map((l) => (
            <article className="box" key={l.id}>
              <span className="eyebrow">
                {l.business || "Neighbour"} · {l.area}{" "}
                {l.distance != null && Number(l.distance).toFixed(1) + " km"}
              </span>
              <h2>{l.title}</h2>
              <b>
                {rupees(Math.round((l.price * (100 - l.discount)) / 100))} ·{" "}
                {l.kind} {l.discount > 0 && " · " + l.discount + "% off"}
              </b>
              <p>
                {l.stock} left{" "}
                {l.moderated
                  ? "· Hidden by admin"
                  : !l.active
                    ? "· Paused"
                    : ""}
              </p>
              {l.mine ? (
                !l.moderated && (
                  <Form
                    label="Update stock"
                    path={"requests/listings/" + l.id + "/stock"}
                    done={reload}
                    body={(f) => ({
                      stock: Number(f.stock),
                      active: !!f.active,
                    })}
                  >
                    <input
                      type="number"
                      aria-label="Stock"
                      name="stock"
                      min="0"
                      max="100000"
                      defaultValue={l.stock}
                      required
                    />
                    <label className="check">
                      <input
                        name="active"
                        type="checkbox"
                        defaultChecked={l.active}
                      />
                      Available
                    </label>
                  </Form>
                )
              ) : (
                <Action
                  label="Reserve one"
                  path={"requests/listings/" + l.id + "/order"}
                  done={reload}
                  confirmFirst
                />
              )}
              <Report target={l.id} />
            </article>
          ))}
        </>
      )}
    </div>
  );
}

const modules: Record<string, [string, string[]]> = {
  Users: ["auth/admin/users", ["suspend", "restore", "promote", "demote"]],
  Communities: ["auth/admin/circles", ["archive", "reopen"]],
  Vendors: ["auth/admin/vendors", ["approve", "reject"]],
  Trips: ["trips/admin/activity", ["cancel"]],
  Requests: ["requests/admin/activity", ["cancel"]],
  Listings: ["requests/admin/products", ["hide", "restore"]],
  Complaints: ["auth/admin/reports", ["resolve"]],
  Plans: ["auth/admin/subscriptions", ["expire"]],
  Rewards: ["requests/admin/credits", ["revoke", "reinstate"]],
  Transactions: ["requests/admin/orders", []],
  "Account audit": ["auth/admin/audit", []],
  "Trip audit": ["trips/admin/audit", []],
  "Market audit": ["requests/admin/audit", []],
};
function Admin({ q, user }: Props) {
  const [module, select] = useState("Users"),
    [page, next] = useState(0),
    [filter, set] = useState("");
  const [path, actions] = modules[module];
  const overview = useData<Row>("auth/admin/overview");
  const health = useData<Row>("matches/system");
  const rows = useData<Row[]>(
    path +
      "?page=" +
      page +
      "&q=" +
      encodeURIComponent(q) +
      "&filter=" +
      encodeURIComponent(filter),
  );
  useEffect(() => next(0), [q, module, filter]);
  return (
    <div className="stack">
      <div className="metrics">
        {overview.state}
        {overview.data &&
          Object.entries(overview.data).map(([k, v]) => (
            <div key={k}>
              <h2>{v}</h2>
              {k}
            </div>
          ))}
      </div>
      <details className="box">
        <summary>Service health</summary>
        {health.state}
        {Object.entries(health.data || {}).map(([name, status]) => (
          <p key={name}>
            {name} · {String(status)}
          </p>
        ))}
        <button className="action" onClick={health.reload}>
          Check again
        </button>
      </details>
      <div className="pair">
        <label>
          Manage
          <select
            aria-label="Manage"
            value={module}
            onChange={(e) => {
              select(e.target.value);
              set("");
            }}
          >
            {Object.keys(modules).map((k) => (
              <option key={k}>{k}</option>
            ))}
          </select>
        </label>
        <label>
          Exact status
          <input
            placeholder="e.g. ACTIVE"
            value={filter}
            onChange={(e) => set(e.target.value)}
          />
        </label>
      </div>
      <p>
        Use the header search to find records. Assign circle moderators in
        Circles → Open feed → Manage members.
      </p>
      {rows.state}
      {rows.data?.length === 0 && <p>No matching records.</p>}
      {rows.data?.slice(0, 10).map((r) => (
        <article className="box" key={r.id}>
          <table>
            <tbody>
              {Object.entries(r).map(([key, val]) => (
                <tr key={key}>
                  <th>{key}</th>
                  <td>{String(val ?? "—")}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div className="choices">
            {actions
              .filter((a) => {
                if (module === "Users" && (r.id === user.id || sandbox))
                  return false;
                if (module === "Vendors" && sandbox) return false;
                if (["suspend", "restore"].includes(a) && module === "Users")
                  return a === (r.status === "ACTIVE" ? "suspend" : "restore");
                if (module === "Users")
                  return (
                    a === (r.roles.includes("ADMIN") ? "demote" : "promote")
                  );
                if (module === "Listings")
                  return a === (r.status === "VISIBLE" ? "hide" : "restore");
                if (module === "Communities")
                  return a === (r.status === "ACTIVE" ? "archive" : "reopen");
                if (module === "Rewards")
                  return (
                    a === (r.status === "AWARDED" ? "revoke" : "reinstate")
                  );
                if (a === "cancel" || a === "resolve")
                  return r.status === "OPEN";
                return true;
              })
              .map((action) => (
                <Action
                  key={action}
                  path={
                    path.split("/admin")[0] + "/admin/" + r.id + "/" + action
                  }
                  label={action}
                  confirmFirst
                  done={() => {
                    rows.reload();
                    overview.reload();
                  }}
                />
              ))}
          </div>
        </article>
      ))}
      <div className="choices">
        <button
          className="action"
          disabled={!page}
          onClick={() => next(page - 1)}
        >
          Previous
        </button>
        Page {page + 1}
        <button
          className="action"
          disabled={(rows.data?.length || 0) <= 10}
          onClick={() => next(page + 1)}
        >
          Next
        </button>
      </div>
    </div>
  );
}
export function Advanced(props: Props & { page: string }) {
  if (props.page === "Circles") return <Circles {...props} />;
  if (props.page === "Admin" && props.user.roles.includes("ADMIN"))
    return <Admin {...props} />;
  return (
    <Market key={props.page} {...props} vendor={props.page === "Vendor"} />
  );
}
