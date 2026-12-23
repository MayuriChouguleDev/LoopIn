import { expect, it, vi } from "vitest";
import { paise, feed, api } from "./api";
it("keeps budgets in integer paise", () => {
  expect(paise("12.10")).toBe(1210);
  expect(paise("0.05")).toBe(5);
  expect(() => paise("1.005")).toThrow();
});
it("never replaces failed gateway calls with demo data", async () => {
  vi.stubGlobal(
    "fetch",
    vi.fn().mockResolvedValue(new Response("{}", { status: 503 })),
  );
  await expect(feed("")).rejects.toThrow("503");
  vi.unstubAllGlobals();
});

it("accepts bodyless recovery and verification responses", async () => {
  vi.stubGlobal("fetch", vi.fn(async () => new Response(null, { status: 202 })));
  try {
    for (const path of ["auth/verify", "auth/recovery"]) {
      await expect(api(path, {})).resolves.toBeUndefined();
    }
  } finally {
    vi.unstubAllGlobals();
  }
});
