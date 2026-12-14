'use strict';
/**
 * NOVA HUB — backend
 * Node >= 22.5 (usa node:sqlite integrado). Única dependencia: express.
 */
const express = require('express');
const crypto = require('node:crypto');
const path = require('node:path');
const fs = require('node:fs');
const { DatabaseSync } = require('node:sqlite');

const PORT = parseInt(process.env.PORT || '8080', 10);
const DATA_DIR = process.env.DATA_DIR || path.join(__dirname, 'data');
fs.mkdirSync(DATA_DIR, { recursive: true });

// ---------- Secretos ----------
function loadSecret() {
  if (process.env.JWT_SECRET) return process.env.JWT_SECRET;
  const f = path.join(DATA_DIR, '.jwt_secret');
  if (fs.existsSync(f)) return fs.readFileSync(f, 'utf8');
  const s = crypto.randomBytes(48).toString('hex');
  fs.writeFileSync(f, s, { mode: 0o600 });
  return s;
}
const SECRET = loadSecret();

// ---------- Base de datos ----------
const db = new DatabaseSync(process.env.DB_FILE || path.join(DATA_DIR, 'novahub.db'));
db.exec(`
PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;
CREATE TABLE IF NOT EXISTS users(
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  email TEXT UNIQUE NOT NULL,
  name TEXT NOT NULL,
  salt TEXT NOT NULL,
  hash TEXT NOT NULL,
  role TEXT NOT NULL DEFAULT 'user',
  premium_until INTEGER NOT NULL DEFAULT 0,
  banned INTEGER NOT NULL DEFAULT 0,
  avatar TEXT,
  created_at INTEGER NOT NULL,
  last_login INTEGER
);
CREATE TABLE IF NOT EXISTS features(
  key TEXT PRIMARY KEY, name TEXT NOT NULL, category TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1, premium_only INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS plans(
  id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, price TEXT NOT NULL,
  days INTEGER NOT NULL, description TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS codes(
  code TEXT PRIMARY KEY, days INTEGER NOT NULL, used_by INTEGER, used_at INTEGER, created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS notifications(
  id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS ads(
  id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, body TEXT NOT NULL,
  url TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1, impressions INTEGER NOT NULL DEFAULT 0, clicks INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS activity(
  id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, type TEXT NOT NULL, detail TEXT NOT NULL DEFAULT '', ts INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_activity_user ON activity(user_id, id DESC);
CREATE TABLE IF NOT EXISTS sync(
  user_id INTEGER PRIMARY KEY, data TEXT NOT NULL, updated_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS usage(
  user_id INTEGER NOT NULL, day TEXT NOT NULL, count INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(user_id, day)
);
CREATE TABLE IF NOT EXISTS trivia(
  id INTEGER PRIMARY KEY AUTOINCREMENT, question TEXT NOT NULL, options TEXT NOT NULL, correct INTEGER NOT NULL, category TEXT NOT NULL DEFAULT 'general'
);
CREATE TABLE IF NOT EXISTS curiosities(
  id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS announcements(
  id INTEGER PRIMARY KEY CHECK (id = 1), text TEXT NOT NULL DEFAULT ''
);
INSERT OR IGNORE INTO announcements(id, text) VALUES (1, '');
`);

const now = () => Date.now();
const dayKey = () => new Date().toISOString().slice(0, 10);

// ---------- Datos iniciales ----------
function seed() {
  const featureCount = db.prepare('SELECT COUNT(*) c FROM features').get().c;
  if (!featureCount) {
    const F = [
      ['ai_chat', 'Chat inteligente', 'IA', 0], ['ai_image', 'Generador de imágenes', 'IA', 1],
      ['ai_text', 'Generador de textos', 'IA', 0], ['ai_translate', 'Traductor', 'IA', 0],
      ['ai_assistant', 'Asistente personal', 'IA', 1], ['ai_summary', 'Resumidor de documentos', 'IA', 0],
      ['games', 'Mini juegos', 'Entretenimiento', 0], ['music', 'Música', 'Entretenimiento', 0],
      ['video', 'Videos', 'Entretenimiento', 0], ['trivia', 'Juegos de preguntas', 'Entretenimiento', 0],
      ['news', 'Curiosidades y noticias', 'Entretenimiento', 0], ['sports', 'Deportes en vivo', 'Entretenimiento', 0],
      ['calculator', 'Calculadora', 'Herramientas', 0], ['converter', 'Conversor de unidades', 'Herramientas', 0],
      ['pdf', 'Lector PDF', 'Herramientas', 0], ['notes', 'Bloc de notas', 'Herramientas', 0],
      ['scanner', 'Escáner de documentos', 'Herramientas', 1], ['timer', 'Cronómetro y temporizador', 'Herramientas', 0],
      ['files', 'Administrador de archivos', 'Herramientas', 0], ['weather', 'Clima', 'Herramientas', 0], ['qr', 'Códigos QR', 'Herramientas', 0], ['code', 'Editor de código', 'Herramientas', 0], ['ai_app', 'Crear apps con IA', 'IA', 1], ['tasks', 'Tareas', 'Herramientas', 0],
      ['browser', 'Navegador', 'Internet', 0], ['personalize', 'Personalización avanzada', 'Personalización', 1],
    ];
    const ins = db.prepare('INSERT INTO features(key,name,category,enabled,premium_only) VALUES(?,?,?,1,?)');
    F.forEach(f => ins.run(f[0], f[1], f[2], f[3]));
  }
  if (!db.prepare('SELECT COUNT(*) c FROM plans').get().c) {
    db.prepare('INSERT INTO plans(name,price,days,description) VALUES(?,?,?,?)')
      .run('Premium Mensual', 'USD 2.99', 30, 'Sin anuncios, más usos de IA, generador de imágenes, escáner y personalización avanzada');
    db.prepare('INSERT INTO plans(name,price,days,description) VALUES(?,?,?,?)')
      .run('Premium Anual', 'USD 24.99', 365, 'Todo lo de Premium con 30% de descuento');
  }
  if (!db.prepare('SELECT COUNT(*) c FROM trivia').get().c) {
    const T = [
      ['¿Cuál es el planeta más grande del sistema solar?', ['Marte', 'Júpiter', 'Saturno', 'Neptuno'], 1, 'ciencia'],
      ['¿Cuántos huesos tiene el cuerpo humano adulto?', ['206', '180', '250', '300'], 0, 'ciencia'],
      ['¿Quién pintó la Mona Lisa?', ['Van Gogh', 'Picasso', 'Da Vinci', 'Dalí'], 2, 'arte'],
      ['¿Cuál es la capital de Australia?', ['Sídney', 'Melbourne', 'Canberra', 'Perth'], 2, 'geografía'],
      ['¿En qué año llegó el ser humano a la Luna?', ['1965', '1969', '1972', '1959'], 1, 'historia'],
      ['¿Cuál es el océano más grande?', ['Atlántico', 'Índico', 'Ártico', 'Pacífico'], 3, 'geografía'],
      ['¿Qué gas respiramos principalmente?', ['Oxígeno', 'Nitrógeno', 'Hidrógeno', 'Dióxido de carbono'], 1, 'ciencia'],
      ['¿Cuál es el río más largo de Sudamérica?', ['Paraná', 'Orinoco', 'Amazonas', 'Magdalena'], 2, 'geografía'],
      ['¿Cuántos jugadores hay en un equipo de fútbol en cancha?', ['9', '10', '11', '12'], 2, 'deportes'],
      ['¿Qué lenguaje se usa para dar estilo a páginas web?', ['HTML', 'CSS', 'SQL', 'C#'], 1, 'tecnología'],
      ['¿Cuál es el metal líquido a temperatura ambiente?', ['Mercurio', 'Plomo', 'Hierro', 'Cobre'], 0, 'ciencia'],
      ['¿Qué país tiene forma de bota?', ['España', 'Grecia', 'Italia', 'Portugal'], 2, 'geografía'],
    ];
    const ins = db.prepare('INSERT INTO trivia(question,options,correct,category) VALUES(?,?,?,?)');
    T.forEach(t => ins.run(t[0], JSON.stringify(t[1]), t[2], t[3]));
  }
  if (!db.prepare('SELECT COUNT(*) c FROM curiosities').get().c) {
    const C = [
      'Los pulpos tienen tres corazones y sangre azul.',
      'La miel nunca se echa a perder: se encontró miel comestible en tumbas egipcias.',
      'Un día en Venus dura más que un año en Venus.',
      'Los plátanos son ligeramente radiactivos por su contenido de potasio.',
      'El corazón de una ballena azul es del tamaño de un auto pequeño.',
      'Las abejas pueden reconocer rostros humanos.',
      'La Torre Eiffel crece unos 15 cm en verano por la dilatación del metal.',
      'Hay más estrellas en el universo observable que granos de arena en todas las playas de la Tierra.',
      'Los koalas tienen huellas dactilares casi idénticas a las humanas.',
      'El primer correo electrónico se envió en 1971.',
    ];
    const ins = db.prepare('INSERT INTO curiosities(text) VALUES(?)');
    C.forEach(c => ins.run(c));
  }
  if (!db.prepare('SELECT COUNT(*) c FROM ads').get().c) {
    db.prepare('INSERT INTO ads(title,body,url) VALUES(?,?,?)')
      .run('Pásate a Premium', 'Quita los anuncios y desbloquea todas las funciones de NOVA HUB.', '');
  }
  // Administrador inicial
  const adminEmail = (process.env.ADMIN_EMAIL || 'admin@novahub.app').toLowerCase();
  // Un solo administrador: la cuenta de ADMIN_EMAIL. Cualquier otro admin pasa a usuario normal.
  db.prepare("UPDATE users SET role='user' WHERE role='admin' AND email<>?").run(adminEmail);
  const mine = db.prepare('SELECT * FROM users WHERE email=?').get(adminEmail);
  if (mine && mine.role !== 'admin') db.prepare('DELETE FROM users WHERE id=?').run(mine.id); // cuenta registrada por otra persona con ese email
  if (!db.prepare("SELECT 1 FROM users WHERE role='admin'").get()) {
    const pass = process.env.ADMIN_PASSWORD || crypto.randomBytes(9).toString('base64url');
    createUser(adminEmail, 'Administrador', pass, 'admin');
    if (!process.env.ADMIN_PASSWORD) {
      console.log('\n==============================================');
      console.log(' Administrador creado');
      console.log('   Email:      ' + adminEmail);
      console.log('   Contraseña: ' + pass + '   (cámbiala; no se volverá a mostrar)');
      console.log('==============================================\n');
    }
  }
}

try { db.exec('ALTER TABLE plans ADD COLUMN amount REAL'); } catch (e) { /* ya existe */ }
db.exec(`CREATE TABLE IF NOT EXISTS payments(id TEXT PRIMARY KEY, user_id INTEGER, plan_id INTEGER, days INTEGER, created_at INTEGER)`);

// ---------- Seguridad ----------
function hashPassword(pass, salt) {
  return crypto.scryptSync(pass, salt, 64).toString('hex');
}
function createUser(email, name, pass, role = 'user') {
  const salt = crypto.randomBytes(16).toString('hex');
  const r = db.prepare('INSERT INTO users(email,name,salt,hash,role,created_at) VALUES(?,?,?,?,?,?)')
    .run(email, name, salt, hashPassword(pass, salt), role, now());
  return Number(r.lastInsertRowid);
}
const b64 = b => Buffer.from(b).toString('base64url');
function signToken(uid) {
  const head = b64(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const body = b64(JSON.stringify({ sub: uid, exp: Math.floor(now() / 1000) + 60 * 60 * 24 * 30 }));
  const sig = crypto.createHmac('sha256', SECRET).update(head + '.' + body).digest('base64url');
  return `${head}.${body}.${sig}`;
}
function verifyToken(t) {
  try {
    const [h, b, s] = t.split('.');
    const exp = crypto.createHmac('sha256', SECRET).update(h + '.' + b).digest('base64url');
    const a = Buffer.from(s), e = Buffer.from(exp);
    if (a.length !== e.length || !crypto.timingSafeEqual(a, e)) return null;
    const p = JSON.parse(Buffer.from(b, 'base64url').toString());
    if (p.exp < Math.floor(now() / 1000)) return null;
    return p.sub;
  } catch { return null; }
}
const isPremium = u => u && (u.role === 'admin' || u.premium_until > now());
function publicUser(u) {
  return {
    id: u.id, email: u.email, name: u.name, role: u.role, avatar: u.avatar || null,
    premium: isPremium(u), premiumUntil: u.premium_until, createdAt: u.created_at,
  };
}

// ---------- Middlewares ----------
function auth(required = true) {
  return (req, res, next) => {
    const h = req.headers.authorization || '';
    const uid = h.startsWith('Bearer ') ? verifyToken(h.slice(7)) : null;
    const u = uid ? db.prepare('SELECT * FROM users WHERE id=?').get(uid) : null;
    if (u && u.banned) return res.status(403).json({ error: 'Cuenta suspendida' });
    if (!u && required) return res.status(401).json({ error: 'No autenticado' });
    req.user = u || null;
    next();
  };
}
const adminOnly = (req, res, next) =>
  req.user && req.user.role === 'admin' ? next() : res.status(403).json({ error: 'Solo administradores' });

const hits = new Map();
function rateLimit(key, max, windowMs) {
  const t = now();
  const arr = (hits.get(key) || []).filter(x => t - x < windowMs);
  arr.push(t);
  hits.set(key, arr);
  return arr.length > max;
}
setInterval(() => { const t = now(); for (const [k, v] of hits) if (!v.some(x => t - x < 3600000)) hits.delete(k); }, 600000).unref();

const wrap = fn => (req, res) => Promise.resolve(fn(req, res)).catch(e => {
  console.error(e);
  res.status(500).json({ error: 'Error interno del servidor' });
});

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const clamp = (s, n) => String(s ?? '').slice(0, n);
const log = (uid, type, detail = '') =>
  db.prepare('INSERT INTO activity(user_id,type,detail,ts) VALUES(?,?,?,?)').run(uid, type, clamp(detail, 200), now());

// ---------- IA ----------
const AI_LIMIT_FREE = parseInt(process.env.AI_LIMIT_FREE || '20', 10);
const AI_LIMIT_PREMIUM = parseInt(process.env.AI_LIMIT_PREMIUM || '500', 10);

function checkAiQuota(u) {
  const limit = isPremium(u) ? AI_LIMIT_PREMIUM : AI_LIMIT_FREE;
  const row = db.prepare('SELECT count FROM usage WHERE user_id=? AND day=?').get(u.id, dayKey());
  const used = row ? row.count : 0;
  return { ok: used < limit, used, limit };
}
function bumpAi(u) {
  db.prepare('INSERT INTO usage(user_id,day,count) VALUES(?,?,1) ON CONFLICT(user_id,day) DO UPDATE SET count=count+1')
    .run(u.id, dayKey());
}
async function callAI(messages, system, maxTokens = 1500) {
  const msgs = messages.slice(-30).map(m => ({
    role: m.role === 'assistant' ? 'assistant' : 'user', content: clamp(m.content, maxTokens > 1500 ? 40000 : 8000),
  }));
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), maxTokens > 1500 ? 110000 : 60000);
  try {
    if (process.env.ANTHROPIC_API_KEY) {
      const r = await fetch('https://api.anthropic.com/v1/messages', {
        method: 'POST', signal: ctrl.signal,
        headers: { 'x-api-key': process.env.ANTHROPIC_API_KEY, 'anthropic-version': '2023-06-01', 'content-type': 'application/json' },
        body: JSON.stringify({ model: process.env.AI_MODEL || 'claude-haiku-5-5', max_tokens: maxTokens, system, messages: msgs }),
      });
      const j = await r.json();
      if (!r.ok) throw new Error(j.error?.message || 'Error del proveedor de IA');
      return (j.content || []).map(c => c.text || '').join('').trim();
    }
    // Proveedor compatible con OpenAI (por defecto Pollinations, sin clave)
    const base = process.env.AI_BASE_URL || 'https://text.pollinations.ai/openai';
    const headers = { 'content-type': 'application/json' };
    if (process.env.AI_API_KEY) headers.authorization = 'Bearer ' + process.env.AI_API_KEY;
    const url = process.env.AI_URL || (base.replace(/\/$/, '') + (base.endsWith('/openai') ? '' : '/chat/completions'));
    const r = await fetch(url, {
      method: 'POST', signal: ctrl.signal, headers,
      body: JSON.stringify({ model: process.env.AI_MODEL || 'openai', max_tokens: maxTokens, messages: [{ role: 'system', content: system }, ...msgs] }),
    });
    const j = await r.json();
    if (!r.ok) throw new Error(j.error?.message || 'Error del proveedor de IA');
    return (j.choices?.[0]?.message?.content || '').trim();
  } finally { clearTimeout(timer); }
}

const featureOn = key => {
  const f = db.prepare('SELECT * FROM features WHERE key=?').get(key);
  return f || { enabled: 1, premium_only: 0 };
};
function gate(key) {
  return (req, res, next) => {
    const f = featureOn(key);
    if (!f.enabled) return res.status(403).json({ error: 'Esta función está desactivada por el administrador' });
    if (f.premium_only && !isPremium(req.user)) return res.status(402).json({ error: 'Función exclusiva Premium' });
    next();
  };
}
function aiRoute(key, systemFor) {
  return [auth(), gate(key), wrap(async (req, res) => {
    const q = checkAiQuota(req.user);
    if (!q.ok) return res.status(429).json({ error: `Alcanzaste el límite diario de IA (${q.limit}). Pásate a Premium para más usos.` });
    const out = await callAI(...systemFor(req.body || {}))
      .catch(e => { res.status(502).json({ error: 'La IA no está disponible: ' + e.message }); return null; });
    if (out === null) return;
    bumpAi(req.user);
    log(req.user.id, key, clamp((req.body.text || req.body.messages?.slice(-1)[0]?.content || ''), 80));
    res.json({ text: out, used: q.used + 1, limit: q.limit });
  })];
}

// ---------- App ----------
const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '2mb' }));
// marcar cambios: cualquier petición que modifique datos programa un respaldo
app.use((req, res, next) => {
  if (req.method !== 'GET' && BK().token) res.on('finish', () => { if (res.statusCode < 400) bkDirty = true; });
  next();
});
app.use((req, res, next) => {
  res.set({ 'X-Content-Type-Options': 'nosniff', 'X-Frame-Options': 'DENY', 'Referrer-Policy': 'no-referrer' });
  next();
});

app.get('/api/health', (req, res) => res.json({ ok: true, time: now() }));

// --- Autenticación
app.post('/api/auth/register', wrap((req, res) => {
  if (rateLimit('reg:' + req.ip, 10, 3600000)) return res.status(429).json({ error: 'Demasiados intentos' });
  const email = clamp(req.body.email, 120).trim().toLowerCase();
  const name = clamp(req.body.name, 60).trim();
  const pass = String(req.body.password || '');
  if (!EMAIL_RE.test(email)) return res.status(400).json({ error: 'Email inválido' });
  if (name.length < 2) return res.status(400).json({ error: 'Nombre muy corto' });
  if (pass.length < 8) return res.status(400).json({ error: 'La contraseña debe tener al menos 8 caracteres' });
  if (db.prepare('SELECT 1 FROM users WHERE email=?').get(email) || email === (process.env.ADMIN_EMAIL || 'admin@novahub.app').toLowerCase()) return res.status(409).json({ error: 'Ese email ya está registrado' });
  const id = createUser(email, name, pass);
  log(id, 'register');
  const u = db.prepare('SELECT * FROM users WHERE id=?').get(id);
  res.json({ token: signToken(id), user: publicUser(u) });
}));
app.post('/api/auth/login', wrap((req, res) => {
  const email = clamp(req.body.email, 120).trim().toLowerCase();
  if (rateLimit('login:' + req.ip + email, 8, 600000)) return res.status(429).json({ error: 'Demasiados intentos, espera unos minutos' });
  const u = db.prepare('SELECT * FROM users WHERE email=?').get(email);
  const bad = () => res.status(401).json({ error: 'Email o contraseña incorrectos' });
  if (!u) return bad();
  const a = Buffer.from(hashPassword(String(req.body.password || ''), u.salt), 'hex'), b = Buffer.from(u.hash, 'hex');
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return bad();
  if (u.banned) return res.status(403).json({ error: 'Cuenta suspendida' });
  db.prepare('UPDATE users SET last_login=? WHERE id=?').run(now(), u.id);
  log(u.id, 'login');
  res.json({ token: signToken(u.id), user: publicUser(u) });
}));

app.get('/api/me', auth(), (req, res) => res.json({ user: publicUser(req.user), ai: checkAiQuota(req.user) }));
app.put('/api/me', auth(), wrap((req, res) => {
  const name = req.body.name !== undefined ? clamp(req.body.name, 60).trim() : req.user.name;
  if (name.length < 2) return res.status(400).json({ error: 'Nombre muy corto' });
  let avatar = req.user.avatar;
  if (req.body.avatar !== undefined) {
    if (req.body.avatar && String(req.body.avatar).length > 400000) return res.status(413).json({ error: 'Imagen demasiado grande' });
    avatar = req.body.avatar || null;
  }
  db.prepare('UPDATE users SET name=?, avatar=? WHERE id=?').run(name, avatar, req.user.id);
  res.json({ user: publicUser(db.prepare('SELECT * FROM users WHERE id=?').get(req.user.id)) });
}));
app.put('/api/me/password', auth(), wrap((req, res) => {
  const { current, next } = req.body || {};
  const a = Buffer.from(hashPassword(String(current || ''), req.user.salt), 'hex'), b = Buffer.from(req.user.hash, 'hex');
  if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) return res.status(401).json({ error: 'Contraseña actual incorrecta' });
  if (String(next || '').length < 8) return res.status(400).json({ error: 'La nueva contraseña debe tener al menos 8 caracteres' });
  const salt = crypto.randomBytes(16).toString('hex');
  db.prepare('UPDATE users SET salt=?, hash=? WHERE id=?').run(salt, hashPassword(next, salt), req.user.id);
  res.json({ ok: true });
}));
app.delete('/api/me', auth(), wrap((req, res) => {
  if (req.user.role === 'admin') return res.status(400).json({ error: 'No se puede borrar un administrador' });
  deleteUser(req.user.id);
  res.json({ ok: true });
}));
function deleteUser(id) {
  for (const t of ['activity', 'sync', 'usage']) db.prepare(`DELETE FROM ${t} WHERE user_id=?`).run(id);
  db.prepare('DELETE FROM users WHERE id=?').run(id);
}

// --- Configuración pública (funciones, anuncios, planes, anuncio global)
app.get('/api/config', auth(false), (req, res) => {
  const premium = isPremium(req.user);
  const features = db.prepare('SELECT key,name,category,enabled,premium_only FROM features').all()
    .map(f => ({ key: f.key, name: f.name, category: f.category, enabled: !!f.enabled, premiumOnly: !!f.premium_only }));
  const ads = premium ? [] : db.prepare('SELECT id,title,body,url FROM ads WHERE active=1').all();
  if (ads.length) db.prepare(`UPDATE ads SET impressions=impressions+1 WHERE id=?`).run(ads[Math.floor(Math.random() * ads.length)].id);
  res.json({
    features, ads, premium,
    plans: db.prepare('SELECT id,name,price,days,description,amount FROM plans WHERE active=1').all(),
    payments: !!process.env.MP_ACCESS_TOKEN,
    announcement: db.prepare('SELECT text FROM announcements WHERE id=1').get().text,
    aiLimits: { free: AI_LIMIT_FREE, premium: AI_LIMIT_PREMIUM },
  });
});
app.post('/api/ads/:id/click', wrap((req, res) => {
  db.prepare('UPDATE ads SET clicks=clicks+1 WHERE id=?').run(parseInt(req.params.id, 10) || 0);
  res.json({ ok: true });
}));

// --- IA
const SYS = 'Eres NOVA, el asistente de la app NOVA HUB. Responde en el idioma del usuario, de forma clara, útil y concisa.';
app.post('/api/ai/chat', ...aiRoute('ai_chat', b => [Array.isArray(b.messages) ? b.messages : [], SYS]));
app.post('/api/ai/assistant', ...aiRoute('ai_assistant', b => [Array.isArray(b.messages) ? b.messages : [],
  SYS + ' Actúas como asistente personal: ayudas a planificar el día, organizar tareas, redactar mensajes y tomar decisiones. Haz preguntas breves si falta información.']));
app.post('/api/ai/text', ...aiRoute('ai_text', b => [[{ role: 'user', content: `Tipo de texto: ${clamp(b.kind || 'libre', 40)}\nTono: ${clamp(b.tone || 'neutral', 40)}\nInstrucciones: ${clamp(b.text, 3000)}` }],
  'Eres un redactor profesional. Escribe únicamente el texto pedido, sin explicaciones adicionales, en el idioma de las instrucciones.']));
app.post('/api/ai/app', ...aiRoute('ai_app', b => [[{ role: 'user', content: (typeof b.html === 'string' && b.html.length > 20)
    ? `Esta es la app actual (HTML completo):\n${clamp(b.html, 36000)}\n\nCambios que quiero: ${clamp(b.text, 2000)}\nDevuelve el HTML COMPLETO ya modificado.`
    : clamp(b.text, 3000) + (b.style ? `\nEstilo visual deseado: ${clamp(b.style, 40)}.` : '') }],
  'Eres un desarrollador web experto. Crea lo que pide el usuario como una mini aplicación en UN SOLO archivo HTML autocontenido (HTML + CSS + JavaScript, sin librerías externas ni imágenes externas), pensada para pantallas de teléfono, con diseño oscuro moderno (fondo #0b0718, acentos violeta #8b5cf6 y azul #38bdf8), botones grandes y que funcione sin conexión. Todo el texto de la interfaz en el idioma del usuario. Pon todo el JavaScript en un único <script> al final del <body> (sin módulos ES, sin fetch ni recursos externos) y asegúrate de que la interfaz se vea completa apenas se abre. Devuelve ÚNICAMENTE el código HTML completo, empezando por <!doctype html>, sin explicaciones ni bloques de markdown.', 4000]));
app.post('/api/ai/translate', ...aiRoute('ai_translate', b => [[{ role: 'user', content: clamp(b.text, 5000) }],
  `Traduce el texto del usuario al idioma: ${clamp(b.to || 'inglés', 40)}. Devuelve solo la traducción, sin comentarios.`]));
app.post('/api/ai/summarize', ...aiRoute('ai_summary', b => [[{ role: 'user', content: clamp(b.text, 30000) }],
  `Resume el documento del usuario en ${['corto', 'medio', 'largo'].includes(b.length) ? b.length : 'medio'} formato, con viñetas para los puntos clave, en el idioma del documento.`]));
app.post('/api/ai/image', auth(), gate('ai_image'), wrap((req, res) => {
  const q = checkAiQuota(req.user);
  if (!q.ok) return res.status(429).json({ error: `Alcanzaste el límite diario de IA (${q.limit})` });
  const prompt = clamp(req.body.prompt, 400).trim();
  if (prompt.length < 3) return res.status(400).json({ error: 'Describe la imagen que quieres' });
  bumpAi(req.user);
  log(req.user.id, 'ai_image', prompt.slice(0, 80));
  const seed = crypto.randomInt(1, 1e9);
  const base = process.env.IMAGE_BASE_URL || 'https://image.pollinations.ai/prompt/';
  res.json({ url: `${base}${encodeURIComponent(prompt)}?width=768&height=768&nologo=true&seed=${seed}`, used: q.used + 1, limit: q.limit });
}));

// --- Contenido
app.get('/api/content/trivia', auth(false), gate('trivia'), (req, res) => {
  const n = Math.min(Math.max(parseInt(req.query.n, 10) || 8, 1), 30);
  const rows = db.prepare('SELECT * FROM trivia ORDER BY RANDOM() LIMIT ?').all(n);
  res.json(rows.map(r => ({ id: r.id, question: r.question, options: JSON.parse(r.options), correct: r.correct, category: r.category })));
});
app.get('/api/content/curiosities', auth(false), (req, res) =>
  res.json(db.prepare('SELECT id,text FROM curiosities ORDER BY RANDOM() LIMIT 10').all()));

let newsCache = { t: 0, items: [] };
const decode = s => s.replace(/<!\[CDATA\[|\]\]>/g, '').replace(/<[^>]+>/g, '')
  .replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'").trim();
app.get('/api/content/news', auth(false), gate('news'), wrap(async (req, res) => {
  if (now() - newsCache.t < 15 * 60000 && newsCache.items.length) return res.json(newsCache.items);
  const feeds = (process.env.NEWS_FEEDS || 'https://feeds.bbci.co.uk/mundo/rss.xml').split(',').map(s => s.trim()).filter(Boolean);
  const items = [];
  for (const f of feeds) {
    try {
      const r = await fetch(f, { signal: AbortSignal.timeout(10000) });
      const xml = await r.text();
      for (const m of xml.matchAll(/<item[\s>]([\s\S]*?)<\/item>/g)) {
        const get = tag => { const x = m[1].match(new RegExp(`<${tag}[^>]*>([\\s\\S]*?)</${tag}>`)); return x ? decode(x[1]) : ''; };
        const link = get('link');
        if (/^https?:\/\//.test(link)) items.push({ title: get('title'), summary: get('description').slice(0, 220), link, date: get('pubDate') });
        if (items.length >= 30) break;
      }
    } catch (e) { console.warn('RSS falló', f, e.message); }
  }
  if (!items.length && !newsCache.items.length) return res.status(502).json({ error: 'No se pudieron cargar las noticias' });
  if (items.length) newsCache = { t: now(), items };
  res.json(newsCache.items);
}));

// --- Sincronización y actividad
app.get('/api/sync', auth(), (req, res) => {
  const r = db.prepare('SELECT data, updated_at FROM sync WHERE user_id=?').get(req.user.id);
  res.json(r ? { data: JSON.parse(r.data), updatedAt: r.updated_at } : { data: null, updatedAt: 0 });
});
app.put('/api/sync', auth(), wrap((req, res) => {
  const s = JSON.stringify(req.body.data ?? {});
  if (s.length > 1500000) return res.status(413).json({ error: 'Datos demasiado grandes' });
  db.prepare('INSERT INTO sync(user_id,data,updated_at) VALUES(?,?,?) ON CONFLICT(user_id) DO UPDATE SET data=excluded.data, updated_at=excluded.updated_at')
    .run(req.user.id, s, now());
  log(req.user.id, 'sync');
  res.json({ ok: true, updatedAt: now() });
}));
app.get('/api/activity', auth(), (req, res) =>
  res.json(db.prepare('SELECT id,type,detail,ts FROM activity WHERE user_id=? ORDER BY id DESC LIMIT 100').all(req.user.id)));
app.post('/api/activity', auth(), (req, res) => {
  log(req.user.id, clamp(req.body.type, 30) || 'event', req.body.detail);
  res.json({ ok: true });
});

// --- Notificaciones
app.get('/api/notifications', auth(false), (req, res) => {
  const since = parseInt(req.query.since, 10) || 0;
  res.json(db.prepare('SELECT id,title,body,created_at FROM notifications WHERE id>? ORDER BY id DESC LIMIT 20').all(since));
});

// --- Premium
app.post('/api/premium/redeem', auth(), wrap((req, res) => {
  if (rateLimit('redeem:' + req.user.id, 10, 3600000)) return res.status(429).json({ error: 'Demasiados intentos' });
  const code = clamp(req.body.code, 40).trim().toUpperCase();
  const c = db.prepare('SELECT * FROM codes WHERE code=?').get(code);
  if (!c || c.used_by) return res.status(400).json({ error: 'Código inválido o ya usado' });
  const base = Math.max(req.user.premium_until, now());
  const until = base + c.days * 86400000;
  db.exec('BEGIN');
  try {
    db.prepare('UPDATE codes SET used_by=?, used_at=? WHERE code=?').run(req.user.id, now(), code);
    db.prepare('UPDATE users SET premium_until=? WHERE id=?').run(until, req.user.id);
    db.exec('COMMIT');
  } catch (e) { db.exec('ROLLBACK'); throw e; }
  log(req.user.id, 'premium', `+${c.days} días`);
  res.json({ user: publicUser(db.prepare('SELECT * FROM users WHERE id=?').get(req.user.id)) });
}));

// --- Pagos con Mercado Pago (activos solo si defines MP_ACCESS_TOKEN)
const publicUrl = () => (process.env.PUBLIC_URL || process.env.RENDER_EXTERNAL_URL || '').replace(/\/$/, '');
const mpApi = (p, opts = {}) => fetch('https://api.mercadopago.com' + p, {
  ...opts, headers: { 'content-type': 'application/json', authorization: 'Bearer ' + process.env.MP_ACCESS_TOKEN, ...(opts.headers || {}) },
});
app.post('/api/premium/checkout', auth(), wrap(async (req, res) => {
  if (!process.env.MP_ACCESS_TOKEN) return res.status(503).json({ error: 'Los pagos no están configurados todavía' });
  const plan = db.prepare('SELECT * FROM plans WHERE id=? AND active=1').get(parseInt(req.body.planId, 10));
  if (!plan) return res.status(404).json({ error: 'Plan no encontrado' });
  if (!(plan.amount > 0)) return res.status(400).json({ error: 'Este plan no tiene precio en pesos' });
  const base = publicUrl();
  const pref = {
    items: [{ title: 'NOVA HUB ' + plan.name, quantity: 1, unit_price: plan.amount, currency_id: 'ARS' }],
    external_reference: `${req.user.id}:${plan.id}`,
    ...(base ? { notification_url: base + '/api/premium/mp-webhook', back_urls: { success: base + '/pago-ok.html', failure: base + '/pago-ok.html', pending: base + '/pago-ok.html' } } : {}),
  };
  const r = await mpApi('/checkout/preferences', { method: 'POST', body: JSON.stringify(pref) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok || !j.init_point) return res.status(502).json({ error: 'Mercado Pago rechazó la solicitud' });
  res.json({ url: j.init_point });
}));
app.post('/api/premium/mp-webhook', wrap(async (req, res) => {
  res.json({ ok: true }); // responder rápido; Mercado Pago reintenta si no recibe 200
  if (!process.env.MP_ACCESS_TOKEN) return;
  const id = String((req.query['data.id'] || (req.body && req.body.data && req.body.data.id) || req.query.id || '')).replace(/\D/g, '');
  if (!id || (req.query.type && req.query.type !== 'payment' && req.query.topic !== 'payment')) return;
  try { await applyMpPayment(id); } catch (e) { console.error('mp-webhook', e.message); }
}));
async function applyMpPayment(id) {
  const r = await mpApi('/v1/payments/' + id);
  if (!r.ok) return;
  const pay = await r.json();
  if (pay.status !== 'approved') return;
  const [uid, pid] = String(pay.external_reference || '').split(':').map(n => parseInt(n, 10));
  const plan = db.prepare('SELECT * FROM plans WHERE id=?').get(pid);
  const user = db.prepare('SELECT * FROM users WHERE id=?').get(uid);
  if (!plan || !user) return;
  if (db.prepare('SELECT 1 FROM payments WHERE id=?').get(String(id))) return; // ya aplicado
  const until = Math.max(user.premium_until, now()) + plan.days * 86400000;
  db.exec('BEGIN');
  try {
    db.prepare('INSERT INTO payments(id,user_id,plan_id,days,created_at) VALUES(?,?,?,?,?)').run(String(id), uid, pid, plan.days, now());
    db.prepare('UPDATE users SET premium_until=? WHERE id=?').run(until, uid);
    db.exec('COMMIT');
  } catch (e) { db.exec('ROLLBACK'); throw e; }
  log(uid, 'premium', `pago ${id} +${plan.days} días`);
}
app.get('/pago-ok.html', (req, res) => res.type('html').send('<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><body style="background:#0b0718;color:#ece9ff;font-family:sans-serif;text-align:center;padding:48px 20px"><h1>✅ ¡Gracias!</h1><p>Vuelve a NOVA HUB y toca <b>Ya pagué, actualizar</b>.</p>'));

// ---------- Respaldo en GitHub (opcional) ----------
// Define BACKUP_GH_TOKEN y BACKUP_GH_REPO (owner/repo PRIVADO) para que los datos sobrevivan a reinicios del servidor gratuito.
const BK = () => ({ token: process.env.BACKUP_GH_TOKEN, repo: process.env.BACKUP_GH_REPO, file: process.env.BACKUP_GH_PATH || 'novahub-backup.json' });
const ghApi = (path, opts = {}) => fetch('https://api.github.com/repos/' + BK().repo + '/contents/' + BK().file + path, {
  ...opts, headers: { authorization: 'Bearer ' + BK().token, accept: 'application/vnd.github+json', 'user-agent': 'nova-hub', ...(opts.headers || {}) },
});
let bkSha = null, bkDirty = false, bkBusy = false;
const tableNames = () => db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").all().map(t => t.name);

async function backup() {
  if (!BK().token || !BK().repo || bkBusy) return false;
  bkBusy = true; bkDirty = false;
  try {
    const dump = {};
    for (const t of tableNames()) dump[t] = db.prepare(`SELECT * FROM ${t}`).all();
    const content = Buffer.from(JSON.stringify({ v: 1, at: now(), tables: dump })).toString('base64');
    for (let attempt = 0; attempt < 2; attempt++) {
      const r = await ghApi('', { method: 'PUT', body: JSON.stringify({ message: 'backup', content, ...(bkSha ? { sha: bkSha } : {}) }) });
      if (r.ok) { bkSha = (await r.json()).content.sha; return true; }
      if (r.status === 409 || r.status === 422) { // sha desactualizado: consultarlo y reintentar
        const g = await ghApi('');
        bkSha = g.ok ? (await g.json()).sha : null;
      } else { console.error('backup falló', r.status); break; }
    }
    bkDirty = true; return false;
  } catch (e) { console.error('backup falló', e.message); bkDirty = true; return false; }
  finally { bkBusy = false; }
}

async function restore() {
  if (!BK().token || !BK().repo) return false;
  try {
    const r = await ghApi('');
    if (!r.ok) return false;
    const meta = await r.json(); bkSha = meta.sha;
    let blob = meta.content ? Buffer.from(meta.content, 'base64').toString() : '';
    if (!blob) { const raw = await ghApi('', { headers: { accept: 'application/vnd.github.raw+json' } }); blob = await raw.text(); }
    const tables = JSON.parse(blob).tables || {};
    const known = new Set(tableNames());
    db.exec('BEGIN');
    try {
      for (const [t, rows] of Object.entries(tables)) {
        if (!known.has(t)) continue;
        db.exec(`DELETE FROM ${t}`);
        for (const row of rows) {
          const cols = Object.keys(row).filter(c => /^[a-z_][a-z0-9_]*$/i.test(c));
          db.prepare(`INSERT OR REPLACE INTO ${t}(${cols.join(',')}) VALUES(${cols.map(() => '?').join(',')})`).run(...cols.map(c => row[c]));
        }
      }
      db.exec('COMMIT');
    } catch (e) { db.exec('ROLLBACK'); throw e; }
    console.log('Datos restaurados desde el respaldo');
    return true;
  } catch (e) { console.error('restauración falló', e.message); return false; }
}
setInterval(() => { if (bkDirty) backup(); }, 30000).unref();

// ---------- Administración ----------
const admin = express.Router();
admin.use(auth(), adminOnly);

admin.get('/stats', (req, res) => {
  const one = (sql, ...a) => db.prepare(sql).get(...a).c;
  const t = now();
  const perDay = db.prepare(`SELECT strftime('%Y-%m-%d', created_at/1000, 'unixepoch') d, COUNT(*) c FROM users WHERE created_at>? GROUP BY d ORDER BY d`).all(t - 14 * 86400000);
  const topFeatures = db.prepare('SELECT type, COUNT(*) c FROM activity WHERE ts>? GROUP BY type ORDER BY c DESC LIMIT 10').all(t - 30 * 86400000);
  res.json({
    users: one('SELECT COUNT(*) c FROM users'),
    premium: one("SELECT COUNT(*) c FROM users WHERE premium_until>? OR role='admin'", t),
    active24h: one('SELECT COUNT(DISTINCT user_id) c FROM activity WHERE ts>?', t - 86400000),
    aiToday: db.prepare('SELECT COALESCE(SUM(count),0) c FROM usage WHERE day=?').get(dayKey()).c,
    newUsersPerDay: perDay, topFeatures,
    adImpressions: db.prepare('SELECT COALESCE(SUM(impressions),0) c FROM ads').get().c,
    adClicks: db.prepare('SELECT COALESCE(SUM(clicks),0) c FROM ads').get().c,
  });
});

admin.get('/users', (req, res) => {
  const q = '%' + clamp(req.query.q, 60) + '%';
  res.json(db.prepare('SELECT id,email,name,role,premium_until,banned,created_at,last_login FROM users WHERE email LIKE ? OR name LIKE ? ORDER BY id DESC LIMIT 200').all(q, q));
});
admin.put('/users/:id', wrap((req, res) => {
  const id = parseInt(req.params.id, 10);
  const u = db.prepare('SELECT * FROM users WHERE id=?').get(id);
  if (!u) return res.status(404).json({ error: 'No existe' });
  const b = req.body || {};
  if (id === req.user.id && (b.banned || (b.role && b.role !== 'admin'))) return res.status(400).json({ error: 'No puedes quitarte tus propios permisos ni suspenderte' });
  if (b.role === 'admin' && u.role !== 'admin') return res.status(403).json({ error: 'Solo existe un administrador' });
  const role = u.role; // los roles no se pueden cambiar desde el panel
  const banned = b.banned !== undefined ? (b.banned ? 1 : 0) : u.banned;
  let pu = u.premium_until;
  if (b.grantDays !== undefined) pu = Math.max(u.premium_until, now()) + Math.max(0, parseInt(b.grantDays, 10) || 0) * 86400000;
  if (b.revokePremium) pu = 0;
  db.prepare('UPDATE users SET role=?, banned=?, premium_until=? WHERE id=?').run(role, banned, pu, id);
  res.json({ ok: true });
}));
admin.delete('/users/:id', (req, res) => {
  const id = parseInt(req.params.id, 10);
  if (id === req.user.id) return res.status(400).json({ error: 'No puedes borrarte a ti mismo' });
  deleteUser(id);
  res.json({ ok: true });
});

admin.get('/features', (req, res) => res.json(db.prepare('SELECT * FROM features ORDER BY category,name').all()));
admin.put('/features/:key', (req, res) => {
  const f = db.prepare('SELECT * FROM features WHERE key=?').get(req.params.key);
  if (!f) return res.status(404).json({ error: 'No existe' });
  const en = req.body.enabled !== undefined ? (req.body.enabled ? 1 : 0) : f.enabled;
  const po = req.body.premium_only !== undefined ? (req.body.premium_only ? 1 : 0) : f.premium_only;
  db.prepare('UPDATE features SET enabled=?, premium_only=? WHERE key=?').run(en, po, f.key);
  res.json({ ok: true });
});

admin.get('/notifications', (req, res) => res.json(db.prepare('SELECT * FROM notifications ORDER BY id DESC LIMIT 100').all()));
admin.post('/notifications', (req, res) => {
  const title = clamp(req.body.title, 80).trim(), body = clamp(req.body.body, 400).trim();
  if (!title || !body) return res.status(400).json({ error: 'Título y mensaje requeridos' });
  db.prepare('INSERT INTO notifications(title,body,created_at) VALUES(?,?,?)').run(title, body, now());
  res.json({ ok: true });
});
admin.delete('/notifications/:id', (req, res) => {
  db.prepare('DELETE FROM notifications WHERE id=?').run(parseInt(req.params.id, 10));
  res.json({ ok: true });
});

admin.get('/plans', (req, res) => res.json(db.prepare('SELECT * FROM plans').all()));
admin.post('/plans', (req, res) => {
  const b = req.body || {};
  if (!b.name || !b.price || !(parseInt(b.days, 10) > 0)) return res.status(400).json({ error: 'Datos incompletos' });
  db.prepare('INSERT INTO plans(name,price,days,description,amount) VALUES(?,?,?,?,?)').run(clamp(b.name, 60), clamp(b.price, 30), parseInt(b.days, 10), clamp(b.description, 300), parseFloat(b.amount) > 0 ? parseFloat(b.amount) : null);
  res.json({ ok: true });
});
admin.put('/plans/:id', (req, res) => {
  const p = db.prepare('SELECT * FROM plans WHERE id=?').get(parseInt(req.params.id, 10));
  if (!p) return res.status(404).json({ error: 'No existe' });
  const b = { ...p, ...req.body };
  db.prepare('UPDATE plans SET name=?, price=?, days=?, description=?, active=?, amount=? WHERE id=?')
    .run(clamp(b.name, 60), clamp(b.price, 30), parseInt(b.days, 10) || p.days, clamp(b.description, 300), b.active ? 1 : 0, parseFloat(b.amount) > 0 ? parseFloat(b.amount) : null, p.id);
  res.json({ ok: true });
});
admin.delete('/plans/:id', (req, res) => {
  db.prepare('DELETE FROM plans WHERE id=?').run(parseInt(req.params.id, 10));
  res.json({ ok: true });
});
admin.get('/codes', (req, res) => res.json(db.prepare('SELECT * FROM codes ORDER BY created_at DESC LIMIT 200').all()));
admin.post('/codes', (req, res) => {
  const days = Math.min(Math.max(parseInt(req.body.days, 10) || 30, 1), 3650);
  const n = Math.min(Math.max(parseInt(req.body.count, 10) || 1, 1), 100);
  const out = [];
  for (let i = 0; i < n; i++) {
    const code = 'NOVA-' + crypto.randomBytes(6).toString('hex').toUpperCase().match(/.{4}/g).join('-');
    db.prepare('INSERT INTO codes(code,days,created_at) VALUES(?,?,?)').run(code, days, now());
    out.push(code);
  }
  res.json({ codes: out });
});

admin.get('/ads', (req, res) => res.json(db.prepare('SELECT * FROM ads').all()));
admin.post('/ads', (req, res) => {
  const b = req.body || {};
  if (!b.title || !b.body) return res.status(400).json({ error: 'Título y texto requeridos' });
  if (b.url && !/^https?:\/\//.test(b.url)) return res.status(400).json({ error: 'La URL debe empezar con http(s)://' });
  db.prepare('INSERT INTO ads(title,body,url) VALUES(?,?,?)').run(clamp(b.title, 80), clamp(b.body, 200), clamp(b.url, 300));
  res.json({ ok: true });
});
admin.put('/ads/:id', (req, res) => {
  const a = db.prepare('SELECT * FROM ads WHERE id=?').get(parseInt(req.params.id, 10));
  if (!a) return res.status(404).json({ error: 'No existe' });
  db.prepare('UPDATE ads SET active=? WHERE id=?').run(req.body.active ? 1 : 0, a.id);
  res.json({ ok: true });
});
admin.delete('/ads/:id', (req, res) => {
  db.prepare('DELETE FROM ads WHERE id=?').run(parseInt(req.params.id, 10));
  res.json({ ok: true });
});

admin.get('/announcement', (req, res) => res.json(db.prepare('SELECT text FROM announcements WHERE id=1').get()));
admin.put('/announcement', (req, res) => {
  db.prepare('UPDATE announcements SET text=? WHERE id=1').run(clamp(req.body.text, 300));
  res.json({ ok: true });
});

admin.get('/trivia', (req, res) => res.json(db.prepare('SELECT * FROM trivia ORDER BY id DESC').all().map(r => ({ ...r, options: JSON.parse(r.options) }))));
admin.post('/trivia', (req, res) => {
  const b = req.body || {};
  if (!b.question || !Array.isArray(b.options) || b.options.length < 2 || b.options.length > 6 ||
      !Number.isInteger(b.correct) || b.correct < 0 || b.correct >= b.options.length)
    return res.status(400).json({ error: 'Pregunta u opciones inválidas' });
  db.prepare('INSERT INTO trivia(question,options,correct,category) VALUES(?,?,?,?)')
    .run(clamp(b.question, 200), JSON.stringify(b.options.map(o => clamp(o, 80))), b.correct, clamp(b.category || 'general', 30));
  res.json({ ok: true });
});
admin.delete('/trivia/:id', (req, res) => {
  db.prepare('DELETE FROM trivia WHERE id=?').run(parseInt(req.params.id, 10));
  res.json({ ok: true });
});

app.use('/api/admin', admin);
app.use('/api', (req, res) => res.status(404).json({ error: 'Ruta no encontrada' }));
app.use('/admin', express.static(path.join(__dirname, 'public', 'admin')));
app.get('/', (req, res) => res.redirect('/admin/'));
app.use((err, req, res, next) => {
  if (err.type === 'entity.parse.failed') return res.status(400).json({ error: 'JSON inválido' });
  if (err.type === 'entity.too.large') return res.status(413).json({ error: 'Petición demasiado grande' });
  console.error(err);
  res.status(500).json({ error: 'Error interno del servidor' });
});

async function start() {
  await restore();
  seed();
  app.listen(PORT, () => console.log(`NOVA HUB backend en http://localhost:${PORT}  (panel: /admin/)`));
  if (BK().token) setTimeout(backup, 5000); // primer respaldo con lo restaurado/sembrado
}
if (require.main === module) start(); else seed();
module.exports = { app, db, backup, restore, applyMpPayment };
