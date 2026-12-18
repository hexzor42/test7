const express = require('express');
const multer = require('multer');
const path = require('path');
const { authRequired } = require('../auth');
const { insertStory, storyById, storiesFeed, storiesByUser, viewStoryStmt, incStoryViews, now, userById } = require('../db');
const db = require('../db').db;

const router = express.Router();
const storage = multer.diskStorage({
  destination: path.join(__dirname, '..', '..', 'uploads'),
  filename: (req, file, cb) => cb(null, `story_${Date.now()}-${Math.random().toString(36).slice(2,6)}${path.extname(file.originalname)||'.jpg'}`)
});
const upload = multer({ storage, limits:{ fileSize: 15*1024*1024 }});

db.exec(`
CREATE TABLE IF NOT EXISTS story_audience (
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id),
  can_view INTEGER NOT NULL DEFAULT 1,
  PRIMARY KEY (story_id, user_id)
);
CREATE TABLE IF NOT EXISTS story_blocks (
  blocker_id INTEGER NOT NULL,
  blocked_id INTEGER NOT NULL,
  PRIMARY KEY (blocker_id, blocked_id)
);
CREATE TABLE IF NOT EXISTS story_archive (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  story_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  file_url TEXT NOT NULL,
  caption TEXT,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  deleted INTEGER NOT NULL DEFAULT 0
);
`);

router.post('/stories', authRequired, upload.single('file'), (req, res)=>{
  if(!req.file) return res.status(400).json({error:'file required'});
  const type = (req.file.mimetype||'').startsWith('video') ? 'video' : 'image';
  const caption = req.body.caption || null;
  const expiresIn = Math.min(Math.max(parseInt(req.body.expiresIn||req.body.expiresHours||24), 6), 48);
  const audience = req.body.audience || 'contacts';
  const created = now();
  const expires = created + expiresIn*60*60*1000;
  const r = insertStory.run(req.userId, `/uploads/${req.file.filename}`, type, caption, created, expires);
  const storyId = r.lastInsertRowid;
  try {
    if (audience === 'selected' && req.body.audienceIds) {
      const ids = JSON.parse(req.body.audienceIds);
      for (const uid of ids) db.prepare('INSERT OR IGNORE INTO story_audience (story_id, user_id, can_view) VALUES (?,?,1)').run(storyId, uid);
    }
    if (req.body.exceptions) {
      const ex = JSON.parse(req.body.exceptions);
      for (const uid of ex) db.prepare('INSERT OR REPLACE INTO story_audience (story_id, user_id, can_view) VALUES (?,?,0)').run(storyId, uid);
    }
  } catch(e){}
  const story = storyById.get(storyId);
  req.app.locals.io.emit('story:new', story);
  res.status(201).json({ ...story, expiresIn, audience });
});

router.get('/stories/feed', authRequired, (req,res)=>{
  const rows = storiesFeed.all(now());
  const map = new Map();
  for(const r of rows){
    const blocked = db.prepare('SELECT 1 FROM story_blocks WHERE blocker_id=? AND blocked_id=?').get(r.user_id, req.userId);
    if (blocked) continue;
    const acl = db.prepare('SELECT can_view FROM story_audience WHERE story_id=? AND user_id=?').get(r.id, req.userId);
    if (acl && acl.can_view === 0) continue;
    const viewed = db.prepare('SELECT 1 FROM story_views WHERE story_id=? AND viewer_id=?').get(r.id, req.userId);
    if(!map.has(r.user_id)) map.set(r.user_id, { user:{id:r.user_id, username:r.username, displayName:r.display_name, avatarUrl:r.avatar_url}, stories:[]});
    map.get(r.user_id).stories.push({id:r.id, userId:r.user_id, fileUrl:r.file_url, type:r.type, caption:r.caption, views:r.views, createdAt:r.created_at, expiresAt:r.expires_at, viewed: !!viewed});
  }
  res.json([...map.values()]);
});

router.get('/stories/:userId', authRequired, (req,res)=>{
  const uid = Number(req.params.userId);
  const blocked = db.prepare('SELECT 1 FROM story_blocks WHERE blocker_id=? AND blocked_id=?').get(uid, req.userId);
  if (blocked) return res.json([]);
  res.json(storiesByUser.all(uid, now()).filter(s=>{
    const acl = db.prepare('SELECT can_view FROM story_audience WHERE story_id=? AND user_id=?').get(s.id, req.userId);
    return !(acl && acl.can_view===0);
  }).map(s=>({id:s.id, userId:s.user_id, fileUrl:s.file_url, type:s.type, caption:s.caption, views:s.views, createdAt:s.created_at, expiresAt:s.expires_at, viewed: !!db.prepare('SELECT 1 FROM story_views WHERE story_id=? AND viewer_id=?').get(s.id, req.userId) })));
});

router.post('/stories/:id/view', authRequired, (req,res)=>{
  const id = Number(req.params.id);
  const s = storyById.get(id);
  if(!s) return res.status(404).json({error:'not found'});
  const acl = db.prepare('SELECT can_view FROM story_audience WHERE story_id=? AND user_id=?').get(id, req.userId);
  if (acl && acl.can_view===0) return res.status(403).json({error:'no access'});
  if (s.expires_at <= now()) return res.status(410).json({error:'expired'});
  const existing = db.prepare('SELECT 1 FROM story_views WHERE story_id=? AND viewer_id=?').get(id, req.userId);
  if (!existing) {
    viewStoryStmt.run(id, req.userId, now());
    incStoryViews.run(id);
    req.app.locals.io.to(`user:${req.userId}`).emit('story:viewed', { storyId: id });
  }
  res.json({ok:true, views: storyById.get(id).views});
});

router.patch('/stories/:id', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  const s=storyById.get(id);
  if(!s) return res.status(404).json({error:'not found'});
  if(s.user_id!==req.userId) return res.status(403).json({error:'only owner'});
  if (req.body.caption !== undefined) db.prepare('UPDATE stories SET caption=? WHERE id=?').run(req.body.caption, id);
  if (req.body.audience) {
    db.prepare('DELETE FROM story_audience WHERE story_id=?').run(id);
  }
  res.json(storyById.get(id));
});

router.get('/stories/:id/viewers', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  const s=storyById.get(id);
  if(!s) return res.status(404).json({error:'not found'});
  if(s.user_id!==req.userId) return res.status(403).json({error:'only owner'});
  const rows = db.prepare('SELECT u.id, u.username, u.display_name, u.avatar_url, sv.viewed_at FROM story_views sv JOIN users u ON u.id=sv.viewer_id WHERE sv.story_id=? ORDER BY sv.viewed_at DESC').all(id);
  res.json(rows);
});

router.delete('/stories/:id', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  const s=storyById.get(id);
  if(!s) return res.status(404).json({error:'not found'});
  if(s.user_id!==req.userId) return res.status(403).json({error:'only owner'});
  db.prepare('INSERT INTO story_archive (story_id, user_id, file_url, caption, created_at, expires_at) VALUES (?,?,?,?,?,?)').run(s.id, s.user_id, s.file_url, s.caption, s.created_at, s.expires_at);
  require('../db').db.prepare('DELETE FROM stories WHERE id=?').run(id);
  res.json({ok:true});
});

router.get('/stories/archive/me', authRequired, (req,res)=>{
  const rows = db.prepare('SELECT * FROM story_archive WHERE user_id=? AND deleted=0 ORDER BY created_at DESC').all(req.userId);
  res.json(rows);
});

module.exports = router;
