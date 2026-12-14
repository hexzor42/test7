const jwt = require('jsonwebtoken');
const { SECRET } = require('./auth');
const {
  memberOf, addMessage, toggleReaction, messageById, updateLastSeen, membersOf, now, chatById, userById, editMessage, deleteMessage, togglePin
} = require('./db');
const { notifyChat } = require('./push');

module.exports = function setupSocket(io, onlineUsers) {
  io.use((socket, next) => {
    const token = socket.handshake.auth?.token || socket.handshake.query?.token;
    if (!token) return next(new Error('No token'));
    try { socket.data.userId = jwt.verify(token, SECRET).id; next(); } catch { next(new Error('Invalid token')); }
  });

  io.on('connection', (socket) => {
    const userId = socket.data.userId;
    socket.join(`user:${userId}`);
    if (!onlineUsers.has(userId)) onlineUsers.set(userId, new Set());
    onlineUsers.get(userId).add(socket.id);
    io.emit('user:status', { userId, online: true });

    socket.on('joinChat', (chatId) => { if (memberOf.get(chatId, userId)) socket.join(`chat:${chatId}`); });

    socket.on('sendMessage', (payload) => {
      const { chatId, text, type, fileUrl, duration, replyTo, forwardFrom, isEncrypted } = payload || {};
      if (!chatId || !memberOf.get(chatId, userId)) return;
      const msg = addMessage({ chatId, senderId: userId, type: type || 'text', text, fileUrl, duration, replyTo, forwardFrom, isEncrypted });
      io.to(`chat:${chatId}`).emit('message:new', msg);
      for (const m of membersOf.all(chatId)) io.to(`user:${m.id}`).emit('chat:updated', { chatId });
      try {
        const chat = chatById.get(chatId); const sender = userById.get(userId);
        const title = chat.type === 'direct' ? sender.display_name : (chat.title || 'Группа');
        let preview = msg.text || (msg.type === 'voice' ? '🎙 Голосовое' : msg.type === 'image' ? '📷 Фото' : msg.type === 'poll' ? '📊 Опрос' : '📎 Файл');
        if (msg.isEncrypted) preview = "🔒 Зашифрованное сообщение";
        if (chat.is_encrypted) preview = "🔒 Зашифрованное сообщение";
        notifyChat(chatId, userId, preview, title);
      } catch (_) {}
    });

    socket.on('editMessage', (payload) => {
      const { messageId, text } = payload || {};
      const msg = messageById.get(Number(messageId));
      if (!msg || msg.sender_id !== userId) return;
      const updated = editMessage(msg.id, String(text).trim());
      io.to(`chat:${msg.chat_id}`).emit('message:updated', updated);
    });

    socket.on('deleteMessage', (payload) => {
      const { messageId } = payload || {};
      const msg = messageById.get(Number(messageId));
      if (!msg || msg.sender_id !== userId) return;
      deleteMessage(msg.id);
      io.to(`chat:${msg.chat_id}`).emit('message:deleted', { id: msg.id, chatId: msg.chat_id });
    });

    socket.on('typing', (payload) => {
      const { chatId, isTyping } = payload || {};
      if (chatId && memberOf.get(chatId, userId)) socket.to(`chat:${chatId}`).emit('typing', { chatId, userId, isTyping: !!isTyping });
    });
    socket.on('reaction', (payload) => {
      const { messageId, emoji } = payload || {};
      const msg = messageById.get(Number(messageId));
      if (!msg || !emoji || !memberOf.get(msg.chat_id, userId)) return;
      const updated = toggleReaction(Number(messageId), userId, emoji);
      io.to(`chat:${msg.chat_id}`).emit('reaction:update', updated);
    });
    socket.on('pinMessage', (payload) => {
      const { messageId } = payload || {};
      const msg = messageById.get(Number(messageId));
      if (!msg || !memberOf.get(msg.chat_id, userId)) return;
      const pinned = togglePin(msg.chat_id, msg.id, userId);
      io.to(`chat:${msg.chat_id}`).emit('message:pinned', { messageId: msg.id, chatId: msg.chat_id, pinned });
    });

    // WebRTC signaling 1-1
    socket.on('call:offer', (p)=>{ const {calleeId, offer, callId} = p||{}; if(calleeId) io.to(`user:${calleeId}`).emit('call:offer', {callerId:userId, offer, callId}); });
    socket.on('call:answer', (p)=>{ const {callerId, answer, callId} = p||{}; if(callerId) io.to(`user:${callerId}`).emit('call:answer', {calleeId:userId, answer, callId}); });
    socket.on('call:ice', (p)=>{ const {targetId, candidate, callId}=p||{}; if(targetId) io.to(`user:${targetId}`).emit('call:ice', {fromId:userId, candidate, callId}); });
    socket.on('call:hangup', (p)=>{ const {targetId, callId}=p||{}; if(targetId) io.to(`user:${targetId}`).emit('call:hangup', {fromId:userId, callId}); });

    // SFU group calls
    socket.on('sfu:join', (p)=>{ const {roomId}=p||{}; if(roomId) { socket.join(`sfu:${roomId}`); socket.to(`sfu:${roomId}`).emit('sfu:peer_joined', {roomId, userId}); } });
    socket.on('sfu:leave', (p)=>{ const {roomId}=p||{}; if(roomId) { socket.leave(`sfu:${roomId}`); socket.to(`sfu:${roomId}`).emit('sfu:peer_left', {roomId, userId}); } });
    socket.on('sfu:offer', (p)=>{ const {roomId, targetId, offer}=p||{}; if(targetId) io.to(`user:${targetId}`).emit('sfu:offer', {roomId, fromId:userId, offer}); else io.to(`sfu:${roomId}`).emit('sfu:offer', {roomId, fromId:userId, offer}); });
    socket.on('sfu:answer', (p)=>{ const {roomId, targetId, answer}=p||{}; if(targetId) io.to(`user:${targetId}`).emit('sfu:answer', {roomId, fromId:userId, answer}); });
    socket.on('sfu:ice', (p)=>{ const {roomId, targetId, candidate}=p||{}; if(targetId) io.to(`user:${targetId}`).emit('sfu:ice', {roomId, fromId:userId, candidate}); else io.to(`sfu:${roomId}`).emit('sfu:ice', {roomId, fromId:userId, candidate}); });
    socket.on('sfu:media', (p)=>{ const {roomId, isMuted, isVideoOn}=p||{}; if(roomId) io.to(`sfu:${roomId}`).emit('sfu:media', {roomId, userId, isMuted, isVideoOn}); });

    // stories replies + polls realtime
    socket.on('story:typing', (p)=>{ const {storyId}=p||{}; socket.broadcast.emit('story:typing', {storyId, userId}); });
    socket.on('story:poll_vote', (p)=>{ const {storyId, pollId, optionId}=p||{}; if(storyId) io.to(`story:${storyId}`).emit('story:poll:vote', {storyId, pollId, optionId, userId}); });
    socket.on('story:poll:new', (p)=>{ if(p?.storyId) socket.broadcast.emit('story:poll:new', p); });
    // SFU recording
    socket.on('sfu:recording_start', (p)=>{ const {roomId}=p||{}; if(roomId) io.to(`sfu:${roomId}`).emit('sfu:recording_started', {roomId, by:userId}); });
    socket.on('sfu:recording_stop', (p)=>{ const {roomId}=p||{}; if(roomId) io.to(`sfu:${roomId}`).emit('sfu:recording_stopped', {roomId}); });
    socket.on('sfu:media', (p)=>{ const {roomId, isMuted, isVideoOn}=p||{}; if(roomId) io.to(`sfu:${roomId}`).emit('sfu:media', {roomId, userId, isMuted, isVideoOn}); });
    // crypto pay realtime
    socket.on('crypto:invoice_created', (p)=>{ const {chatId}=p||{}; if(chatId) io.to(`chat:${chatId}`).emit('crypto:invoice_created', p); });

    socket.on('disconnect', () => {
      const set = onlineUsers.get(userId);
      if (!set) return;
      set.delete(socket.id);
      if (set.size === 0) {
        onlineUsers.delete(userId);
        updateLastSeen.run(now(), userId);
        io.emit('user:status', { userId, online: false, lastSeen: now() });
      }
    });
  });
};
