const express = require('express');
const { authRequired } = require('../auth');
const { insertCryptoInvoice, cryptoInvoiceById, cryptoInvoicesForUser, cryptoInvoicesForBot, updateCryptoInvoiceStatus, cryptoProvidersAll, botById, now, db } = require('../db');
const { createInvoice, isRussianCryptoProvider } = require('../cryptoProviders');

const router = express.Router();

// GET /api/crypto/providers — только RU крипта
router.get('/crypto/providers', authRequired, (req,res)=>{
  res.json(cryptoProvidersAll.all().map(p=>({
    code:p.code, name:p.name,
    currencies: p.code==='cryptobot' ? ['TON','BTC','ETH','USDT'] : ['BTC','USDT','ETH','TON'],
    networks: ['TRC20','BEP20','TON','BTC'],
    note: 'Только крипта • Только российские сервисы'
  })));
});

// POST /api/crypto/invoices { amountRub, currency, provider, botId?, chatId? } — создать инвойс
router.post('/crypto/invoices', authRequired, async (req,res)=>{
  const { amountRub, currency='USDT', provider='cryptocloud', botId, chatId } = req.body||{};
  const rub = Number(amountRub);
  if(!rub || rub < 10) return res.status(400).json({error:'amountRub >= 10 required'});
  if(!isRussianCryptoProvider(provider)) return res.status(400).json({error:'Только российские крипто-провайдеры: cryptocloud, heleket, aaio, cryptobot, lava_crypto'});
  if(!['BTC','USDT','ETH','TON','USDC'].includes(currency)) return res.status(400).json({error:'currency must be crypto: BTC, USDT, ETH, TON, USDC'});
  // запретить фиат
  if(['RUB','USD','EUR'].includes(provider)) return res.status(400).json({error:'Фиат запрещен — только крипта'});

  let bot = null;
  if(botId){
    bot = botById.get(Number(botId));
    if(!bot) return res.status(404).json({error:'bot not found'});
  }

  const expires = now() + 30*60*1000;
  // заглушка invoice, потом перезапишем pay_url/address от провайдера
  const stub = await createInvoice(provider, { amountRub: rub, currency, orderId: Date.now(), webhook: `${req.protocol}://${req.get('host')}/api/crypto/webhook/${provider}` });

  const r = insertCryptoInvoice.run(
    bot ? bot.id : null, req.userId, chatId ? Number(chatId) : null,
    provider, rub, Number(stub.amount_crypto), currency, stub.network, stub.address, stub.pay_url,
    'pending', now(), expires
  );
  const inv = cryptoInvoiceById.get(r.lastInsertRowid);
  // socket уведомит бота/чат
  if(bot && chatId) req.app.locals.io.to(`chat:${chatId}`).emit('crypto:invoice_created', { invoiceId: inv.id, provider, amountRub: rub, currency, chatId });
  res.status(201).json(inv);
});

// GET /api/crypto/invoices — мои инвойсы
router.get('/crypto/invoices', authRequired, (req,res)=>{
  res.json(cryptoInvoicesForUser.all(req.userId));
});

// GET /api/crypto/invoices/:id
router.get('/crypto/invoices/:id', authRequired, (req,res)=>{
  const inv = cryptoInvoiceById.get(Number(req.params.id));
  if(!inv) return res.status(404).json({error:'not found'});
  if(inv.creator_id !== req.userId){
    // бот-владелец тоже может смотреть
    const bot = inv.bot_id ? botById.get(inv.bot_id) : null;
    if(!bot || bot.owner_id !== req.userId) return res.status(403).json({error:'forbidden'});
  }
  res.json(inv);
});

// POST /api/crypto/invoices/:id/simulate-pay — эмуляция оплаты (для тестов, т.к. реальный коллбек от CryptoCloud/Heleket требует внешки)
router.post('/crypto/invoices/:id/simulate-pay', authRequired, (req,res)=>{
  const inv = cryptoInvoiceById.get(Number(req.params.id));
  if(!inv) return res.status(404).json({error:'not found'});
  if(inv.status === 'paid') return res.json(inv);
  const tx = 'tx_ru_' + Math.random().toString(36).slice(2,10) + '_' + Date.now().toString(36);
  updateCryptoInvoiceStatus.run('paid', tx, now(), inv.id);
  const upd = cryptoInvoiceById.get(inv.id);
  // уведомить чат/бота + сокет
  if(upd.chat_id) req.app.locals.io.to(`chat:${upd.chat_id}`).emit('crypto:paid', { invoiceId: upd.id, tx_hash: tx, provider: upd.provider, amountRub: upd.amount_rub });
  if(upd.bot_id) req.app.locals.io.emit('crypto:bot_paid', { botId: upd.bot_id, invoiceId: upd.id });
  res.json(upd);
});

// POST /api/crypto/webhook/:provider — реальный коллбек от российского сервиса (CryptoCloud/Heleket/AAIO)
router.post('/crypto/webhook/:provider', (req,res)=>{
  const provider = req.params.provider;
  if(!isRussianCryptoProvider(provider)) return res.status(400).json({error:'unknown provider'});
  // логируем
  try { db.prepare('INSERT INTO crypto_webhooks (provider, payload, created_at) VALUES (?, ?, ?)').run(provider, JSON.stringify(req.body), now()); } catch {}
  const { invoice_id, order_id, status, tx_hash } = req.body||{};
  const id = invoice_id || order_id;
  if(id && status === 'paid'){
    try { updateCryptoInvoiceStatus.run('paid', tx_hash||null, now(), Number(id)); } catch {}
    const inv = cryptoInvoiceById.get(Number(id));
    if(inv && inv.chat_id) req.app.locals.io.to(`chat:${inv.chat_id}`).emit('crypto:paid', { invoiceId: inv.id, provider });
  }
  res.json({ ok:true, note:'Только крипта, только RU сервисы' });
});

// GET /api/bots/:id/crypto/invoices — инвойсы бота (для владельца бота)
router.get('/bots/:id/crypto/invoices', authRequired, (req,res)=>{
  const bot = botById.get(Number(req.params.id));
  if(!bot || bot.owner_id !== req.userId) return res.status(404).json({error:'not found'});
  res.json(cryptoInvoicesForBot.all(bot.id));
});

module.exports = router;
