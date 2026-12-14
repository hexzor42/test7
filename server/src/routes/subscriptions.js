const express = require('express');
const { authRequired } = require('../auth');
const { allSubscriptionPlans, subscriptionPlanById, subscriptionPlanByCode, insertSubscription, subscriptionById, subscriptionsForUser, activeSubscriptionForUser, updateSubscriptionStatus, updateSubscriptionPayUrl, insertSubscriptionPayment, subscriptionPayments, userById, now } = require('../db');
const { createSubscriptionPayment, MIR_PROVIDERS, isAllowedProvider, isRussianCryptoProvider } = require('../subscriptionProviders');

const router = express.Router();

// GET /api/subscriptions/plans — список тарифов (публичный, но нужен auth для персонализации)
router.get('/subscriptions/plans', (req,res)=>{
  const plans = allSubscriptionPlans.all().map(p=>({
    id:p.id, code:p.code, title:p.title, description:p.description,
    priceRub:p.price_rub, interval:p.interval,
    features: JSON.parse(p.features||'[]'),
    isActive: !!p.is_active
  }));
  res.json(plans);
});

// GET /api/subscriptions/me — моя активная подписка
router.get('/subscriptions/me', authRequired, (req,res)=>{
  const active = activeSubscriptionForUser.get(req.userId, now());
  const history = subscriptionsForUser.all(req.userId);
  res.json({ active: active||null, history });
});

// GET /api/subscriptions/providers — доступные провайдеры для подписки (крипта + МИР)
router.get('/subscriptions/providers', authRequired, (req,res)=>{
  const crypto = [
    { code:'cryptocloud', name:'CryptoCloud (cryptocloud.plus) — РФ', method:'crypto', currencies:['BTC','USDT','ETH','TON'] },
    { code:'heleket', name:'Heleket — РФ', method:'crypto', currencies:['BTC','USDT','ETH','TON'] },
    { code:'aaio', name:'AAIO — РФ', method:'crypto', currencies:['BTC','USDT','ETH','TON'] },
    { code:'cryptobot', name:'CryptoBot @CryptoBot', method:'crypto', currencies:['TON','BTC','ETH','USDT'] },
    { code:'lava_crypto', name:'Lava.ru — крипта', method:'crypto', currencies:['BTC','USDT','ETH','TON'] },
  ];
  const mir = Object.entries(MIR_PROVIDERS).map(([code,v])=>({ code, name: v.name, method:'mir', card:'МИР', currencies:['RUB'] }));
  res.json({ crypto, mir, all:[...crypto, ...mir] });
});

// POST /api/subscriptions/subscribe { planId|planCode, provider, paymentMethod: 'crypto'|'mir', currency? }
router.post('/subscriptions/subscribe', authRequired, async (req,res)=>{
  const { planId, planCode, provider, paymentMethod, currency='USDT' } = req.body||{};
  if(!provider) return res.status(400).json({error:'provider required: выберите провайдера (МИР или крипта)'});
  if(!isAllowedProvider(provider)) return res.status(400).json({error:'Разрешён только РФ провайдер: ЮKassa/CloudPayments/Сбер/Тинькофф/Robokassa/Lava (МИР) или CryptoCloud/Heleket/AAIO/CryptoBot/Lava (крипта)'});
  const inferredMethod = ['yookassa','cloudpayments','sber','tinkoff','robokassa','lava_mir'].includes(provider) ? 'mir' : 'crypto';
  const method = paymentMethod || inferredMethod;
  if(!['crypto','mir'].includes(method)) return res.status(400).json({error:'paymentMethod must be crypto or mir'});

  let plan = null;
  if(planId) plan = subscriptionPlanById.get(Number(planId));
  else if(planCode) plan = subscriptionPlanByCode.get(String(planCode));
  if(!plan) return res.status(404).json({error:'Тариф не найден'});

  const user = userById.get(req.userId);
  const orderId = Date.now();
  const webhook = `${req.protocol}://${req.get('host')}/api/subscriptions/webhook/${provider}`;

  const payment = await createSubscriptionPayment({
    provider,
    amountRub: plan.price_rub,
    currency: method==='mir' ? 'RUB' : currency,
    orderId,
    webhook,
    description: plan.title + ' — Caducei',
    email: user.email || `user${user.id}@caducei.ru`
  });
  if(!payment) return res.status(500).json({error:'Не удалось создать платёж'});

  // Создаём подписку в pending
  const r = insertSubscription.run(
    req.userId, plan.id, 'pending', method, provider,
    plan.price_rub, method==='mir' ? 'RUB' : (payment.currency||currency),
    payment.pay_url, payment.external_id, null, null, now()
  );
  const sub = subscriptionById.get(r.lastInsertRowid);
  insertSubscriptionPayment.run(sub.id, provider, plan.price_rub, 'pending', null, JSON.stringify(payment), now());

  // socket
  req.app.locals.io.to(`user:${req.userId}`).emit('subscription:created', { subscriptionId: sub.id, planCode: plan.code, payUrl: payment.pay_url });

  res.status(201).json({
    subscription: { id: sub.id, planCode: plan.code, title: plan.title, amountRub: plan.price_rub, method, provider, status:'pending', payUrl: payment.pay_url, externalId: payment.external_id },
    payment: { pay_url: payment.pay_url, external_id: payment.external_id, provider, amountRub: plan.price_rub, currency: method==='mir' ? 'RUB' : (payment.currency||currency), address: payment.address, network: payment.network }
  });
});

// POST /api/subscriptions/:id/simulate-pay — тестовая оплата (для демо, без реальных денег)
router.post('/subscriptions/:id/simulate-pay', authRequired, (req,res)=>{
  const sub = subscriptionById.get(Number(req.params.id));
  if(!sub || sub.user_id !== req.userId) return res.status(404).json({error:'Подписка не найдена'});
  if(sub.status==='active') return res.json({ subscription: sub, message:'Уже активна' });

  const plan = subscriptionPlanById.get(sub.plan_id);
  const periodMs = plan.interval==='year' ? 365*24*3600*1000 : plan.interval==='lifetime' ? 100*365*24*3600*1000 : 30*24*3600*1000;
  const started = now();
  const expires = plan.interval==='lifetime' ? null : started + periodMs;
  updateSubscriptionStatus.run('active', started, expires, null, sub.id);
  insertSubscriptionPayment.run(sub.id, sub.provider, sub.amount_rub, 'paid', 'tx_'+Math.random().toString(36).slice(2,8), JSON.stringify({simulate:true}), now());
  const upd = subscriptionById.get(sub.id);
  req.app.locals.io.to(`user:${req.userId}`).emit('subscription:activated', { subscriptionId: sub.id, planCode: plan.code, expiresAt: expires });
  res.json({ subscription: upd, plan, message:'Оплата подтверждена — Premium активирован!' });
});

// POST /api/subscriptions/:id/cancel — отмена (не возвращает деньги, но останавливает автопродление)
router.post('/subscriptions/:id/cancel', authRequired, (req,res)=>{
  const sub = subscriptionById.get(Number(req.params.id));
  if(!sub || sub.user_id !== req.userId) return res.status(404).json({error:'Не найдено'});
  if(sub.status==='cancelled') return res.json({ subscription: sub });
  updateSubscriptionStatus.run('cancelled', sub.started_at, sub.expires_at, now(), sub.id);
  res.json({ subscription: subscriptionById.get(sub.id), message:'Подписка отменена. Доступ сохранится до конца периода.' });
});

// POST /api/subscriptions/webhook/:provider — реальный коллбек от ЮKassa/CloudPayments/крипты
router.post('/subscriptions/webhook/:provider', (req,res)=>{
  const provider = req.params.provider;
  if(!isAllowedProvider(provider)) return res.status(400).json({error:'unknown provider'});
  // логируем
  try { require('../db').db.prepare('INSERT INTO crypto_webhooks (provider, payload, created_at) VALUES (?, ?, ?)').run(provider, JSON.stringify(req.body), now()); } catch {}
  const { orderId, subscription_id, external_id, status, tx_hash } = req.body||{};
  const sid = subscription_id || external_id || orderId;
  // В реале проверяем подпись YooKassa/CloudPayments — здесь упрощено
  if(sid && (status==='succeeded' || status==='paid' || status==='completed')){
    try {
      // пытаемся найти по external_id
      let sub = null;
      if(!isNaN(Number(sid))) sub = subscriptionById.get(Number(sid));
      if(!sub) {
        try { sub = require('../db').db.prepare('SELECT * FROM subscriptions WHERE external_id=?').get(String(sid)); } catch {}
      }
      if(sub){
        const plan = subscriptionPlanById.get(sub.plan_id);
        const periodMs = plan.interval==='year' ? 365*24*3600*1000 : plan.interval==='lifetime' ? 100*365*24*3600*1000 : 30*24*3600*1000;
        const started = now();
        const expires = plan.interval==='lifetime' ? null : started + periodMs;
        updateSubscriptionStatus.run('active', started, expires, null, sub.id);
        insertSubscriptionPayment.run(sub.id, provider, sub.amount_rub, 'paid', tx_hash||null, JSON.stringify(req.body), now());
        req.app.locals.io.to(`user:${sub.user_id}`).emit('subscription:activated', { subscriptionId: sub.id, planCode: plan.code });
      }
    } catch {}
  }
  res.json({ ok:true });
});

// GET /api/subscriptions/:id — детали
router.get('/subscriptions/:id', authRequired, (req,res)=>{
  const sub = subscriptionById.get(Number(req.params.id));
  if(!sub || sub.user_id !== req.userId) return res.status(404).json({error:'Не найдено'});
  const plan = subscriptionPlanById.get(sub.plan_id);
  const payments = subscriptionPayments.all(sub.id);
  res.json({ subscription: sub, plan, payments });
});

module.exports = router;
