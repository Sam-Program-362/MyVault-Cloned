"use client";

import { useEffect, useState } from "react";
import { Download, Share, X } from "lucide-react";

interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: "accepted" | "dismissed"; platform: string }>;
}

const DISMISS_KEY = "myvault_pwa_banner_dismissed";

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

    let wasDismissed = false;
    try {
      wasDismissed = window.sessionStorage.getItem(DISMISS_KEY) === "1";
    } catch {
      wasDismissed = false;
    }
    if (wasDismissed) return;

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
      timer = setTimeout(() => setShowIosGuide(true), 0);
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
      window.sessionStorage.setItem(DISMISS_KEY, "1");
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
    <div className="fixed bottom-4 right-4 z-50 max-w-xs">
      <div className="flex items-center gap-2 rounded-2xl border border-white/15 bg-[#202020]/95 px-3.5 py-2.5 text-xs text-[#EAE9E4] shadow-2xl backdrop-blur">
        {deferredPrompt ? (
          <button
            type="button"
            onClick={() => void handleInstall()}
            className="flex items-center gap-2 font-semibold text-[#EAE9E4] hover:text-white"
          >
            <span className="flex h-6 w-6 items-center justify-center rounded-lg bg-[#4F46E5] text-white">
              <Download size={13} />
            </span>
            <span>Install MyVault app</span>
          </button>
        ) : (
          <div className="flex flex-col gap-1">
            <button
              type="button"
              onClick={() => setIosGuideOpen((v) => !v)}
              className="flex items-center gap-2 text-left font-semibold text-[#EAE9E4]"
            >
              <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-lg bg-[#4F46E5] text-white">
                <Share size={13} />
              </span>
              <span>Install full-screen app</span>
            </button>
            {iosGuideOpen && (
              <p className="pl-8 text-[11px] leading-snug text-[#9F9E96]">
                Tap <strong>Share</strong> in Safari, then choose <strong>Add to Home Screen</strong>.
              </p>
            )}
          </div>
        )}
        <button
          type="button"
          onClick={handleDismiss}
          aria-label="Dismiss install prompt"
          className="ml-1 rounded-lg p-1 text-[#9F9E96] hover:bg-white/10 hover:text-white"
        >
          <X size={13} />
        </button>
      </div>
    </div>
  );
}
