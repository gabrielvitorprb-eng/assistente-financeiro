import { useEffect, useState } from "react";
export function usePwa() {
  const [online, set] = useState(navigator.onLine);
  const [update, ready] = useState(null);
  useEffect(() => {
    const change = () => set(navigator.onLine);
    if (import.meta.env.PROD)
      fetch("/finora.svg?online", { method: "HEAD", cache: "no-store" }).catch(
        () => set(false),
      );
    window.addEventListener("offline", change);
    window.addEventListener("online", change);
    if (import.meta.env.PROD && navigator.serviceWorker)
      navigator.serviceWorker
        .register("/sw.js")
        .then((r) => {
          if (r.waiting) ready(r.waiting);
          r.onupdatefound = () => {
            const w = r.installing;
            w.onstatechange = () => {
              if (w.state === "installed" && navigator.serviceWorker.controller)
                ready(w);
            };
          };
        })
        .catch(() => {});
    return () => {
      window.removeEventListener("offline", change);
      window.removeEventListener("online", change);
    };
  }, []);
  return {
    online,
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
