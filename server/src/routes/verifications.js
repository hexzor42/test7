const express = require('express');
const { authRequired } = require('../auth');
const { now, userById, insertVerificationRequest, verificationById, verificationsByUser, verificationsPending, verificationsAll, updateVerificationStatus, setUserVerified, setUserAdmin } = require('../db');

const router = express.Router();
router.use(authRequired);

function isAdmin(userId) {
  const u = userById.get(userId);
  return u && u.is_admin === 1;
}

// POST /api/verifications/request — запросить галочку
router.post('/verifications/request', (req, res) => {
  const u = userById.get(req.userId);
  if (!u) return res.status(404).json({ error: 'user not found' });
  if (u.is_verified) return res.status(400).json({ error: 'already verified' });
  const { reason, docsUrl } = req.body || {};
  if (!reason || String(reason).trim().length < 10) return res.status(400).json({ error: 'reason required, min 10 chars' });
  // нельзя спамить — 1 pending на юзера
  const existing = verificationsByUser.all(req.userId).find(v => v.status === 'pending');
  if (existing) return res.status(400).json({ error: 'you already have pending request', id: existing.id });
  const info = insertVerificationRequest.run(req.userId, u.display_name, String(reason).slice(0, 1000), docsUrl ? String(docsUrl).slice(0, 500) : null, now());
  res.json({ id: info.lastInsertRowid, status: 'pending' });
});

// GET /api/verifications/me — мой статус
router.get('/verifications/me', (req, res) => {
  const u = userById.get(req.userId);
  const list = verificationsByUser.all(req.userId);
  res.json({ isVerified: !!u.is_verified, badge: u.verified_badge || 'blue', verifiedAt: u.verified_at || null, requests: list });
});

// GET /api/verifications/requests — админ: pending или все
router.get('/verifications/requests', (req, res) => {
  if (!isAdmin(req.userId)) return res.status(403).json({ error: 'admin only' });
  const { all, limit=50, offset=0 } = req.query;
  if (all === '1') {
    const rows = verificationsAll.all(Math.min(100, Number(limit)||50), Math.max(0, Number(offset)||0));
    return res.json({ requests: rows });
  }
  const rows = verificationsPending.all(Math.min(100, Number(limit)||50));
  res.json({ requests: rows });
});

// POST /api/verifications/:id/approve — выдать галочку
router.post('/verifications/:id/approve', (req, res) => {
  if (!isAdmin(req.userId)) return res.status(403).json({ error: 'admin only' });
  const vr = verificationById.get(Number(req.params.id));
  if (!vr) return res.status(404).json({ error: 'not found' });
  if (vr.status !== 'pending') return res.status(400).json({ error: 'already reviewed: '+vr.status });
  const badge = (req.body && req.body.badge) ? String(req.body.badge) : 'blue'; // blue|gold
  updateVerificationStatus.run('approved', req.userId, now(), vr.id);
  setUserVerified.run(1, now(), badge, vr.user_id);
  res.json({ ok: true, userId: vr.user_id, badge });
});

// POST /api/verifications/:id/reject
router.post('/verifications/:id/reject', (req, res) => {
  if (!isAdmin(req.userId)) return res.status(403).json({ error: 'admin only' });
  const vr = verificationById.get(Number(req.params.id));
  if (!vr) return res.status(404).json({ error: 'not found' });
  if (vr.status !== 'pending') return res.status(400).json({ error: 'already reviewed' });
  updateVerificationStatus.run('rejected', req.userId, now(), vr.id);
  res.json({ ok: true });
});

// POST /api/users/:id/verify — прямое управление админом (выдать/снять галочку без заявки)
router.post('/users/:id/verify', (req, res) => {
  if (!isAdmin(req.userId)) return res.status(403).json({ error: 'admin only' });
  const target = userById.get(Number(req.params.id));
  if (!target) return res.status(404).json({ error: 'user not found' });
  const { verified, badge='blue' } = req.body || {};
  const v = verified ? 1 : 0;
  setUserVerified.run(v, v?now():null, badge, target.id);
  res.json({ ok: true, userId: target.id, isVerified: !!v, badge });
});

// POST /api/users/:id/admin — выдать админку (только админ)
router.post('/users/:id/admin', (req, res) => {
  if (!isAdmin(req.userId)) return res.status(403).json({ error: 'admin only' });
  const target = userById.get(Number(req.params.id));
  if (!target) return res.status(404).json({ error: 'user not found' });
  const makeAdmin = req.body && req.body.isAdmin !== undefined ? (req.body.isAdmin ? 1 : 0) : 1;
  setUserAdmin.run(makeAdmin, target.id);
  res.json({ ok: true, userId: target.id, isAdmin: !!makeAdmin });
});

module.exports = router;
