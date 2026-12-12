import { createServer } from "node:http";
import { analyze, AnalysisError } from "./analysis.mjs";

async function readInput(req) {
  if (req.headers["content-type"]?.split(";")[0] !== "application/json") {
    throw new AnalysisError(415, "expected_json");
  }
  const chunks = [];
  let bytes = 0;
  for await (const chunk of req) {
    bytes += chunk.length;
    if (bytes > 4096) throw new AnalysisError(413, "too_large");
    chunks.push(chunk);
  }
  try {
    return JSON.parse(Buffer.concat(chunks).toString("utf8"));
  } catch {
    throw new AnalysisError(400, "invalid_json");
  }
}

export function createAnalysisServer(handler = analyze) {
  let requests = [];
  return createServer(async (req, res) => {
    res.setHeader("Content-Type", "application/json");
    res.setHeader("Cache-Control", "no-store");
    try {
      if (req.headers.origin || !/^(localhost|127\.0\.0\.1)(:\d+)?$/.test(req.headers.host)) {
        throw new AnalysisError(403, "forbidden");
      }
      if (req.method !== "POST" || req.url !== "/analyze") {
        throw new AnalysisError(404, "not_found");
      }
      const input = await readInput(req);
      const now = Date.now();
      requests = requests.filter(time => time > now - 60000);
      if (requests.length >= 10) throw new AnalysisError(429, "rate_limited");
      requests.push(now);

      const disconnect = new AbortController();
      res.on("close", () => disconnect.abort());
      const signal = AbortSignal.any([disconnect.signal, AbortSignal.timeout(30000)]);
      res.end(JSON.stringify(await handler(input, signal)));
    } catch (error) {
      res.statusCode = error instanceof AnalysisError ? error.status : 500;
      res.end(JSON.stringify({ error: error instanceof AnalysisError ? error.message : "server_error" }));
    }
  });
}

if (import.meta.main) {
  createAnalysisServer().listen(8787, "127.0.0.1", () => {
    console.log("CalMe listening on http://127.0.0.1:8787");
    if (!process.env.OPENAI_API_KEY && !process.env.ANTHROPIC_API_KEY) {
      console.warn("Set OPENAI_API_KEY or ANTHROPIC_API_KEY to enable analysis.");
    }
  });
}
