const express = require('express');
const { authRequired } = require('../auth');
const db = require('../db').db;
const crypto = require('crypto');
const router = express.Router();

// Инициализация таблиц (миграции)
db.exec(`
CREATE TABLE IF NOT EXISTS friendships (
  user_low INTEGER NOT NULL,
  user_high INTEGER NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending', -- pending/accepted/blocked
  initiator_id INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  PRIMARY KEY (user_low, user_high)
);
CREATE TABLE IF NOT EXISTS friend_requests_daily (
  user_id INTEGER NOT NULL,
  day TEXT NOT NULL,
  cnt INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, day)
);
CREATE TABLE IF NOT EXISTS invite_links (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  owner_id INTEGER NOT NULL REFERENCES users(id),
  token_hash TEXT NOT NULL UNIQUE,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at INTEGER,
  revoked INTEGER NOT NULL DEFAULT 0
);
`);

function pair(a,b){ return a<b ? [a,b] : [b,a]; }
function canDiscover(user){ // пока все discoverable, можно расширить флагом в users
  return true;
}

// GET /api/friends — список друзей
router.get('/friends', authRequired, (req,res)=>{
  const rows = db.prepare(`SELECT u.id, u.username, u.display_name, u.avatar_url, u.last_seen FROM friendships f JOIN users u ON u.id = CASE WHEN f.user_low=? THEN f.user_high ELSE f.user_low END WHERE (f.user_low=? OR f.user_high=?) AND f.status='accepted'`).all(req.userId, req.userId, req.userId);
  res.json(rows);
});
// GET /api/friends/requests — входящие+исходящие
router.get('/friends/requests', authRequired, (req,res)=>{
  const incoming = db.prepare(`SELECT f.*, u.username, u.display_name, u.avatar_url FROM friendships f JOIN users u ON u.id=f.initiator_id WHERE (f.user_low=? OR f.user_high=?) AND f.status='pending' AND f.initiator_id != ?`).all(req.userId, req.userId, req.userId);
  const outgoing = db.prepare(`SELECT f.*, u.id as target_id, u.username as target_username FROM friendships f JOIN users u ON u.id = CASE WHEN f.user_low=? THEN f.user_high ELSE f.user_low END WHERE f.status='pending' AND f.initiator_id=?`).all(req.userId, req.userId);
  res.json({ incoming, outgoing });
});
// POST /api/friends/requests { targetId } — создать заявку (TZ 3.04)
router.post('/friends/requests', authRequired, (req,res)=>{
  const target = Number(req.body.targetId || req.body.userId);
  if (!target || target===req.userId) return res.status(400).json({error:'invalid target'});
  const user = db.prepare('SELECT id FROM users WHERE id=?').get(target);
  if (!user) return res.status(404).json({error:'not found'});
  // блок проверка
  const [low,high]=pair(req.userId,target);
  const existing = db.prepare('SELECT * FROM friendships WHERE user_low=? AND user_high=?').get(low,high);
  if (existing) {
    if (existing.status==='blocked') return res.status(403).json({error:'blocked'});
    if (existing.status==='accepted') return res.json({status:'already friends'});
    if (existing.status==='pending') return res.json({status:'pending', friendship: existing});
  }
  // лимит 20/сутки
  const day = new Date().toISOString().slice(0,10);
  const cntRow = db.prepare('SELECT cnt FROM friend_requests_daily WHERE user_id=? AND day=?').get(req.userId, day);
  const cnt = cntRow ? cntRow.cnt : 0;
  if (cnt >= 20) return res.status(429).json({error:'daily limit 20'});
  db.prepare('INSERT OR REPLACE INTO friend_requests_daily (user_id, day, cnt) VALUES (?,?,?)').run(req.userId, day, cnt+1);
  db.prepare('INSERT INTO friendships (user_low, user_high, status, initiator_id, version, created_at, updated_at) VALUES (?,?,?,?,?,?,?)').run(low,high,'pending',req.userId,1,Date.now(),Date.now());
  const fr = db.prepare('SELECT * FROM friendships WHERE user_low=? AND user_high=?').get(low,high);
  try{ req.app.locals.io.to(`user:${target}`).emit('friend:request', { from: req.userId }); }catch{}
  res.status(201).json(fr);
});
// POST /api/friends/requests/:id/accept
router.post('/friends/requests/:pairId/accept', authRequired, (req,res)=>{
  // pairId — id инициатора (упрощённо)
  const initiator = Number(req.params.pairId);
  const [low,high]=pair(req.userId, initiator);
  const fr = db.prepare('SELECT * FROM friendships WHERE user_low=? AND user_high=? AND status=?').get(low,high,'pending');
  if (!fr || fr.initiator_id===req.userId) return res.status(404).json({error:'not found'});
  db.prepare('UPDATE friendships SET status=?, updated_at=?, version=version+1 WHERE user_low=? AND user_high=?').run('accepted', Date.now(), low,high);
  try{ req.app.locals.io.to(`user:${initiator}`).emit('friend:accepted', { by: req.userId }); }catch{}
  res.json({ok:true});
});
router.post('/friends/requests/:pairId/reject', authRequired, (req,res)=>{
  const initiator = Number(req.params.pairId);
  const [low,high]=pair(req.userId, initiator);
  db.prepare('DELETE FROM friendships WHERE user_low=? AND user_high=? AND status=?').run(low,high,'pending');
  res.json({ok:true});
});
router.delete('/friends/:userId', authRequired, (req,res)=>{
  const target = Number(req.params.userId);
  const [low,high]=pair(req.userId,target);
  db.prepare('DELETE FROM friendships WHERE user_low=? AND user_high=?').run(low,high);
  try{ req.app.locals.io.to(`user:${target}`).emit('friend:removed', { by: req.userId }); }catch{}
  res.json({ok:true});
});
router.post('/friends/:userId/block', authRequired, (req,res)=>{
  const target = Number(req.params.userId);
  const [low,high]=pair(req.userId,target);
  db.prepare('INSERT OR REPLACE INTO friendships (user_low, user_high, status, initiator_id, version, created_at, updated_at) VALUES (?,?,?,?,?,?,?)').run(low,high,'blocked',req.userId,1,Date.now(),Date.now());
  res.json({ok:true});
});
router.post('/friends/:userId/unblock', authRequired, (req,res)=>{
  const target = Number(req.params.userId);
  const [low,high]=pair(req.userId,target);
  db.prepare('DELETE FROM friendships WHERE user_low=? AND user_high=? AND status=?').run(low,high,'blocked');
  res.json({ok:true});
});
// Пригласительные ссылки TZ 3.06-3.12
router.post('/invites', authRequired, (req,res)=>{
  const token = crypto.randomBytes(16).toString('hex'); // 128 бит
  const hash = crypto.createHash('sha256').update(token).digest('hex');
  const now = Date.now();
  const expires = now + 7*24*60*60*1000;
  db.prepare('INSERT INTO invite_links (owner_id, token_hash, created_at, expires_at) VALUES (?,?,?,?)').run(req.userId, hash, now, expires);
  // отдаём токен только владельцу один раз
  res.status(201).json({ token, expiresAt: expires, url: `https://caducei.ru/invite/${token}` });
});
router.get('/invites', authRequired, (req,res)=>{
  const rows = db.prepare('SELECT id, created_at, expires_at, used_at, revoked FROM invite_links WHERE owner_id=? ORDER BY id DESC').all(req.userId);
  res.json(rows);
});
router.post('/invites/:id/revoke', authRequired, (req,res)=>{
  db.prepare('UPDATE invite_links SET revoked=1 WHERE id=? AND owner_id=?').run(req.params.id, req.userId);
  res.json({ok:true});
});
router.get('/invites/resolve/:token', (req,res)=>{
  const hash = crypto.createHash('sha256').update(req.params.token).digest('hex');
  const row = db.prepare('SELECT l.*, u.username, u.display_name, u.avatar_url FROM invite_links l JOIN users u ON u.id=l.owner_id WHERE l.token_hash=?').get(hash);
  if (!row) return res.status(404).json({error:'invalid'});
  if (row.revoked) return res.status(410).json({error:'revoked'});
  if (row.expires_at < Date.now()) return res.status(410).json({error:'expired'});
  if (row.used_at) return res.status(410).json({error:'used'});
  res.json({ owner:{ id: row.owner_id, username: row.username, displayName: row.display_name, avatarUrl: row.avatar_url }, expiresAt: row.expires_at });
});
router.post('/invites/redeem', authRequired, (req,res)=>{
  const token = req.body.token;
  if (!token) return res.status(400).json({error:'token required'});
  const hash = crypto.createHash('sha256').update(token).digest('hex');
  const row = db.prepare('SELECT * FROM invite_links WHERE token_hash=?').get(hash);
  if (!row) return res.status(404).json({error:'invalid'});
  if (row.revoked || row.expires_at < Date.now() || row.used_at) return res.status(410).json({error:'invalid'});
  // гасим при успешном создании заявки (одноразовая)
  db.prepare('UPDATE invite_links SET used_at=? WHERE id=?').run(Date.now(), row.id);
  // создаём заявку от текущего к владельцу ссылки
  const [low,high]=pair(req.userId, row.owner_id);
  const existing = db.prepare('SELECT * FROM friendships WHERE user_low=? AND user_high=?').get(low,high);
  if (existing && existing.status==='accepted') return res.json({status:'already friends'});
  if (existing && existing.status==='pending') return res.json({status:'pending'});
  db.prepare('INSERT OR REPLACE INTO friendships (user_low, user_high, status, initiator_id, version, created_at, updated_at) VALUES (?,?,?,?,?,?,?)').run(low,high,'pending',req.userId,1,Date.now(),Date.now());
  res.json({ok:true, to: row.owner_id});
});
module.exports = router;
