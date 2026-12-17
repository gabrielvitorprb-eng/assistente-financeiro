self.addEventListener("install", (event) =>
  event.waitUntil(
    caches.open(version).then(async (cache) => {
      const responses = await Promise.all(
        shell.map((path) =>
          fetch(path, {
            cache: "no-store",
            integrity: integrity[path],
            redirect: "error",
            credentials: "same-origin",
          }),
        ),
      );
      for (const [index, response] of responses.entries()) {
        const html = response.headers
          .get("content-type")
          ?.includes("text/html");
        if (
          response.status !== 200 ||
          response.redirected ||
          (shell[index] === "/" ? !html : html)
        )
          throw Error("Recurso indisponível");
      }
      await Promise.all(
        responses.map((response, i) => cache.put(shell[i], response)),
      );
    }),
  ),
);
self.addEventListener("activate", (event) =>
  event.waitUntil(
    (async () => {
      for (const key of await caches.keys())
        if (key.startsWith("finora-") && key !== version)
          await caches.delete(key);
      await self.clients.claim();
    })(),
  ),
);
self.addEventListener("message", (event) => {
  if (event.data === "activate") self.skipWaiting();
});
self.addEventListener("fetch", (event) => {
  const url = new URL(event.request.url);
  if (
    event.request.method !== "GET" ||
    url.origin !== self.location.origin ||
    url.search ||
    !shell.includes(url.pathname) ||
    event.request.headers.has("Authorization") ||
    event.request.headers.has("X-API-Key") ||
    event.request.headers.has("Range")
  )
    return;
  event.respondWith(
    caches
      .open(version)
      .then(async (c) => (await c.match(url.pathname)) || fetch(event.request)),
  );
});
