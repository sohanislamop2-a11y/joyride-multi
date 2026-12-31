#!/usr/bin/env node
// Bangla Voice Agent — Bro Backend contract test (Base44 / Lovable, ek-i contract)
//
// Contract:
//   POST { task, screenText, history, model }
//   Header: Authorization: Bearer <DEVICE_TOKEN>
//   Response 200: { text, provider, usage }
//   Token na thakle / vul hole: 401. Boro input: 413 ba 400 (200 na).
//
// Usage:
//   BRO_DEVICE_TOKEN=<token> node backend/test-contract.mjs <endpoint-url>
//   node backend/test-contract.mjs https://.../functions/broAi
//
// Token code-e nai, shudhu env theke ashe, kokhono print hoy na.
// BRO_DEVICE_TOKEN na thakle valid-token test SKIP hobe, 401 test cholbe.
// Exit code: 0 = sob PASS/SKIP, 1 = kono FAIL, 2 = usage error.

const url = process.argv[2];
const token = process.env.BRO_DEVICE_TOKEN || "";

if (!url || !/^https?:\/\//.test(url)) {
  console.error("Usage: BRO_DEVICE_TOKEN=<token> node backend/test-contract.mjs <endpoint-url>");
  console.error("Example: BRO_DEVICE_TOKEN=xxxx node backend/test-contract.mjs https://your0ai1is2here.base44.app/functions/broAi");
  console.error("Token env theke ashe (BRO_DEVICE_TOKEN), code-e token lekha jabe na.");
  process.exit(2);
}
if (url.startsWith("http://")) {
  console.warn("WARN: http:// endpoint — DEVICE_TOKEN plain text-e jabe. Production-e https:// lagbei.");
}

const TIMEOUT_MS = 20000;
let pass = 0, fail = 0, skip = 0;

function report(status, name, detail = "") {
  if (status === "PASS") pass++;
  else if (status === "FAIL") fail++;
  else skip++;
  console.log(`${status}  ${name}${detail ? " — " + detail : ""}`);
}

async function post(body, authToken /* undefined = header nai */, rawBody = null) {
  const headers = { "Content-Type": "application/json" };
  if (authToken !== undefined) headers["Authorization"] = `Bearer ${authToken}`;
  const res = await fetch(url, {
    method: "POST",
    headers,
    body: rawBody ?? JSON.stringify(body),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  const text = await res.text();
  let json = null;
  try { json = JSON.parse(text); } catch { /* non-JSON body */ }
  return { status: res.status, text, json };
}

// Error/response body-te Gemini key pattern leak hocche kina (AIza...).
function leaksKey(bodyText) {
  return /AIza[0-9A-Za-z_-]{20,}/.test(bodyText || "");
}

const smallBody = {
  task: "test: bolo 'ok'",
  screenText: "Home screen",
  history: [],
  model: "fast",
};

async function main() {
  console.log(`Endpoint: ${url}`);
  console.log(`Token env: ${token ? "ache (print hobe na)" : "NAI — valid-token test SKIP hobe"}\n`);

  // 1) Token chara -> 401
  try {
    const r = await post(smallBody, undefined);
    if (r.status === 401) report("PASS", "token chara 401");
    else report("FAIL", "token chara 401", `pawa gelo ${r.status}`);
    if (leaksKey(r.text)) report("FAIL", "401 body-te key leak", "AIza pattern pawa geche!");
  } catch (e) {
    report("FAIL", "token chara 401", `request fail: ${e.message}`);
  }

  // 2) Vul token -> 401
  try {
    const r = await post(smallBody, "vul-token-test-0000");
    if (r.status === 401) report("PASS", "vul token-e 401");
    else report("FAIL", "vul token-e 401", `pawa gelo ${r.status}`);
    if (leaksKey(r.text)) report("FAIL", "401 body-te key leak", "AIza pattern pawa geche!");
  } catch (e) {
    report("FAIL", "vul token-e 401", `request fail: ${e.message}`);
  }

  // 3) Thik token -> 200 + response shape {text, provider, usage}
  if (!token) {
    report("SKIP", "thik token-e response shape", "BRO_DEVICE_TOKEN env nai");
  } else {
    try {
      const r = await post(smallBody, token);
      if (r.status !== 200) {
        report("FAIL", "thik token-e 200", `pawa gelo ${r.status}: ${r.text.slice(0, 200)}`);
      } else if (!r.json || typeof r.json !== "object") {
        report("FAIL", "response JSON", `body: ${r.text.slice(0, 200)}`);
      } else {
        const hasText = typeof r.json.text === "string" && r.json.text.length > 0;
        const hasAction = r.json.action !== undefined;
        const hasProvider = typeof r.json.provider === "string" && r.json.provider.length > 0;
        const hasUsage = r.json.usage !== undefined &&
          (typeof r.json.usage === "object" || typeof r.json.usage === "number");
        if (hasText && hasProvider && hasUsage) {
          report("PASS", "response shape {text, provider, usage}",
            `provider=${r.json.provider}`);
        } else if (!hasText && hasAction && hasProvider && hasUsage) {
          // BACKEND-2AI-PLAN.md-te response-e `action` ache, contract-e `text`.
          // Konta final, Boss/backend agent thik korbe — ekhane FAIL dhora holo.
          report("FAIL", "response shape {text, provider, usage}",
            "`text` nai, `action` ache — plan vs contract mismatch, ekta final koro");
        } else {
          report("FAIL", "response shape {text, provider, usage}",
            `keys: ${Object.keys(r.json).join(",") || "(khali)"}`);
        }
        if (leaksKey(r.text)) report("FAIL", "200 body-te key leak", "AIza pattern pawa geche!");
      }
    } catch (e) {
      report("FAIL", "thik token-e response shape", `request fail: ${e.message}`);
    }
  }

  // 4) Boro input cap -> 413/400, kokhonoi 200 na (quota bachano)
  //    ~200KB screenText. Valid token lagbe, na hole 401 age ashte pare.
  if (!token) {
    report("SKIP", "boro input cap", "BRO_DEVICE_TOKEN env nai, cap test-e valid token lage");
  } else {
    try {
      const big = { ...smallBody, screenText: "x".repeat(200_000) };
      const r = await post(big, token);
      if (r.status === 413 || r.status === 400) {
        report("PASS", "boro input cap", `${r.status} asche, 200 ashe nai`);
      } else {
        report("FAIL", "boro input cap",
          `200KB input-e ${r.status} — server-e size cap nai ba onek boro`);
      }
    } catch (e) {
      report("FAIL", "boro input cap", `request fail: ${e.message}`);
    }
  }

  // 5) Bonus: vanga JSON -> 400/401, 500 na (500 mane error handling durbol,
  //    stack trace leak-er risk)
  try {
    const r = await post(null, token || "vul-token-test-0000", "{vanga json");
    if (r.status === 400 || r.status === 401) report("PASS", "vanga JSON-e 400/401", `${r.status}`);
    else report("FAIL", "vanga JSON-e 400/401", `pawa gelo ${r.status}`);
    if (leaksKey(r.text)) report("FAIL", "error body-te key leak", "AIza pattern pawa geche!");
  } catch (e) {
    report("FAIL", "vanga JSON-e 400/401", `request fail: ${e.message}`);
  }

  console.log(`\nResult: ${pass} PASS, ${fail} FAIL, ${skip} SKIP`);
  process.exit(fail > 0 ? 1 : 0);
}

main();
