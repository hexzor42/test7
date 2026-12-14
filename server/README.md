# Messenger Server
Express + Socket.io + SQLite (better-sqlite3)

## Запуск
```bash
cd server
npm install
npm run dev
# -> http://localhost:3000
# health: GET /health
# REST base: /api  |  uploads: /uploads/*  |  ws: socket.io
```

## Переменные окружения
- `PORT=3000`
- `JWT_SECRET=...`

## REST API
- `POST /api/auth/register` {username, displayName, password} -> {token, user}
- `POST /api/auth/login`    {username, password} -> {token, user}
- `GET  /api/auth/me`  (Bearer)
- `GET  /api/users/search?q=` ; `GET /api/users/:id` ; `PUT /api/users/me`
- `GET  /api/chats` ; `GET /api/chats/:id`
- `POST /api/chats/direct` {userId}
- `POST /api/chats/group`  {title, memberIds}
- `POST /api/chats/channel` {title, memberIds}
- `GET  /api/chats/:id/messages?before=&limit=`
- `POST /api/chats/:id/messages` {text, type, fileUrl, duration, replyTo}
- `POST /api/messages/:id/reaction` {emoji}
- `POST /api/chats/:id/read` {lastId}
- `POST /api/upload` multipart file -> {url}

## Socket.io
auth: `{ token }` (query или handshake.auth)
- joinChat {chatId}
- sendMessage {chatId, text, type, fileUrl, duration, replyTo}
- typing {chatId, isTyping}
- reaction {messageId, emoji}
События сервера: `message:new`, `reaction:update`, `typing`, `user:status`, `chat:updated`
