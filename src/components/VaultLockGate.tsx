"use client";

import { useCallback, useEffect, useState, type FormEvent, type ReactNode } from "react";
import { AlertTriangle, Loader2, Lock, RefreshCw, Sparkles } from "lucide-react";

interface Props {
  children: ReactNode;
}

export default function VaultLockGate({ children }: Props) {
  const [status, setStatus] = useState<"loading" | "locked" | "unlocked" | "error">("loading");
  const [passcode, setPasscode] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const checkStatus = useCallback(async () => {
    setStatus("loading");
    try {
      const res = await fetch("/api/auth/status", { cache: "no-store" });
      if (!res.ok) {
        setStatus("error");
        return;
      }
      const data = (await res.json()) as { lockEnabled: boolean; authenticated: boolean };
      setStatus(data.lockEnabled && !data.authenticated ? "locked" : "unlocked");
    } catch {
      setStatus("error");
    }
  }, []);

  useEffect(() => {
    let active = true;
    fetch("/api/auth/status", { cache: "no-store" })
      .then(async (res) => {
        if (!res.ok) throw new Error("Auth status check failed");
        return (await res.json()) as { lockEnabled: boolean; authenticated: boolean };
      })
      .then((data) => {
        if (!active) return;
        setStatus(data.lockEnabled && !data.authenticated ? "locked" : "unlocked");
      })
      .catch(() => {
        if (active) setStatus("error");
      });
    return () => {
      active = false;
    };
  }, []);

  const handleUnlock = async (event: FormEvent) => {
    event.preventDefault();
    if (!passcode.trim() || submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      const res = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ passcode }),
      });
      if (!res.ok) {
        const body = (await res.json().catch(() => ({}))) as { error?: string };
        setError(body.error || "Incorrect passcode");
        return;
      }
      setPasscode("");
      setStatus("unlocked");
    } catch {
      setError("Could not reach server. Try again.");
    } finally {
      setSubmitting(false);
    }
  };

  if (status === "loading") {
    return (
      <div className="default-wallpaper-splash flex min-h-screen items-center justify-center text-[#EAE9E4]">
        <Loader2 className="animate-spin text-[#A5B4FC]" size={26} aria-label="Loading vault" />
      </div>
    );
  }

  if (status === "error") {
    return (
      <main className="default-wallpaper-splash flex min-h-screen items-center justify-center px-4 text-[#EAE9E4]">
        <div className="w-full max-w-sm rounded-2xl border border-[#373734] bg-[#202020]/95 p-7 shadow-2xl backdrop-blur">
          <div className="mb-3 flex items-center gap-2 text-[#FCA5A5]">
            <AlertTriangle size={18} />
            <span className="text-xs font-semibold uppercase tracking-[0.16em]">Connection error</span>
          </div>
          <h1 className="text-xl font-bold text-[#EAE9E4]">Unable to verify vault status</h1>
          <p className="mt-2 text-sm text-[#9F9E96]">
            Could not reach the server to verify your session. Check your connection and try again.
          </p>
          <button
            type="button"
            onClick={() => void checkStatus()}
            className="mt-5 flex w-full items-center justify-center gap-2 rounded-xl bg-[#4F46E5] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-[#4338CA]"
          >
            <RefreshCw size={15} />
            Retry
          </button>
        </div>
      </main>
    );
  }

  if (status === "unlocked") return <>{children}</>;

  return (
    <main className="default-wallpaper-splash flex min-h-screen items-center justify-center px-4 text-[#EAE9E4]">
      <div className="w-full max-w-sm rounded-2xl border border-[#373734] bg-[#202020]/95 p-7 shadow-2xl backdrop-blur">
        <div className="mb-4 flex items-center gap-2 text-[11px] font-semibold tracking-[0.16em] text-[#A5B4FC] uppercase">
          <Sparkles size={13} />
          <span>Your organized vault</span>
        </div>
        <h1 className="flex items-center gap-2.5 text-2xl font-bold tracking-tight text-[#EAE9E4]">
          <Lock size={20} className="text-[#A5B4FC]" />
          Unlock MyVault
        </h1>
        <p className="mt-2 text-sm text-[#9F9E96]">
          Enter your vault passcode to access your spaces and entries.
        </p>

        <form onSubmit={(e) => void handleUnlock(e)} className="mt-6 space-y-4">
          <div>
            <label htmlFor="vault-passcode" className="sr-only">
              Vault passcode
            </label>
            <input
              id="vault-passcode"
              type="password"
              autoFocus
              autoComplete="current-password"
              value={passcode}
              onChange={(e) => setPasscode(e.target.value)}
              placeholder="Passcode"
              className="w-full rounded-xl border border-[#373734] bg-[#191918] px-3.5 py-2.5 text-sm text-[#EAE9E4] placeholder:text-[#74736D] focus:border-[#4F46E5] focus:outline-none focus:ring-2 focus:ring-[#4F46E5]/40"
            />
          </div>
          {error && (
            <p className="text-xs font-medium text-[#FCA5A5]" role="alert">
              {error}
            </p>
          )}
          <button
            type="submit"
            disabled={submitting || !passcode.trim()}
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#4F46E5] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-[#4338CA] disabled:cursor-not-allowed disabled:opacity-60"
          >
            {submitting && <Loader2 size={15} className="animate-spin" />}
            Unlock vault
          </button>
        </form>
      </div>
    </main>
  );
}
