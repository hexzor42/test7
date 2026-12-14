const express = require('express');
const crypto = require('crypto');
const { authRequired, SECRET } = require('../auth');
const jwt = require('jsonwebtoken');
const { insertBot, botByToken, botByUsername, botById, botsByOwner, updateBotWebhook, insertBotCommand, botCommands, userById, insertChat, addMember, addMessage, membersOf, now } = require('../db');
const axios = require('axios').create({timeout:5000});

const router = express.Router();

// POST /api/bots { username, displayName, description } -> bot with token
router.post('/bots', authRequired, (req,res)=>{
  const {username, displayName, description} = req.body||{};
  if(!username || !/^[a-z0-9_]{3,32}$/.test(username)) return res.status(400).json({error:'username 3-32 a-z0_ required'});
  if(botByUsername.get(username)) return res.status(409).json({error:'username taken'});
  const token = `${Math.floor(Math.random()*1e9)}_${crypto.randomBytes(18).toString('hex')}`;
  const r = insertBot.run(req.userId, username, displayName||username, description||'', token, now());
  // дефолт команды
  insertBotCommand.run(r.lastInsertRowid, 'start', 'Запустить бота');
  insertBotCommand.run(r.lastInsertRowid, 'help', 'Помощь');
  res.status(201).json({id:r.lastInsertRowid, username, token, displayName: displayName||username});
});

// GET /api/bots
router.get('/bots', authRequired, (req,res)=>{
  res.json(botsByOwner.all(req.userId).map(b=>({id:b.id, username:b.username, displayName:b.display_name, description:b.description, webhookUrl:b.webhook_url, token:b.token})));
});

// PUT /api/bots/:id/webhook { url }
router.put('/bots/:id/webhook', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  const b=botById.get(id);
  if(!b || b.owner_id!==req.userId) return res.status(404).json({error:'not found'});
  updateBotWebhook.run(req.body.url||null, id);
  res.json({ok:true});
});

// POST /api/bots/:id/commands { command, description }
router.post('/bots/:id/commands', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  const b=botById.get(id);
  if(!b || b.owner_id!==req.userId) return res.status(404).json({error:'not found'});
  const {command, description}=req.body||{};
  if(!command) return res.status(400).json({error:'command required'});
  insertBotCommand.run(id, command.replace('/',''), description||'');
  res.json({ok:true});
});

// GET /api/bots/:id/commands
router.get('/bots/:id/commands', authRequired, (req,res)=>{
  const id=Number(req.params.id);
  res.json(botCommands.all(id));
});

// Bot API (без JWT, по токену как в Telegram): POST /api/bot/:token/sendMessage { chatId, text, replyMarkup? }
router.post('/bot/:token/sendMessage', async (req,res)=>{
  const token=req.params.token;
  const bot=botByToken.get(token);
  if(!bot) return res.status(401).json({error:'invalid bot token'});
  const {chatId, text, replyMarkup} = req.body||{};
  const cid=Number(chatId);
  if(!cid || !text) return res.status(400).json({error:'chatId and text required'});
  const msg = addMessage({chatId:cid, senderId: bot.owner_id, type:'text', text:`🤖 ${bot.username}: ${text}`, fileUrl:null});
  if(replyMarkup){
    const { setMessageMeta } = require('../db');
    try { setMessageMeta.run(msg.id, JSON.stringify(replyMarkup), 1, bot.id); msg.replyMarkup = replyMarkup; } catch{}
  }
  if(req.app?.locals?.io) {
    req.app.locals.io.to(`chat:${cid}`).emit('message:new', {...msg, bot:true, replyMarkup});
    for(const m of membersOf.all(cid)) req.app.locals.io.to(`user:${m.id}`).emit('chat:updated',{chatId:cid});
  }
  res.json(msg);
});

// Bot inline: answer callback query
router.post('/bot/:token/answerCallbackQuery', (req,res)=>{
  const bot=botByToken.get(req.params.token);
  if(!bot) return res.status(401).json({error:'invalid'});
  const { callbackQueryId, text } = req.body||{};
  if(req.app?.locals?.io) req.app.locals.io.emit('bot:answer_callback', { botId: bot.id, callbackQueryId, text });
  res.json({ ok:true });
});

// Обработка входящих сообщений — вызывать webhook
async function triggerBotWebhooks(chatId, senderId, text){
  const allBots = require('../db').db.prepare('SELECT * FROM bots').all();
  for(const bot of allBots){
    if(!bot.webhook_url) continue;
    try {
      await axios.post(bot.webhook_url, { update_id: Date.now(), message:{ chat:{id:chatId}, from:{id:senderId}, text, bot_id: bot.id }});
    } catch(e){ /* игнор */ }
  }
  // встроенный Echo-бот демо: если текст /echo
  if(text && text.startsWith('/echo')){
    for(const bot of allBots){
      if(bot.username==='echo'){
        const reply = text.replace('/echo','').trim() || 'Эхо!';
        const msg = addMessage({chatId, senderId: bot.owner_id, type:'text', text:`🤖 echo: ${reply}`});
        // нужен io — вызовется из messages route позже, здесь просто вернём
      }
    }
  }
}

module.exports = router;
module.exports.triggerBotWebhooks = triggerBotWebhooks;
