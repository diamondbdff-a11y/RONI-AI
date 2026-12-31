const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = process.env.PORT || 3000;
const ROOT = path.join(__dirname, 'public');

const server = http.createServer((req, res) => {
  const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);

  if (url.pathname === '/api/health') {
    res.writeHead(200, {'Content-Type':'application/json'});
    return res.end(JSON.stringify({ok:true, app:'RONI AI', mode:'starter-demo'}));
  }

  if (url.pathname === '/api/chat' && req.method === 'POST') {
    let body = '';
    req.on('data', chunk => body += chunk);
    req.on('end', () => {
      let message = '';
      try { message = JSON.parse(body || '{}').message || ''; } catch {}
      const reply = message.trim()
        ? `তোমার নির্দেশটি বুঝেছি: “${message.trim()}”।\n\nএটি RONI AI-এর প্রাথমিক ডেমো। বাস্তবে AI উত্তর এবং ফোনের কাজ চালু করতে পরে নিরাপদ AI API ও Android companion app যুক্ত করতে হবে।`
        : 'কী করতে হবে বলো।';
      res.writeHead(200, {'Content-Type':'application/json; charset=utf-8'});
      res.end(JSON.stringify({reply}));
    });
    return;
  }

  let file = url.pathname === '/' ? 'index.html' : url.pathname.replace(/^\/+/, '');
  const full = path.normalize(path.join(ROOT, file));
  if (!full.startsWith(ROOT)) {
    res.writeHead(403); return res.end('Forbidden');
  }
  fs.readFile(full, (err, data) => {
    if (err) { res.writeHead(404); return res.end('Not found'); }
    const ext = path.extname(full);
    const types = {'.html':'text/html; charset=utf-8','.css':'text/css; charset=utf-8','.js':'text/javascript; charset=utf-8','.svg':'image/svg+xml'};
    res.writeHead(200, {'Content-Type': types[ext] || 'application/octet-stream'});
    res.end(data);
  });
});

server.listen(PORT, () => console.log(`RONI AI running on ${PORT}`));
