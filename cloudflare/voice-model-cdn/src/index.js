const MODEL_ID = "kokoro-en-v0_19";
const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
  "Access-Control-Allow-Headers": "Range, If-Range, If-None-Match",
  "Access-Control-Expose-Headers": "Accept-Ranges, Content-Length, Content-Range, ETag",
  "Cache-Control": "public, max-age=3600"
};

function response(body, status = 200, headers = {}) {
  return new Response(body, { status, headers: { ...CORS, ...headers } });
}

async function loadModel(env) {
  return env.DB.prepare(
    "SELECT * FROM voice_models WHERE model_id = ? AND enabled = 1 LIMIT 1"
  ).bind(MODEL_ID).first();
}

function parseRange(value, size) {
  if (!value) return null;
  const match = /^bytes=(\d*)-(\d*)$/.exec(value.trim());
  if (!match) return false;
  let start, end;
  if (!match[1]) {
    const suffix = Number(match[2]);
    if (!Number.isSafeInteger(suffix) || suffix <= 0) return false;
    start = Math.max(0, size - suffix);
    end = size - 1;
  } else {
    start = Number(match[1]);
    end = match[2] ? Number(match[2]) : size - 1;
  }
  if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end) ||
      start < 0 || end < start || start >= size) return false;
  return { offset: start, length: Math.min(end, size - 1) - start + 1 };
}

async function serveObject(request, env, objectKey, expectedSize, sha256) {
  if (!objectKey || !sha256 || !Number.isSafeInteger(Number(expectedSize)) || Number(expectedSize) <= 0) {
    return response("Model asset metadata is not configured.", 503);
  }
  const size = Number(expectedSize);
  const etag = `"${sha256}"`;
  if (request.headers.get("If-None-Match") === etag) {
    return response(null, 304, { ETag: etag });
  }
  const range = parseRange(request.headers.get("Range"), size);
  if (range === false) {
    return response(null, 416, { "Content-Range": `bytes */${size}`, "Accept-Ranges": "bytes" });
  }
  const object = await env.VOICE_MODELS.get(
    objectKey,
    range ? { range: { offset: range.offset, length: range.length } } : undefined
  );
  if (!object) return response("Model asset not found in R2.", 404);
  const headers = {
    "Content-Type": "application/octet-stream",
    "Accept-Ranges": "bytes",
    "ETag": etag,
    "Content-Disposition": `attachment; filename="${objectKey.split("/").pop()}"`,
    "Content-Length": String(range ? range.length : size)
  };
  if (range) {
    headers["Content-Range"] = `bytes ${range.offset}-${range.offset + range.length - 1}/${size}`;
    return response(request.method === "HEAD" ? null : object.body, 206, headers);
  }
  return response(request.method === "HEAD" ? null : object.body, 200, headers);
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return response(null, 204);
    if (request.method !== "GET" && request.method !== "HEAD") {
      return response("Method not allowed.", 405, { Allow: "GET, HEAD, OPTIONS" });
    }
    const url = new URL(request.url);
    if (url.pathname === `/v1/voice/${MODEL_ID}/manifest`) {
      const model = await loadModel(env);
      if (!model) return response("Voice model manifest not found.", 404);
      const origin = url.origin;
      const configured = model.archive_bytes > 0 && model.lexicon_bytes > 0 &&
        /^[a-f0-9]{64}$/i.test(model.archive_sha256 || "") &&
        /^[a-f0-9]{64}$/i.test(model.lexicon_sha256 || "");
      if (!configured) return response("Voice model metadata is awaiting asset upload and checksum registration.", 503);
      return response(JSON.stringify({
        id: MODEL_ID,
        version: model.version,
        archive: {
          url: `${origin}/v1/voice/${MODEL_ID}/archive`,
          bytes: Number(model.archive_bytes),
          sha256: model.archive_sha256.toLowerCase()
        },
        lexicon: {
          url: `${origin}/v1/voice/${MODEL_ID}/lexicon`,
          bytes: Number(model.lexicon_bytes),
          sha256: model.lexicon_sha256.toLowerCase()
        }
      }), 200, { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "public, max-age=300" });
    }
    if (url.pathname === `/v1/voice/${MODEL_ID}/archive` || url.pathname === `/v1/voice/${MODEL_ID}/lexicon`) {
      const model = await loadModel(env);
      if (!model) return response("Voice model not found.", 404);
      const archive = url.pathname.endsWith("/archive");
      return serveObject(
        request, env,
        archive ? model.archive_key : model.lexicon_key,
        archive ? model.archive_bytes : model.lexicon_bytes,
        archive ? model.archive_sha256 : model.lexicon_sha256
      );
    }
    return response("Not found.", 404);
  }
};
