/**
 * Push via Firebase Cloud Messaging (FCM).
 * Если нет firebase-service-account.json — пуши просто логируются (сервер всё равно работает).
 */
let admin = null;
let enabled = false;
try {
  const serviceAccount = require('../firebase-service-account.json');
  admin = require('firebase-admin');
  admin.initializeApp({ credential: admin.credential.cert(serviceAccount) });
  enabled = true;
  console.log('FCM enabled');
} catch (e) {
  console.log('FCM disabled — положите firebase-service-account.json в messenger/server/ чтобы включить пуши');
}

const { tokensForChat, db } = require('./db');

// суммарный бейдж для иконки = сумма unread по всем чатам юзера
const totalUnreadForUser = db.prepare(`
  SELECT COALESCE(SUM(
    (SELECT COUNT(*) FROM messages m
     WHERE m.chat_id = c.id
       AND m.id > cm.last_read_at
       AND m.sender_id != cm.user_id
       AND m.deleted = 0)
  ), 0) AS total
  FROM chats c JOIN chat_members cm ON cm.chat_id = c.id AND cm.user_id = ?
`);

async function notifyChat(chatId, senderId, previewText, chatTitle) {
  if (!enabled) {
    console.log(`[push:mock] chat=${chatId} from=${senderId} "${previewText}" -> would push to tokens`);
    return;
  }
  // группируем токены по userId чтобы бейдж считать персонально
  const rows = db.prepare(`
    SELECT pt.user_id, pt.token
    FROM push_tokens pt
    WHERE pt.user_id IN (SELECT user_id FROM chat_members WHERE chat_id = ? AND user_id != ?)
  `).all(chatId, senderId);
  if (rows.length === 0) return;

  const byUser = new Map();
  for (const r of rows) {
    if (!byUser.has(r.user_id)) byUser.set(r.user_id, []);
    byUser.get(r.user_id).push(r.token);
  }

  for (const [userId, tokens] of byUser.entries()) {
    let totalUnread = 0;
    try { totalUnread = totalUnreadForUser.get(userId).total || 0; } catch {}
    // +1 к текущему бейджу т.к. сообщение еще не прочитано (last_read_at не обновлен)
    const badge = totalUnread + 1;
    const title = chatTitle || 'Новое сообщение';
    const body = previewText || '📎 Файл';
    try {
      const res = await admin.messaging().sendEachForMulticast({
        tokens,
        notification: { title, body },
        data: {
          chatId: String(chatId),
          senderId: String(senderId),
          badge: String(badge),
          type: 'new_message'
        },
        android: {
          priority: 'high',
          notification: {
            channelId: 'messages',
            priority: 'max',
            visibility: 'public',
            notificationCount: badge
          }
        },
        apns: {
          payload: {
            aps: {
              sound: 'default',
              badge: badge
            }
          }
        }
      });
      console.log(`[push] sent to ${tokens.length} devices user=${userId} chat=${chatId} badge=${badge}`);
      // чистим невалидные токены (переустановка приложения)
      if (res && res.responses) {
        res.responses.forEach((r, idx) => {
          if (!r.success) {
            const code = r.error && r.error.code ? String(r.error.code) : '';
            if (code.includes('not-found') || code.includes('invalid-registration') || code.includes('unregistered')) {
              try { db.prepare('DELETE FROM push_tokens WHERE token = ?').run(tokens[idx]); console.log(`[push] removed invalid token ${tokens[idx].slice(0,12)}...`); } catch {}
            }
          }
        });
      }
    } catch (e) {
      console.error('[push] error user', userId, e.message);
    }
  }
}

module.exports = { notifyChat, fcmEnabled: () => enabled };
