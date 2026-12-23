import { checkChat, checkPhoto } from "./chat-flow.mjs";
import { chromium, expect } from "@playwright/test";
import { randomUUID } from "node:crypto";
const browser = await chromium.launch(
  process.env.CI ? {} : { channel: "msedge" },
);
const id = randomUUID().slice(0, 8);
const title = "Coffee " + id;
async function user(width) {
  const p = await browser.newPage({ viewport: { width, height: 900 } });
  p.setDefaultTimeout(30000);
  p.on("pageerror", (e) => console.error(e.message));
  await p.goto("http://127.0.0.1:5173/", { waitUntil: "domcontentloaded" });
  await p.getByText("New here?", { exact: false }).click();
  await p.getByLabel("Display name").fill("Browser QA");
  await p.locator(".composer input[name=email]").fill(randomUUID() + "@example.invalid");
  await p.locator(".composer input[name=password]").fill(randomUUID());
  await p.getByRole("button", { name: "Create account" }).click();
  await expect(p.getByText("Open in Pune")).toBeVisible();
  return p;
}
try {
  const a = await user(1380);
  await a.getByText("Create a loop").click();
  await a.getByText("I need something").click();
  await a.getByLabel("Title").fill(title);
  await a.getByLabel("Budget").fill("12.05");
  await a.getByText("Publish request").click();
  await expect(a.getByText(title)).toBeVisible();
  await a.reload({ waitUntil: "domcontentloaded" });
  await expect(a.getByText(title)).toBeVisible();
  const b = await user(390);
  await b.getByPlaceholder("Search loops").fill(title);
  await b
    .locator("article")
    .filter({ hasText: title })
    .getByText("I can help")
    .click();
  await expect(b.getByText("Request accepted", { exact: false })).toBeVisible();
  await b.getByRole("button", { name: "History", exact: true }).click();
  await expect(b.getByText(title)).toBeVisible();
  await checkChat(a, b, title);
  await b.getByRole("button", { name: "Profile", exact: true }).click();
  await checkPhoto(b);
  await b.getByText("Activate free demo").click();
  await b.getByText("Cancel demo").click();
  await expect(b.getByText("Activate free demo")).toBeVisible();
  console.log("Free demo activation and cancellation passed");
  await b.getByText("Log out").click();
  await expect(b.getByText("Welcome back")).toBeVisible();
  console.log(
    "Browser desktop and mobile registration, publication, refresh, search, acceptance, history and logout passed",
  );
} finally {
  await browser.close();
}
