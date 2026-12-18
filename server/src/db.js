const Database = require('better-sqlite3');
const path = require('path');

const db = new Database(path.join(__dirname, '..', 'data.db'));
db.pragma('journal_mode = WAL');
db.pragma('foreign_keys = ON');

db.exec(`
CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT UNIQUE NOT NULL,
  display_name TEXT NOT NULL,
  password_hash TEXT NOT NULL,
  avatar_url TEXT,
  public_key TEXT,
  email TEXT,
  is_verified INTEGER NOT NULL DEFAULT 0,
  verified_at INTEGER,
  verified_badge TEXT DEFAULT 'blue',
  is_admin INTEGER NOT NULL DEFAULT 0,
  last_seen INTEGER,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chats (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  type TEXT NOT NULL CHECK (type IN ('direct', 'group', 'channel')),
  title TEXT,
  avatar_url TEXT,
  owner_id INTEGER NOT NULL REFERENCES users(id),
  is_encrypted INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_members (
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role TEXT NOT NULL DEFAULT 'member',
  last_read_at INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (chat_id, user_id)
);

CREATE TABLE IF NOT EXISTS messages (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  sender_id INTEGER NOT NULL REFERENCES users(id),
  type TEXT NOT NULL DEFAULT 'text',
  text TEXT,
  file_url TEXT,
  duration INTEGER,
  reply_to INTEGER REFERENCES messages(id),
  forward_from INTEGER REFERENCES messages(id),
  is_encrypted INTEGER NOT NULL DEFAULT 0,
  edited_at INTEGER,
  deleted INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS reactions (
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  emoji TEXT NOT NULL,
  PRIMARY KEY (message_id, user_id, emoji)
);

CREATE TABLE IF NOT EXISTS push_tokens (
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, token)
);

CREATE TABLE IF NOT EXISTS pinned_messages (
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  pinned_by INTEGER NOT NULL REFERENCES users(id),
  pinned_at INTEGER NOT NULL,
  PRIMARY KEY (chat_id, message_id)
);

CREATE TABLE IF NOT EXISTS poll_options (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  text TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS poll_votes (
  option_id INTEGER NOT NULL REFERENCES poll_options(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  PRIMARY KEY (option_id, user_id)
);

CREATE TABLE IF NOT EXISTS stories (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  file_url TEXT NOT NULL,
  type TEXT NOT NULL DEFAULT 'image',
  caption TEXT,
  views INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS story_views (
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  viewer_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  viewed_at INTEGER NOT NULL,
  PRIMARY KEY (story_id, viewer_id)
);

CREATE TABLE IF NOT EXISTS folders (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  owner_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  icon TEXT NOT NULL DEFAULT '📁',
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS folder_chats (
  folder_id INTEGER NOT NULL REFERENCES folders(id) ON DELETE CASCADE,
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  PRIMARY KEY (folder_id, chat_id)
);

CREATE TABLE IF NOT EXISTS bots (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  owner_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  username TEXT UNIQUE NOT NULL,
  display_name TEXT NOT NULL,
  description TEXT,
  token TEXT UNIQUE NOT NULL,
  webhook_url TEXT,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS bot_commands (
  bot_id INTEGER NOT NULL REFERENCES bots(id) ON DELETE CASCADE,
  command TEXT NOT NULL,
  description TEXT NOT NULL,
  PRIMARY KEY (bot_id, command)
);

CREATE TABLE IF NOT EXISTS calls (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  chat_id INTEGER REFERENCES chats(id) ON DELETE SET NULL,
  caller_id INTEGER NOT NULL REFERENCES users(id),
  callee_id INTEGER NOT NULL REFERENCES users(id),
  type TEXT NOT NULL DEFAULT 'voice',
  status TEXT NOT NULL DEFAULT 'ringing',
  started_at INTEGER NOT NULL,
  ended_at INTEGER,
  duration INTEGER
);

-- 3.0: Stories ответы
CREATE TABLE IF NOT EXISTS story_replies (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS story_reactions (
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  emoji TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (story_id, user_id)
);

-- 3.0: Bot inline-кнопки и callback
CREATE TABLE IF NOT EXISTS messages_meta (
  message_id INTEGER PRIMARY KEY REFERENCES messages(id) ON DELETE CASCADE,
  reply_markup TEXT,
  is_bot_message INTEGER NOT NULL DEFAULT 0,
  bot_id INTEGER REFERENCES bots(id) ON DELETE SET NULL
);
CREATE TABLE IF NOT EXISTS bot_callback_queries (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  bot_id INTEGER NOT NULL REFERENCES bots(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id),
  message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
  data TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- 3.0: Group calls SFU
CREATE TABLE IF NOT EXISTS sfu_rooms (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  title TEXT,
  created_by INTEGER NOT NULL REFERENCES users(id),
  status TEXT NOT NULL DEFAULT 'active',
  created_at INTEGER NOT NULL,
  ended_at INTEGER
);
CREATE TABLE IF NOT EXISTS sfu_participants (
  room_id INTEGER NOT NULL REFERENCES sfu_rooms(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  is_muted INTEGER NOT NULL DEFAULT 0,
  is_video_on INTEGER NOT NULL DEFAULT 0,
  is_screen_share INTEGER NOT NULL DEFAULT 0,
  role TEXT NOT NULL DEFAULT 'member',
  joined_at INTEGER NOT NULL,
  PRIMARY KEY (room_id, user_id)
);

-- 3.1: Stories-опросы
CREATE TABLE IF NOT EXISTS story_polls (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  story_id INTEGER NOT NULL REFERENCES stories(id) ON DELETE CASCADE,
  question TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS story_poll_options (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  poll_id INTEGER NOT NULL REFERENCES story_polls(id) ON DELETE CASCADE,
  text TEXT NOT NULL,
  votes INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS story_poll_votes (
  poll_id INTEGER NOT NULL REFERENCES story_polls(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  option_id INTEGER NOT NULL REFERENCES story_poll_options(id) ON DELETE CASCADE,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (poll_id, user_id)
);

-- 3.1: SFU запись
CREATE TABLE IF NOT EXISTS sfu_recordings (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  room_id INTEGER NOT NULL REFERENCES sfu_rooms(id) ON DELETE CASCADE,
  started_by INTEGER NOT NULL REFERENCES users(id),
  file_url TEXT,
  status TEXT NOT NULL DEFAULT 'recording',
  duration INTEGER NOT NULL DEFAULT 0,
  started_at INTEGER NOT NULL,
  ended_at INTEGER
);

-- 3.1: Крипто-платежи (ТОЛЬКО крипта, ТОЛЬКО российские сервисы)
CREATE TABLE IF NOT EXISTS crypto_providers (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT UNIQUE NOT NULL,
  name TEXT NOT NULL,
  is_active INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS crypto_invoices (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  bot_id INTEGER REFERENCES bots(id) ON DELETE SET NULL,
  creator_id INTEGER NOT NULL REFERENCES users(id),
  chat_id INTEGER REFERENCES chats(id) ON DELETE SET NULL,
  provider TEXT NOT NULL,
  amount_rub REAL NOT NULL,
  amount_crypto REAL,
  currency TEXT NOT NULL,
  network TEXT,
  address TEXT,
  pay_url TEXT,
  status TEXT NOT NULL DEFAULT 'pending',
  tx_hash TEXT,
  created_at INTEGER NOT NULL,
  paid_at INTEGER,
  expires_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS crypto_webhooks (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  provider TEXT NOT NULL,
  payload TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS subscription_plans (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT UNIQUE NOT NULL,
  title TEXT NOT NULL,
  description TEXT NOT NULL,
  price_rub REAL NOT NULL,
  interval TEXT NOT NULL CHECK (interval IN ('month','year','lifetime')),
  features TEXT NOT NULL,
  is_active INTEGER NOT NULL DEFAULT 1,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS subscriptions (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  plan_id INTEGER NOT NULL REFERENCES subscription_plans(id),
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','active','expired','cancelled')),
  payment_method TEXT NOT NULL CHECK (payment_method IN ('crypto','mir')),
  provider TEXT NOT NULL,
  amount_rub REAL NOT NULL,
  currency TEXT,
  pay_url TEXT,
  external_id TEXT,
  started_at INTEGER,
  expires_at INTEGER,
  cancelled_at INTEGER,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS subscription_payments (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  subscription_id INTEGER NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
  provider TEXT NOT NULL,
  amount_rub REAL NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending',
  tx_hash TEXT,
  payload TEXT,
  created_at INTEGER NOT NULL
);
`);

// миграция для старых БД — добавим колонки если их нет
try { db.exec(`ALTER TABLE messages ADD COLUMN edited_at INTEGER`); } catch {}
try { db.exec(`ALTER TABLE messages ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE messages ADD COLUMN forward_from INTEGER REFERENCES messages(id)`); } catch {}
try { db.exec(`ALTER TABLE messages ADD COLUMN is_encrypted INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE chats ADD COLUMN is_encrypted INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN public_key TEXT`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN email TEXT`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN last_name TEXT`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN middle_name TEXT`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN bio TEXT`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN url TEXT`); } catch {}
try { db.exec(`CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email ON users(email)`); } catch {}
const now = () => Date.now();

// ---------------- users ----------------
const insertUser = db.prepare('INSERT INTO users (username, display_name, email, password_hash, created_at) VALUES (?, ?, ?, ?, ?)');
const userByUsername = db.prepare('SELECT * FROM users WHERE username = ?');
const userByEmail = db.prepare('SELECT * FROM users WHERE email = ?');
const userById = db.prepare('SELECT * FROM users WHERE id = ?');
const updateProfile = db.prepare('UPDATE users SET display_name = ?, avatar_url = ?, last_name = ?, middle_name = ?, bio = ?, url = ?, username = ? WHERE id = ?');
const updatePublicKey = db.prepare('UPDATE users SET public_key = ? WHERE id = ?');
const updateLastSeen = db.prepare('UPDATE users SET last_seen = ? WHERE id = ?');
const searchUsers = db.prepare(`
  SELECT id, username, display_name, avatar_url, last_name, middle_name, bio, url, last_seen, public_key, is_verified, verified_badge, verified_at, is_admin
  FROM users WHERE id != ? AND (username LIKE ? OR display_name LIKE ?)
  ORDER BY display_name LIMIT 20
`);
function publicUser(row, onlineSet) {
  if (!row) return null;
  return {
    id: row.id, username: row.username, displayName: row.display_name,
    email: row.email || null,
    avatarUrl: row.avatar_url || null, lastName: row.last_name || null, middleName: row.middle_name || null, bio: row.bio || null, url: row.url || null,
    lastSeen: row.last_seen || null,
    publicKey: row.public_key || null,
    isVerified: !!row.is_verified,
    verifiedBadge: row.verified_badge || 'blue',
    verifiedAt: row.verified_at || null,
    isAdmin: !!row.is_admin,
    online: onlineSet ? onlineSet.has(row.id) : false,
  };
}

// ---------------- chats ----------------
const insertChat = db.prepare('INSERT INTO chats (type, title, avatar_url, owner_id, is_encrypted, created_at) VALUES (?, ?, ?, ?, ?, ?)');
const addMember = db.prepare('INSERT OR IGNORE INTO chat_members (chat_id, user_id, role) VALUES (?, ?, ?)');
const chatById = db.prepare('SELECT * FROM chats WHERE id = ?');
const memberOf = db.prepare('SELECT * FROM chat_members WHERE chat_id = ? AND user_id = ?');
const membersOf = db.prepare(`SELECT u.id, u.username, u.display_name, u.avatar_url, u.last_name, u.middle_name, u.bio, u.url, u.last_seen, u.public_key, u.is_verified, u.verified_badge, u.verified_at, u.is_admin, cm.role, cm.last_read_at FROM chat_members cm JOIN users u ON u.id = cm.user_id WHERE cm.chat_id = ?`);
const findDirectChat = db.prepare(`SELECT c.id FROM chats c JOIN chat_members m1 ON m1.chat_id = c.id AND m1.user_id = ? JOIN chat_members m2 ON m2.chat_id = c.id AND m2.user_id = ? WHERE c.type = 'direct' LIMIT 1`);
const setEncryptedChat = db.prepare('UPDATE chats SET is_encrypted = ? WHERE id = ?');
const chatListRows = db.prepare(`
  SELECT c.id, c.type, c.title, c.avatar_url, c.owner_id, c.is_encrypted, c.created_at,
    (SELECT text FROM messages m WHERE m.chat_id = c.id AND m.deleted = 0 ORDER BY m.id DESC LIMIT 1) AS last_text,
    (SELECT type FROM messages m WHERE m.chat_id = c.id AND m.deleted = 0 ORDER BY m.id DESC LIMIT 1) AS last_type,
    (SELECT created_at FROM messages m WHERE m.chat_id = c.id ORDER BY m.id DESC LIMIT 1) AS last_at,
    (SELECT COUNT(*) FROM messages m WHERE m.chat_id = c.id AND m.id > cm.last_read_at AND m.sender_id != ? AND m.deleted = 0) AS unread,
    (SELECT COUNT(*) FROM pinned_messages pm WHERE pm.chat_id = c.id) AS pinned_count
  FROM chats c JOIN chat_members cm ON cm.chat_id = c.id AND cm.user_id = ?
  ORDER BY COALESCE(last_at, c.created_at) DESC
`);
const setLastRead = db.prepare('UPDATE chat_members SET last_read_at = MAX(last_read_at, ?) WHERE chat_id = ? AND user_id = ?');

function chatList(userId, onlineSet) {
  const rows = chatListRows.all(userId, userId);
  return rows.map((r) => {
    let title = r.title; let otherUser = null;
    if (r.type === 'direct') {
      const other = membersOf.all(r.id).find((m) => m.id !== userId);
      if (other) { title = other.display_name; otherUser = publicUser(other, onlineSet); }
    }
    // Для E2E чатов не светим шифртекст в превью — показываем заглушку
    let lastText = r.last_text || null;
    if (r.is_encrypted && lastText) lastText = "🔒 Зашифрованное сообщение";
    else if (r.last_type === 'image' && lastText == null) lastText = "📷 Фото";
    else if (r.last_type === 'voice' && lastText == null) lastText = "🎙 Голосовое";
    else if (r.last_type === 'file' && lastText == null) lastText = "📎 Файл";
    return {
      id: r.id, type: r.type, title, avatarUrl: r.avatar_url || null,
      isEncrypted: !!r.is_encrypted, lastText, lastType: r.last_type || null,
      lastAt: r.last_at || r.created_at, unread: r.unread, pinnedCount: r.pinned_count, otherUser,
    };
  });
}
function chatDetail(chatId, onlineSet, viewerId = null) {
  const c = chatById.get(chatId);
  if (!c) return null;
  const members = membersOf.all(chatId).map((m) => ({ ...publicUser(m, onlineSet), role: m.role, lastReadAt: m.last_read_at }));
  const pinned = db.prepare('SELECT message_id FROM pinned_messages WHERE chat_id = ? ORDER BY pinned_at DESC').all(chatId).map(r=>r.message_id);
  // unread для текущего пользователя
  let unread = 0;
  if (viewerId != null) {
    try {
      const lr = db.prepare('SELECT last_read_at FROM chat_members WHERE chat_id=? AND user_id=?').get(chatId, viewerId);
      const lastRead = lr ? lr.last_read_at : 0;
      const row = db.prepare('SELECT COUNT(*) as c FROM messages WHERE chat_id=? AND id > ? AND sender_id != ? AND deleted=0').get(chatId, lastRead, viewerId);
      unread = row ? row.c : 0;
    } catch {}
  }
  // детальная инфа о закрепах (для полупрозрачного баннера)
  let pinnedMessages = [];
  if (pinned.length) {
    try {
      const placeholders = pinned.map(()=>'?').join(',');
      const rows = db.prepare(`SELECT * FROM messages WHERE id IN (${placeholders})`).all(...pinned);
      pinnedMessages = withReactions(rows, viewerId || 0);
    } catch {}
  }
  return {
    id: c.id, type: c.type, title: c.title, avatarUrl: c.avatar_url || null,
    ownerId: c.owner_id, isEncrypted: !!c.is_encrypted, createdAt: c.created_at, members, pinnedMessageIds: pinned,
    unread, pinnedMessages,
  };
}

// Миграция для TZ 02/04: groupId + clientId + operationKey
try { db.prepare("ALTER TABLE messages ADD COLUMN group_id TEXT").run(); } catch(_){}
try { db.prepare("ALTER TABLE messages ADD COLUMN client_id TEXT").run(); } catch(_){}
try { db.prepare("ALTER TABLE messages ADD COLUMN operation_key TEXT").run(); } catch(_){}

// ---------------- messages ----------------
const insertMessage = db.prepare(`INSERT INTO messages (chat_id, sender_id, type, text, file_url, duration, reply_to, forward_from, is_encrypted, group_id, client_id, operation_key, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`);
const messageById = db.prepare('SELECT * FROM messages WHERE id = ?');
const messagesPage = db.prepare(`SELECT * FROM messages WHERE chat_id = ? AND (? IS NULL OR id < ?) ORDER BY id DESC LIMIT ?`);
const reactionsForChat = db.prepare(`SELECT r.message_id, r.emoji, r.user_id FROM reactions r JOIN messages m ON m.id = r.message_id WHERE m.chat_id = ?`);
const getPinForMessage = db.prepare('SELECT 1 FROM pinned_messages WHERE chat_id = ? AND message_id = ?');

function withReactions(rows, viewerId) {
  if (rows.length === 0) return [];
  const byMsg = new Map();
  for (const r of reactionsForChat.all(rows[0].chat_id)) {
    if (!byMsg.has(r.message_id)) byMsg.set(r.message_id, new Map());
    const em = byMsg.get(r.message_id);
    if (!em.has(r.emoji)) em.set(r.emoji, { emoji: r.emoji, count: 0, mine: false });
    const entry = em.get(r.emoji);
    entry.count += 1;
    if (r.user_id === viewerId) entry.mine = true;
  }
  // meta for inline keyboards
  const metaById = new Map();
  try {
    const ids = rows.map(r=>r.id);
    if(ids.length){
      const placeholders = ids.map(()=>'?').join(',');
      const metas = db.prepare(`SELECT * FROM messages_meta WHERE message_id IN (${placeholders})`).all(...ids);
      for(const mm of metas) metaById.set(mm.message_id, mm);
    }
  } catch {}
  return rows.map((m) => {
    const meta = metaById.get(m.id);
    let replyMarkup = null;
    if(meta && meta.reply_markup) try{ replyMarkup = JSON.parse(meta.reply_markup)} catch{}
    return {
      id: m.id, chatId: m.chat_id, senderId: m.sender_id, type: m.type,
      text: m.deleted ? null : m.text, fileUrl: m.deleted ? null : m.file_url,
      duration: m.duration, replyTo: m.reply_to, forwardFrom: m.forward_from || null,
      isEncrypted: !!m.is_encrypted, groupId: m.group_id || null, clientId: m.client_id || null, operationKey: m.operation_key || null,
      editedAt: m.edited_at || null, deleted: !!m.deleted,
      isPinned: !!getPinForMessage.get(m.chat_id, m.id),
      createdAt: m.created_at,
      replyMarkup,
      reactions: [...(byMsg.get(m.id)?.values() || [])],
    };
  });
}
function getMessages(chatId, viewerId, limit = 50, before = null) {
  const rows = messagesPage.all(chatId, before, before, limit).reverse();
  return withReactions(rows, viewerId);
}
function addMessage({ chatId, senderId, type = 'text', text = null, fileUrl = null, duration = null, replyTo = null, forwardFrom = null, isEncrypted = false, groupId = null, clientId = null, operationKey = null }) {
  const info = insertMessage.run(chatId, senderId, type, text, fileUrl, duration, replyTo, forwardFrom, isEncrypted ? 1 : 0, groupId, clientId, operationKey, now());
  return withReactions([messageById.get(info.lastInsertRowid)], senderId)[0];
}
const hasReaction = db.prepare('SELECT 1 FROM reactions WHERE message_id = ? AND user_id = ? AND emoji = ?');
const insertReaction = db.prepare('INSERT INTO reactions (message_id, user_id, emoji) VALUES (?, ?, ?)');
const deleteReaction = db.prepare('DELETE FROM reactions WHERE message_id = ? AND user_id = ? AND emoji = ?');
function toggleReaction(messageId, userId, emoji) {
  if (hasReaction.get(messageId, userId, emoji)) deleteReaction.run(messageId, userId, emoji);
  else insertReaction.run(messageId, userId, emoji);
  return withReactions([messageById.get(messageId)], userId)[0];
}
const updateMessageText = db.prepare('UPDATE messages SET text = ?, edited_at = ? WHERE id = ?');
function editMessage(messageId, newText) {
  updateMessageText.run(newText, now(), messageId);
  const m = messageById.get(messageId);
  return withReactions([m], m.sender_id)[0];
}
const softDelete = db.prepare('UPDATE messages SET deleted = 1, text = NULL, file_url = NULL WHERE id = ?');
function deleteMessage(messageId) {
  softDelete.run(messageId);
  const m = messageById.get(messageId);
  return withReactions([m], m.sender_id)[0];
}
const pinStmt = db.prepare('INSERT OR IGNORE INTO pinned_messages (chat_id, message_id, pinned_by, pinned_at) VALUES (?, ?, ?, ?)');
const unpinStmt = db.prepare('DELETE FROM pinned_messages WHERE chat_id = ? AND message_id = ?');
function togglePin(chatId, messageId, userId) {
  if (getPinForMessage.get(chatId, messageId)) { unpinStmt.run(chatId, messageId); return false; }
  else { pinStmt.run(chatId, messageId, userId, now()); return true; }
}
const searchInChat = db.prepare(`SELECT * FROM messages WHERE chat_id = ? AND deleted = 0 AND (text LIKE ? OR file_url LIKE ?) ORDER BY id DESC LIMIT ?`);
function searchMessages(chatId, q, viewerId, limit=50) {
  const like = `%${q}%`;
  const rows = searchInChat.all(chatId, like, like, limit).reverse();
  return withReactions(rows, viewerId);
}

// poll helpers
const insertPollOption = db.prepare('INSERT INTO poll_options (message_id, text) VALUES (?, ?)');
const votesForMessage = db.prepare(`SELECT po.id as optionId, po.text, COUNT(pv.user_id) as votes, GROUP_CONCAT(pv.user_id) as voters FROM poll_options po LEFT JOIN poll_votes pv ON pv.option_id = po.id WHERE po.message_id = ? GROUP BY po.id`);
const addVote = db.prepare('INSERT OR IGNORE INTO poll_votes (option_id, user_id) VALUES (?, ?)');
const removeVotesForUser = db.prepare('DELETE FROM poll_votes WHERE option_id IN (SELECT id FROM poll_options WHERE message_id = ?) AND user_id = ?');

// stories
const insertStory = db.prepare('INSERT INTO stories (user_id, file_url, type, caption, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?)');
const storyById = db.prepare('SELECT * FROM stories WHERE id = ?');
const storiesFeed = db.prepare(`SELECT s.*, u.username, u.display_name, u.avatar_url FROM stories s JOIN users u ON u.id = s.user_id WHERE s.expires_at > ? ORDER BY s.created_at DESC LIMIT 50`);
const storiesByUser = db.prepare('SELECT * FROM stories WHERE user_id = ? AND expires_at > ? ORDER BY created_at DESC');
const viewStoryStmt = db.prepare('INSERT OR IGNORE INTO story_views (story_id, viewer_id, viewed_at) VALUES (?, ?, ?)');
const incStoryViews = db.prepare('UPDATE stories SET views = views + 1 WHERE id = ?');
const deleteExpiredStories = db.prepare('DELETE FROM stories WHERE expires_at <= ?');
setInterval(()=>{ try{ deleteExpiredStories.run(now()) } catch{} }, 60*1000);

// folders
const insertFolder = db.prepare('INSERT INTO folders (owner_id, title, icon, created_at) VALUES (?, ?, ?, ?)');
const foldersByOwner = db.prepare('SELECT * FROM folders WHERE owner_id = ? ORDER BY created_at ASC');
const folderById = db.prepare('SELECT * FROM folders WHERE id = ?');
const deleteFolderStmt = db.prepare('DELETE FROM folders WHERE id = ? AND owner_id = ?');
const addChatToFolder = db.prepare('INSERT OR IGNORE INTO folder_chats (folder_id, chat_id) VALUES (?, ?)');
const removeChatFromFolder = db.prepare('DELETE FROM folder_chats WHERE folder_id = ? AND chat_id = ?');
const chatsInFolder = db.prepare('SELECT chat_id FROM folder_chats WHERE folder_id = ?');
const foldersForChat = db.prepare('SELECT folder_id FROM folder_chats WHERE chat_id = ?');

// bots
const insertBot = db.prepare('INSERT INTO bots (owner_id, username, display_name, description, token, created_at) VALUES (?, ?, ?, ?, ?, ?)');
const botByToken = db.prepare('SELECT * FROM bots WHERE token = ?');
const botByUsername = db.prepare('SELECT * FROM bots WHERE username = ?');
const botById = db.prepare('SELECT * FROM bots WHERE id = ?');
const botsByOwner = db.prepare('SELECT * FROM bots WHERE owner_id = ?');
const updateBotWebhook = db.prepare('UPDATE bots SET webhook_url = ? WHERE id = ?');
const insertBotCommand = db.prepare('INSERT OR REPLACE INTO bot_commands (bot_id, command, description) VALUES (?, ?, ?)');
const botCommands = db.prepare('SELECT command, description FROM bot_commands WHERE bot_id = ?');

// calls
const insertCall = db.prepare('INSERT INTO calls (chat_id, caller_id, callee_id, type, status, started_at) VALUES (?, ?, ?, ?, ?, ?)');
const callById = db.prepare('SELECT * FROM calls WHERE id = ?');
const updateCallStatus = db.prepare('UPDATE calls SET status = ?, ended_at = ?, duration = ? WHERE id = ?');
const callsForUser = db.prepare('SELECT * FROM calls WHERE caller_id = ? OR callee_id = ? ORDER BY started_at DESC LIMIT 20');

// 3.0 stories replies
const insertStoryReply = db.prepare('INSERT INTO story_replies (story_id, user_id, text, created_at) VALUES (?, ?, ?, ?)');
const repliesForStory = db.prepare('SELECT r.*, u.username, u.display_name, u.avatar_url FROM story_replies r JOIN users u ON u.id = r.user_id WHERE r.story_id = ? ORDER BY r.created_at ASC');
const insertStoryReaction = db.prepare('INSERT OR REPLACE INTO story_reactions (story_id, user_id, emoji, created_at) VALUES (?, ?, ?, ?)');
const reactionsForStory = db.prepare('SELECT emoji, COUNT(*) as cnt FROM story_reactions WHERE story_id = ? GROUP BY emoji');
const storyReactionByUser = db.prepare('SELECT emoji FROM story_reactions WHERE story_id = ? AND user_id = ?');

// 3.0 bot inline
const setMessageMeta = db.prepare('INSERT OR REPLACE INTO messages_meta (message_id, reply_markup, is_bot_message, bot_id) VALUES (?, ?, ?, ?)');
const getMessageMeta = db.prepare('SELECT * FROM messages_meta WHERE message_id = ?');
const insertCallbackQuery = db.prepare('INSERT INTO bot_callback_queries (bot_id, message_id, user_id, data, created_at) VALUES (?, ?, ?, ?, ?)');
const callbacksForBot = db.prepare('SELECT * FROM bot_callback_queries WHERE bot_id = ? ORDER BY created_at DESC LIMIT 20');

// 3.0 SFU
const insertSfuRoom = db.prepare('INSERT INTO sfu_rooms (chat_id, title, created_by, status, created_at) VALUES (?, ?, ?, ?, ?)');
const sfuRoomById = db.prepare('SELECT * FROM sfu_rooms WHERE id = ?');
const sfuRoomsForChat = db.prepare('SELECT * FROM sfu_rooms WHERE chat_id = ? AND status = ? ORDER BY created_at DESC');
const updateSfuRoomStatus = db.prepare('UPDATE sfu_rooms SET status = ?, ended_at = ? WHERE id = ?');
const joinSfuRoom = db.prepare('INSERT OR REPLACE INTO sfu_participants (room_id, user_id, is_muted, is_video_on, joined_at) VALUES (?, ?, ?, ?, ?)');
const leaveSfuRoom = db.prepare('DELETE FROM sfu_participants WHERE room_id = ? AND user_id = ?');
const participantsForRoom = db.prepare('SELECT p.*, u.username, u.display_name, u.avatar_url FROM sfu_participants p JOIN users u ON u.id = p.user_id WHERE p.room_id = ?');
const isParticipant = db.prepare('SELECT 1 FROM sfu_participants WHERE room_id = ? AND user_id = ?');
const updateParticipantMedia = db.prepare('UPDATE sfu_participants SET is_muted = ?, is_video_on = ?, is_screen_share = ? WHERE room_id = ? AND user_id = ?');

// 3.1 stories-опросы
const insertStoryPoll = db.prepare('INSERT INTO story_polls (story_id, question, created_at) VALUES (?, ?, ?)');
const insertStoryPollOption = db.prepare('INSERT INTO story_poll_options (poll_id, text) VALUES (?, ?)');
const storyPollByStoryId = db.prepare('SELECT * FROM story_polls WHERE story_id = ?');
const storyPollOptions = db.prepare('SELECT * FROM story_poll_options WHERE poll_id = ?');
const storyPollVotesAgg = db.prepare(`SELECT o.id, o.text, COUNT(v.user_id) as votes FROM story_poll_options o LEFT JOIN story_poll_votes v ON v.option_id=o.id WHERE o.poll_id=? GROUP BY o.id`);
const hasVotedStoryPoll = db.prepare('SELECT 1 FROM story_poll_votes WHERE poll_id=? AND user_id=?');
const insertStoryPollVote = db.prepare('INSERT INTO story_poll_votes (poll_id, user_id, option_id, created_at) VALUES (?, ?, ?, ?)');
const incStoryPollOptionVotes = db.prepare('UPDATE story_poll_options SET votes=votes+1 WHERE id=?');

// 3.1 SFU запись
const insertSfuRecording = db.prepare('INSERT INTO sfu_recordings (room_id, started_by, status, started_at) VALUES (?, ?, ?, ?)');
const sfuRecordingById = db.prepare('SELECT * FROM sfu_recordings WHERE id=?');
const activeRecordingForRoom = db.prepare('SELECT * FROM sfu_recordings WHERE room_id=? AND status=? LIMIT 1');
const updateSfuRecording = db.prepare('UPDATE sfu_recordings SET status=?, file_url=?, duration=?, ended_at=? WHERE id=?');
const recordingsForRoom = db.prepare('SELECT * FROM sfu_recordings WHERE room_id=? ORDER BY started_at DESC');

// 3.1 крипто-платежи (только RU сервисы)
const seedCryptoProviders = db.prepare(`INSERT OR IGNORE INTO crypto_providers (id, code, name) VALUES (?, ?, ?)`);
try {
  seedCryptoProviders.run(1, 'cryptocloud', 'CryptoCloud (cryptocloud.plus) — РФ');
  seedCryptoProviders.run(2, 'heleket', 'Heleket (ex B2BinPay) — РФ');
  seedCryptoProviders.run(3, 'aaio', 'AAIO — РФ (крипта)');
  seedCryptoProviders.run(4, 'cryptobot', 'CryptoBot @CryptoBot — Telegram (RU)');
  seedCryptoProviders.run(5, 'lava_crypto', 'Lava.ru — РФ (крипта)');
} catch {}
const insertCryptoInvoice = db.prepare('INSERT INTO crypto_invoices (bot_id, creator_id, chat_id, provider, amount_rub, amount_crypto, currency, network, address, pay_url, status, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)');
const cryptoInvoiceById = db.prepare('SELECT * FROM crypto_invoices WHERE id=?');
const cryptoInvoicesForUser = db.prepare('SELECT * FROM crypto_invoices WHERE creator_id=? ORDER BY created_at DESC LIMIT 20');
const cryptoInvoicesForBot = db.prepare('SELECT * FROM crypto_invoices WHERE bot_id=? ORDER BY created_at DESC LIMIT 20');
const updateCryptoInvoiceStatus = db.prepare('UPDATE crypto_invoices SET status=?, tx_hash=?, paid_at=? WHERE id=?');
const cryptoProvidersAll = db.prepare('SELECT * FROM crypto_providers WHERE is_active=1');

// subscriptions — seed + helpers
const seedSubscriptionPlans = db.prepare(`INSERT OR IGNORE INTO subscription_plans (id, code, title, description, price_rub, interval, features, is_active, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`);
try {
  const featsMonth = JSON.stringify(["Без рекламы","Увеличенный лимит файлов до 4 ГБ","Эксклюзивные стикеры и эмодзи","Расшифровка голосовых","Приоритетная поддержка","Значок Premium ★"]);
  const featsYear = JSON.stringify(["Всё из Premium месяц","Экономия 33% — 199 ₽/мес","Ранний доступ к новинкам","Безлимитные папки (20)","Перевод сообщений"]);
  const featsBusiness = JSON.stringify(["Всё из Premium","Для команд до 50 чел","Продвинутые боты и аналитика","Белая метка (white label)","Приоритетные SFU до 100 участников","Менеджер поддержки"]);
  const featsLife = JSON.stringify(["Пожизненный доступ","Все будущие функции","Значок Founder ★","One-time платёж"]);
  seedSubscriptionPlans.run(1, 'premium_month', 'Caducei Premium', 'На месяц — попробуй без риска', 299, 'month', featsMonth, 1, now());
  seedSubscriptionPlans.run(2, 'premium_year', 'Caducei Premium Год', 'Выгоднее на 33% — всего 199 ₽/мес', 2390, 'year', featsYear, 1, now());
  seedSubscriptionPlans.run(3, 'business', 'Caducei Business', 'Для команд и бизнеса', 599, 'month', featsBusiness, 1, now());
  seedSubscriptionPlans.run(4, 'premium_lifetime', 'Caducei Lifetime', 'Пожизненный — один раз и навсегда', 8990, 'lifetime', featsLife, 1, now());
} catch {}
const allSubscriptionPlans = db.prepare('SELECT * FROM subscription_plans WHERE is_active=1 ORDER BY price_rub ASC');
const subscriptionPlanById = db.prepare('SELECT * FROM subscription_plans WHERE id=?');
const subscriptionPlanByCode = db.prepare('SELECT * FROM subscription_plans WHERE code=?');
const insertSubscription = db.prepare('INSERT INTO subscriptions (user_id, plan_id, status, payment_method, provider, amount_rub, currency, pay_url, external_id, started_at, expires_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)');
const subscriptionById = db.prepare('SELECT * FROM subscriptions WHERE id=?');
const subscriptionsForUser = db.prepare('SELECT s.*, p.title as plan_title, p.code as plan_code FROM subscriptions s JOIN subscription_plans p ON p.id=s.plan_id WHERE s.user_id=? ORDER BY s.created_at DESC');
const activeSubscriptionForUser = db.prepare(`SELECT s.*, p.title as plan_title FROM subscriptions s JOIN subscription_plans p ON p.id=s.plan_id WHERE s.user_id=? AND s.status='active' AND (s.expires_at IS NULL OR s.expires_at > ?) ORDER BY s.expires_at DESC LIMIT 1`);
const updateSubscriptionStatus = db.prepare('UPDATE subscriptions SET status=?, started_at=?, expires_at=?, cancelled_at=? WHERE id=?');
const updateSubscriptionPayUrl = db.prepare('UPDATE subscriptions SET pay_url=?, external_id=? WHERE id=?');
const insertSubscriptionPayment = db.prepare('INSERT INTO subscription_payments (subscription_id, provider, amount_rub, status, tx_hash, payload, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)');
const subscriptionPayments = db.prepare('SELECT * FROM subscription_payments WHERE subscription_id=? ORDER BY created_at DESC');

// ── Reports: жалобы на аккаунты и сообщения ──
db.exec(`
CREATE TABLE IF NOT EXISTS reports (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  reporter_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  target_type TEXT NOT NULL CHECK (target_type IN ('user','message')),
  target_user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
  target_message_id INTEGER REFERENCES messages(id) ON DELETE SET NULL,
  reason TEXT NOT NULL,
  description TEXT,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','reviewed','resolved','rejected')),
  reviewed_by INTEGER REFERENCES users(id) ON DELETE SET NULL,
  reviewed_at INTEGER,
  created_at INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS verification_requests (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  display_name TEXT NOT NULL,
  reason TEXT NOT NULL,
  docs_url TEXT,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected')),
  reviewed_by INTEGER REFERENCES users(id) ON DELETE SET NULL,
  reviewed_at INTEGER,
  created_at INTEGER NOT NULL
);
`);
try { db.exec(`ALTER TABLE users ADD COLUMN is_verified INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN is_admin INTEGER NOT NULL DEFAULT 0`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN verified_at INTEGER`); } catch {}
try { db.exec(`ALTER TABLE users ADD COLUMN verified_badge TEXT DEFAULT 'blue'`); } catch {}
// первый зарегистрированный становится админом (если ещё нет админов)
try {
  const cnt = db.prepare(`SELECT COUNT(*) as c FROM users WHERE is_admin=1`).get();
  if (cnt && cnt.c === 0) {
    const first = db.prepare(`SELECT id FROM users ORDER BY id ASC LIMIT 1`).get();
    if (first) db.prepare(`UPDATE users SET is_admin=1 WHERE id=?`).run(first.id);
  }
} catch {}

const insertReport = db.prepare(`INSERT INTO reports (reporter_id, target_type, target_user_id, target_message_id, reason, description, status, created_at) VALUES (?, ?, ?, ?, ?, ?, 'pending', ?)`);
const reportById = db.prepare(`SELECT r.*, u.username as reporter_username, u.display_name as reporter_name FROM reports r JOIN users u ON u.id=r.reporter_id WHERE r.id=?`);
const reportsAll = db.prepare(`SELECT r.*, u.username as reporter_username, u.display_name as reporter_name, tu.username as target_username, tu.display_name as target_display FROM reports r JOIN users u ON u.id=r.reporter_id LEFT JOIN users tu ON tu.id=r.target_user_id ORDER BY r.created_at DESC LIMIT ? OFFSET ?`);
const reportsByReporter = db.prepare(`SELECT * FROM reports WHERE reporter_id=? ORDER BY created_at DESC LIMIT ? OFFSET ?`);
const reportsPending = db.prepare(`SELECT r.*, u.username as reporter_username FROM reports r JOIN users u ON u.id=r.reporter_id WHERE r.status='pending' ORDER BY r.created_at DESC LIMIT ?`);
const updateReportStatus = db.prepare(`UPDATE reports SET status=?, reviewed_by=?, reviewed_at=? WHERE id=?`);
const reportsCountPending = db.prepare(`SELECT COUNT(*) as c FROM reports WHERE status='pending'`);

const insertVerificationRequest = db.prepare(`INSERT INTO verification_requests (user_id, display_name, reason, docs_url, status, created_at) VALUES (?, ?, ?, ?, 'pending', ?)`);
const verificationById = db.prepare(`SELECT * FROM verification_requests WHERE id=?`);
const verificationsByUser = db.prepare(`SELECT * FROM verification_requests WHERE user_id=? ORDER BY created_at DESC`);
const verificationsPending = db.prepare(`SELECT vr.*, u.username, u.display_name, u.avatar_url FROM verification_requests vr JOIN users u ON u.id=vr.user_id WHERE vr.status='pending' ORDER BY vr.created_at DESC LIMIT ?`);
const verificationsAll = db.prepare(`SELECT vr.*, u.username, u.display_name FROM verification_requests vr JOIN users u ON u.id=vr.user_id ORDER BY vr.created_at DESC LIMIT ? OFFSET ?`);
const updateVerificationStatus = db.prepare(`UPDATE verification_requests SET status=?, reviewed_by=?, reviewed_at=? WHERE id=?`);
const setUserVerified = db.prepare(`UPDATE users SET is_verified=?, verified_at=?, verified_badge=? WHERE id=?`);
const setUserAdmin = db.prepare(`UPDATE users SET is_admin=? WHERE id=?`);

// push tokens
// ── E2E chat keys: каждый участник хранит AES ключ чата, зашифрованный его RSA публичным ключом
db.exec(`
CREATE TABLE IF NOT EXISTS chat_keys (
  chat_id INTEGER NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  encrypted_key TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (chat_id, user_id)
);
`);

const upsertChatKey = db.prepare('INSERT OR REPLACE INTO chat_keys (chat_id, user_id, encrypted_key, created_at) VALUES (?, ?, ?, ?)');
const chatKeyForUser = db.prepare('SELECT encrypted_key FROM chat_keys WHERE chat_id = ? AND user_id = ?');
const chatKeysForChat = db.prepare('SELECT user_id, encrypted_key FROM chat_keys WHERE chat_id = ?');

// OTP for email login
db.exec(`
CREATE TABLE IF NOT EXISTS otp_codes (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  email TEXT NOT NULL,
  code TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  used INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_otp_email_code ON otp_codes(email, code);
`);
const insertOtp = db.prepare('INSERT INTO otp_codes (email, code, created_at, expires_at) VALUES (?, ?, ?, ?)');
const getValidOtp = db.prepare('SELECT * FROM otp_codes WHERE email = ? AND code = ? AND used = 0 AND expires_at > ? ORDER BY created_at DESC LIMIT 1');
const markOtpUsed = db.prepare('UPDATE otp_codes SET used = 1 WHERE id = ?');
const deleteExpiredOtp = db.prepare('DELETE FROM otp_codes WHERE expires_at < ?');
const clearOtpForEmail = db.prepare('DELETE FROM otp_codes WHERE email = ? AND used = 0');
setInterval(() => { try { deleteExpiredOtp.run(now()); } catch {} }, 5 * 60 * 1000);

db.exec(`
CREATE TABLE IF NOT EXISTS user_photos (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  file_url TEXT NOT NULL,
  created_at INTEGER NOT NULL
);
`);

const insertUserPhoto = db.prepare('INSERT INTO user_photos (user_id, file_url, created_at) VALUES (?, ?, ?)');
const photosByUser = db.prepare('SELECT * FROM user_photos WHERE user_id = ? ORDER BY created_at DESC');
const photoById = db.prepare('SELECT * FROM user_photos WHERE id = ?');
const deleteUserPhoto = db.prepare('DELETE FROM user_photos WHERE id = ? AND user_id = ?');

const upsertPushToken = db.prepare('INSERT OR IGNORE INTO push_tokens (user_id, token, created_at) VALUES (?, ?, ?)');
const tokensForChat = db.prepare(`SELECT pt.token FROM push_tokens pt WHERE pt.user_id IN (SELECT user_id FROM chat_members WHERE chat_id = ? AND user_id != ?)`);
const deletePushToken = db.prepare('DELETE FROM push_tokens WHERE token = ?');

module.exports = {
  db, now, publicUser, userById, userByUsername, insertUser, updateProfile, updatePublicKey, updateLastSeen, searchUsers,
  insertOtp, getValidOtp, markOtpUsed, clearOtpForEmail,
  insertChat, addMember, chatById, memberOf, membersOf, findDirectChat, chatList, chatDetail, setLastRead, setEncryptedChat,
  getMessages, addMessage, toggleReaction, messageById, editMessage, deleteMessage, togglePin, searchMessages,
  insertPollOption, votesForMessage, addVote, removeVotesForUser,
  insertStory, storyById, storiesFeed, storiesByUser, viewStoryStmt, incStoryViews,
  insertFolder, foldersByOwner, folderById, deleteFolderStmt, addChatToFolder, removeChatFromFolder, chatsInFolder, foldersForChat,
  insertBot, botByToken, botByUsername, botById, botsByOwner, updateBotWebhook, insertBotCommand, botCommands,
  insertCall, callById, updateCallStatus, callsForUser,
  insertStoryReply, repliesForStory, insertStoryReaction, reactionsForStory, storyReactionByUser,
  setMessageMeta, getMessageMeta, insertCallbackQuery, callbacksForBot,
  insertSfuRoom, sfuRoomById, sfuRoomsForChat, updateSfuRoomStatus, joinSfuRoom, leaveSfuRoom, participantsForRoom, isParticipant, updateParticipantMedia,
  insertStoryPoll, insertStoryPollOption, storyPollByStoryId, storyPollOptions, storyPollVotesAgg, hasVotedStoryPoll, insertStoryPollVote, incStoryPollOptionVotes,
  insertSfuRecording, sfuRecordingById, activeRecordingForRoom, updateSfuRecording, recordingsForRoom,
  insertCryptoInvoice, cryptoInvoiceById, cryptoInvoicesForUser, cryptoInvoicesForBot, updateCryptoInvoiceStatus, cryptoProvidersAll,
  userByEmail,
  allSubscriptionPlans, subscriptionPlanById, subscriptionPlanByCode, insertSubscription, subscriptionById, subscriptionsForUser, activeSubscriptionForUser, updateSubscriptionStatus, updateSubscriptionPayUrl, insertSubscriptionPayment, subscriptionPayments,
  upsertChatKey, chatKeyForUser, chatKeysForChat,
  insertUserPhoto, photosByUser, photoById, deleteUserPhoto,
  upsertPushToken, tokensForChat, deletePushToken,
  // reports & verification
  insertReport, reportById, reportsAll, reportsByReporter, reportsPending, updateReportStatus, reportsCountPending,
  insertVerificationRequest, verificationById, verificationsByUser, verificationsPending, verificationsAll, updateVerificationStatus,
  setUserVerified, setUserAdmin,
};
