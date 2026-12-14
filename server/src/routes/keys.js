const express = require('express');
const { authRequired } = require('../auth');
const { userById, updatePublicKey } = require('../db');

const router = express.Router();
router.use(authRequired);

// PUT /api/keys/me  { publicKey: "base64..." }
router.put('/keys/me', (req, res) => {
  const { publicKey } = req.body || {};
  if (!publicKey) return res.status(400).json({ error: 'publicKey required' });
  updatePublicKey.run(publicKey, req.userId);
  res.json({ ok: true });
});

// GET /api/keys/:userId
router.get('/keys/:userId', (req, res) => {
  const u = userById.get(Number(req.params.userId));
  if (!u) return res.status(404).json({ error: 'Not found' });
  res.json({ userId: u.id, publicKey: u.public_key || null });
});

// POST /api/chats/:id/encrypted { enabled: bool }
router.post('/chats/:id/encrypted', (req, res) => {
  const chatId = Number(req.params.id);
  const { enabled } = req.body || {};
  const { memberOf, setEncryptedChat } = require('../db');
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  setEncryptedChat.run(enabled ? 1 : 0, chatId);
  req.app.locals.io.to(`chat:${chatId}`).emit('chat:encrypted', { chatId, enabled: !!enabled });
  res.json({ ok: true, enabled: !!enabled });
});

// POST /api/chats/:id/keys  { userId, encryptedKey } — сохранить AES ключ чата для пользователя (зашифрован его RSA)
router.post('/chats/:id/keys', (req, res) => {
  const chatId = Number(req.params.id);
  const { userId, encryptedKey } = req.body || {};
  const { memberOf, upsertChatKey } = require('../db');
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const targetId = Number(userId);
  if (!targetId || !encryptedKey) return res.status(400).json({ error: 'userId and encryptedKey required' });
  if (!memberOf.get(chatId, targetId)) return res.status(400).json({ error: 'Target not a member' });
  upsertChatKey.run(chatId, targetId, String(encryptedKey), Date.now());
  res.json({ ok: true });
});

// GET /api/chats/:id/keys — получить свой зашифрованный AES ключ для этого чата
router.get('/chats/:id/keys', (req, res) => {
  const chatId = Number(req.params.id);
  const { memberOf, chatKeyForUser } = require('../db');
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const row = chatKeyForUser.get(chatId, req.userId);
  if (!row) return res.status(404).json({ error: 'No key' });
  res.json({ chatId, encryptedKey: row.encrypted_key });
});

module.exports = router;
