import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import express from 'express';
import type { Request, Response } from 'express';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT || 3000);
const APK_RELATIVE_PATH = 'app/build/outputs/apk/debug/app-debug.apk';
const APK_FILENAME = 'TactPlan-debug.apk';

interface ApkMetadata {
  available: boolean;
  fileName: string;
  packageName: string;
  versionName: string;
  minSdk: number;
  targetSdk: number;
  sizeBytes: number;
  sha256: string;
  updatedAtIso: string;
}

let cachedMeta: { mtimeMs: number; data: ApkMetadata } | null = null;

function resolveApkPath(): string {
  return path.resolve(__dirname, APK_RELATIVE_PATH);
}

async function getApkMetadata(): Promise<ApkMetadata> {
  const apkPath = resolveApkPath();
  if (!fs.existsSync(apkPath)) {
    return {
      available: false,
      fileName: APK_FILENAME,
      packageName: 'com.tactplan.app.debug',
      versionName: '1.0.0',
      minSdk: 28,
      targetSdk: 35,
      sizeBytes: 0,
      sha256: '',
      updatedAtIso: '',
    };
  }

  const stat = fs.statSync(apkPath);
  if (cachedMeta && cachedMeta.mtimeMs === stat.mtimeMs) {
    return cachedMeta.data;
  }

  const sha256 = await new Promise<string>((resolve, reject) => {
    const hash = crypto.createHash('sha256');
    const stream = fs.createReadStream(apkPath);
    stream.on('data', (chunk) => hash.update(chunk));
    stream.on('end', () => resolve(hash.digest('hex')));
    stream.on('error', reject);
  });

  const data: ApkMetadata = {
    available: true,
    fileName: APK_FILENAME,
    packageName: 'com.tactplan.app.debug',
    versionName: '1.0.0',
    minSdk: 28,
    targetSdk: 35,
    sizeBytes: stat.size,
    sha256,
    updatedAtIso: stat.mtime.toISOString(),
  };

  cachedMeta = { mtimeMs: stat.mtimeMs, data };
  return data;
}

async function startServer() {
  const app = express();
  app.disable('x-powered-by');

  app.get('/api/apk-info', async (_req: Request, res: Response) => {
    try {
      const metadata = await getApkMetadata();
      res.setHeader('Cache-Control', 'no-store');
      res.json(metadata);
    } catch (error) {
      console.error('Failed to read APK metadata:', error);
      res.status(500).json({ error: 'تعذر قراءة بيانات ملف APK' });
    }
  });

  app.get('/api/download/tactplan-apk/chunk', (req: Request, res: Response) => {
    const apkPath = resolveApkPath();
    if (!fs.existsSync(apkPath)) {
      res.status(404).json({
        error: 'ملف APK غير موجود بعد. قم ببنائه عبر ./gradlew :app:assembleDebug',
      });
      return;
    }

    const stat = fs.statSync(apkPath);
    const offset = Number(req.query.offset);
    const requestedLength = Number(req.query.length);
    const maxChunkBytes = 16 * 1024 * 1024;

    if (
      !Number.isInteger(offset) ||
      !Number.isInteger(requestedLength) ||
      offset < 0 ||
      offset >= stat.size ||
      requestedLength <= 0 ||
      requestedLength > maxChunkBytes
    ) {
      res.status(400).json({ error: 'Invalid chunk range' });
      return;
    }

    const actualLength = Math.min(requestedLength, stat.size - offset);
    res.status(200);
    res.setHeader('Content-Type', 'application/octet-stream');
    res.setHeader('Content-Length', String(actualLength));
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');

    const stream = fs.createReadStream(apkPath, {
      start: offset,
      end: offset + actualLength - 1,
    });
    stream.on('error', (err) => {
      console.error('APK chunk stream error:', err);
      if (!res.headersSent) {
        res.status(500).json({ error: 'حدث خطأ أثناء قراءة جزء من الملف' });
      } else {
        res.destroy(err);
      }
    });
    req.on('close', () => {
      stream.destroy();
    });
    stream.pipe(res);
  });

  app.get('/api/download/tactplan-apk', (req: Request, res: Response) => {
    const apkPath = resolveApkPath();
    if (!fs.existsSync(apkPath)) {
      res.status(404).json({
        error: 'ملف APK غير موجود بعد. قم ببنائه عبر ./gradlew :app:assembleDebug',
      });
      return;
    }

    res.download(
      apkPath,
      APK_FILENAME,
      {
        headers: {
          'Content-Type': 'application/vnd.android.package-archive',
          'Cache-Control': 'no-store',
          'X-Content-Type-Options': 'nosniff',
        },
      },
      (err) => {
        if (err && !res.headersSent) {
          console.error('APK download error:', err);
          if (req.aborted) {
            return;
          }
          res.status(500).json({ error: 'حدث خطأ أثناء إرسال ملف APK' });
        }
      },
    );
  });

  if (process.env.NODE_ENV !== 'production') {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req: Request, res: Response) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`TactPlan APK distribution server listening on http://0.0.0.0:${PORT}`);
  });
}

startServer().catch((error) => {
  console.error('Server startup failure:', error);
  process.exit(1);
});
