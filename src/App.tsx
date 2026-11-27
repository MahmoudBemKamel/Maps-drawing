/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  Check,
  CheckCircle2,
  Copy,
  Download,
  FileArchive,
  Loader2,
  QrCode,
  ShieldCheck,
  Smartphone,
  X,
} from 'lucide-react';
import QRCode from 'qrcode';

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

const CHUNK_DOWNLOAD_PATH = '/api/download/tactplan-apk/chunk';
const DIRECT_DOWNLOAD_PATH = '/api/download/tactplan-apk';
const CHUNK_SIZE_BYTES = 4 * 1024 * 1024; // 4 MB per request (safe under Cloud Run 32 MB cap)

function formatMegabytes(bytes: number): string {
  if (!bytes) return '—';
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function formatDateArabic(iso: string): string {
  if (!iso) return '—';
  try {
    return new Intl.DateTimeFormat('ar-EG', {
      dateStyle: 'medium',
      timeStyle: 'short',
    }).format(new Date(iso));
  } catch {
    return iso;
  }
}

function triggerBlobDownload(blobUrl: string, fileName: string) {
  const anchor = document.createElement('a');
  anchor.href = blobUrl;
  anchor.download = fileName;
  anchor.rel = 'noopener';
  anchor.style.display = 'none';
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
}

export default function App() {
  const [apkInfo, setApkInfo] = useState<ApkMetadata | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [copiedType, setCopiedType] = useState<'page' | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState<string>('');

  const [downloading, setDownloading] = useState(false);
  const [downloadedBytes, setDownloadedBytes] = useState(0);
  const [readyBlobUrl, setReadyBlobUrl] = useState<string | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);

  const abortControllerRef = useRef<AbortController | null>(null);

  const pageUrl = useMemo(
    () => (typeof window !== 'undefined' ? window.location.href.split('#')[0] : ''),
    [],
  );

  useEffect(() => {
    let active = true;

    async function loadApkInfo() {
      try {
        const response = await fetch('/api/apk-info', { cache: 'no-store' });
        if (!response.ok) {
          throw new Error('تعذر جلب معلومات الحزمة');
        }
        const data: ApkMetadata = await response.json();
        if (active) {
          setApkInfo(data);
        }
      } catch (err) {
        if (active) {
          setErrorMsg(err instanceof Error ? err.message : 'تعذر التحقق من ملف APK');
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }

    loadApkInfo();
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    return () => {
      abortControllerRef.current?.abort();
      if (readyBlobUrl) {
        URL.revokeObjectURL(readyBlobUrl);
      }
    };
  }, [readyBlobUrl]);

  useEffect(() => {
    if (!pageUrl) return;
    let active = true;

    QRCode.toDataURL(pageUrl, {
      width: 220,
      margin: 2,
      color: {
        dark: '#0f172a',
        light: '#ffffff',
      },
    })
      .then((url) => {
        if (active) setQrDataUrl(url);
      })
      .catch(() => {
        if (active) setQrDataUrl('');
      });

    return () => {
      active = false;
    };
  }, [pageUrl]);

  async function fetchChunkWithRetry(
    offset: number,
    length: number,
    signal: AbortSignal,
  ): Promise<ArrayBuffer> {
    let lastError: Error | null = null;
    for (let attempt = 1; attempt <= 3; attempt += 1) {
      try {
        const url = `${CHUNK_DOWNLOAD_PATH}?offset=${offset}&length=${length}`;
        const response = await fetch(url, { cache: 'no-store', signal });
        if (!response.ok) {
          throw new Error(`HTTP ${response.status}`);
        }
        return await response.arrayBuffer();
      } catch (err) {
        if (signal.aborted) {
          throw err;
        }
        lastError = err instanceof Error ? err : new Error('فشل تنزيل الجزء');
        if (attempt < 3) {
          await new Promise((resolve) => setTimeout(resolve, attempt * 600));
        }
      }
    }
    throw lastError ?? new Error('تعذر تنزيل الملف');
  }

  async function handleStartDownload() {
    if (downloading) return;

    if (readyBlobUrl) {
      triggerBlobDownload(readyBlobUrl, apkInfo?.fileName ?? 'TactPlan-debug.apk');
      return;
    }

    setDownloadError(null);
    setDownloadedBytes(0);
    setDownloading(true);

    const controller = new AbortController();
    abortControllerRef.current = controller;

    try {
      let meta = apkInfo;
      if (!meta) {
        const infoResp = await fetch('/api/apk-info', {
          cache: 'no-store',
          signal: controller.signal,
        });
        if (!infoResp.ok) {
          throw new Error('تعذر الاتصال بالخادم لجلب بيانات الملف');
        }
        meta = (await infoResp.json()) as ApkMetadata;
        setApkInfo(meta);
      }

      if (!meta.available || meta.sizeBytes <= 0) {
        throw new Error('ملف APK غير متوفر حالياً على الخادم');
      }

      const chunks: BlobPart[] = [];
      let received = 0;

      while (received < meta.sizeBytes) {
        const length = Math.min(CHUNK_SIZE_BYTES, meta.sizeBytes - received);
        const buffer = await fetchChunkWithRetry(received, length, controller.signal);
        if (buffer.byteLength === 0) {
          throw new Error('انقطع نقل البيانات من الخادم');
        }
        chunks.push(buffer);
        received += buffer.byteLength;
        setDownloadedBytes(received);
      }

      const blob = new Blob(chunks, {
        type: 'application/vnd.android.package-archive',
      });
      const blobUrl = URL.createObjectURL(blob);
      setReadyBlobUrl(blobUrl);
      triggerBlobDownload(blobUrl, meta.fileName);
    } catch (err) {
      if (!controller.signal.aborted) {
        setDownloadError(
          err instanceof Error
            ? `تعذر إكمال التنزيل: ${err.message}`
            : 'تعذر إكمال تنزيل الملف',
        );
      }
    } finally {
      if (abortControllerRef.current === controller) {
        abortControllerRef.current = null;
      }
      setDownloading(false);
    }
  }

  function handleCancelDownload() {
    abortControllerRef.current?.abort();
    abortControllerRef.current = null;
    setDownloading(false);
    setDownloadedBytes(0);
  }

  async function handleCopyPageUrl() {
    try {
      await navigator.clipboard.writeText(pageUrl);
      setCopiedType('page');
      setTimeout(() => {
        setCopiedType((current) => (current === 'page' ? null : current));
      }, 2000);
    } catch {
      // Clipboard may be blocked in restricted contexts; URL remains visible below.
    }
  }

  const totalBytes = apkInfo?.sizeBytes ?? 0;
  const progressPercent =
    totalBytes > 0 ? Math.min(100, Math.round((downloadedBytes / totalBytes) * 100)) : 0;

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 px-4 py-8 sm:py-12">
      <main className="mx-auto max-w-3xl space-y-6">
        <header className="rounded-2xl border border-slate-800 bg-slate-900/80 p-6 sm:p-8 shadow-xl">
          <div className="flex items-start justify-between gap-4">
            <div className="space-y-2 min-w-0">
              <div className="inline-flex items-center gap-2 rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 text-xs font-medium text-emerald-300">
                <Smartphone className="h-4 w-4 shrink-0" />
                <span>تطبيق Android أصلي فقط (Android 9+)</span>
              </div>
              <h1 className="text-2xl sm:text-3xl font-bold tracking-tight text-white">
                TactPlan — المخطط التكتيكي
              </h1>
              <p className="text-sm sm:text-base text-slate-300 leading-relaxed max-w-xl">
                هذه الصفحة مخصصة لتنزيل حزمة التثبيت المباشر (APK) إلى هاتفك أو جهازك اللوحي
                عبر المتصفح دون الحاجة إلى Android Studio، باستخدام تنزيل مجزأ ومستقر.
              </p>
            </div>
            <div className="hidden xs:flex sm:flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl border border-slate-700 bg-slate-800 text-emerald-400">
              <FileArchive className="h-7 w-7" />
            </div>
          </div>

          <div className="mt-6 grid grid-cols-2 sm:grid-cols-4 gap-3 text-sm">
            <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
              <div className="text-xs text-slate-400">اسم الحزمة</div>
              <div className="mt-1 font-mono text-[11px] sm:text-xs text-slate-100 break-all" dir="ltr">
                {apkInfo?.packageName ?? 'com.tactplan.app.debug'}
              </div>
            </div>
            <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
              <div className="text-xs text-slate-400">الحجم</div>
              <div className="mt-1 font-semibold text-slate-100" dir="ltr">
                {loading ? 'جاري الفحص...' : formatMegabytes(apkInfo?.sizeBytes ?? 0)}
              </div>
            </div>
            <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
              <div className="text-xs text-slate-400">التوافق</div>
              <div className="mt-1 font-semibold text-slate-100 text-xs sm:text-sm" dir="ltr">
                Android 9+ (SDK {apkInfo?.minSdk ?? 28}–{apkInfo?.targetSdk ?? 35})
              </div>
            </div>
            <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3">
              <div className="text-xs text-slate-400">الإصدار</div>
              <div className="mt-1 font-semibold text-slate-100" dir="ltr">
                v{apkInfo?.versionName ?? '1.0.0'}
              </div>
            </div>
          </div>

          {errorMsg && (
            <div
              role="alert"
              className="mt-4 flex items-center gap-2 rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
            >
              <AlertCircle className="h-4 w-4 shrink-0" />
              <span>{errorMsg}</span>
            </div>
          )}

          {!loading && apkInfo && !apkInfo.available && (
            <div
              role="alert"
              className="mt-4 flex items-center gap-2 rounded-xl border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-sm text-amber-200"
            >
              <AlertCircle className="h-4 w-4 shrink-0" />
              <span>ملف app-debug.apk غير متوفر حالياً على الخادم.</span>
            </div>
          )}

          {downloadError && (
            <div
              role="alert"
              className="mt-4 flex items-center gap-2 rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
            >
              <AlertCircle className="h-4 w-4 shrink-0" />
              <span>{downloadError}</span>
            </div>
          )}

          <div className="mt-6 flex flex-col sm:flex-row gap-3">
            <button
              type="button"
              onClick={handleStartDownload}
              disabled={downloading || apkInfo?.available === false}
              className="inline-flex flex-1 flex-wrap items-center justify-center gap-2 rounded-xl bg-emerald-500 px-6 py-4 text-base font-bold text-slate-950 shadow-lg shadow-emerald-500/20 transition hover:bg-emerald-400 disabled:cursor-not-allowed disabled:opacity-70 focus:outline-none focus:ring-2 focus:ring-emerald-300"
            >
              {downloading ? (
                <>
                  <Loader2 className="h-5 w-5 shrink-0 animate-spin" />
                  <span>
                    جاري التحميل... ({progressPercent}%)
                  </span>
                </>
              ) : readyBlobUrl ? (
                <>
                  <CheckCircle2 className="h-5 w-5 shrink-0" />
                  <span>حفظ الملف الآن</span>
                  <bdi dir="ltr" className="font-mono text-xs sm:text-sm bg-slate-950/15 px-2 py-0.5 rounded-md">
                    {apkInfo?.fileName ?? 'TactPlan-debug.apk'}
                  </bdi>
                </>
              ) : (
                <>
                  <Download className="h-5 w-5 shrink-0" />
                  <span>تحميل التطبيق الآن</span>
                  <bdi dir="ltr" className="font-mono text-xs sm:text-sm bg-slate-950/15 px-2 py-0.5 rounded-md">
                    {apkInfo?.fileName ?? 'TactPlan-debug.apk'}
                  </bdi>
                </>
              )}
            </button>

            {downloading ? (
              <button
                type="button"
                onClick={handleCancelDownload}
                className="inline-flex items-center justify-center gap-2 rounded-xl border border-rose-500/40 bg-rose-500/10 px-5 py-4 text-sm font-semibold text-rose-200 transition hover:bg-rose-500/20"
              >
                <X className="h-4 w-4" />
                <span>إلغاء</span>
              </button>
            ) : (
              <button
                type="button"
                onClick={handleCopyPageUrl}
                className="inline-flex items-center justify-center gap-2 rounded-xl border border-slate-700 bg-slate-800 px-5 py-4 text-sm font-semibold text-slate-100 transition hover:bg-slate-700 focus:outline-none focus:ring-2 focus:ring-slate-500"
              >
                {copiedType === 'page' ? (
                  <>
                    <Check className="h-4 w-4 text-emerald-400" />
                    <span>تم نسخ رابط الصفحة</span>
                  </>
                ) : (
                  <>
                    <Copy className="h-4 w-4" />
                    <span>نسخ رابط هذه الصفحة</span>
                  </>
                )}
              </button>
            )}
          </div>

          {downloading && (
            <div className="mt-4 space-y-2" aria-live="polite">
              <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-800">
                <div
                  className="h-full rounded-full bg-emerald-400 transition-all duration-200"
                  style={{ width: `${progressPercent}%` }}
                />
              </div>
              <div className="flex items-center justify-between text-xs text-slate-300" dir="ltr">
                <span>
                  {formatMegabytes(downloadedBytes)} / {formatMegabytes(totalBytes)}
                </span>
                <span>{progressPercent}%</span>
              </div>
            </div>
          )}

          {readyBlobUrl && (
            <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-emerald-500/40 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-100">
              <span>اكتمل تجهيز ملف التثبيت بنجاح.</span>
              <a
                href={readyBlobUrl}
                download={apkInfo?.fileName ?? 'TactPlan-debug.apk'}
                className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-500 px-3.5 py-2 text-xs font-bold text-slate-950 hover:bg-emerald-400"
              >
                <Download className="h-3.5 w-3.5" />
                <span>تنزيل / حفظ الملف</span>
              </a>
            </div>
          )}
        </header>

        <section className="grid gap-6 md:grid-cols-5">
          <div className="md:col-span-3 rounded-2xl border border-slate-800 bg-slate-900/70 p-6 space-y-4">
            <div className="flex items-center gap-2 text-base font-bold text-white">
              <ShieldCheck className="h-5 w-5 text-emerald-400" />
              <h2>خطوات التثبيت على هاتف Android</h2>
            </div>

            <ol className="space-y-3 text-sm text-slate-300 leading-relaxed list-decimal list-inside">
              <li>
                افتح هذه الصفحة في متصفح الهاتف (Chrome) أو امسح رمز QR المقابل بكاميرا الهاتف، ثم اضغط
                على زر <strong className="text-white">تحميل التطبيق الآن</strong> وانتظر وصول الشريط إلى 100%.
              </li>
              <li>
                إذا كنت تفتح المعاينة داخل نافذة AI Studio ولم يبدأ الحفظ التلقائي، انسخ رابط الصفحة
                وافتحه مباشرة في تبويب متصفح عادي.
              </li>
              <li>
                بعد حفظ ملف <span className="font-mono text-slate-100" dir="ltr">TactPlan-debug.apk</span>، افتحه من إشعار المتصفح أو من مجلد التنزيلات (Downloads).
              </li>
              <li>
                إذا طلب النظام الإذن، فعّل <strong className="text-white">السماح بالتثبيت من هذا المصدر</strong> ثم اضغط <strong className="text-white">تثبيت (Install)</strong>.
              </li>
            </ol>

            {apkInfo?.sha256 && (
              <div className="pt-2 border-t border-slate-800 space-y-1.5 text-xs">
                <div className="flex items-center justify-between text-slate-400">
                  <span>تاريخ البناء</span>
                  <span>{formatDateArabic(apkInfo.updatedAtIso)}</span>
                </div>
                <div className="text-slate-400">بصمة التحقق SHA-256:</div>
                <div
                  className="rounded-lg bg-slate-950 border border-slate-800 p-2 font-mono text-[11px] text-slate-300 break-all"
                  dir="ltr"
                >
                  {apkInfo.sha256}
                </div>
                <div className="pt-1 text-[11px] text-slate-400">
                  رابط محلي مباشر (بدون وكيل):{' '}
                  <a
                    href={DIRECT_DOWNLOAD_PATH}
                    download={apkInfo.fileName}
                    className="underline text-slate-300 hover:text-white"
                    dir="ltr"
                  >
                    {DIRECT_DOWNLOAD_PATH}
                  </a>
                </div>
              </div>
            )}
          </div>

          <div className="md:col-span-2 rounded-2xl border border-slate-800 bg-slate-900/70 p-6 flex flex-col items-center justify-between text-center gap-4">
            <div className="flex items-center gap-2 text-sm font-bold text-white">
              <QrCode className="h-4 w-4 text-emerald-400" />
              <span>مسح بالكاميرا لفتح الصفحة على الهاتف</span>
            </div>

            {qrDataUrl ? (
              <div className="rounded-xl bg-white p-3 shadow-inner">
                <img
                  src={qrDataUrl}
                  alt="QR Code لفتح صفحة تنزيل TactPlan-debug.apk"
                  className="h-44 w-44"
                />
              </div>
            ) : (
              <div className="h-48 w-48 rounded-xl border border-dashed border-slate-700 flex items-center justify-center text-xs text-slate-400">
                جاري تجهيز رمز QR...
              </div>
            )}

            <div className="w-full rounded-lg bg-slate-950 border border-slate-800 p-2 font-mono text-[10px] text-slate-400 break-all" dir="ltr">
              {pageUrl}
            </div>
          </div>
        </section>
      </main>
    </div>
  );
}
