const express = require('express');
const { authRequired } = require('../auth');
const { userById, userByUsername, publicUser, searchUsers, updateProfile } = require('../db');
const multer = require('multer');
const path = require('path');

const router = express.Router();

router.use(authRequired);

// GET /api/users/search?q=foo
router.get('/users/search', (req, res) => {
  const q = (req.query.q || '').trim();
  if (!q) return res.json([]);
  const like = `%${q}%`;
  const rows = searchUsers.all(req.userId, like, like);
  const online = new Set(req.app.locals.onlineUsers.keys());
  res.json(rows.map((r) => publicUser({ ...r, display_name: r.display_name }, online)));
});

// GET /api/users/:id
router.get('/users/:id', (req, res) => {
  const u = userById.get(Number(req.params.id));
  if (!u) return res.status(404).json({ error: 'Not found' });
  res.json(publicUser(u, new Set(req.app.locals.onlineUsers.keys())));
});

// GET /api/users/:id/photos
router.get('/users/:id/photos', (req, res) => {
  const uid = Number(req.params.id);
  try {
    const { photosByUser } = require('../db');
    const rows = photosByUser.all(uid);
    res.json(rows);
  } catch (e) { res.json([]); }
});

// POST /api/users/me/photos  { fileUrl }
router.post('/users/me/photos', (req, res) => {
  const { fileUrl } = req.body || {};
  if (!fileUrl) return res.status(400).json({ error: 'fileUrl required' });
  const { insertUserPhoto, now } = require('../db');
  const r = insertUserPhoto.run(req.userId, fileUrl, now());
  // also update avatar if none
  const u = userById.get(req.userId);
  if (!u.avatar_url) {
    const { db } = require('../db');
    db.prepare('UPDATE users SET avatar_url = ? WHERE id = ?').run(fileUrl, req.userId);
  }
  res.status(201).json({ id: r.lastInsertRowid, file_url: fileUrl });
});

// DELETE /api/users/me/photos/:photoId
router.delete('/users/me/photos/:photoId', (req, res) => {
  const pid = Number(req.params.photoId);
  try {
    const { photoById, deleteUserPhoto } = require('../db');
    const p = photoById.get(pid);
    if (!p) return res.status(404).json({ error: 'not found' });
    if (p.user_id !== req.userId) return res.status(403).json({ error: 'forbidden' });
    deleteUserPhoto.run(pid, req.userId);
    // if deleted was avatar, set to latest remaining
    const u = userById.get(req.userId);
    if (u.avatar_url === p.file_url) {
      const { photosByUser, db } = require('../db');
      const remaining = photosByUser.all(req.userId);
      const newAv = remaining[0]?.file_url || null;
      db.prepare('UPDATE users SET avatar_url = ? WHERE id = ?').run(newAv, req.userId);
    }
    res.json({ ok: true });
  } catch (e) { res.status(500).json({ error: e.message }); }
});

// PUT /api/users/me  { displayName, username, lastName, middleName, bio, url, avatarUrl }
router.put('/users/me', (req, res) => {
  const u = userById.get(req.userId);
  const { displayName, username, lastName, middleName, bio, url, avatarUrl } = req.body || {};
  // username unique check
  let newUsername = u.username;
  if (username !== undefined && username.trim() !== "" && username.trim() !== u.username) {
    const clean = username.trim().replace(/^@/, '').toLowerCase();
    if (!/^[a-z0-9_]{3,24}$/.test(clean)) return res.status(400).json({ error: 'username must be 3-24 a-z0-9_' });
    const exists = userByUsername.get(clean);
    if (exists && exists.id !== req.userId) return res.status(409).json({ error: 'username taken' });
    newUsername = clean;
  }
  updateProfile.run(
    displayName || u.display_name,
    avatarUrl !== undefined ? avatarUrl : u.avatar_url,
    lastName !== undefined ? lastName : u.last_name,
    middleName !== undefined ? middleName : u.middle_name,
    bio !== undefined ? bio : u.bio,
    url !== undefined ? url : u.url,
    newUsername,
    req.userId
  );
  res.json(publicUser(userById.get(req.userId)));
});

module.exports = router;
