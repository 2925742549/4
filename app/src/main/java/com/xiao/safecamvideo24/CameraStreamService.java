package com.xiao.safecamvideo24;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Size;

import androidx.annotation.Nullable;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleService;

import com.google.common.util.concurrent.ListenableFuture;

import fi.iki.elonen.NanoHTTPD;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CameraStreamService extends LifecycleService {
    public static final String ACTION_START = "com.xiao.safecamvideo24.START";
    public static final String ACTION_STOP = "com.xiao.safecamvideo24.STOP";

    private static final String CHANNEL_ID = "safe_cam_video24_channel";
    private static final int NOTIFICATION_ID = 1001;

    private ExecutorService cameraExecutor;
    private LocalHttpServer server;
    private ProcessCameraProvider cameraProvider;
    private Camera camera;
    private VideoCapture<Recorder> videoCapture;
    private Recording currentRecording;
    private PowerManager.WakeLock wakeLock;
    private Boolean lastTorchState = null;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable segmentRunnable;

    private long lastLiveFrameMs = 0L;
    private long lastCleanupMs = 0L;
    private boolean recordingStarting = false;

    @Override
    public void onCreate() {
        super.onCreate();
        cameraExecutor = Executors.newSingleThreadExecutor();
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        super.onStartCommand(intent, flags, startId);

        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return Service.START_NOT_STICKY;
        }

        startAsForeground();
        acquireWakeLock();
        startServer(AppSettings.port(this), AppSettings.pin(this));
        startCamera();

        return Service.START_STICKY;
    }

    private void startAsForeground() {
        createNotificationChannel();

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("SafeCam Video 24 is running")
                .setContentText("Visible live view and MP4 segment recording are active.")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "SafeCam Video 24 running status",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SafeCamVideo24:StreamLock");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire(12 * 60 * 60 * 1000L);
            }
        } catch (Exception ignored) {}
    }

    private void startServer(int port, String pin) {
        if (server != null) return;
        server = new LocalHttpServer(this, port, pin);
        try {
            server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false);
        } catch (IOException e) {
            stopSelf();
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();

                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setTargetResolution(new Size(640, 480))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();
                analysis.setAnalyzer(cameraExecutor, this::analyzeFrame);

                Quality quality = qualityFromSettings();
                Recorder recorder = new Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(quality))
                        .build();
                videoCapture = VideoCapture.withOutput(recorder);

                cameraProvider.unbindAll();
                camera = cameraProvider.bindToLifecycle(
                        this,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        analysis,
                        videoCapture
                );

                applyTorchSetting();
                manageRecording();
            } catch (Exception e) {
                stopSelf();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private Quality qualityFromSettings() {
        String q = AppSettings.videoQuality(this);
        if ("FHD".equals(q)) return Quality.FHD;
        if ("SD".equals(q)) return Quality.SD;
        return Quality.HD;
    }

    private void analyzeFrame(ImageProxy image) {
        try {
            applyTorchSetting();
            manageRecording();

            long now = System.currentTimeMillis();
            if (now - lastLiveFrameMs >= 500) {
                lastLiveFrameMs = now;
                byte[] jpeg = YuvToJpeg.convert(image, 68);
                if (AppSettings.previewNight(this)) {
                    jpeg = ImageEnhancer.enhanceLowLight(
                            jpeg,
                            AppSettings.previewBrightness(this),
                            AppSettings.previewContrast(this),
                            AppSettings.previewGray(this)
                    );
                }
                FrameStore.latestJpeg.set(jpeg);
            }

            if (now - lastCleanupMs >= 5 * 60 * 1000L) {
                lastCleanupMs = now;
                VideoManager.cleanup(this);
            }
        } catch (Exception ignored) {
        } finally {
            image.close();
        }
    }

    private void manageRecording() {
        if (videoCapture == null) return;

        if (!AppSettings.videoRecording(this)) {
            stopRecording();
            return;
        }

        if (currentRecording == null && !recordingStarting) {
            startNewSegment();
        }
    }

    private void startNewSegment() {
        if (videoCapture == null || currentRecording != null || recordingStarting) return;
        recordingStarting = true;

        try {
            VideoManager.cleanup(this);

            File file = VideoManager.newSegmentFile(this);
            FileOutputOptions outputOptions = new FileOutputOptions.Builder(file).build();

            currentRecording = videoCapture.getOutput()
                    .prepareRecording(this, outputOptions)
                    .start(ContextCompat.getMainExecutor(this), event -> {
                        if (event instanceof VideoRecordEvent.Start) {
                            recordingStarting = false;
                        } else if (event instanceof VideoRecordEvent.Finalize) {
                            currentRecording = null;
                            recordingStarting = false;
                            VideoManager.cleanup(this);
                            if (AppSettings.videoRecording(this)) {
                                mainHandler.postDelayed(this::startNewSegment, 700);
                            }
                        }
                    });

            scheduleSegmentRestart();
        } catch (Exception e) {
            recordingStarting = false;
            currentRecording = null;
        }
    }

    private void scheduleSegmentRestart() {
        if (segmentRunnable != null) {
            mainHandler.removeCallbacks(segmentRunnable);
        }
        long ms = AppSettings.segmentMinutes(this) * 60L * 1000L;
        segmentRunnable = () -> {
            if (currentRecording != null) {
                try {
                    currentRecording.stop();
                } catch (Exception ignored) {}
                currentRecording = null;
            }
            if (AppSettings.videoRecording(this)) {
                mainHandler.postDelayed(this::startNewSegment, 700);
            }
        };
        mainHandler.postDelayed(segmentRunnable, ms);
    }

    private void stopRecording() {
        if (segmentRunnable != null) {
            mainHandler.removeCallbacks(segmentRunnable);
            segmentRunnable = null;
        }
        if (currentRecording != null) {
            try {
                currentRecording.stop();
            } catch (Exception ignored) {}
            currentRecording = null;
        }
        recordingStarting = false;
    }

    private void applyTorchSetting() {
        try {
            if (camera == null || !camera.getCameraInfo().hasFlashUnit()) return;
            boolean want = AppSettings.torchEnabled(this);
            if (lastTorchState == null || lastTorchState != want) {
                lastTorchState = want;
                camera.getCameraControl().enableTorch(want);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onDestroy() {
        stopRecording();

        try {
            if (camera != null && camera.getCameraInfo().hasFlashUnit()) {
                camera.getCameraControl().enableTorch(false);
            }
        } catch (Exception ignored) {}

        if (cameraProvider != null) cameraProvider.unbindAll();
        if (server != null) {
            server.stop();
            server = null;
        }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (cameraExecutor != null) cameraExecutor.shutdownNow();
        FrameStore.latestJpeg.set(null);
        super.onDestroy();
    }
}
