const express = require('express');
const { authRequired } = require('../auth');
const { db, now, userById, messageById, insertReport, reportById, reportsAll, reportsByReporter, reportsPending, updateReportStatus, reportsCountPending } = require('../db');

const router = express.Router();
router.use(authRequired);

const REASONS = ['spam','scam','harassment','fake','nsfw','violence','other'];

function isAdmin(userId) {
  const u = userById.get(userId);
  return u && u.is_admin === 1;
}

// POST /api/reports — пожаловаться на аккаунт или сообщение
router.post('/reports', (req, res) => {
  const { targetType, targetUserId, targetMessageId, reason, description } = req.body || {};
  if (!['user','message'].includes(targetType)) return res.status(400).json({ error: 'targetType must be user or message' });
  if (!REASONS.includes(reason)) return res.status(400).json({ error: 'invalid reason', allowed: REASONS });
  if (targetType === 'user') {
    if (!targetUserId) return res.status(400).json({ error: 'targetUserId required' });
    const tu = userById.get(Number(targetUserId));
    if (!tu) return res.status(404).json({ error: 'target user not found' });
    if (Number(targetUserId) === req.userId) return res.status(400).json({ error: 'cannot report yourself' });
  } else {
    if (!targetMessageId) return res.status(400).json({ error: 'targetMessageId required' });
    const m = messageById.get(Number(targetMessageId));
    if (!m) return res.status(404).json({ error: 'message not found' });
  }
  const desc = description ? String(description).slice(0, 1000) : null;
  const info = insertReport.run(req.userId, targetType, targetUserId ? Number(targetUserId) : null, targetMessageId ? Number(targetMessageId) : null, reason, desc, now());
  const report = reportById.get(info.lastInsertRowid);
  res.json({ id: report.id, status: report.status, createdAt: report.created_at });
});

// GET /api/reports — мои жалобы, или все для админа
router.get('/reports', (req, res) => {
  const { mine, pendingOnly, limit=50, offset=0 } = req.query;
  const lim = Math.min(100, Number(limit)||50);
  const off = Math.max(0, Number(offset)||0);
  if (isAdmin(req.userId) && mine !== '1') {
    // админ видит все
    if (pendingOnly === '1') {
      const rows = reportsPending.all(lim);
      return res.json({ reports: rows, pendingCount: reportsCountPending.get().c, isAdmin: true });
    }
    const rows = reportsAll.all(lim, off);
    return res.json({ reports: rows, isAdmin: true });
  }
  // обычный пользователь — только свои
  const rows = reportsByReporter.all(req.userId, lim, off);
  res.json({ reports: rows, isAdmin: false });
});

// GET /api/reports/count — количество pending для бейджа админу
router.get('/reports/count', (req, res) => {
  const c = reportsCountPending.get().c;
  res.json({ pending: c });
});

// GET /api/reports/:id
router.get('/reports/:id', (req, res) => {
  const r = reportById.get(Number(req.params.id));
  if (!r) return res.status(404).json({ error: 'not found' });
  if (!isAdmin(req.userId) && r.reporter_id !== req.userId) return res.status(403).json({ error: 'forbidden' });
  res.json(r);
});

// POST /api/reports/:id/review — админ действие
router.post('/reports/:id/review', (req, res) => {
  if (!isAdmin(req.userId)) return res.status(403).json({ error: 'admin only' });
  const r = reportById.get(Number(req.params.id));
  if (!r) return res.status(404).json({ error: 'not found' });
  const { action } = req.body || {};
  if (!['reviewed','resolved','rejected'].includes(action)) return res.status(400).json({ error: 'action must be reviewed|resolved|rejected' });
  updateReportStatus.run(action, req.userId, now(), r.id);
  res.json({ ok: true, id: r.id, status: action });
});

module.exports = router;
