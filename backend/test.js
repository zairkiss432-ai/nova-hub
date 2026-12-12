'use strict';
// Pruebas de integración del backend. Uso: npm test
process.env.DATA_DIR = require('node:fs').mkdtempSync(require('node:os').tmpdir() + '/nova-');
process.env.ADMIN_PASSWORD = 'AdminPass123';
process.env.AI_BASE_URL = 'http://127.0.0.1:0'; // fuerza fallo controlado de IA
const assert = require('node:assert/strict');
const { app } = require('./server');

(async () => {
  const srv = app.listen(0);
  const base = `http://127.0.0.1:${srv.address().port}`;
  const call = async (method, url, body, token) => {
    const r = await fetch(base + url, {
      method, headers: { 'content-type': 'application/json', ...(token ? { authorization: 'Bearer ' + token } : {}) },
      body: body ? JSON.stringify(body) : undefined,
    });
    return { status: r.status, body: await r.json().catch(() => null) };
  };
  let n = 0;
  const ok = (name) => console.log(`  ✓ ${++n}. ${name}`);

  let r = await call('GET', '/api/health'); assert.equal(r.status, 200); ok('health');
  r = await call('POST', '/api/auth/register', { email: 'bad', name: 'Ana', password: '12345678' }); assert.equal(r.status, 400); ok('registro rechaza email inválido');
  r = await call('POST', '/api/auth/register', { email: 'ana@test.com', name: 'Ana', password: 'short' }); assert.equal(r.status, 400); ok('registro rechaza contraseña corta');
  r = await call('POST', '/api/auth/register', { email: 'ana@test.com', name: 'Ana', password: 'password123' }); assert.equal(r.status, 200);
  const tok = r.body.token; assert.equal(r.body.user.premium, false); ok('registro correcto');
  r = await call('POST', '/api/auth/register', { email: 'ana@test.com', name: 'Ana', password: 'password123' }); assert.equal(r.status, 409); ok('email duplicado');
  r = await call('POST', '/api/auth/login', { email: 'ana@test.com', password: 'mala' }); assert.equal(r.status, 401); ok('login con clave incorrecta');
  r = await call('POST', '/api/auth/login', { email: 'ana@test.com', password: 'password123' }); assert.equal(r.status, 200); ok('login correcto');
  r = await call('GET', '/api/me'); assert.equal(r.status, 401); ok('/me sin token = 401');
  r = await call('GET', '/api/me', null, tok); assert.equal(r.body.user.email, 'ana@test.com'); ok('/me con token');
  r = await call('PUT', '/api/me', { name: 'Ana López' }, tok); assert.equal(r.body.user.name, 'Ana López'); ok('editar perfil');

  r = await call('GET', '/api/config', null, tok); assert.ok(r.body.features.length >= 18); assert.ok(r.body.ads.length >= 1); ok('config con anuncios para usuario gratis');
  r = await call('POST', '/api/ai/image', { prompt: 'un gato' }, tok); assert.equal(r.status, 402); ok('imágenes IA exclusivas Premium (402)');
  r = await call('POST', '/api/ai/chat', { messages: [{ role: 'user', content: 'hola' }] }, tok); assert.equal(r.status, 502); ok('chat IA devuelve error controlado si el proveedor falla');

  r = await call('GET', '/api/content/trivia?n=5'); assert.equal(r.body.length, 5); assert.ok(r.body[0].options.length >= 2); ok('trivia');
  r = await call('GET', '/api/content/curiosities'); assert.ok(r.body.length > 0); ok('curiosidades');

  r = await call('PUT', '/api/sync', { data: { notes: [{ id: 1, t: 'hola' }] } }, tok); assert.equal(r.status, 200);
  r = await call('GET', '/api/sync', null, tok); assert.equal(r.body.data.notes[0].t, 'hola'); ok('sincronización en la nube');
  r = await call('GET', '/api/activity', null, tok); assert.ok(r.body.length >= 2); ok('historial de actividad');

  // Admin
  r = await call('GET', '/api/admin/stats', null, tok); assert.equal(r.status, 403); ok('usuario normal no accede al admin');
  r = await call('POST', '/api/auth/login', { email: 'admin@novahub.app', password: 'AdminPass123' }); assert.equal(r.status, 200);
  const adm = r.body.token;
  r = await call('GET', '/api/admin/stats', null, adm); assert.equal(r.body.users, 2); ok('estadísticas');
  r = await call('PUT', '/api/admin/features/ai_chat', { enabled: false }, adm); assert.equal(r.status, 200);
  r = await call('POST', '/api/ai/chat', { messages: [] }, tok); assert.equal(r.status, 403); ok('desactivar función la bloquea en la app');
  await call('PUT', '/api/admin/features/ai_chat', { enabled: true }, adm);
  r = await call('POST', '/api/admin/notifications', { title: 'Hola', body: 'Novedades' }, adm); assert.equal(r.status, 200);
  r = await call('GET', '/api/notifications?since=0'); assert.equal(r.body[0].title, 'Hola'); ok('notificaciones');
  r = await call('POST', '/api/admin/codes', { days: 30, count: 1 }, adm); const code = r.body.codes[0];
  r = await call('POST', '/api/premium/redeem', { code: 'NOPE' }, tok); assert.equal(r.status, 400);
  r = await call('POST', '/api/premium/redeem', { code }, tok); assert.equal(r.body.user.premium, true); ok('canje de código Premium');
  r = await call('POST', '/api/premium/redeem', { code }, tok); assert.equal(r.status, 400); ok('código no reutilizable');
  r = await call('GET', '/api/config', null, tok); assert.equal(r.body.ads.length, 0); ok('Premium sin anuncios');
  r = await call('POST', '/api/ai/image', { prompt: 'un gato astronauta' }, tok); assert.equal(r.status, 200); assert.match(r.body.url, /^https:\/\//); ok('imágenes IA con Premium');
  const uid = (await call('GET', '/api/admin/users?q=ana', null, adm)).body[0].id;
  r = await call('PUT', '/api/admin/users/' + uid, { banned: true }, adm); assert.equal(r.status, 200);
  r = await call('GET', '/api/me', null, tok); assert.equal(r.status, 403); ok('usuario suspendido queda bloqueado');
  r = await call('DELETE', '/api/admin/users/' + uid, null, adm); assert.equal(r.status, 200); ok('borrar usuario');
  r = await call('PUT', '/api/admin/announcement', { text: 'Mantenimiento' }, adm);
  r = await call('GET', '/api/config'); assert.equal(r.body.announcement, 'Mantenimiento'); ok('anuncio global');

  srv.close();
  console.log(`\nTodas las pruebas pasaron (${n}).`);
  process.exit(0);
})().catch(e => { console.error('\nFALLÓ:', e); process.exit(1); });
