import { isRequestAuthenticated, isVaultLockEnabled } from "@/lib/auth";

export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const lockEnabled = isVaultLockEnabled();
  const authenticated = lockEnabled ? isRequestAuthenticated(request) : true;
  return Response.json(
    { lockEnabled, authenticated },
    { headers: { "Cache-Control": "no-store" } },
  );
}
