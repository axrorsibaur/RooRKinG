// RooR relay-server: bir xonadagi qurilmalar o'rtasida joylashuv xabarlarini uzatadi.
// Ishga tushirish:  npm install  &&  node server.js   (standart port 8080)
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 8080;
const wss = new WebSocketServer({ port: PORT });
const rooms = new Map(); // room -> Set<ws>

function presence(room) {
  const set = rooms.get(room);
  if (!set) return;
  const msg = JSON.stringify({ type: 'presence', count: set.size });
  for (const c of set) if (c.readyState === 1) c.send(msg);
}

wss.on('connection', (ws) => {
  ws.isAlive = true;
  ws.on('pong', () => { ws.isAlive = true; });

  ws.on('message', (raw) => {
    let m;
    try { m = JSON.parse(raw.toString()); } catch { return; }

    if (m.type === 'join') {
      ws.room = String(m.room || '').slice(0, 64);
      ws.deviceId = String(m.deviceId || '').slice(0, 64);
      if (!ws.room) return;
      if (!rooms.has(ws.room)) rooms.set(ws.room, new Set());
      rooms.get(ws.room).add(ws);
      presence(ws.room);
      return;
    }

    if (!ws.room || m.type !== 'loc') return;
    const out = JSON.stringify(m);
    for (const c of rooms.get(ws.room)) {
      if (c !== ws && c.readyState === 1) c.send(out);
    }
  });

  ws.on('close', () => {
    const set = ws.room && rooms.get(ws.room);
    if (!set) return;
    set.delete(ws);
    if (set.size === 0) rooms.delete(ws.room);
    else presence(ws.room);
  });
});

// o'lik ulanishlarni tozalash
setInterval(() => {
  for (const ws of wss.clients) {
    if (!ws.isAlive) { ws.terminate(); continue; }
    ws.isAlive = false;
    ws.ping();
  }
}, 30000);

console.log(`RooR server ${PORT}-portda ishlayapti`);
