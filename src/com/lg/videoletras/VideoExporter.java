package com.lg.videoletras;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Surface;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Real on-device H.264 + AAC MP4 exporter.
 * Uses a 2-phase deadlock-free pipeline:
 *  Phase 1: Decode MP3 -> real beat RMS energy array -> encode AAC temp .m4a
 *  Phase 2: Render exact WYSIWYG LyricCanvasRenderer frames -> EGL14/GLES20 -> H.264 MediaCodec -> interleave with AAC in MediaMuxer
 * Output is saved directly to Movies/VideoLetrasLG/ so it appears immediately in Galeria/TikTok/WhatsApp.
 */
public final class VideoExporter {
    public interface Callback {
        void onProgress(int percent, String statusText);
        void onComplete(Uri savedUri, String displayLocation);
        void onError(String message);
        void onCancelled();
    }

    private static final int EGL_RECORDABLE_ANDROID = 0x3142;

    private final Context ctx;
    private final LyricProject project;
    private final long rangeStartMs;
    private final long rangeEndMs;
    private final Callback callback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public VideoExporter(Context ctx, LyricProject project, long rangeStartMs, long rangeEndMs, Callback callback) {
        this.ctx = ctx.getApplicationContext();
        this.project = project.copy();
        this.rangeStartMs = Math.max(0L, rangeStartMs);
        this.rangeEndMs = Math.max(this.rangeStartMs + 1000L, rangeEndMs);
        this.callback = callback;
    }

    public void cancel() {
        cancelled.set(true);
    }

    public void start() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                runExport();
            }
        }, "VideoLetrasExporter").start();
    }

    private void postProgress(final int pct, final String msg) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onProgress(Math.max(0, Math.min(100, pct)), msg);
            }
        });
    }

    private void postError(final String msg) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onError(msg);
            }
        });
    }

    private void postCancelled() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onCancelled();
            }
        });
    }

    private void postComplete(final Uri uri, final String location) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (callback != null) callback.onComplete(uri, location);
            }
        });
    }

    private void runExport() {
        File cacheDir = ctx.getCacheDir();
        String stamp = String.valueOf(System.currentTimeMillis());
        File tempAudioFile = new File(cacheDir, "vlg_audio_" + stamp + ".m4a");
        File tempMp4File = new File(cacheDir, "vlg_out_" + stamp + ".mp4");

        int width = align16(project.getExportWidth());
        int height = align16(project.getExportHeight());
        int fps = (project.fps == 24 || project.fps == 30) ? project.fps : 30;
        long durMs = rangeEndMs - rangeStartMs;
        int totalFrames = Math.max(1, (int) Math.ceil((durMs / 1000.0) * fps));
        float[] energyPerFrame = new float[totalFrames];

        boolean hasAudio = false;
        File srcAudio = (project.audioPath != null && !project.audioPath.isEmpty())
                ? new File(project.audioPath) : null;

        try {
            // Phase 1: Audio MP3 -> AAC + real RMS energy per frame
            if (srcAudio != null && srcAudio.exists()) {
                postProgress(2, "Preparando audio MP3 y ritmo…");
                hasAudio = transcodeAudioToAac(srcAudio, tempAudioFile, rangeStartMs, rangeEndMs, fps, energyPerFrame);
                if (cancelled.get()) {
                    postCancelled();
                    return;
                }
            } else {
                // Smooth synthetic energy curve when exporting without MP3
                for (int i = 0; i < totalFrames; i++) {
                    double t = i / (double) fps;
                    energyPerFrame[i] = (float) (0.3 + 0.35 * Math.abs(Math.sin(t * 2.8)));
                }
            }

            // Phase 2: Video rendering + H.264 encode + interleave with AAC
            postProgress(hasAudio ? 18 : 5, "Creando video " + width + "×" + height + "…");
            renderAndMuxVideo(tempMp4File, hasAudio ? tempAudioFile : null, width, height, fps, totalFrames, energyPerFrame);
            if (cancelled.get()) {
                postCancelled();
                return;
            }

            // Phase 3: Save to Gallery Movies/VideoLetrasLG/
            postProgress(97, "Guardando en tu Galería…");
            String fileName = sanitizeFileName(project.title) + "_" + (project.aspectRatio.replace(':', 'x'))
                    + "_" + stamp.substring(Math.max(0, stamp.length() - 5)) + ".mp4";
            Uri savedUri = saveToMovies(tempMp4File, fileName);
            postProgress(100, "¡Video listo!");
            postComplete(savedUri, "Movies/VideoLetrasLG/" + fileName);
        } catch (Exception e) {
            e.printStackTrace();
            if (cancelled.get()) {
                postCancelled();
            } else {
                String msg = e.getMessage();
                if (msg == null || msg.trim().isEmpty()) msg = e.getClass().getSimpleName();
                postError("No se pudo exportar el video: " + msg);
            }
        } finally {
            try { tempAudioFile.delete(); } catch (Exception ignored) {}
            try { tempMp4File.delete(); } catch (Exception ignored) {}
        }
    }

    private boolean transcodeAudioToAac(File mp3File, File outM4a, long startMs, long endMs,
                                        int fps, float[] energyOut) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        try {
            extractor.setDataSource(mp3File.getAbsolutePath());
            int audioTrack = -1;
            MediaFormat inFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    inFormat = f;
                    break;
                }
            }
            if (audioTrack < 0 || inFormat == null) return false;

            extractor.selectTrack(audioTrack);
            long startUs = startMs * 1000L;
            long endUs = endMs * 1000L;
            if (startUs > 0) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            }

            String inMime = inFormat.getString(MediaFormat.KEY_MIME);
            int sampleRate = inFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = inFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
            if (channels > 2) channels = 2;

            decoder = MediaCodec.createDecoderByType(inMime);
            decoder.configure(inFormat, null, null, 0);
            decoder.start();

            MediaFormat aacFormat = MediaFormat.createAudioFormat("audio/mp4a-latm", sampleRate, channels);
            aacFormat.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            aacFormat.setInteger(MediaFormat.KEY_BIT_RATE, 160_000);
            aacFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384 * 4);
            encoder = MediaCodec.createEncoderByType("audio/mp4a-latm");
            encoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();

            muxer = new MediaMuxer(outM4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int muxTrack = -1;
            boolean muxStarted = false;

            MediaCodec.BufferInfo decInfo = new MediaCodec.BufferInfo();
            MediaCodec.BufferInfo encInfo = new MediaCodec.BufferInfo();
            boolean extractorDone = false;
            boolean decoderDone = false;
            boolean encoderInputDone = false;
            boolean encoderDone = false;

            long encPtsCursorSamples = 0L;
            byte[] pendingPcm = new byte[0];
            int pendingOffset = 0;
            int bytesPerFrame = Math.max(2, channels * 2);

            double[] energySum = new double[energyOut.length];
            int[] energyCount = new int[energyOut.length];
            long totalRangeUs = Math.max(1L, endUs - startUs);

            while (!encoderDone) {
                if (cancelled.get()) return false;

                // Feed decoder
                if (!extractorDone) {
                    int inIdx = decoder.dequeueInputBuffer(5000);
                    if (inIdx >= 0) {
                        ByteBuffer ib = decoder.getInputBuffer(inIdx);
                        int read = extractor.readSampleData(ib, 0);
                        long sTime = extractor.getSampleTime();
                        if (read < 0 || sTime > endUs + 200_000L) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            extractorDone = true;
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, read, Math.max(0L, sTime), 0);
                            extractor.advance();
                        }
                    }
                }

                // Drain decoder -> fill pendingPcm (trimmed to [startUs, endUs])
                if (!decoderDone && pendingOffset >= pendingPcm.length) {
                    int outIdx = decoder.dequeueOutputBuffer(decInfo, 5000);
                    if (outIdx >= 0) {
                        ByteBuffer ob = decoder.getOutputBuffer(outIdx);
                        boolean eos = (decInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        if (decInfo.size > 0 && ob != null && decInfo.presentationTimeUs + 50_000L >= startUs) {
                            ob.position(decInfo.offset);
                            ob.limit(decInfo.offset + decInfo.size);
                            byte[] chunk = new byte[decInfo.size];
                            ob.get(chunk);

                            // Record real RMS energy for video visualizer
                            long relUs = Math.max(0L, decInfo.presentationTimeUs - startUs);
                            int vf = (int) ((relUs / 1_000_000.0) * fps);
                            if (vf >= 0 && vf < energyOut.length) {
                                ShortBuffer sb = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                                int n = sb.remaining();
                                if (n > 0) {
                                    double sumSq = 0;
                                    int step = Math.max(1, n / 64);
                                    int cnt = 0;
                                    for (int k = 0; k < n; k += step) {
                                        double v = sb.get(k) / 32768.0;
                                        sumSq += v * v;
                                        cnt++;
                                    }
                                    double rms = Math.sqrt(sumSq / Math.max(1, cnt));
                                    energySum[vf] += Math.min(1.0, rms * 2.4);
                                    energyCount[vf]++;
                                }
                            }

                            if (decInfo.presentationTimeUs <= endUs) {
                                pendingPcm = chunk;
                                pendingOffset = 0;
                            }
                            if (decInfo.presentationTimeUs >= endUs) {
                                decoderDone = true;
                            }
                            int p = 2 + (int) Math.min(14, (relUs * 14L) / totalRangeUs);
                            postProgress(p, "Preparando audio MP3 y ritmo…");
                        }
                        decoder.releaseOutputBuffer(outIdx, false);
                        if (eos) decoderDone = true;
                    }
                }

                // Feed encoder from pendingPcm
                if (!encoderInputDone) {
                    int remaining = pendingPcm.length - pendingOffset;
                    if (remaining > 0) {
                        int inIdx = encoder.dequeueInputBuffer(5000);
                        if (inIdx >= 0) {
                            ByteBuffer ib = encoder.getInputBuffer(inIdx);
                            int toCopy = Math.min(remaining, ib.capacity());
                            toCopy = (toCopy / bytesPerFrame) * bytesPerFrame;
                            if (toCopy <= 0) {
                                encoder.queueInputBuffer(inIdx, 0, 0, 0, 0);
                            } else {
                                ib.clear();
                                ib.put(pendingPcm, pendingOffset, toCopy);
                                long ptsUs = (encPtsCursorSamples * 1_000_000L) / sampleRate;
                                encPtsCursorSamples += (toCopy / bytesPerFrame);
                                encoder.queueInputBuffer(inIdx, 0, toCopy, ptsUs, 0);
                                pendingOffset += toCopy;
                            }
                        }
                    } else if (decoderDone) {
                        int inIdx = encoder.dequeueInputBuffer(5000);
                        if (inIdx >= 0) {
                            long ptsUs = (encPtsCursorSamples * 1_000_000L) / sampleRate;
                            encoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            encoderInputDone = true;
                        }
                    }
                }

                // Drain AAC encoder into temp .m4a
                int outIdx = encoder.dequeueOutputBuffer(encInfo, 5000);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxStarted) {
                        muxTrack = muxer.addTrack(encoder.getOutputFormat());
                        muxer.start();
                        muxStarted = true;
                    }
                } else if (outIdx >= 0) {
                    ByteBuffer ob = encoder.getOutputBuffer(outIdx);
                    if ((encInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        encInfo.size = 0;
                    }
                    if (encInfo.size > 0 && muxStarted && ob != null) {
                        ob.position(encInfo.offset);
                        ob.limit(encInfo.offset + encInfo.size);
                        muxer.writeSampleData(muxTrack, ob, encInfo);
                    }
                    encoder.releaseOutputBuffer(outIdx, false);
                    if ((encInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        encoderDone = true;
                    }
                }
            }

            // Smooth energy array for gorgeous beat reactivity
            float prev = 0.2f;
            for (int i = 0; i < energyOut.length; i++) {
                float raw = energyCount[i] > 0 ? (float) (energySum[i] / energyCount[i]) : prev * 0.88f;
                prev = prev * 0.45f + raw * 0.55f;
                energyOut[i] = Math.max(0.08f, Math.min(1f, prev));
            }
            return muxStarted;
        } finally {
            try { if (decoder != null) { decoder.stop(); decoder.release(); } } catch (Exception ignored) {}
            try { if (encoder != null) { encoder.stop(); encoder.release(); } } catch (Exception ignored) {}
            try { extractor.release(); } catch (Exception ignored) {}
            try { if (muxer != null) { muxer.stop(); muxer.release(); } } catch (Exception ignored) {}
        }
    }

    private void renderAndMuxVideo(File outMp4, File audioM4a, int width, int height,
                                   int fps, int totalFrames, float[] energyPerFrame) throws Exception {
        MediaCodec videoEnc = null;
        Surface inputSurface = null;
        EglSurfaceBridge egl = null;
        MediaMuxer muxer = null;
        MediaExtractor audioExt = null;
        Bitmap frameBmp = null;
        LyricCanvasRenderer renderer = new LyricCanvasRenderer();

        try {
            // Prepare optional audio extractor so we know its format upfront
            int srcAudioTrack = -1;
            MediaFormat audioFormat = null;
            if (audioM4a != null && audioM4a.exists()) {
                audioExt = new MediaExtractor();
                audioExt.setDataSource(audioM4a.getAbsolutePath());
                for (int i = 0; i < audioExt.getTrackCount(); i++) {
                    MediaFormat f = audioExt.getTrackFormat(i);
                    String m = f.getString(MediaFormat.KEY_MIME);
                    if (m != null && m.startsWith("audio/")) {
                        srcAudioTrack = i;
                        audioFormat = f;
                        audioExt.selectTrack(i);
                        break;
                    }
                }
            }

            // Configure H.264 encoder
            MediaFormat vFormat = MediaFormat.createVideoFormat("video/avc", width, height);
            vFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            vFormat.setInteger(MediaFormat.KEY_BIT_RATE, project.fullHd ? 8_000_000 : 4_500_000);
            vFormat.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
            vFormat.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);

            videoEnc = MediaCodec.createEncoderByType("video/avc");
            videoEnc.configure(vFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            inputSurface = videoEnc.createInputSurface();
            videoEnc.start();

            egl = new EglSurfaceBridge(inputSurface, width, height);
            frameBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas bmpCanvas = new Canvas(frameBmp);

            muxer = new MediaMuxer(outMp4.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int muxVideoTrack = -1;
            int muxAudioTrack = -1;
            boolean muxStarted = false;
            MediaCodec.BufferInfo vInfo = new MediaCodec.BufferInfo();

            ByteBuffer audioBuf = ByteBuffer.allocate(256 * 1024);
            MediaCodec.BufferInfo aInfo = new MediaCodec.BufferInfo();
            boolean audioDone = (srcAudioTrack < 0 || audioFormat == null);

            long frameStepUs = 1_000_000L / fps;
            long startClock = System.currentTimeMillis();

            for (int f = 0; f < totalFrames; f++) {
                if (cancelled.get()) return;

                long relUs = f * frameStepUs;
                long songPosMs = rangeStartMs + (relUs / 1000L);
                float en = energyPerFrame[f];

                // Draw WYSIWYG frame onto Bitmap
                renderer.drawFrame(bmpCanvas, width, height, project, songPosMs, en);

                // Upload Bitmap to GLES texture & swap to encoder surface with exact timestamp
                egl.drawBitmapAndSwap(frameBmp, relUs * 1000L);

                // Drain available H.264 output
                while (true) {
                    int outIdx = videoEnc.dequeueOutputBuffer(vInfo, 0);
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxStarted) {
                            muxVideoTrack = muxer.addTrack(videoEnc.getOutputFormat());
                            if (!audioDone) muxAudioTrack = muxer.addTrack(audioFormat);
                            muxer.start();
                            muxStarted = true;
                        }
                    } else if (outIdx >= 0) {
                        ByteBuffer ob = videoEnc.getOutputBuffer(outIdx);
                        if ((vInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                            vInfo.size = 0;
                        }
                        if (vInfo.size > 0 && muxStarted && ob != null) {
                            ob.position(vInfo.offset);
                            ob.limit(vInfo.offset + vInfo.size);
                            muxer.writeSampleData(muxVideoTrack, ob, vInfo);
                        }
                        videoEnc.releaseOutputBuffer(outIdx, false);
                    } else {
                        break;
                    }
                }

                // Interleave audio packets up to current video timestamp
                if (muxStarted && !audioDone && audioExt != null) {
                    while (!audioDone) {
                        long aPts = audioExt.getSampleTime();
                        if (aPts < 0 || aPts > relUs + 50_000L) break;
                        audioBuf.clear();
                        int n = audioExt.readSampleData(audioBuf, 0);
                        if (n < 0) {
                            audioDone = true;
                            break;
                        }
                        aInfo.offset = 0;
                        aInfo.size = n;
                        aInfo.presentationTimeUs = aPts;
                        aInfo.flags = audioExt.getSampleFlags();
                        muxer.writeSampleData(muxAudioTrack, audioBuf, aInfo);
                        if (!audioExt.advance()) audioDone = true;
                    }
                }

                if (f % 6 == 0 || f == totalFrames - 1) {
                    int pct = (audioM4a != null ? 18 : 5) + (int) (((f + 1L) * (audioM4a != null ? 76L : 89L)) / totalFrames);
                    long elapsed = Math.max(1L, System.currentTimeMillis() - startClock);
                    long etaSec = Math.max(0L, Math.round((elapsed * (totalFrames - f - 1)) / Math.max(1.0, (f + 1) * 1000.0)));
                    String status = String.format(Locale.US, "Creando video: %d%% (falta ~%ds)", Math.min(96, pct), etaSec);
                    postProgress(pct, status);
                }
            }

            // Signal end of video stream & drain remaining encoded frames
            videoEnc.signalEndOfInputStream();
            while (true) {
                int outIdx = videoEnc.dequeueOutputBuffer(vInfo, 10_000);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxStarted) {
                        muxVideoTrack = muxer.addTrack(videoEnc.getOutputFormat());
                        if (!audioDone) muxAudioTrack = muxer.addTrack(audioFormat);
                        muxer.start();
                        muxStarted = true;
                    }
                } else if (outIdx >= 0) {
                    ByteBuffer ob = videoEnc.getOutputBuffer(outIdx);
                    if ((vInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        vInfo.size = 0;
                    }
                    if (vInfo.size > 0 && muxStarted && ob != null) {
                        ob.position(vInfo.offset);
                        ob.limit(vInfo.offset + vInfo.size);
                        muxer.writeSampleData(muxVideoTrack, ob, vInfo);
                    }
                    videoEnc.releaseOutputBuffer(outIdx, false);
                    if ((vInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    break;
                }
            }

            // Drain any remaining tail audio packets
            if (muxStarted && !audioDone && audioExt != null) {
                while (true) {
                    audioBuf.clear();
                    int n = audioExt.readSampleData(audioBuf, 0);
                    if (n < 0) break;
                    aInfo.offset = 0;
                    aInfo.size = n;
                    aInfo.presentationTimeUs = Math.max(0L, audioExt.getSampleTime());
                    aInfo.flags = audioExt.getSampleFlags();
                    muxer.writeSampleData(muxAudioTrack, audioBuf, aInfo);
                    if (!audioExt.advance()) break;
                }
            }
        } finally {
            renderer.release();
            if (frameBmp != null && !frameBmp.isRecycled()) frameBmp.recycle();
            try { if (audioExt != null) audioExt.release(); } catch (Exception ignored) {}
            try { if (egl != null) egl.release(); } catch (Exception ignored) {}
            try { if (videoEnc != null) { videoEnc.stop(); videoEnc.release(); } } catch (Exception ignored) {}
            try { if (inputSurface != null) inputSurface.release(); } catch (Exception ignored) {}
            try { if (muxer != null) { muxer.stop(); muxer.release(); } } catch (Exception ignored) {}
        }
    }

    private Uri saveToMovies(File srcMp4, String fileName) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver cr = ctx.getContentResolver();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Video.Media.DISPLAY_NAME, fileName);
            cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
            cv.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VideoLetrasLG");
            cv.put(MediaStore.Video.Media.IS_PENDING, 1);

            Uri uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new Exception("No se pudo crear el archivo en la Galería");

            try (FileInputStream in = new FileInputStream(srcMp4);
                 OutputStream out = cr.openOutputStream(uri)) {
                if (out == null) throw new Exception("No se pudo escribir el video");
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            }

            ContentValues done = new ContentValues();
            done.put(MediaStore.Video.Media.IS_PENDING, 0);
            cr.update(uri, done, null, null);
            return uri;
        } else {
            File moviesDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "VideoLetrasLG");
            if (!moviesDir.exists()) moviesDir.mkdirs();
            File dst = new File(moviesDir, fileName);
            try (FileInputStream in = new FileInputStream(srcMp4);
                 FileOutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            }
            MediaScannerConnection.scanFile(ctx, new String[]{dst.getAbsolutePath()}, new String[]{"video/mp4"}, null);
            return Uri.fromFile(dst);
        }
    }

    private static int align16(int v) {
        return Math.max(16, (v + 15) & ~15);
    }

    private static String sanitizeFileName(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "VideoLetrasLG";
        String s = raw.trim().replaceAll("[^a-zA-Z0-9_\\- ]", "").replaceAll("\\s+", "_");
        if (s.isEmpty()) return "VideoLetrasLG";
        return s.length() > 40 ? s.substring(0, 40) : s;
    }

    /**
     * Minimal EGL14 + GLES20 bridge that renders an Android Bitmap onto a MediaCodec input Surface
     * with exact presentation timestamps (nanoseconds).
     */
    private static final class EglSurfaceBridge {
        private static final String VS =
                "attribute vec2 aPos;\n" +
                "attribute vec2 aTex;\n" +
                "varying vec2 vTex;\n" +
                "void main() {\n" +
                "  gl_Position = vec4(aPos, 0.0, 1.0);\n" +
                "  vTex = aTex;\n" +
                "}";
        private static final String FS =
                "precision mediump float;\n" +
                "varying vec2 vTex;\n" +
                "uniform sampler2D uTex;\n" +
                "void main() {\n" +
                "  gl_FragColor = texture2D(uTex, vTex);\n" +
                "}";

        private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
        private EGLContext context = EGL14.EGL_NO_CONTEXT;
        private EGLSurface surface = EGL14.EGL_NO_SURFACE;
        private int program;
        private int texId;
        private int aPos, aTex, uTex;
        private final FloatBuffer posBuf;
        private final FloatBuffer texBuf;
        private final int width, height;

        EglSurfaceBridge(Surface outSurface, int w, int h) throws Exception {
            this.width = w;
            this.height = h;
            float[] quadPos = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
            // Flip V so Android Bitmap top row maps to OpenGL top edge
            float[] quadTex = {0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f};
            posBuf = ByteBuffer.allocateDirect(quadPos.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            posBuf.put(quadPos).position(0);
            texBuf = ByteBuffer.allocateDirect(quadTex.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            texBuf.put(quadTex).position(0);

            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (display == EGL14.EGL_NO_DISPLAY) throw new Exception("EGL no disponible");
            int[] ver = new int[2];
            if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) throw new Exception("No se pudo iniciar EGL");

            int[] attribs = {
                    EGL14.EGL_RED_SIZE, 8,
                    EGL14.EGL_GREEN_SIZE, 8,
                    EGL14.EGL_BLUE_SIZE, 8,
                    EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL_RECORDABLE_ANDROID, 1,
                    EGL14.EGL_NONE
            };
            EGLConfig[] configs = new EGLConfig[1];
            int[] num = new int[1];
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) || num[0] <= 0) {
                throw new Exception("No se encontró configuración EGL para video");
            }
            int[] ctxAttribs = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE};
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0);
            int[] surfAttribs = {EGL14.EGL_NONE};
            surface = EGL14.eglCreateWindowSurface(display, configs[0], outSurface, surfAttribs, 0);
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                throw new Exception("No se pudo activar superficie EGL");
            }

            program = linkProgram(VS, FS);
            aPos = GLES20.glGetAttribLocation(program, "aPos");
            aTex = GLES20.glGetAttribLocation(program, "aTex");
            uTex = GLES20.glGetUniformLocation(program, "uTex");

            int[] tex = new int[1];
            GLES20.glGenTextures(1, tex, 0);
            texId = tex[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        }

        void drawBitmapAndSwap(Bitmap bmp, long ptsNs) {
            GLES20.glViewport(0, 0, width, height);
            GLES20.glClearColor(0f, 0f, 0f, 1f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            GLES20.glUseProgram(program);

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0);
            GLES20.glUniform1i(uTex, 0);

            GLES20.glEnableVertexAttribArray(aPos);
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, posBuf);
            GLES20.glEnableVertexAttribArray(aTex);
            GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, texBuf);

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);

            GLES20.glDisableVertexAttribArray(aPos);
            GLES20.glDisableVertexAttribArray(aTex);

            EGLExt.eglPresentationTimeANDROID(display, surface, ptsNs);
            EGL14.eglSwapBuffers(display, surface);
        }

        private int linkProgram(String vs, String fs) throws Exception {
            int v = compileShader(GLES20.GL_VERTEX_SHADER, vs);
            int f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs);
            int p = GLES20.glCreateProgram();
            GLES20.glAttachShader(p, v);
            GLES20.glAttachShader(p, f);
            GLES20.glLinkProgram(p);
            int[] linked = new int[1];
            GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, linked, 0);
            if (linked[0] == 0) {
                throw new Exception("Error GLSL: " + GLES20.glGetProgramInfoLog(p));
            }
            return p;
        }

        private int compileShader(int type, String src) throws Exception {
            int s = GLES20.glCreateShader(type);
            GLES20.glShaderSource(s, src);
            GLES20.glCompileShader(s);
            int[] ok = new int[1];
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) {
                throw new Exception("Shader error: " + GLES20.glGetShaderInfoLog(s));
            }
            return s;
        }

        void release() {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface);
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context);
                EGL14.eglTerminate(display);
            }
            display = EGL14.EGL_NO_DISPLAY;
            context = EGL14.EGL_NO_CONTEXT;
            surface = EGL14.EGL_NO_SURFACE;
        }
    }
}
