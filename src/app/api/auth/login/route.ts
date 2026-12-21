import {
  buildSessionCookieHeader,
  checkLoginRateLimit,
  clearLoginFailures,
  createSessionToken,
  getClientIp,
  isVaultLockEnabled,
  recordLoginFailure,
  verifyPasscodeAsync,
} from "@/lib/auth";
import { validateCsrfOrigin } from "@/lib/security";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const csrf = validateCsrfOrigin(request);
  if (!csrf.ok) {
    return Response.json({ error: csrf.reason }, { status: 403 });
  }

  if (!isVaultLockEnabled()) {
    return Response.json({ ok: true, lockEnabled: false });
  }

  const clientIp = getClientIp(request);
  const rate = checkLoginRateLimit(clientIp);
  if (!rate.allowed) {
    return Response.json(
      { error: "Too many unlock attempts. Please wait and try again." },
      {
        status: 429,
        headers: {
          "Retry-After": String(rate.retryAfterSeconds),
          "Cache-Control": "no-store",
        },
      },
    );
  }

  let body: { passcode?: unknown };
  try {
    body = (await request.json()) as { passcode?: unknown };
  } catch {
    return Response.json({ error: "Invalid request body" }, { status: 400 });
  }

  const passcode = typeof body.passcode === "string" ? body.passcode : "";
  const valid = await verifyPasscodeAsync(passcode);
  if (!valid) {
    recordLoginFailure(clientIp);
    return Response.json(
      { error: "Incorrect passcode" },
      {
        status: 401,
        headers: { "Cache-Control": "no-store" },
      },
    );
  }

  clearLoginFailures(clientIp);
  const token = createSessionToken();
  return Response.json(
    { ok: true, lockEnabled: true },
    {
      headers: {
        "Set-Cookie": buildSessionCookieHeader(token),
        "Cache-Control": "no-store",
      },
    },
  );
}
