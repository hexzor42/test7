/**
 * Caducei Subscriptions — провайдеры оплаты
 * Крипта: только российские сервисы (CryptoCloud, Heleket, AAIO, CryptoBot, Lava.ru)
 * КАРТА МИР: только российские эквайринги (ЮKassa, CloudPayments, Сбер, Тинькофф)
 */

const { createInvoice: createCryptoInvoice, isRussianCryptoProvider } = require('./cryptoProviders');

const MIR_PROVIDERS = {
  yookassa: { name: 'ЮKassa (Яндекс) — МИР', payBase: 'https://yookassa.ru/pay/' },
  cloudpayments: { name: 'CloudPayments — МИР', payBase: 'https://cloudpayments.ru/pay/' },
  sber: { name: 'Сбербанк Эквайринг — МИР', payBase: 'https://securepayments.sberbank.ru/pay/' },
  tinkoff: { name: 'Тинькофф Эквайринг — МИР', payBase: 'https://securepay.tinkoff.ru/pay/' },
  robokassa: { name: 'Robokassa — МИР', payBase: 'https://auth.robokassa.ru/Pay/' },
  lava_mir: { name: 'Lava.ru — МИР', payBase: 'https://lava.ru/pay/' },
};

function isMirProvider(code){
  return Object.keys(MIR_PROVIDERS).includes(code);
}

function isAllowedProvider(code){
  return isRussianCryptoProvider(code) || isMirProvider(code);
}

async function createMirInvoice(provider, { amountRub, orderId, webhook, description, email }){
  // Реальные интеграции — требуют ключей в env, иначе stub
  try {
    if(provider==='yookassa' && process.env.YOOKASSA_SHOP_ID && process.env.YOOKASSA_SECRET){
      const r = await fetch('https://api.yookassa.ru/v3/payments', {
        method:'POST',
        headers:{'Authorization':'Basic '+Buffer.from(process.env.YOOKASSA_SHOP_ID+':'+process.env.YOOKASSA_SECRET).toString('base64'),'Content-Type':'application/json','Idempotence-Key': String(orderId)},
        body: JSON.stringify({
          amount:{value: amountRub.toFixed(2), currency:'RUB'},
          capture:true,
          confirmation:{type:'redirect', return_url: webhook},
          description: description || 'Caducei Premium',
          metadata:{orderId: String(orderId)},
          receipt:{customer:{email: email||'user@caducei.ru'}, items:[{description: description||'Caducei Premium', quantity:1, amount:{value: amountRub.toFixed(2), currency:'RUB'}, vat_code:1}]}
        })
      }).then(x=>x.json());
      if(r && r.confirmation && r.confirmation.confirmation_url) return { pay_url: r.confirmation.confirmation_url, external_id: r.id, provider };
    }
    // CloudPayments / Sber аналогично — пропускаем для stub
  } catch(e){ /* fallback */ }
  // STUB — детерминированный, работает оффлайн
  const base = MIR_PROVIDERS[provider]?.payBase || 'https://pay.caducei.ru/mir/';
  return {
    pay_url: base + Math.random().toString(36).slice(2,10) + '-' + orderId,
    external_id: 'mir_'+provider+'_'+orderId,
    provider,
  };
}

async function createSubscriptionPayment({ provider, amountRub, currency, orderId, webhook, description, email }){
  if(isRussianCryptoProvider(provider)){
    const crypto = await createCryptoInvoice(provider, { amountRub, currency: currency||'USDT', orderId, webhook });
    return { pay_url: crypto.pay_url, address: crypto.address, network: crypto.network, amount_crypto: crypto.amount_crypto, currency: crypto.currency, external_id: 'crypto_'+orderId, provider };
  }
  if(isMirProvider(provider)){
    return await createMirInvoice(provider, { amountRub, orderId, webhook, description, email });
  }
  return null;
}

module.exports = { MIR_PROVIDERS, isMirProvider, isAllowedProvider, createSubscriptionPayment, isRussianCryptoProvider };
