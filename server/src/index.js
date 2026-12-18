const express = require('express');
const cors = require('cors');
const http = require('http');
const { Server } = require('socket.io');
const path = require('path');
const fs = require('fs');

const setupSocket = require('./socket');

const app = express();
const server = http.createServer(app);
const io = new Server(server, { cors: { origin: '*' } });

// userId -> Set<socketId>, shared with routes for "online" flags
const onlineUsers = new Map();
app.locals.onlineUsers = onlineUsers;
app.locals.io = io;

app.use(cors());
app.use(express.json());

const uploadsDir = path.join(__dirname, '..', 'uploads');
fs.mkdirSync(uploadsDir, { recursive: true });
app.use('/uploads', express.static(uploadsDir));

// public first (bot API без JWT)
app.use('/api', require('./routes/bots'));

app.use('/api/auth', require('./routes/auth'));
app.use('/api', require('./routes/users'));
app.use('/api', require('./routes/chats'));
app.use('/api', require('./routes/messages'));
app.use('/api/upload', require('./routes/upload'));
app.use('/api', require('./routes/push'));
app.use('/api', require('./routes/keys'));
app.use('/api', require('./routes/stories'));
app.use('/api/storyReplies', require('./routes/storyReplies'));
app.use('/api', require('./routes/folders'));
app.use('/api', require('./routes/calls'));
app.use('/api', require('./routes/sfu'));
app.use('/api', require('./routes/storyPolls'));
app.use('/api', require('./routes/sfuRecording'));
app.use('/api', require('./routes/cryptoPay'));
app.use('/api', require('./routes/subscriptions'));
app.use('/api', require('./routes/reports'));
app.use('/api', require('./routes/verifications'));
app.use('/api', require('./routes/friends'));
app.use('/.well-known', express.static(path.join(__dirname, '..', 'public/.well-known')));
app.get('/invite/:token', (req,res)=> res.sendFile(path.join(__dirname,'..','public/invite.html')));

app.get('/health', (req, res) => res.json({ ok: true, app: "Caducei", version: "3.1.0" }));

setupSocket(io, onlineUsers);

const PORT = process.env.PORT || 3000;
server.listen(PORT, '0.0.0.0', () => {
  console.log(`Caducei server listening on http://localhost:${PORT}`);
});
