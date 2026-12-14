const express = require('express');
const { authRequired } = require('../auth');
const {
  chatList, chatDetail, insertChat, addMember, findDirectChat,
  memberOf, membersOf, now, chatById
} = require('../db');

const router = express.Router();
router.use(authRequired);

// GET /api/chats
router.get('/chats', (req, res) => {
  const online = new Set(req.app.locals.onlineUsers.keys());
  res.json(chatList(req.userId, online));
});

// GET /api/chats/:id
router.get('/chats/:id', (req, res) => {
  const id = Number(req.params.id);
  if (!memberOf.get(id, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const detail = chatDetail(id, new Set(req.app.locals.onlineUsers.keys()), req.userId);
  res.json(detail);
});

// POST /api/chats/direct  { userId }
router.post('/chats/direct', (req, res) => {
  const otherId = Number(req.body?.userId);
  if (!otherId || otherId === req.userId) return res.status(400).json({ error: 'Bad userId' });
  const existing = findDirectChat.get(req.userId, otherId);
  if (existing) return res.json({ id: existing.id });
  const r = insertChat.run('direct', null, null, req.userId, 0, now());
  const chatId = r.lastInsertRowid;
  addMember.run(chatId, req.userId, 'owner');
  addMember.run(chatId, otherId, 'member');
  for (const uid of [req.userId, otherId]) req.app.locals.io.to(`user:${uid}`).emit('chat:updated', { chatId });
  res.status(201).json({ id: chatId });
});

// POST /api/chats/group  { title, memberIds: number[] }
// POST /api/channels      { title }
function createChat(type, req, res) {
  const { title, memberIds, avatarUrl } = req.body || {};
  if (!title || title.trim().length < 2) return res.status(400).json({ error: 'Title required' });
  const r = insertChat.run(type, title.trim(), avatarUrl || null, req.userId, 0, now());
  const chatId = r.lastInsertRowid;
  addMember.run(chatId, req.userId, 'owner');
  for (const mid of (memberIds || [])) addMember.run(chatId, Number(mid), 'member');
  // broadcast
  const members = membersOf.all(chatId);
  for (const m of members) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated', { chatId });
  res.status(201).json({ id: chatId });
}
router.post('/chats/group', (req, res) => createChat('group', req, res));
router.post('/chats/channel', (req, res) => createChat('channel', req, res));

// POST /api/chats/:id/members  { userId }
router.post('/chats/:id/members', (req, res) => {
  const chatId = Number(req.params.id);
  const userId = Number(req.body?.userId);
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  if (!userId) return res.status(400).json({ error: 'userId required' });
  addMember.run(chatId, userId, 'member');
  req.app.locals.io.to(`chat:${chatId}`).emit('chat:member_added', { chatId, userId });
  for (const m of membersOf.all(chatId)) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated', { chatId });
  res.json({ ok: true });
});

// DELETE /api/chats/:id — удалить/выйти из чата (owner удаляет для всех, member выходит)
router.delete('/chats/:id', (req, res) => {
  const chatId = Number(req.params.id);
  if (!chatId) return res.status(400).json({ error: 'Bad id' });
  const me = memberOf.get(chatId, req.userId);
  if (!me) return res.status(403).json({ error: 'Not a member' });
  const chat = chatById.get(chatId);
  if (!chat) return res.status(404).json({ error: 'Not found' });
  const { db } = require('../db');
  if (me.role === 'owner') {
    try { db.prepare('DELETE FROM chats WHERE id=?').run(chatId); } catch(e) { return res.status(500).json({ error: e.message }); }
    req.app.locals.io.to(`chat:${chatId}`).emit('chat:deleted', { chatId });
    req.app.locals.io.emit('chat:updated', { chatId });
  } else {
    try { db.prepare('DELETE FROM chat_members WHERE chat_id=? AND user_id=?').run(chatId, req.userId); } catch(e) { return res.status(500).json({ error: e.message }); }
    req.app.locals.io.to(`chat:${chatId}`).emit('chat:member_removed', { chatId, userId: req.userId });
    req.app.locals.io.to(`user:${req.userId}`).emit('chat:updated', { chatId });
  }
  res.json({ ok: true });
});

// DELETE /api/chats/:id/members/:userId — удалить участника (owner может кикать, участник может выйти сам)
router.delete('/chats/:id/members/:userId', (req, res) => {
  const chatId = Number(req.params.id);
  const targetId = Number(req.params.userId);
  if (!chatId || !targetId) return res.status(400).json({ error: 'Bad id' });
  const me = memberOf.get(chatId, req.userId);
  if (!me) return res.status(403).json({ error: 'Not a member' });
  const chat = chatById.get(chatId);
  if (!chat) return res.status(404).json({ error: 'Chat not found' });
  if (chat.type === 'direct') return res.status(400).json({ error: 'Cannot remove from direct' });
  // только owner может кикать других, каждый может выйти сам
  if (targetId !== req.userId && me.role !== 'owner') return res.status(403).json({ error: 'Only owner can remove others' });
  // нельзя кикнуть owner
  const targetMember = memberOf.get(chatId, targetId);
  if (!targetMember) return res.status(404).json({ error: 'Target not a member' });
  if (targetMember.role === 'owner' && targetId !== req.userId) return res.status(403).json({ error: 'Cannot remove owner' });
  const { db } = require('../db');
  try { db.prepare('DELETE FROM chat_members WHERE chat_id=? AND user_id=?').run(chatId, targetId); } catch(e) { return res.status(500).json({ error: e.message }); }
  req.app.locals.io.to(`chat:${chatId}`).emit('chat:member_removed', { chatId, userId: targetId });
  // чат обновился для всех оставшихся + для кикнутого (чтобы пропал из списка)
  for (const m of membersOf.all(chatId)) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated', { chatId });
  req.app.locals.io.to(`user:${targetId}`).emit('chat:updated', { chatId });
  res.json({ ok: true });
});

module.exports = router;
