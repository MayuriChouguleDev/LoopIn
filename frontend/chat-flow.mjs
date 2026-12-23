import { expect } from "@playwright/test";
export async function checkChat(a, b, title) {
  await a.getByRole("button", { name: "History", exact: true }).click();
  for (const page of [a, b]) {
    const card = page.locator("article").filter({ hasText: title });
    await card.getByText("Private live chat").click();
    await expect(card.getByText("Connected · private live chat")).toBeVisible({
      timeout: 8000,
    });
  }
  await a.getByPlaceholder("Message your neighbour").fill("See you soon");
  await a.getByText("Send", { exact: true }).click();
  await expect(b.getByText("Neighbour · See you soon")).toBeVisible();
  await a.getByText("Confirm help received").click();
  await expect(a.getByText("Help confirmed ✓")).toBeVisible();
  console.log("Private WebSocket chat and completion passed");
}
export async function checkPhoto(p) {
  const png = await p.screenshot({
    clip: { x: 0, y: 0, width: 32, height: 32 },
  });
  await p
    .locator("input[name=image]")
    .setInputFiles({ name: "avatar.png", mimeType: "image/png", buffer: png });
  await p.getByText("Save photo").click();
  await expect(p.getByAltText("Your avatar")).toBeVisible({ timeout: 6000 });
  console.log("Avatar upload passed");
}
