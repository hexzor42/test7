const express = require('express');
const { authRequired } = require('../auth');
const { sfuRoomById, insertSfuRecording, activeRecordingForRoom, updateSfuRecording, recordingsForRoom, now } = require('../db');
const path = require('path');
const fs = require('fs');

const router = express.Router();

// POST /api/sfu/rooms/:id/record/start
router.post('/sfu/rooms/:id/record/start', authRequired, (req,res)=>{
  const rid = Number(req.params.id);
  const room = sfuRoomById.get(rid);
  if(!room) return res.status(404).json({error:'room not found'});
  if(room.status !== 'active') return res.status(400).json({error:'room not active'});
  const active = activeRecordingForRoom.get(rid, 'recording');
  if(active) return res.status(400).json({error:'already recording', recordingId: active.id});
  const r = insertSfuRecording.run(rid, req.userId, 'recording', now());
  const rec = { id:r.lastInsertRowid, room_id:rid, started_by:req.userId, status:'recording', started_at: now() };
  req.app.locals.io.to(`sfu:${rid}`).emit('sfu:recording_started', { roomId:rid, recordingId: rec.id, by: req.userId });
  req.app.locals.io.to(`chat:${room.chat_id}`).emit('sfu:recording_started', { roomId:rid });
  res.status(201).json(rec);
});

// POST /api/sfu/rooms/:id/record/stop  { duration? }
router.post('/sfu/rooms/:id/record/stop', authRequired, (req,res)=>{
  const rid = Number(req.params.id);
  const rec = activeRecordingForRoom.get(rid, 'recording');
  if(!rec) return res.status(404).json({error:'no active recording'});
  const room = sfuRoomById.get(rid);
  const duration = Number(req.body.duration) || Math.floor((now() - rec.started_at)/1000);
  // заглушка файла — в реале тут был бы MediaRecorder SFU -> /uploads/rec_...
  const fakeUrl = `/uploads/rec_sfu_${rid}_${rec.id}.webm`;
  // создадим пустой файл чтобы /uploads отдавал
  try {
    const full = path.join(__dirname,'..','..','uploads', `rec_sfu_${rid}_${rec.id}.webm`);
    if(!fs.existsSync(full)) fs.writeFileSync(full, `SFU recording room=${rid} rec=${rec.id} started_by=${rec.started_by} duration=${duration}s — stub. Replace with real SFU mixer output.`);
  } catch {}
  updateSfuRecording.run('done', fakeUrl, duration, now(), rec.id);
  req.app.locals.io.to(`sfu:${rid}`).emit('sfu:recording_stopped', { roomId:rid, recordingId: rec.id, fileUrl: fakeUrl, duration });
  res.json({ id: rec.id, fileUrl: fakeUrl, duration, status:'done' });
});

// GET /api/sfu/rooms/:id/recordings
router.get('/sfu/rooms/:id/recordings', authRequired, (req,res)=>{
  const rid = Number(req.params.id);
  res.json(recordingsForRoom.all(rid));
});

// GET /api/sfu/recordings/:id
router.get('/sfu/recordings/:id', authRequired, (req,res)=>{
  const rec = require('../db').sfuRecordingById.get(Number(req.params.id));
  if(!rec) return res.status(404).json({error:'not found'});
  res.json(rec);
});

module.exports = router;
