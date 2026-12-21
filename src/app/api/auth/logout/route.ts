import { buildClearSessionCookieHeader } from "@/lib/auth";
import { validateCsrfOrigin } from "@/lib/security";

export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const csrf = validateCsrfOrigin(request);
  if (!csrf.ok) {
    return Response.json({ error: csrf.reason }, { status: 403 });
  }

  return Response.json(
    { ok: true },
    {
      headers: {
        "Set-Cookie": buildClearSessionCookieHeader(),
        "Cache-Control": "no-store",
      },
    },
  );
}
