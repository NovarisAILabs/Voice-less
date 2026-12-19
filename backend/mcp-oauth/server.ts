import express, { type Request, type Response } from "express";
import { verifyFirebaseUserId } from "./firebaseAuth.js";
import { registerMcpOAuthRoutes } from "./routes.js";
import { createFirestoreConnectionStore } from "./firestoreStore.js";

const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "256kb" }));

app.get("/", (_req: Request, res: Response) => {
  res.json({ service: "aurora-mcp-oauth-backend", status: "ok" });
});

app.get("/health", (_req: Request, res: Response) => {
  res.status(200).json({ ok: true });
});

const store = createFirestoreConnectionStore();
registerMcpOAuthRoutes(app, store, verifyFirebaseUserId);

const port = Number(process.env.PORT) || 10000;
const host = "0.0.0.0";

const server = app.listen(port, host, () => {
  console.log(`AURORA MCP OAuth backend listening on http://${host}:${port}`);
});

function shutdown(signal: string) {
  console.log(`Received ${signal}, shutting down gracefully...`);
  server.close(() => {
    process.exit(0);
  });
}

process.on("SIGTERM", () => shutdown("SIGTERM"));
process.on("SIGINT", () => shutdown("SIGINT"));
