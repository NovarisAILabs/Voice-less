import { initializeApp, getApps, applicationDefault, cert, type ServiceAccount } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import type { Request } from "express";

function ensureFirebaseAdmin() {
  if (getApps().length === 0) {
    const projectId = process.env.FIREBASE_PROJECT_ID?.trim();
    if (!projectId) {
      throw new Error("FIREBASE_PROJECT_ID must be set to verify Android user sign-in tokens.");
    }
    const serviceAccountRaw = process.env.FIREBASE_SERVICE_ACCOUNT_JSON?.trim();
    if (serviceAccountRaw) {
      const parsed = JSON.parse(serviceAccountRaw) as ServiceAccount;
      initializeApp({
        credential: cert(parsed),
        projectId,
      });
    } else {
      initializeApp({
        credential: applicationDefault(),
        projectId,
      });
    }
  }
}

/**
 * Verifies the Firebase Auth ID token sent by the AURORA Android app in
 * `Authorization: Bearer <idToken>` and returns the authenticated user's UID.
 */
export async function verifyFirebaseUserId(req: Request): Promise<string> {
  const header = req.header("authorization") ?? "";
  if (!header.toLowerCase().startsWith("bearer ")) {
    throw new Error("Missing Bearer Firebase ID token.");
  }
  const idToken = header.slice(7).trim();
  if (!idToken) {
    throw new Error("Empty Firebase ID token.");
  }
  ensureFirebaseAdmin();
  const decoded = await getAuth().verifyIdToken(idToken);
  if (!decoded.uid) {
    throw new Error("Invalid Firebase token payload.");
  }
  return decoded.uid;
}
