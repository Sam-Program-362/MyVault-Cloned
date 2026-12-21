import { buildSessionCookieHeader, createSessionToken, isVaultLockEnabled, verifyPasscode } from "@/lib/auth";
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

  let body: { passcode?: unknown };
  try {
    body = (await request.json()) as { passcode?: unknown };
  } catch {
    return Response.json({ error: "Invalid request body" }, { status: 400 });
  }

  const passcode = typeof body.passcode === "string" ? body.passcode : "";
  if (!verifyPasscode(passcode)) {
    return Response.json({ error: "Incorrect passcode" }, { status: 401 });
  }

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
