const express = require('express');
const { authRequired } = require('../auth');
const { insertCall, callById, updateCallStatus, callsForUser, memberOf, now } = require('../db');

const router = express.Router();
router.use(authRequired);

// POST /api/calls { calleeId, chatId?, type: voice|video }
router.post('/calls', (req,res)=>{
  const {calleeId, chatId, type} = req.body||{};
  const callee = Number(calleeId);
  if(!callee) return res.status(400).json({error:'calleeId required'});
  const r = insertCall.run(chatId||null, req.userId, callee, type||'voice', 'ringing', now());
  const call = callById.get(r.lastInsertRowid);
  // уведомить callee
  req.app.locals.io.to(`user:${callee}`).emit('call:incoming', call);
  req.app.locals.io.to(`user:${req.userId}`).emit('call:created', call);
  res.status(201).json(call);
});

// GET /api/calls
router.get('/calls', (req,res)=>{
  res.json(callsForUser.all(req.userId, req.userId));
});

// GET /api/calls/:id
router.get('/calls/:id', (req,res)=>{
  const c=callById.get(Number(req.params.id));
  if(!c) return res.status(404).json({error:'not found'});
  res.json(c);
});

// POST /api/calls/:id/{accept,reject,hangup}
router.post('/calls/:id/accept', (req,res)=>{
  const c=callById.get(Number(req.params.id));
  if(!c) return res.status(404).json({error:'not found'});
  if(c.callee_id!==req.userId) return res.status(403).json({error:'not callee'});
  updateCallStatus.run('active', null, null, c.id);
  const upd = callById.get(c.id);
  req.app.locals.io.to(`user:${c.caller_id}`).emit('call:accepted', upd);
  req.app.locals.io.to(`user:${c.callee_id}`).emit('call:accepted', upd);
  res.json(upd);
});
router.post('/calls/:id/reject', (req,res)=>{
  const c=callById.get(Number(req.params.id));
  if(!c) return res.status(404).json({error:'not found'});
  updateCallStatus.run('rejected', now(), 0, c.id);
  const upd=callById.get(c.id);
  req.app.locals.io.to(`user:${c.caller_id}`).emit('call:rejected', upd);
  res.json(upd);
});
router.post('/calls/:id/hangup', (req,res)=>{
  const c=callById.get(Number(req.params.id));
  if(!c) return res.status(404).json({error:'not found'});
  const dur = c.started_at ? Math.floor((now()-c.started_at)/1000) : 0;
  updateCallStatus.run('ended', now(), dur, c.id);
  const upd=callById.get(c.id);
  req.app.locals.io.to(`user:${c.caller_id}`).emit('call:ended', upd);
  req.app.locals.io.to(`user:${c.callee_id}`).emit('call:ended', upd);
  res.json(upd);
});

module.exports = router;
