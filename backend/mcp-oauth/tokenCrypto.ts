import crypto from "node:crypto";

const ENVELOPE_PREFIX = "v1";

function loadKey(): Buffer {
  const raw = process.env.TOKEN_ENCRYPTION_KEY?.trim() ?? "";
  if (!raw) {
    throw new Error("TOKEN_ENCRYPTION_KEY is required (32-byte base64 or 64-char hex).");
  }
  const key = /^[0-9a-fA-F]{64}$/.test(raw)
    ? Buffer.from(raw, "hex")
    : Buffer.from(raw, "base64");
  if (key.length !== 32) {
    throw new Error("TOKEN_ENCRYPTION_KEY must decode to exactly 32 bytes for AES-256-GCM.");
  }
  return key;
}

export function encryptSecret(plaintext: string): string {
  const key = loadKey();
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([cipher.update(plaintext, "utf8"), cipher.final()]);
  const tag = cipher.getAuthTag();
  return `${ENVELOPE_PREFIX}:${iv.toString("base64url")}:${tag.toString("base64url")}:${encrypted.toString("base64url")}`;
}

export function decryptSecret(envelope: string): string {
  const parts = envelope.split(":");
  if (parts.length !== 4 || parts[0] !== ENVELOPE_PREFIX) {
    throw new Error("Invalid encrypted token envelope.");
  }
  const key = loadKey();
  const iv = Buffer.from(parts[1], "base64url");
  const tag = Buffer.from(parts[2], "base64url");
  const ciphertext = Buffer.from(parts[3], "base64url");
  if (iv.length !== 12 || tag.length !== 16) {
    throw new Error("Invalid IV or authentication tag length.");
  }
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, iv);
  decipher.setAuthTag(tag);
  return Buffer.concat([decipher.update(ciphertext), decipher.final()]).toString("utf8");
}

function getStateSecret(): Buffer {
  const raw = process.env.MCP_STATE_SECRET?.trim() ?? "";
  if (raw.length < 16) {
    throw new Error("MCP_STATE_SECRET must be configured with at least 16 characters.");
  }
  return Buffer.from(raw, "utf8");
}

export interface SignedOAuthState {
  uid: string;
  provider: string;
  nonce: string;
  exp: number;
}

export function signOAuthState(payload: SignedOAuthState): string {
  const data = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const sig = crypto.createHmac("sha256", getStateSecret()).update(data).digest("base64url");
  return `${data}.${sig}`;
}

export function verifyOAuthState(token: string): SignedOAuthState {
  const parts = token.split(".");
  if (parts.length !== 2) throw new Error("Malformed OAuth state.");
  const [data, sig] = parts;
  const expected = crypto.createHmac("sha256", getStateSecret()).update(data).digest("base64url");
  const a = Buffer.from(sig, "utf8");
  const b = Buffer.from(expected, "utf8");
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
    throw new Error("OAuth state signature verification failed.");
  }
  const parsed = JSON.parse(Buffer.from(data, "base64url").toString("utf8")) as SignedOAuthState;
  if (!parsed.uid || !parsed.provider || !parsed.nonce || typeof parsed.exp !== "number") {
    throw new Error("Invalid OAuth state payload.");
  }
  if (Date.now() > parsed.exp) {
    throw new Error("OAuth state expired.");
  }
  return parsed;
}
