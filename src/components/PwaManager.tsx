"use client";

import { useEffect, useState } from "react";
import { Download, Share, X } from "lucide-react";

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed"; platform: string }>;
}

const DISMISS_UNTIL_KEY = "myvault_pwa_dismiss_until";
const COOLDOWN_MS = 14 * 24 * 60 * 60 * 1000; // 14 days

function isStandaloneDisplay(): boolean {
  if (typeof window === "undefined") return false;
  return (
    window.matchMedia?.("(display-mode: standalone)").matches ||
    window.matchMedia?.("(display-mode: fullscreen)").matches ||
    (window.navigator as Navigator & { standalone?: boolean }).standalone === true
  );
}

function isIosSafariBrowser(): boolean {
  if (typeof window === "undefined") return false;
  const ua = window.navigator.userAgent;
  const isIos = /iPad|iPhone|iPod/.test(ua) || (ua.includes("Mac") && "ontouchend" in document);
  const isSafari = /Safari/.test(ua) && !/CriOS|FxiOS|EdgiOS|OPiOS/.test(ua);
  return isIos && isSafari;
}

export default function PwaManager() {
  const [deferredPrompt, setDeferredPrompt] = useState<BeforeInstallPromptEvent | null>(null);
  const [showIosGuide, setShowIosGuide] = useState(false);
  const [iosGuideOpen, setIosGuideOpen] = useState(false);
  const [dismissed, setDismissed] = useState(false);

  useEffect(() => {
    if (typeof window === "undefined") return;

    // Register service worker for Android / Desktop PWA installability and offline shell.
    if ("serviceWorker" in navigator && window.isSecureContext) {
      navigator.serviceWorker.register("/sw.js", { scope: "/" }).catch(() => {
        // Ignore registration errors in restricted or private contexts.
      });
    }

    if (isStandaloneDisplay()) return;

    try {
      const until = Number(window.localStorage.getItem(DISMISS_UNTIL_KEY) || "0");
      if (Number.isFinite(until) && until > Date.now()) return;
    } catch {
      // Ignore storage access errors.
    }

    const onBeforeInstallPrompt = (event: Event) => {
      event.preventDefault();
      setDeferredPrompt(event as BeforeInstallPromptEvent);
    };

    const onAppInstalled = () => {
      setDeferredPrompt(null);
      setShowIosGuide(false);
    };

    window.addEventListener("beforeinstallprompt", onBeforeInstallPrompt);
    window.addEventListener("appinstalled", onAppInstalled);

    let timer: ReturnType<typeof setTimeout> | null = null;
    if (isIosSafariBrowser()) {
      // Gentle delay so the Splash screen feels calm and unobstructed on first load.
      timer = setTimeout(() => setShowIosGuide(true), 4000);
    }

    return () => {
      window.removeEventListener("beforeinstallprompt", onBeforeInstallPrompt);
      window.removeEventListener("appinstalled", onAppInstalled);
      if (timer) clearTimeout(timer);
    };
  }, []);

  if (dismissed || (!deferredPrompt && !showIosGuide)) return null;

  const handleDismiss = () => {
    setDismissed(true);
    setIosGuideOpen(false);
    try {
      window.localStorage.setItem(DISMISS_UNTIL_KEY, String(Date.now() + COOLDOWN_MS));
    } catch {
      // Ignore storage errors.
    }
  };

  const handleInstall = async () => {
    if (!deferredPrompt) return;
    await deferredPrompt.prompt();
    const choice = await deferredPrompt.userChoice;
    if (choice.outcome === "accepted") {
      setDeferredPrompt(null);
    }
  };

  return (
    <div
      className="fixed inset-x-3 z-50 sm:inset-x-auto sm:right-4 sm:max-w-xs"
      style={{ bottom: "max(1rem, env(safe-area-inset-bottom))" }}
    >
      <div className="flex items-center justify-between gap-2 rounded-2xl border border-black/10 bg-[#FFFFFF]/95 px-3.5 py-2 text-xs text-[#292825] shadow-2xl backdrop-blur dark:border-white/15 dark:bg-[#202020]/95 dark:text-[#EAE9E4]">
        {deferredPrompt ? (
          <button
            type="button"
            onClick={() => void handleInstall()}
            className="flex min-w-0 flex-1 items-center gap-2.5 py-1 text-left font-semibold"
          >
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img
              src="/icons/icon-192.png"
              alt=""
              width={26}
              height={26}
              className="h-6 w-6 shrink-0 rounded-md"
            />
            <span className="truncate">Install MyVault app</span>
            <Download size={14} className="ml-auto shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" />
          </button>
        ) : (
          <div className="flex min-w-0 flex-1 flex-col gap-1 py-1">
            <button
              type="button"
              onClick={() => setIosGuideOpen((v) => !v)}
              className="flex items-center gap-2.5 text-left font-semibold"
            >
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src="/icons/icon-192.png"
                alt=""
                width={26}
                height={26}
                className="h-6 w-6 shrink-0 rounded-md"
              />
              <span className="truncate">Install full-screen app</span>
              <Share size={13} className="ml-auto shrink-0 text-[#4F46E5] dark:text-[#A5B4FC]" />
            </button>
            {iosGuideOpen && (
              <p className="pl-8 text-[11px] leading-snug text-[#64635E] dark:text-[#9F9E96]">
                Tap <strong>Share</strong> in Safari, then choose <strong>Add to Home Screen</strong>.
              </p>
            )}
          </div>
        )}
        <button
          type="button"
          onClick={handleDismiss}
          aria-label="Dismiss install prompt"
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl text-[#64635E] transition hover:bg-black/5 hover:text-[#292825] dark:text-[#9F9E96] dark:hover:bg-white/10 dark:hover:text-white"
        >
          <X size={15} />
        </button>
      </div>
    </div>
  );
}
