const express = require('express');
const { authRequired } = require('../auth');
const { upsertPushToken, now, db } = require('../db');

const router = express.Router();

// POST /api/push/token { token }
router.post('/push/token', authRequired, (req, res) => {
  const { token } = req.body || {};
  if (!token) return res.status(400).json({ error: 'token required' });
  upsertPushToken.run(req.userId, token, now());
  res.json({ ok: true });
});

// GET /api/push/tokens — список сессий/устройств (п.11)
router.get('/push/tokens', authRequired, (req, res) => {
  const rows = db.prepare('SELECT token, created_at FROM push_tokens WHERE user_id = ? ORDER BY created_at DESC').all(req.userId);
  res.json(rows.map(r => ({ token: r.token.slice(0,12)+'...', createdAt: r.created_at, fullToken: r.token })));
});

// DELETE /api/push/token { token }
router.delete('/push/token', authRequired, (req, res) => {
  const { token } = req.body || {};
  if (token) db.prepare('DELETE FROM push_tokens WHERE token = ? AND user_id = ?').run(token, req.userId);
  res.json({ ok: true });
});

// DELETE /api/push/tokens — выйти со всех устройств (п.11)
router.delete('/push/tokens', authRequired, (req, res) => {
  db.prepare('DELETE FROM push_tokens WHERE user_id = ?').run(req.userId);
  res.json({ ok: true });
});

module.exports = router;
