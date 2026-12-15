import { createServer as createHttpServer } from "node:http";
import { createServer as createViteServer } from "vite";
const upstream = createHttpServer((req, res) => {
  res.setHeader("Content-Type", "application/json");
  res.end(
    JSON.stringify({
      origin: req.headers.origin || null,
      authorization: req.headers.authorization || null,
      path: req.url,
    }),
  );
});
let vite;
try {
  await new Promise((resolve) => upstream.listen(0, "127.0.0.1", resolve));
  process.env.API_PROXY_TARGET = `http://127.0.0.1:${upstream.address().port}`;
  vite = await createViteServer({
    root: process.cwd(),
    configFile: "vite.config.ts",
    server: { host: "127.0.0.1", port: 0, strictPort: false },
    logLevel: "error",
  });
  await vite.listen();
  const port = vite.httpServer.address().port;
  const response = await fetch(`http://127.0.0.1:${port}/api/v1/proxy-check`, {
    method: "POST",
    headers: {
      Origin: "http://127.0.0.1:3001",
      Authorization: "Bearer fixture-only-token",
      "Content-Type": "application/json",
    },
    body: "{}",
  });
  const result = await response.json();
  if (
    response.status !== 200 ||
    result.origin !== null ||
    result.authorization !== "Bearer fixture-only-token" ||
    result.path !== "/api/v1/proxy-check"
  )
    throw Error("Unexpected development proxy behavior");
  console.log(
    "Development proxy passed: path and authentication preserved; browser Origin not forwarded.",
  );
} finally {
  if (vite) await vite.close();
  await new Promise((resolve) => upstream.close(resolve));
}
