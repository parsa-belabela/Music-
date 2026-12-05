// Optional Cloudflare Worker route snippet for `/proxy` + WebP forwarding.
// Paste inside your Worker's `fetch(request, env, ctx)` handler if `/proxy` is not already present:
if (url.pathname === "/proxy") {
  const target = url.searchParams.get("url");
  if (!target) return new Response("Missing url", { status: 400 });
  const w = Number(url.searchParams.get("w")) || undefined;
  const q = Number(url.searchParams.get("q")) || 82;
  const fmt = url.searchParams.get("format") === "webp" ? "webp" : undefined;
  const upstream = await fetch(target, {
    headers: { "Accept": request.headers.get("Accept") || "image/webp,image/*;q=0.8", "User-Agent": "Mozilla/5.0" },
    cf: fmt ? { image: { format: fmt, quality: q, width: w, fit: "scale-down" }, cacheEverything: true, cacheTtl: 86400 } : { cacheEverything: true }
  });
  const headers = new Headers(upstream.headers);
  headers.set("Cache-Control", "public, max-age=86400, immutable");
  headers.set("Access-Control-Allow-Origin", "*");
  return new Response(upstream.body, { status: upstream.status, headers });
}
