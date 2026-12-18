const express = require('express');
const { authRequired } = require('../auth');
const {
  memberOf, getMessages, addMessage, toggleReaction, messageById, setLastRead,
  chatById, membersOf, userById, editMessage, deleteMessage, togglePin, searchMessages,
  insertPollOption, votesForMessage, addVote, removeVotesForUser,
  setMessageMeta, getMessageMeta, insertCallbackQuery, botById
} = require('../db');
const { notifyChat } = require('../push');

const router = express.Router();
router.use(authRequired);

// GET /api/chats/:id/messages?before=&limit=
router.get('/chats/:id/messages', (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const limit = Math.min(Number(req.query.limit) || 50, 100);
  const before = req.query.before ? Number(req.query.before) : null;
  res.json(getMessages(chatId, req.userId, limit, before));
});

// GET /api/chats/:id/search?q=hello
router.get('/chats/:id/search', (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const q = (req.query.q || '').trim();
  if (!q) return res.json([]);
  res.json(searchMessages(chatId, q, req.userId, 50));
});

// TZ 2.08-2.09: поддержка альбомов (groupId), operationKey для идемпотентности, clientId в ответе (TZ 4.09)
const recentOpsMsg = new Map();
setInterval(()=>{ const now=Date.now(); for(const [k,v] of recentOpsMsg) if(now-v.ts>24*60*60*1000) recentOpsMsg.delete(k); }, 60*1000);

// POST /api/chats/:id/messages  { text, type, fileUrl, duration, replyTo, forwardFrom, isEncrypted, operationKey, clientId, groupId, pollOptions: string[] }
router.post('/chats/:id/messages', (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const { text, type, fileUrl, duration, replyTo, forwardFrom, isEncrypted, operationKey, clientId, groupId, pollOptions } = req.body || {};
  if (!text && !fileUrl && !pollOptions) return res.status(400).json({ error: 'text or fileUrl or pollOptions required' });
  // идемпотентность по ключу операции (повтор не создаёт дубль)
  if (operationKey && recentOpsMsg.has(operationKey)) {
    const cached = recentOpsMsg.get(operationKey);
    return res.status(201).json({ ...cached.msg, clientId, dedup:true });
  }
  const msgType = pollOptions ? 'poll' : (type || 'text');
  const msg = addMessage({
    chatId, senderId: req.userId, type: msgType, text, fileUrl, duration,
    replyTo: replyTo || null, forwardFrom: forwardFrom || null, isEncrypted: !!isEncrypted,
    groupId: groupId || null, clientId: clientId || null
  });
  if (operationKey) recentOpsMsg.set(operationKey, { msg: enrichPoll(msg), ts: Date.now() });
  if (pollOptions && Array.isArray(pollOptions)) {
    for (const opt of pollOptions.slice(0, 10)) insertPollOption.run(msg.id, String(opt).slice(0, 120));
  }
  if (req.body.replyMarkup) {
    try { setMessageMeta.run(msg.id, JSON.stringify(req.body.replyMarkup), 0, null); msg.replyMarkup = req.body.replyMarkup; } catch{}
  }
  const enriched = enrichPoll({ ...msg, clientId });
  req.app.locals.io.to(`chat:${chatId}`).emit('message:new', enriched);
  for (const m of membersOf.all(chatId)) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated', { chatId });
  try {
    const chat = chatById.get(chatId);
    const sender = userById.get(req.userId);
    const title = chat.type === 'direct' ? sender.display_name : (chat.title || 'Группа');
    let preview = pollOptions ? '📊 Опрос' : (msg.text || (msg.type === 'voice' ? '🎙 Голосовое' : msg.type === 'image' ? '📷 Фото' : '📎 Файл'));
    if (msg.isEncrypted) preview = "🔒 Зашифрованное сообщение";
    notifyChat(chatId, req.userId, preview, title);
  } catch (_) {}
  res.status(201).json(enriched);
});

// PUT /api/messages/:id  { text }
router.put('/messages/:id', (req, res) => {
  const msgId = Number(req.params.id);
  const { text } = req.body || {};
  const msg = messageById.get(msgId);
  if (!msg) return res.status(404).json({ error: 'Not found' });
  if (msg.sender_id !== req.userId) return res.status(403).json({ error: 'Only author can edit' });
  if (!text || !text.trim()) return res.status(400).json({ error: 'text required' });
  if (msg.deleted) return res.status(400).json({ error: 'Deleted' });
  const updated = editMessage(msgId, text.trim());
  req.app.locals.io.to(`chat:${msg.chat_id}`).emit('message:updated', enrichPoll(updated));
  res.json(enrichPoll(updated));
});

// DELETE /api/messages/:id  (soft delete)
router.delete('/messages/:id', (req, res) => {
  const msgId = Number(req.params.id);
  const msg = messageById.get(msgId);
  if (!msg) return res.status(404).json({ error: 'Not found' });
  if (msg.sender_id !== req.userId) return res.status(403).json({ error: 'Only author can delete' });
  const updated = deleteMessage(msgId);
  req.app.locals.io.to(`chat:${msg.chat_id}`).emit('message:deleted', { id: msgId, chatId: msg.chat_id });
  res.json(enrichPoll(updated));
});

// POST /api/messages/:id/forward  { targetChatId }
router.post('/messages/:id/forward', (req, res) => {
  const msgId = Number(req.params.id);
  const { targetChatId } = req.body || {};
  const target = Number(targetChatId);
  const orig = messageById.get(msgId);
  if (!orig) return res.status(404).json({ error: 'Not found' });
  if (!memberOf.get(target, req.userId)) return res.status(403).json({ error: 'Not a member of target' });
  const fwd = addMessage({
    chatId: target, senderId: req.userId, type: orig.type, text: orig.text, fileUrl: orig.file_url,
    duration: orig.duration, forwardFrom: msgId, isEncrypted: !!orig.is_encrypted
  });
  req.app.locals.io.to(`chat:${target}`).emit('message:new', enrichPoll(fwd));
  for (const m of membersOf.all(target)) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated', { chatId: target });
  res.status(201).json(enrichPoll(fwd));
});

// POST /api/messages/:id/pin
router.post('/messages/:id/pin', (req, res) => {
  const msgId = Number(req.params.id);
  const msg = messageById.get(msgId);
  if (!msg) return res.status(404).json({ error: 'Not found' });
  if (!memberOf.get(msg.chat_id, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const pinned = togglePin(msg.chat_id, msgId, req.userId);
  req.app.locals.io.to(`chat:${msg.chat_id}`).emit('message:pinned', { messageId: msgId, chatId: msg.chat_id, pinned });
  res.json({ pinned });
});

// POST /api/messages/:id/callback { data }  inline buttons
router.post('/messages/:id/callback', (req, res) => {
  const mid = Number(req.params.id);
  const msg = messageById.get(mid);
  if (!msg) return res.status(404).json({error:'not found'});
  const { data } = req.body || {};
  if (!data) return res.status(400).json({error:'data required'});
  const meta = getMessageMeta.get(mid);
  if (meta && meta.bot_id) {
    insertCallbackQuery.run(meta.bot_id, mid, req.userId, data, Date.now());
    const bot = botById.get(meta.bot_id);
    if (bot && bot.webhook_url) {
      const axios = require('axios');
      axios.post(bot.webhook_url, { callback_query:{ id: Date.now(), from:{id:req.userId}, message:{ message_id: mid, chat:{id: msg.chat_id}}, data }}).catch(()=>{});
    }
    req.app.locals.io.to(`user:${msg.sender_id}`).emit('bot:callback', { botId: meta.bot_id, messageId: mid, userId: req.userId, data });
  }
  res.json({ ok:true, text: `Вы нажали: ${data}` });
});

// GET /api/messages/:id/poll  -> options with votes
router.get('/messages/:id/poll', (req, res) => {
  const msgId = Number(req.params.id);
  const msg = messageById.get(msgId);
  if (!msg) return res.status(404).json({ error: 'Not found' });
  res.json(votesForMessage.all(msgId));
});

// POST /api/messages/:id/poll/vote  { optionId }
router.post('/messages/:id/poll/vote', (req, res) => {
  const msgId = Number(req.params.id);
  const { optionId } = req.body || {};
  if (!optionId) return res.status(400).json({ error: 'optionId required' });
  removeVotesForUser.run(msgId, req.userId);
  addVote.run(Number(optionId), req.userId);
  const votes = votesForMessage.all(msgId);
  req.app.locals.io.to(`chat:${messageById.get(msgId).chat_id}`).emit('poll:updated', { messageId: msgId, votes });
  res.json(votes);
});

function enrichPoll(msg) {
  if (msg.type === 'poll') { try { msg.poll = votesForMessage.all(msg.id); } catch {} }
  try { const meta = getMessageMeta.get(msg.id); if(meta && meta.reply_markup) msg.replyMarkup = JSON.parse(meta.reply_markup); } catch {}
  return msg;
}

// POST /api/messages/:id/reaction  { emoji }
router.post('/messages/:id/reaction', (req, res) => {
  const msgId = Number(req.params.id);
  const { emoji } = req.body || {};
  const msg = messageById.get(msgId);
  if (!msg) return res.status(404).json({ error: 'Not found' });
  if (!memberOf.get(msg.chat_id, req.userId)) return res.status(403).json({ error: 'Not a member' });
  const updated = toggleReaction(msgId, req.userId, emoji);
  req.app.locals.io.to(`chat:${msg.chat_id}`).emit('reaction:update', updated);
  res.json(updated);
});

// POST /api/chats/:id/read  { lastId }
router.post('/chats/:id/read', (req, res) => {
  const chatId = Number(req.params.id);
  const lastId = Number(req.body?.lastId) || 0;
  if (!memberOf.get(chatId, req.userId)) return res.status(403).json({ error: 'Not a member' });
  setLastRead.run(lastId, chatId, req.userId);
  // уведомить владельца, чтобы бейдж обновился
  try { req.app.locals.io.to(`user:${req.userId}`).emit('chat:updated', { chatId }); } catch(_){}
  res.json({ ok: true });
});

module.exports = router;
