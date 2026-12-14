let transporter = null;
try {
  const nodemailer = require('nodemailer');
  const host = process.env.SMTP_HOST || 'smtp.caducei.ru';
  const port = parseInt(process.env.SMTP_PORT || '465', 10);
  const user = process.env.SMTP_USER || 'noreply@caducei.ru';
  const pass = process.env.SMTP_PASS || '7zSTDtcACD';
  const secure = port === 465; // true for 465, false for 587/25

  transporter = nodemailer.createTransport({
    host,
    port,
    secure,
    auth: { user, pass },
    tls: { rejectUnauthorized: false },
    connectionTimeout: 5000,
    greetingTimeout: 5000,
    socketTimeout: 8000,
  });

  // verify at startup (non-blocking)
  transporter.verify((err) => {
    if (err) console.warn('[mailer] SMTP verify failed:', err.message);
    else console.log('[mailer] SMTP ready', host + ':' + port, 'as', user);
  });
} catch (e) {
  console.warn('[mailer] nodemailer not installed or config error:', e.message);
}

async function sendOtpEmail(to, code) {
  const from = process.env.SMTP_FROM || process.env.SMTP_USER || 'noreply@caducei.ru';
  const subject = 'Код входа Caducei';
  const text = `Ваш код входа в Caducei: ${code}\n\nКод действует 10 минут. Никому не сообщайте его.\nЕсли вы не запрашивали код — проигнорируйте это письмо.`;
  const html = `
    <div style="font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; max-width: 480px; margin: 0 auto; padding: 24px; background: #F7F6F8; border-radius: 16px;">
      <div style="text-align:center; margin-bottom: 16px;">
        <div style="display:inline-block; width: 48px; height: 48px; background: #7561A8; border-radius: 12px; line-height: 48px; color: white; font-weight: 800; font-size: 22px;">C</div>
        <div style="font-weight:800; font-size: 18px; margin-top: 8px; color: #2D2934;">Caducei</div>
      </div>
      <h2 style="color:#2D2934; font-size:18px; margin:0 0 8px;">Ваш код входа</h2>
      <p style="color:#898391; font-size:13px; line-height: 1.5; margin:0 0 16px;">Используйте этот код для входа. Код одноразовый и действует 10 минут.</p>
      <div style="background:white; border-radius:12px; padding:16px; text-align:center; border:1px solid #ECE9EF;">
        <div style="font-size:32px; font-weight:800; letter-spacing:8px; color:#7561A8;">${code}</div>
      </div>
      <p style="color:#AAA4B1; font-size:11px; text-align:center; margin-top:16px;">Никому не сообщайте код, даже сотрудникам Caducei.<br>Если вы не запрашивали код — проигнорируйте письмо.</p>
    </div>
  `;

  if (!transporter) {
    console.log(`[mailer DEMO] to=${to} code=${code}`);
    return { demo: true };
  }
  return transporter.sendMail({ from, to, subject, text, html });
}

module.exports = { sendOtpEmail };
