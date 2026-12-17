import { useEffect, useState } from "react";
export function usePwa() {
  const [online, set] = useState(navigator.onLine);
  const [installError, blocked] = useState(false);
  const [prompt, offer] = useState(null);
  const [installed, standalone] = useState(
    () =>
      navigator.standalone === true ||
      matchMedia("(display-mode: standalone)").matches,
  );
  const [update, ready] = useState(null);
  useEffect(() => {
    const install = (e) => {
      e.preventDefault();
      offer(e);
    };
    const complete = () => {
      offer(null);
      standalone(true);
    };
    window.addEventListener("beforeinstallprompt", install);
    window.addEventListener("appinstalled", complete);
    const change = () => set(navigator.onLine);
    if (import.meta.env.PROD)
      fetch("/finora.svg?online", { method: "HEAD", cache: "no-store" }).catch(
        () => set(false),
      );
    window.addEventListener("offline", change);
    window.addEventListener("online", change);
    if (
      import.meta.env.PROD &&
      (!navigator.serviceWorker || !window.isSecureContext)
    )
      blocked(true);
    if (import.meta.env.PROD && navigator.serviceWorker)
      navigator.serviceWorker
        .register("/sw.js")
        .then((r) => {
          if (r.waiting) ready(r.waiting);
          const observe = () => {
            const w = r.installing;
            if (!w) return;
            w.onstatechange = () => {
              if (w.state === "redundant" && !r.active) blocked(true);
              if (w.state === "installed" && navigator.serviceWorker.controller)
                ready(w);
            };
          };
          r.onupdatefound = observe;
          observe();
        })
        .catch(() => blocked(true));
    return () => {
      window.removeEventListener("beforeinstallprompt", install);
      window.removeEventListener("appinstalled", complete);
      window.removeEventListener("offline", change);
      window.removeEventListener("online", change);
    };
  }, []);
  return {
    online,
    installError,
    installed,
    install:
      prompt && !installed && !installError
        ? async () => {
            offer(null);
            try {
              await prompt.prompt();
              await prompt.userChoice;
            } catch {
              blocked(true);
            }
          }
        : null,
    update: update
      ? () => {
          navigator.serviceWorker.addEventListener(
            "controllerchange",
            () => location.reload(),
            { once: true },
          );
          update.postMessage("activate");
        }
      : null,
  };
}
