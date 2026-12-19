import { initializeApp, getApps, applicationDefault, cert, type ServiceAccount } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import type { Request } from "express";

const DEFAULT_FIRESTORE_DATABASE_ID = "ai-studio-android-aurora-99217c72-d5cd-45d0-9b15-34073b1d8f66";

export function ensureFirebaseAdmin() {
  if (getApps().length === 0) {
    const projectId = process.env.FIREBASE_PROJECT_ID?.trim();
    if (!projectId) {
      throw new Error("FIREBASE_PROJECT_ID must be set to initialize Firebase Admin.");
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

let cachedFirestore: Firestore | null = null;

/**
 * Returns the shared Firebase Admin Firestore instance targeting this project's
 * named database by default (overridable via optional FIRESTORE_DATABASE_ID).
 */
export function getAdminFirestore(): Firestore {
  if (!cachedFirestore) {
    ensureFirebaseAdmin();
    const databaseId = process.env.FIRESTORE_DATABASE_ID?.trim() || DEFAULT_FIRESTORE_DATABASE_ID;
    cachedFirestore = getFirestore(databaseId);
  }
  return cachedFirestore;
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
