import assert from "node:assert/strict";
import { once } from "node:events";
import test from "node:test";
import { analyze } from "./analysis.mjs";
import { createAnalysisServer } from "./server.mjs";

const env = { OPENAI_API_KEY: "test-openai", ANTHROPIC_API_KEY: "test-claude" };
const meal = "ข้าวมันไก่ 1 จาน";
const estimate = { calories: 540, protein: 27, portion: "1 จาน" };
const text = JSON.stringify({ recognized: true, ...estimate });
const openai = { provider: "openai", meal };
const claude = { provider: "claude", meal };
const signal = new AbortController().signal;
const message = text => ({
  status: "completed",
  output: [{ type: "reasoning" }, { type: "message", content: [{ type: "output_text", text }] }],
});

test("OpenAI Responses request uses only the meal and parses message after reasoning", async () => {
  let request;
  const result = await analyze({ ...openai, weight: 60 }, signal, env, async (url, options) => {
    request = { url, ...options, body: JSON.parse(options.body) };
    return Response.json(message(text));
  });
  assert.equal(request.url, "https://api.openai.com/v1/responses");
  assert.equal(request.headers.Authorization, "Bearer test-openai");
  assert.equal(request.body.input, meal);
  assert.equal(request.body.store, false);
  assert.equal(request.body.text.format.strict, true);
  assert.equal(request.body.weight, undefined);
  assert.deepEqual(result, estimate);
});

test("Claude Messages sends the schema and reads the text block", async () => {
  let request;
  const result = await analyze(claude, signal, env, async (url, options) => {
    request = { url, ...options, body: JSON.parse(options.body) };
    return Response.json({ stop_reason: "end_turn", content: [{ type: "text", text }] });
  });
  assert.equal(request.url, "https://api.anthropic.com/v1/messages");
  assert.equal(request.headers["x-api-key"], "test-claude");
  assert.deepEqual(request.body.messages, [{ role: "user", content: meal }]);
  assert.equal(request.body.output_config.format.type, "json_schema");
  assert.deepEqual(result, estimate);
});

test("rejects invalid input and missing credentials before making a request", async () => {
  for (const input of [null, {}, { ...openai, meal: " " }, { ...claude, meal: "a".repeat(301) },
    { provider: "other", meal }]) {
    await assert.rejects(analyze(input, signal, {}, assert.fail), { status: 400 });
  }
  for (const input of [openai, claude]) {
    await assert.rejects(analyze(input, signal, {}, assert.fail), { status: 503 });
  }
});

test("incomplete, refused, nonsensical and unrecognized estimates stay out of the log", async () => {
  for (const response of [{ ...message(text), status: "incomplete" },
    { status: "completed", output: [{ type: "message", content: [{ type: "refusal" }] }] },
    message("not-json"), message(text.replace("540", "-1")), message(text.replace("27", "2.7")),
    message(text.replace("1 จาน", ""))]) {
    await assert.rejects(analyze(openai, signal, env, async () => Response.json(response)), { status: 502 });
  }
  await assert.rejects(analyze(claude, signal, env, async () =>
    Response.json({ stop_reason: "max_tokens", content: [{ type: "text", text }] })), { status: 502 });
  await assert.rejects(analyze(openai, signal, env, async () =>
    Response.json(message(text.replace("true", "false")))), { status: 422 });
});

test("rate limits and provider failures are sanitized", async () => {
  for (const [status, expected] of [[429, 429], [401, 502], [500, 502]]) {
    await assert.rejects(analyze(claude, signal, env, async () =>
      new Response("sensitive provider error", { status })),
    error => error.status === expected && !error.message.includes("sensitive"));
  }
});

test("HTTP endpoint accepts UTF-8 JSON, rejects browser origins and limits requests", async t => {
  const server = createAnalysisServer((input, signal) =>
    analyze(input, signal, env, async () => Response.json(message(text))));
  server.listen(0, "127.0.0.1");
  t.after(() => server.close());
  await once(server, "listening");
  const post = (body, headers = {}) => fetch(`http://127.0.0.1:${server.address().port}/analyze`, {
    method: "POST", headers: { "Content-Type": "application/json", ...headers }, body,
  });
  const body = JSON.stringify(openai);
  assert.equal((await post(body, { Origin: "https://example.org" })).status, 403);
  assert.equal((await post("bad json")).status, 400);
  assert.equal((await post("a".repeat(4100))).status, 413);
  assert.deepEqual(await (await post(body)).json(), estimate);
  for (let i = 1; i < 10; i++) assert.equal((await post(body)).status, 200);
  assert.equal((await post(body)).status, 429);
});
