const express = require('express');
const { authRequired } = require('../auth');
const { insertStoryReply, repliesForStory, insertStoryReaction, reactionsForStory, storyById, now } = require('../db');

const router = express.Router();
router.use(authRequired);

// POST /api/stories/:id/reply { text }
router.post('/stories/:id/reply', (req,res)=>{
  const sid = Number(req.params.id);
  const s = storyById.get(sid);
  if(!s) return res.status(404).json({error:'story not found'});
  const { text } = req.body||{};
  if(!text || !text.trim()) return res.status(400).json({error:'text required'});
  const r = insertStoryReply.run(sid, req.userId, text.trim(), now());
  const row = repliesForStory.all(sid).find(x=>x.id===r.lastInsertRowid);
  // уведомить автора сторис + в сокет
  req.app.locals.io.to(`user:${s.user_id}`).emit('story:reply', { storyId: sid, reply: row });
  req.app.locals.io.emit('story:reply:new', { storyId: sid, reply: row });
  res.status(201).json(row);
});

// GET /api/stories/:id/replies
router.get('/stories/:id/replies', (req,res)=>{
  const sid = Number(req.params.id);
  res.json(repliesForStory.all(sid));
});

// POST /api/stories/:id/react { emoji }
router.post('/stories/:id/react', (req,res)=>{
  const sid = Number(req.params.id);
  const { emoji } = req.body||{};
  if(!emoji) return res.status(400).json({error:'emoji required'});
  insertStoryReaction.run(sid, req.userId, emoji, now());
  const reacts = reactionsForStory.all(sid);
  req.app.locals.io.to(`user:${storyById.get(sid).user_id}`).emit('story:reaction', { storyId:sid, emoji, userId:req.userId });
  res.json(reacts);
});

// GET /api/stories/:id/reactions
router.get('/stories/:id/reactions', (req,res)=>{
  res.json(reactionsForStory.all(Number(req.params.id)));
});

module.exports = router;
