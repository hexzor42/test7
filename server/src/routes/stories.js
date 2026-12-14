const express = require('express');
const multer = require('multer');
const path = require('path');
const { authRequired } = require('../auth');
const { insertStory, storyById, storiesFeed, storiesByUser, viewStoryStmt, incStoryViews, now, userById } = require('../db');

const router = express.Router();
const storage = multer.diskStorage({
  destination: path.join(__dirname, '..', '..', 'uploads'),
  filename: (req, file, cb) => cb(null, `story_${Date.now()}-${Math.random().toString(36).slice(2,6)}${path.extname(file.originalname)||'.jpg'}`)
});
const upload = multer({ storage, limits:{ fileSize: 15*1024*1024 }});

// POST /api/stories  multipart file + caption
router.post('/stories', authRequired, upload.single('file'), (req, res)=>{
  if(!req.file) return res.status(400).json({error:'file required'});
  const type = (req.file.mimetype||'').startsWith('video') ? 'video' : 'image';
  const caption = req.body.caption || null;
  const created = now();
  const expires = created + 24*60*60*1000; // 24h как в Telegram Stories
  const r = insertStory.run(req.userId, `/uploads/${req.file.filename}`, type, caption, created, expires);
  const story = storyById.get(r.lastInsertRowid);
  req.app.locals.io.emit('story:new', story);
  res.status(201).json(story);
});

// GET /api/stories/feed  — все активные
router.get('/stories/feed', authRequired, (req,res)=>{
  const rows = storiesFeed.all(now());
  // группируем по юзеру для UI
  const map = new Map();
  for(const r of rows){
    if(!map.has(r.user_id)) map.set(r.user_id, { user:{id:r.user_id, username:r.username, displayName:r.display_name, avatarUrl:r.avatar_url}, stories:[]});
    map.get(r.user_id).stories.push({id:r.id, userId:r.user_id, fileUrl:r.file_url, type:r.type, caption:r.caption, views:r.views, createdAt:r.created_at, expiresAt:r.expires_at});
  }
  res.json([...map.values()]);
});

// GET /api/stories/:userId
router.get('/stories/:userId', authRequired, (req,res)=>{
  const uid = Number(req.params.userId);
  res.json(storiesByUser.all(uid, now()).map(s=>({id:s.id, userId:s.user_id, fileUrl:s.file_url, type:s.type, caption:s.caption, views:s.views, createdAt:s.created_at, expiresAt:s.expires_at})));
});

// POST /api/stories/:id/view
router.post('/stories/:id/view', authRequired, (req,res)=>{
  const id = Number(req.params.id);
  const s = storyById.get(id);
  if(!s) return res.status(404).json({error:'not found'});
  viewStoryStmt.run(id, req.userId, now());
  incStoryViews.run(id);
  res.json({ok:true, views: storyById.get(id).views});
});

// DELETE /api/stories/:id
router.delete('/stories/:id', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  const s=storyById.get(id);
  if(!s) return res.status(404).json({error:'not found'});
  if(s.user_id!==req.userId) return res.status(403).json({error:'only owner'});
  require('../db').db.prepare('DELETE FROM stories WHERE id=?').run(id);
  res.json({ok:true});
});

module.exports = router;
