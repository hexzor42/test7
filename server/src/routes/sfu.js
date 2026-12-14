const express = require('express');
const { authRequired } = require('../auth');
const { insertSfuRoom, sfuRoomById, sfuRoomsForChat, updateSfuRoomStatus, joinSfuRoom, leaveSfuRoom, participantsForRoom, isParticipant, updateParticipantMedia, now, memberOf } = require('../db');

const router = express.Router();
router.use(authRequired);

// POST /api/sfu/rooms { chatId, title }
router.post('/sfu/rooms', (req,res)=>{
  const { chatId, title } = req.body||{};
  const cid = Number(chatId);
  if(!cid || !memberOf.get(cid, req.userId)) return res.status(403).json({error:'not member or chatId required'});
  const r = insertSfuRoom.run(cid, title||'Групповой звонок', req.userId, 'active', now());
  const room = sfuRoomById.get(r.lastInsertRowid);
  joinSfuRoom.run(room.id, req.userId, 0,0, now());
  req.app.locals.io.to(`chat:${cid}`).emit('sfu:room_created', room);
  res.status(201).json(room);
});

// GET /api/sfu/rooms?chatId=
router.get('/sfu/rooms', (req,res)=>{
  const cid = Number(req.query.chatId);
  if(!cid) return res.status(400).json({error:'chatId required'});
  res.json(sfuRoomsForChat.all(cid, 'active'));
});

// GET /api/sfu/rooms/:id
router.get('/sfu/rooms/:id', (req,res)=>{
  const room = sfuRoomById.get(Number(req.params.id));
  if(!room) return res.status(404).json({error:'not found'});
  const parts = participantsForRoom.all(room.id);
  res.json({...room, participants: parts});
});

// POST /api/sfu/rooms/:id/join
router.post('/sfu/rooms/:id/join', (req,res)=>{
  const rid = Number(req.params.id);
  const room = sfuRoomById.get(rid);
  if(!room) return res.status(404).json({error:'not found'});
  if(room.status!=='active') return res.status(400).json({error:'room ended'});
  // проверить что юзер в чате
  if(!memberOf.get(room.chat_id, req.userId)) return res.status(403).json({error:'not member'});
  joinSfuRoom.run(rid, req.userId, 0,0, now());
  const parts = participantsForRoom.all(rid);
  req.app.locals.io.to(`sfu:${rid}`).emit('sfu:participant_joined', { roomId: rid, userId: req.userId, participants: parts });
  req.app.locals.io.to(`chat:${room.chat_id}`).emit('sfu:updated', { roomId: rid });
  // сам вступил в комнату
  res.json({ ok:true, participants: parts });
});

// POST /api/sfu/rooms/:id/leave
router.post('/sfu/rooms/:id/leave', (req,res)=>{
  const rid = Number(req.params.id);
  leaveSfuRoom.run(rid, req.userId);
  const parts = participantsForRoom.all(rid);
  if(parts.length===0){
    updateSfuRoomStatus.run('ended', now(), rid);
    req.app.locals.io.to(`chat:${sfuRoomById.get(rid).chat_id}`).emit('sfu:room_ended', { roomId: rid });
  } else {
    req.app.locals.io.to(`sfu:${rid}`).emit('sfu:participant_left', { roomId: rid, userId: req.userId, participants: parts });
  }
  res.json({ ok:true });
});

// POST /api/sfu/rooms/:id/media { isMuted, isVideoOn, isScreenShare }
router.post('/sfu/rooms/:id/media', (req,res)=>{
  const rid = Number(req.params.id);
  const { isMuted, isVideoOn, isScreenShare } = req.body||{};
  if(!isParticipant.get(rid, req.userId)) return res.status(403).json({error:'not participant'});
  updateParticipantMedia.run(isMuted?1:0, isVideoOn?1:0, isScreenShare?1:0, rid, req.userId);
  req.app.locals.io.to(`sfu:${rid}`).emit('sfu:media_update', { roomId:rid, userId:req.userId, isMuted, isVideoOn, isScreenShare });
  res.json({ ok:true });
});

// POST /api/sfu/rooms/:id/end  (только создатель)
router.post('/sfu/rooms/:id/end', (req,res)=>{
  const rid = Number(req.params.id);
  const room = sfuRoomById.get(rid);
  if(!room) return res.status(404).json({error:'not found'});
  if(room.created_by !== req.userId) return res.status(403).json({error:'only creator'});
  updateSfuRoomStatus.run('ended', now(), rid);
  req.app.locals.io.to(`sfu:${rid}`).emit('sfu:room_ended', { roomId: rid });
  req.app.locals.io.to(`chat:${room.chat_id}`).emit('sfu:room_ended', { roomId: rid });
  res.json({ ok:true });
});

module.exports = router;
