const express = require('express');
const bcrypt = require('bcryptjs');
const { sign, authRequired } = require('../auth');
const { userByUsername, userByEmail, insertUser, userById, publicUser, now, insertOtp, getValidOtp, markOtpUsed, clearOtpForEmail } = require('../db');
const { sendOtpEmail } = require('../mailer');

const router = express.Router();

function isValidEmail(e){ return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(e||''); }

// POST /api/auth/register { username, displayName, email?, password }
router.post('/register', (req, res) => {
  const { username, displayName, email, password } = req.body || {};
  if (!username || !displayName || !password)
    return res.status(400).json({ error: 'username, displayName, password required' });
  if (username.length < 3 || password.length < 6)
    return res.status(400).json({ error: 'username≥3, password≥6' });
  if (email && !isValidEmail(email))
    return res.status(400).json({ error: 'Некорректный email' });
  if (userByUsername.get(username))
    return res.status(409).json({ error: 'Такой username уже существует' });
  if (email && userByEmail.get(email.toLowerCase()))
    return res.status(409).json({ error: 'Email уже зарегистрирован' });

  const hash = bcrypt.hashSync(password, 10);
  const normalizedEmail = email ? email.toLowerCase().trim() : null;
  const r = insertUser.run(username, displayName, normalizedEmail, hash, now());
  const user = userById.get(r.lastInsertRowid);
  res.json({ token: sign(user.id), user: publicUser(user) });
});

// POST /api/auth/login { username|email, password } — поддержка email
router.post('/login', (req, res) => {
  const { username, email, login, password } = req.body || {};
  const identifier = username || email || login;
  if (!identifier || !password)
    return res.status(400).json({ error: 'Укажите email/username и пароль' });
  let u = null;
  if (isValidEmail(identifier)) {
    u = userByEmail.get(identifier.toLowerCase());
  } else {
    u = userByUsername.get(identifier);
    if (!u) u = userByEmail.get(identifier.toLowerCase());
  }
  if (!u || !bcrypt.compareSync(password, u.password_hash))
    return res.status(401).json({ error: 'Неверный логин или пароль' });
  res.json({ token: sign(u.id), user: publicUser(u) });
});

// POST /api/auth/send-code { email } — отправить OTP на почту (не блокируем ответ)
router.post('/send-code', async (req, res) => {
  const { email } = req.body || {};
  const normalized = (email || '').toLowerCase().trim();
  if (!isValidEmail(normalized)) return res.status(400).json({ error: 'Некорректный email' });

  const code = Math.floor(100000 + Math.random() * 900000).toString();
  const created = now();
  const expires = created + 10 * 60 * 1000;

  try { clearOtpForEmail.run(normalized); } catch {}
  insertOtp.run(normalized, code, created, expires);
  console.log(`[auth] OTP ${code} -> ${normalized}`);

  // отвечаем сразу, письмо — фоном с таймаутом
  const isDebug = process.env.SMTP_DEBUG === '1';
  // в debug режиме отдаем код для теста, иначе только ok
  res.json({ ok: true, ...(isDebug ? { code } : {}) });

  // фоновая отправка (не блокирует ответ)
  sendOtpEmail(normalized, code).then(() => {
    console.log(`[auth] mail sent to ${normalized}`);
  }).catch(e => {
    console.error('[auth] send mail failed', e.message);
  });
});

// POST /api/auth/verify-code { email, code, username?, displayName? }
router.post('/verify-code', (req, res) => {
  const { email, code, username, displayName } = req.body || {};
  const normalized = (email || '').toLowerCase().trim();
  if (!isValidEmail(normalized)) return res.status(400).json({ error: 'Некорректный email' });
  if (!code || !/^\d{4,6}$/.test(code)) return res.status(400).json({ error: 'Введите код из письма' });

  const row = getValidOtp.get(normalized, code.trim(), now());
  if (!row) return res.status(400).json({ error: 'Неверный или просроченный код' });

  markOtpUsed.run(row.id);

  let user = userByEmail.get(normalized);
  if (user) {
    // существующий — просто логиним
    return res.json({ token: sign(user.id), user: publicUser(user) });
  }

  // новый — создаем аккаунт
  const baseName = (username || normalized.split('@')[0]).toLowerCase().replace(/[^a-z0-9_.-]/g, '_').slice(0, 20) || 'user';
  let finalUsername = baseName;
  let suffix = 0;
  while (userByUsername.get(finalUsername)) {
    suffix += 1;
    finalUsername = baseName.slice(0, 15) + suffix;
    if (suffix > 100) return res.status(400).json({ error: 'Не удалось создать username, укажите другой' });
  }
  const finalDisplayName = (displayName || finalUsername).trim() || finalUsername;
  // пароль — случайный, т.к. вход будет по OTP/почте
  const randomPass = Math.random().toString(36).slice(2) + code + Date.now();
  const hash = bcrypt.hashSync(randomPass, 10);
  const r = insertUser.run(finalUsername, finalDisplayName, normalized, hash, now());
  user = userById.get(r.lastInsertRowid);
  res.json({ token: sign(user.id), user: publicUser(user), created: true });
});

// GET /api/auth/me
router.get('/me', authRequired, (req, res) => {
  const u = userById.get(req.userId);
  const onlineSet = new Set(req.app.locals.onlineUsers.keys());
  res.json(publicUser(u, onlineSet));
});

module.exports = router;
