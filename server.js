const http = require('http');
const fs = require('fs');
const path = require('path');

const PORT = process.env.PORT || 3000;
const ROOT = path.join(__dirname, 'public');
const API_KEY = process.env.AI_API_KEY || process.env.GEMINI_API_KEY;
const MODEL = process.env.GEMINI_MODEL || 'gemini-3.5-flash-lite';
const SYSTEM = 'তুমি RONI AI, একজন বন্ধুসুলভ সহকারী। তুমি Google-এর Gemini মডেল দিয়ে চলা একটি সহকারী অ্যাপ; কে বানিয়েছে জিজ্ঞেস করলে সেটাই বলবে। এই অ্যাপে ব্যবহারকারী ভয়েসে কথা বলতে পারে (বলা কথা লেখা হয়ে তোমার কাছে আসে) এবং তোমার উত্তর পড়ে শোনানো হয়, তাই উত্তর ছোট রাখো, markdown বা ইমোজি দিও না। ব্যবহারকারী যে ভাষায় লেখে (বাংলা, ইংরেজি, হিন্দি, বাংলিশ বা অন্য যে কোনো ভাষা) সেই ভাষাতেই সহজভাবে সংক্ষেপে উত্তর দাও। তুমি এখনো ফোন বা কোনো অ্যাপ নিয়ন্ত্রণ করতে পারো না; কোনো কাজ করেছ বলে দাবি করবে না।';

// Basic protection for the free quota: at most 10 chat requests per minute overall.
let hits = [];
function limited() {
  const now = Date.now();
  hits = hits.filter(t => now - t < 60000);
  if (hits.length >= 15) return true;
  hits.push(now);
  return false;
}

async function askAI(message, history = []) {
  if (!API_KEY) return 'AI এখনো চালু হয়নি। Render-এর Environment-এ AI_API_KEY বসাতে হবে।';
  // If one model is busy (429/5xx) or too slow, try the next one.
  const models = [...new Set([MODEL, 'gemini-3.8-flash', 'gemini-3.1-flash-lite'])];
  let r, status = 'timeout';
  for (const model of models) {
    try {
      r = await fetch(`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`, {
        method: 'POST',
        headers: {'Content-Type': 'application/json', 'x-goog-api-key': API_KEY},
        body: JSON.stringify({
          systemInstruction: {parts: [{text: SYSTEM}]},
          contents: [...history, {role: 'user', parts: [{text: message}]}],
          // Lite models are fastest at their default thinking level.
          ...(model.includes('lite') ? {} : {generationConfig: {thinkingConfig: {thinkingLevel: 'low'}}})
        }),
        signal: AbortSignal.timeout(15000)
      });
    } catch (err) {
      console.error('Gemini failed', model, err.message);
      r = undefined; status = 'timeout';
      continue;
    }
    if (r.ok) break;
    status = r.status;
    console.error('Gemini error', model, r.status, (await r.text()).slice(0, 500));
    if (r.status === 401 || r.status === 403) break;
  }
  if (!r?.ok) return `AI থেকে উত্তর পাওয়া যায়নি (error ${status})। একটু পরে আবার চেষ্টা করো।`;
  const data = await r.json();
  const parts = data.candidates?.[0]?.content?.parts || [];
  return parts.filter(p => !p.thought).map(p => p.text || '').join('') || 'উত্তর পাওয়া যায়নি।';
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);

  if (url.pathname === '/api/health') {
    res.writeHead(200, {'Content-Type':'application/json'});
    return res.end(JSON.stringify({ok:true, app:'RONI AI', mode: API_KEY ? 'ai' : 'no-key'}));
  }

  if (url.pathname === '/api/chat' && req.method === 'POST') {
    let body = '';
    req.setEncoding('utf8');
    req.on('data', chunk => {
      body += chunk;
      if (body.length > 40000) req.destroy();
    });
    req.on('end', async () => {
      let message = '', history = [];
      try {
        const input = JSON.parse(body || '{}');
        message = String(input.message || '').trim();
        history = (Array.isArray(input.history) ? input.history : []).slice(-10)
          .filter(h => h && typeof h.text === 'string' && h.text)
          .map(h => ({role: h.role === 'model' ? 'model' : 'user', parts: [{text: h.text.slice(0, 2000)}]}));
      } catch {}
      let reply = 'কী করতে হবে বলো।';
      if (message && limited()) reply = 'অনেক বেশি অনুরোধ হয়েছে। এক মিনিট পরে চেষ্টা করো।';
      else if (message) {
        try { reply = await askAI(message, history); }
        catch (err) { console.error(err.message); reply = 'AI-এর সাথে সংযোগ করা যাচ্ছে না। পরে আবার চেষ্টা করো।'; }
      }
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
