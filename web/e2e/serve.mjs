// Serves a production build on this machine only, for the browser tests.
// Usage: node e2e/serve.mjs APP PORT
import { readFile } from 'node:fs/promises';
import { createServer } from 'node:http';
import { extname, join, normalize } from 'node:path';

const [app, port] = process.argv.slice(2);
const root = join(import.meta.dirname, '..', 'dist', app, 'browser');
const types = {
  '.css': 'text/css',
  '.html': 'text/html',
  '.js': 'text/javascript',
  '.json': 'application/json',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
  '.webmanifest': 'application/manifest+json',
};

createServer(async (request, response) => {
  const { pathname } = new URL(request.url, 'http://localhost');
  // Paths without a file extension belong to the app, which handles them itself.
  const file = extname(pathname) ? normalize(pathname) : 'index.html';
  try {
    const body = await readFile(join(root, file));
    response.writeHead(200, { 'Content-Type': types[extname(file)] ?? 'text/plain' }).end(body);
  } catch {
    response.writeHead(404).end();
  }
}).listen(Number(port), '127.0.0.1');
