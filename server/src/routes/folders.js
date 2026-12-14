const express = require('express');
const { authRequired } = require('../auth');
const { insertFolder, foldersByOwner, folderById, deleteFolderStmt, addChatToFolder, removeChatFromFolder, chatsInFolder, now } = require('../db');

const router = express.Router();
router.use(authRequired);

// GET /api/folders
router.get('/folders', (req,res)=>{
  const rows = foldersByOwner.all(req.userId);
  const out = rows.map(f=>({id:f.id, title:f.title, icon:f.icon, chatIds: chatsInFolder.all(f.id).map(r=>r.chat_id)}));
  res.json(out);
});

// POST /api/folders { title, icon }
router.post('/folders', (req,res)=>{
  const {title, icon} = req.body||{};
  if(!title || title.trim().length<1) return res.status(400).json({error:'title required'});
  const r = insertFolder.run(req.userId, title.trim(), icon||'📁', now());
  res.status(201).json({id:r.lastInsertRowid, title:title.trim(), icon:icon||'📁', chatIds:[]});
});

// PUT /api/folders/:id { title, icon }
router.put('/folders/:id', (req,res)=>{
  const id=Number(req.params.id);
  const f=folderById.get(id);
  if(!f || f.owner_id!==req.userId) return res.status(404).json({error:'not found'});
  const {title, icon}=req.body||{};
  require('../db').db.prepare('UPDATE folders SET title=?, icon=? WHERE id=?').run(title||f.title, icon||f.icon, id);
  res.json({ok:true});
});

// DELETE /api/folders/:id
router.delete('/folders/:id', (req,res)=>{
  const id=Number(req.params.id);
  deleteFolderStmt.run(id, req.userId);
  res.json({ok:true});
});

// POST /api/folders/:id/chats { chatId }
router.post('/folders/:id/chats', (req,res)=>{
  const fid=Number(req.params.id);
  const {chatId}=req.body||{};
  const f=folderById.get(fid);
  if(!f || f.owner_id!==req.userId) return res.status(404).json({error:'folder not found'});
  addChatToFolder.run(fid, Number(chatId));
  res.json({ok:true});
});

// DELETE /api/folders/:id/chats/:chatId
router.delete('/folders/:id/chats/:chatId', (req,res)=>{
  const fid=Number(req.params.id);
  const cid=Number(req.params.chatId);
  removeChatFromFolder.run(fid, cid);
  res.json({ok:true});
});

module.exports = router;
