// Local server that runs Code.gs (to test the app without a Google account).
// Usage: node server.js [port] [secret]
const http = require('http');
const { createContext } = require('./mock');

const port = Number(process.argv[2] || 8787);
const secret = process.argv[3] || 'test-secret';
const app = createContext(secret);

http.createServer((req, res) => {
  if (req.method === 'GET' && req.url.startsWith('/dump')) {
    res.setHeader('Content-Type', 'application/json; charset=utf-8');
    const out = {};
    for (const [n, s] of Object.entries(app.sheets)) out[n] = s.cells;
    return res.end(JSON.stringify(out, null, 1));
  }
  let body = '';
  req.on('data', (c) => (body += c));
  req.on('end', () => {
    const out = req.method === 'POST'
      ? app.ctx.doPost({ postData: { contents: body } })
      : app.ctx.doGet();
    res.setHeader('Content-Type', 'application/json; charset=utf-8');
    res.end(out.text);
    if (req.method === 'POST') {
      try {
        const r = JSON.parse(body);
        console.log(new Date().toISOString(), r.deviceName, 'changes=' + (r.changes || []).length, 'since=' + r.since);
      } catch (e) {}
    }
  });
}).listen(port, () => console.log(`Test server on http://127.0.0.1:${port} (key "${secret}")`));
