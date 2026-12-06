// Screenshot docs/design.html as one tall PNG through Brave's devtools protocol.
// Brave's --screenshot flag cuts the page off (it only takes the window), so this sets the width and clips the whole height.
// Usage: node bench/mockup.mjs [html] [png] [width]
import { spawn } from "node:child_process";
import { mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { pathToFileURL } from "node:url";

const BRAVE = "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser";
const [html = "docs/design.html", png = "testdata/out/mockup.png", width = "1400"] = process.argv.slice(2);
const profile = mkdtempSync(join(tmpdir(), "mockup-"));

const brave = spawn(BRAVE, ["--headless", "--disable-gpu", "--hide-scrollbars", "--no-first-run",
  `--window-size=${width},1000`, "--remote-debugging-port=0", `--user-data-dir=${profile}`, "about:blank"],
  { stdio: ["ignore", "pipe", "pipe"] });

const port = await new Promise((resolve, reject) => {
  let log = "";
  const timer = setTimeout(() => reject(new Error("Brave gave no devtools port")), 15000);
  brave.stderr.on("data", (data) => {
    log += data;
    const found = log.match(/DevTools listening on ws:\/\/[^:]+:(\d+)\//);
    if (found) { clearTimeout(timer); resolve(Number(found[1])); }
  });
});

try {
  const targets = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  const ws = new WebSocket(targets.find((t) => t.type === "page").webSocketDebuggerUrl);
  await new Promise((resolve) => ws.addEventListener("open", resolve, { once: true }));

  let nextId = 0;
  const waiting = new Map();
  let loaded = false;
  const pageErrors = [];
  ws.addEventListener("message", (event) => {
    const msg = JSON.parse(event.data);
    if (msg.id && waiting.has(msg.id)) { waiting.get(msg.id)(msg); waiting.delete(msg.id); }
    if (msg.method === "Page.loadEventFired") loaded = true;
    if (msg.method === "Runtime.exceptionThrown") {
      const d = msg.params.exceptionDetails;
      pageErrors.push(d.exception?.description ?? d.text);
    }
    if (msg.method === "Runtime.consoleAPICalled" && msg.params.type === "error") {
      pageErrors.push(msg.params.args.map((a) => a.value ?? a.description).join(" "));
    }
  });
  const send = (method, params = {}) => new Promise((resolve) => {
    const id = ++nextId;
    waiting.set(id, resolve);
    ws.send(JSON.stringify({ id, method, params }));
  });

  await send("Page.enable");
  await send("Runtime.enable");
  await send("Page.navigate", { url: pathToFileURL(html).href });
  for (let i = 0; i < 100 && !loaded; i++) await new Promise((r) => setTimeout(r, 100));
  // Onest comes from Google Fonts; shooting before it is ready gives the fallback font.
  await send("Runtime.evaluate", { expression: "document.fonts.ready", awaitPromise: true });
  // document.fonts.check() says yes for any unknown family, so ask for a loaded Onest face instead.
  const onest = await send("Runtime.evaluate", { returnByValue: true, expression:
    "[...document.fonts].some(f => f.family.replace(/[\"']/g, '') === 'Onest' && f.status === 'loaded')" });
  const { result: { cssContentSize: page } } = await send("Page.getLayoutMetrics");
  const shot = await send("Page.captureScreenshot", {
    format: "png",
    captureBeyondViewport: true,
    clip: { x: 0, y: 0, width: page.width, height: page.height, scale: 1 },
  });
  writeFileSync(png, Buffer.from(shot.result.data, "base64"));
  ws.close();
  const height = Math.ceil(page.height);
  console.log(`${png} ${Math.ceil(page.width)}x${height}`);
  if (!onest.result.result.value) pageErrors.push("Onest missing, the page used the fallback font");
  if (pageErrors.length) {
    console.error(`Page errors:\n  ${pageErrors.join("\n  ")}`);
    process.exitCode = 1;
  }
  // Crops to check one screen: sips -c 1400 1400 --cropOffset <y> 0 <png> --out slice.png
} finally {
  brave.kill();
  try { rmSync(profile, { recursive: true, force: true }); } catch {}
}
