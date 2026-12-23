import { chromium, expect } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { execFileSync } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const sizes = [
  [320, 640],
  [375, 812],
  [390, 844],
  [430, 932],
  [768, 1024],
  [936, 720],
  [1024, 768],
  [1280, 800],
  [1440, 900],
  [1920, 1080],
];
const root = fileURLToPath(new URL("../", import.meta.url));
const output = root + "responsive-report/";
mkdirSync(output, { recursive: true });
const browser = await chromium.launch({ channel: "msedge" });
const url = "http://127.0.0.1:5173/";
const account = () => ({
  email: "qa-" + randomUUID() + "-testing@portfolio.example.invalid",
  password: randomUUID(),
  displayName: "Mira Kulkarni",
});
const owner = account(),
  helper = account();
const button = (p, name) => p.getByRole("button", { name, exact: true });
const click = (p, name) => button(p, name).click();
const card = (p, title) => p.locator("article").filter({ hasText: title });
const visible = async (locator) =>
  expect(locator).toBeVisible({ timeout: 12000 });
const waitFeed = async (p) => {
  await p.locator(".activity-list :is(.empty,article)").first().waitFor();
};
const goto = async (p, name) => {
  await click(p, name);
  await visible(
    p
      .locator("h1")
      .filter({ hasText: name === "Home" ? "Going somewhere" : name }),
  );
  if (name !== "Profile") await waitFeed(p);
};
const issues = [];
async function inspect(p, screen, save = true) {
  const width = p.viewportSize().width;
  await p.evaluate(() => document.fonts.ready);
  const defects = await p.evaluate(() => {
    const errors = [];
    const view = document.documentElement;
    if (view.scrollWidth > view.clientWidth)
      errors.push("document overflow " + view.scrollWidth);
    const rect = (e) => e.getBoundingClientRect();
    const shown = (e) =>
      !!(e.offsetWidth || e.offsetHeight) &&
      (!e.closest("details:not([open])") || e.matches("summary"));
    const root = document.querySelector("dialog[open]") || document;
    for (const el of root.querySelectorAll(
      "button,summary,input,textarea,select,h1,h2,h3,p,.identity,.activity-card,.box,.content,dialog,.profile,.nav-item,form,.hero,.topbar,.right-rail,.pill,.badges,.feed,.toolbar,.activity-meta,.mobile-nav,.sidebar,label",
    )) {
      if (!shown(el)) continue;
      if (el.matches("input[type=search]")) {
        const style = getComputedStyle(el),
          ctx = document.createElement("canvas").getContext("2d");
        ctx.font = style.font;
        if (
          ctx.measureText(el.placeholder).width +
            parseFloat(style.paddingLeft) +
            parseFloat(style.paddingRight) >
          el.clientWidth
        )
          errors.push("short search field");
      }
      if (el.matches("h1,h2,h3,label,button,p,summary,.pill")) {
        for (const child of el.childNodes)
          if (child.nodeType === Node.TEXT_NODE && child.textContent.trim()) {
            const range = document.createRange();
            range.selectNodeContents(child);
            for (const line of range.getClientRects())
              if (line.right > view.clientWidth + 1 || line.left < -1)
                errors.push("text exceeds viewport in " + el.tagName);
          }
      }
      const r = rect(el),
        tag = el.className || el.tagName;
      if (r.left < -0.6 || r.right > view.clientWidth + 0.6)
        errors.push(tag + " outside viewport");
      if (
        el.matches("button,summary,input,textarea,select") &&
        (r.width < 43.9 || r.height < 43.9)
      )
        errors.push(tag + " target " + r.width + "x" + r.height);
      if (
        !el.matches("input,textarea,select") &&
        el.scrollWidth > el.clientWidth + 1
      )
        errors.push(tag + " overflow " + el.scrollWidth + "/" + el.clientWidth);
      if (
        !el.matches("textarea,input,select") &&
        el.scrollHeight > el.clientHeight + 1 &&
        ["hidden", "clip"].includes(getComputedStyle(el).overflowY)
      )
        errors.push(tag + " clipped");
    }
    for (const group of root.querySelectorAll(
      ".content,.hero,.profile,.identity,.badges,.feed-heading,.right-rail,.toolbar,.activity-meta,.topbar,.filters,.activity-list,.activity-body,.segmented,.pair,form,nav,.welcome,.top-actions,.modal-head",
    )) {
      if (!shown(group)) continue;
      const nodes = [...group.children].filter(shown);
      for (let i = 0; i < nodes.length; i++)
        for (const other of nodes.slice(i + 1)) {
          const a = rect(nodes[i]),
            b = rect(other);
          if (
            Math.min(a.right, b.right) - Math.max(a.left, b.left) > 1 &&
            Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top) > 1
          )
            errors.push("overlap in " + group.className);
        }
    }
    return [...new Set(errors)];
  });
  if (defects.length) {
    issues.push({ width, screen, defects });
    console.log(width, screen, defects);
  }
  if (save)
    await p.screenshot({
      path: output + width + "-" + screen + ".png",
      animations: "disabled",
    });
}
async function login(p, who, capture = false) {
  await p.goto(url, { waitUntil: "domcontentloaded" });
  await visible(p.getByText("Welcome back"));
  if (capture) {
    await inspect(p, "login");
    await p.getByText("New here?", { exact: false }).click();
    await inspect(p, "registration");
    await p.getByText("Already a member?", { exact: false }).click();
  }
  await p.locator(".composer input[name=email]").fill(who.email);
  await p.locator(".composer input[name=password]").fill(who.password);
  await click(p, "Sign in");
  await visible(p.getByText("Open in Pune"));
  await waitFeed(p);
}
const post = async (path, data) => {
  const res = await fetch(url + "api/v1/" + path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(data),
  });
  if (!res.ok) throw Error(path + " " + res.status);
  return res.json();
};
const changeRole = (id, role) => {
  if (!/^[0-9a-f-]{36}$/.test(id) || !["USER", "ADMIN"].includes(role))
    throw Error("QA account required");
  execFileSync(
    "docker",
    [
      "compose",
      "exec",
      "-T",
      "postgres",
      "sh",
      "-c",
      'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"',
    ],
    {
      cwd: root,
      input:
        "UPDATE core.users SET roles=ARRAY['" +
        role +
        "'] WHERE id='" +
        id +
        "' AND email='" +
        owner.email +
        "'",
    },
  );
};
async function run(width, height) {
  console.log("Starting", width);
  const pages = [];
  try {
    const page = async () => {
      const p = await browser.newPage({
        viewport: { width, height },
        hasTouch: width < 1200,
        colorScheme: "light",
        reducedMotion: width === 320 ? "reduce" : "no-preference",
      });
      p.setDefaultTimeout(10000);
      p.on("pageerror", (e) =>
        issues.push({ width, screen: "exception", defects: [e.message] }),
      );
      pages.push(p);
      return p;
    };
    const a = await page(),
      b = await page();
    await login(a, owner, true);
    const nav = a.locator("nav:visible");
    await expect(nav.locator("button")).toHaveCount(4);
    for (const item of await nav.locator("button").all())
      await expect(item).toBeInViewport();
    if (width >= 768 && width < 1200) {
      await click(a, "Toggle sidebar");
      await inspect(a, "expanded");
      await click(a, "Toggle sidebar");
    }
    const title = "Coffee pickup · " + width + "-" + owner.email.slice(3,8);
    const trip = "Baner café run · " + width + "-" + owner.email.slice(3,8);
    await click(a, "Create a loop");
    const dialog = a.locator("dialog");
    await dialog.locator("[name=title]").fill(trip);
    await dialog
      .locator("[name=time]")
      .fill(new Date(Date.now() + 86400000).toISOString().slice(0, 16));
    await inspect(a, "trip");
    await button(a, "Publish trip").scrollIntoViewIfNeeded();
    await inspect(a, "trip-submit");
    await click(a, "Publish trip");
    await visible(card(a, trip));
    await click(a, "Create a loop");
    await click(a, "I need something");
    await dialog.locator("[name=title]").fill(title);
    await dialog
      .locator("textarea")
      .fill("Could someone pick up an iced latte on their way back?");
    await dialog.locator("[name=budget]").fill("145.50");
    await inspect(a, "request");
    await button(a, "Publish request").scrollIntoViewIfNeeded();
    await inspect(a, "request-submit");
    await click(a, "Publish request");
    await visible(card(a, title));
    await a.evaluate(() => {
      scrollTo(0, 0);
      document.querySelector(".main").scrollTo(0, 0);
    });
    await inspect(a, "home");
    await login(b, helper);
    await goto(b, "For you");
    await visible(card(b, title));
    await inspect(b, "recommendations");
    await goto(b, "Home");
    await click(b, "Food");
    await b.getByPlaceholder("Search loops").fill(trip);
    await waitFeed(b);
    await click(card(b, trip), "Join trip");
    await visible(b.getByText("Trip joined", { exact: false }));
    await b.getByPlaceholder("Search loops").fill(title);
    await visible(card(b, title));
    await click(card(b, title), "I can help");
    await visible(b.getByText("Request accepted", { exact: false }));
    for (const p of [a, b]) {
      await goto(p, "History");
      await visible(card(p, title));
      if (p === a) await inspect(p, "history");
      await click(card(p, title), "Private live chat");
      await visible(card(p, title).getByText("Connected", { exact: false }));
    }
    await a
      .getByPlaceholder("Message your neighbour")
      .fill("On my way to the café!");
    await click(a, "Send");
    await visible(card(b, title).getByText("Neighbour · On my way", { exact: false }));
    await b
      .getByPlaceholder("Message your neighbour")
      .evaluate((el) => el.scrollIntoView({ block: "center" }));
    await inspect(b, "chat");
    await click(card(a, title), "Confirm help received");
    await visible(a.locator(".feed [role=status]").filter({hasText:"Help confirmed"}));
    await visible(card(a, trip));
    await click(card(a, trip), "Cancel trip");
    await visible(a.getByText("Trip cancelled", { exact: false }));
    await goto(a, "Profile");
    await visible(a.getByText("Activate free demo"));
    await a.evaluate(() => window.scrollTo(0, 0));
    await inspect(a, "profile");

    await click(a, "Toggle theme");
    await inspect(a, "dark");
    await click(a, "Activate free demo");
    await visible(a.getByText("Cancel demo"));
    await button(a, "Cancel demo").evaluate((el) =>
      el.scrollIntoView({ block: "center" }),
    );
    await inspect(a, "plan");
    await click(a, "Cancel demo");
    await visible(a.getByText("Activate free demo"));
    await click(a, "Toggle theme");
    for (const label of [
      "Notifications",
      "Community circles",
      "Local listings",
    ]) {
      const summary = a.locator("summary").filter({ hasText: label });
      await summary.click();
      await summary.evaluate((el) => el.scrollIntoView({ block: "center" }));
      await inspect(a, label.split(" ")[0].toLowerCase());
      await summary.click();
    }
    await a.locator("summary").filter({ hasText: "Local listings" }).click();
    await visible(a.getByPlaceholder("Listing title"));
    await a.getByPlaceholder("Listing title").fill("Fresh sourdough");
    await a.locator("[name=price]").fill("120");
    await visible(a.getByText("Admin dashboard"));
    await a
      .getByPlaceholder("Listing title")
      .evaluate((el) => el.scrollIntoView({ block: "center" }));
    await inspect(a, "vendor-admin");
    await a.locator(".location summary").click()
    await a.locator(".location").evaluate(el=>el.scrollIntoView({block:'center'}))
    await inspect(a,"location")
    await a.locator(".location summary").click()
    for (const section of ['Circles','Market','Vendor','Admin']){
      await click(a,section)
      await visible(a.locator('h1').filter({hasText:section}))
      if(section==='Circles')await a.getByText('Start a community').click()
      if(section==='Market')await a.getByText('List an item').click()
      if(section==='Vendor')await a.getByText('Add a product').click()
      if(section==='Admin'){
        await a.getByPlaceholder('Search loops',{exact:true}).fill(owner.email)
        await visible(a.locator('.feed table').first())
        await a.getByText('Service health').click()
        await visible(a.locator('.feed details').getByText('matching · UP'))
      }
      await a.locator('.feed h1').evaluate(el=>el.scrollIntoView({block:'start'}))
      await inspect(a,section.toLowerCase())
    }
    await goto(a,'Profile')
    await click(a, "Log out");
    await visible(a.getByText("Welcome back"));
    await goto(b, "Profile");
    await click(b, "Log out");
    await visible(b.getByText("Welcome back"));
    console.log("PASS workflows", width);
  } catch (e) {
    console.error(width, e.message.slice(0, 500));
    for (const [i, p] of pages.entries())
      await p
        .screenshot({ path: output + width + "-failed" + i + ".png" })
        .catch(() => {});
    throw e;
  } finally {
    for (const p of pages) await p.close();
  }
}
const { id } = await post("auth/register", owner);
await post("auth/register", helper);
try {
  changeRole(id, "ADMIN");
  const selected = sizes.filter(
    ([w]) => !process.argv[2] || process.argv.slice(2).includes(String(w)),
  );
  for (let i = 0; i < selected.length; i += 2) {
    const results = await Promise.allSettled(
      selected.slice(i, i + 2).map(([w, h]) => run(w, h)),
    );
    const failed = results.find((r) => r.status === "rejected");
    if (failed) throw failed.reason;
  }
} finally {
  changeRole(id, "USER");
  await browser.close();
  writeFileSync(output + "issues.json", JSON.stringify(issues, null, 2));
}
if (issues.length) process.exitCode = 1;
