const express = require('express');
const { authRequired } = require('../auth');
const { storyById, insertStoryPoll, insertStoryPollOption, storyPollByStoryId, storyPollOptions, storyPollVotesAgg, hasVotedStoryPoll, insertStoryPollVote, incStoryPollOptionVotes, now } = require('../db');

const router = express.Router();

// POST /api/stories/:id/poll { question, options: ["Да","Нет"] }
router.post('/stories/:id/poll', authRequired, (req,res)=>{
  const sid = Number(req.params.id);
  const s = storyById.get(sid);
  if(!s) return res.status(404).json({error:'story not found'});
  if(s.user_id !== req.userId) return res.status(403).json({error:'only owner can add poll'});
  const { question, options } = req.body||{};
  if(!question || !Array.isArray(options) || options.length <2 || options.length>4) return res.status(400).json({error:'question and 2-4 options required'});
  const r = insertStoryPoll.run(sid, question.trim(), now());
  const pollId = r.lastInsertRowid;
  for(const o of options) insertStoryPollOption.run(pollId, String(o).trim().slice(0,30));
  const poll = { id:pollId, story_id:sid, question:question.trim(), options: storyPollOptions.all(pollId).map(o=>({id:o.id, text:o.text, votes:o.votes})) };
  req.app.locals.io.emit('story:poll:new', { storyId:sid, poll });
  res.status(201).json(poll);
});

// GET /api/stories/:id/poll
router.get('/stories/:id/poll', authRequired, (req,res)=>{
  const sid = Number(req.params.id);
  const poll = storyPollByStoryId.get(sid);
  if(!poll) return res.json(null);
  const opts = storyPollVotesAgg.all(poll.id);
  res.json({ id:poll.id, story_id:sid, question:poll.question, options: opts });
});

// POST /api/stories/:id/poll/vote { optionId }
router.post('/stories/:id/poll/vote', authRequired, (req,res)=>{
  const sid = Number(req.params.id);
  const poll = storyPollByStoryId.get(sid);
  if(!poll) return res.status(404).json({error:'no poll'});
  const { optionId } = req.body||{};
  if(!optionId) return res.status(400).json({error:'optionId required'});
  if(hasVotedStoryPoll.get(poll.id, req.userId)) return res.status(400).json({error:'already voted'});
  // verify option belongs to poll
  const opts = storyPollOptions.all(poll.id);
  if(!opts.find(o=>o.id===Number(optionId))) return res.status(400).json({error:'invalid option'});
  insertStoryPollVote.run(poll.id, req.userId, Number(optionId), now());
  incStoryPollOptionVotes.run(Number(optionId));
  const agg = storyPollVotesAgg.all(poll.id);
  req.app.locals.io.emit('story:poll:vote', { storyId:sid, pollId: poll.id, options: agg });
  req.app.locals.io.to(`user:${storyPollByStoryId.get(sid) ? require('../db').storyById.get(sid).user_id : 0}`).emit('story:poll:vote', { storyId:sid, options: agg });
  res.json({ ok:true, options: agg });
});

module.exports = router;
