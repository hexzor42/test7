const express = require('express');
const multer = require('multer');
const path = require('path');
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
    // sanitize
    ext = ext.toLowerCase();
    cb(null, `${Date.now()}-${Math.random().toString(36).slice(2, 8)}${ext}`);
  }
});
const upload = multer({ storage, limits: { fileSize: 25 * 1024 * 1024 } });

// POST /api/upload  multipart field "file" -> { url }
router.post('/', authRequired, upload.single('file'), (req, res) => {
  if (!req.file) return res.status(400).json({ error: 'No file' });
  res.json({ url: `/uploads/${req.file.filename}` });
});

module.exports = router;
