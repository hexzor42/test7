const express = require('express');
const multer = require('multer');
const path = require('path');
const fs = require('fs');
const { authRequired } = require('../auth');

const router = express.Router();

const mimeToExt = {
  'image/jpeg': '.jpg',
  'image/jpg': '.jpg',
  'image/png': '.png',
  'image/webp': '.webp',
  'image/gif': '.gif',
  'image/heic': '.heic',
  'video/mp4': '.mp4',
  'video/quicktime': '.mov',
  'audio/mpeg': '.mp3',
  'audio/mp4': '.m4a',
  'audio/ogg': '.ogg',
  'audio/wav': '.wav',
};

const storage = multer.diskStorage({
  destination: path.join(__dirname, '..', '..', 'uploads'),
  filename: (req, file, cb) => {
    let ext = path.extname(file.originalname) || '';
    if (!ext) {
      const mapped = mimeToExt[file.mimetype] || '';
      if (mapped) ext = mapped;
      else if (file.mimetype && file.mimetype.includes('/')) {
        const guessed = '.' + file.mimetype.split('/')[1].split(';')[0].trim();
        if (guessed.length <= 6) ext = guessed;
      }
    }
    ext = ext.toLowerCase();
    cb(null, `${Date.now()}-${Math.random().toString(36).slice(2, 8)}${ext}`);
  }
});
// TZ 2.03: до 100 МБ каждый (было 25), лимиты с сервера
const upload = multer({ storage, limits: { fileSize: 100 * 1024 * 1024 } });

// POST /api/upload  multipart field "file" -> { url }  + idempotency via operationKey header
const recentOps = new Map(); // operationKey -> { url, ts }
setInterval(() => {
  const now = Date.now();
  for (const [k,v] of recentOps) if (now - v.ts > 24*60*60*1000) recentOps.delete(k);
}, 60*1000);

router.post('/', authRequired, upload.single('file'), (req, res) => {
  if (!req.file) return res.status(400).json({ error: 'No file' });
  const opKey = req.headers['x-operation-key'] || req.body.operationKey;
  if (opKey) {
    if (recentOps.has(opKey)) {
      // TZ 2.09 ключ операции исключает дубли
      return res.json({ url: recentOps.get(opKey).url, dedup: true });
    }
    const url = `/uploads/${req.file.filename}`;
    recentOps.set(opKey, { url, ts: Date.now() });
    return res.json({ url });
  }
  res.json({ url: `/uploads/${req.file.filename}` });
});

// GET /api/upload/limits -> для клиента TZ 2.03
router.get('/limits', authRequired, (req,res)=>{
  res.json({ maxFileSize: 100*1024*1024, maxFilesPerSend: 10, serverChunk: true });
});

// Чистка незавершённых старше 24ч (TZ 2.11)
setInterval(()=>{
  try {
    const dir = path.join(__dirname,'..','..','uploads');
    const files = fs.readdirSync(dir);
    const cutoff = Date.now() - 24*60*60*1000;
    for (const f of files) {
      const fp = path.join(dir,f);
      try { const st = fs.statSync(fp); if (st.mtimeMs < cutoff && f.startsWith('tmp_')) fs.unlinkSync(fp); } catch{}
    }
  } catch{}
}, 60*60*1000);

module.exports = router;
