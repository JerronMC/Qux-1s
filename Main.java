package com.qux.one;

import android.Manifest;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.hardware.*;
import android.media.AudioManager;
import android.opengl.GLSurfaceView;
import android.os.*;
import android.speech.*;
import android.view.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import com.google.mediapipe.framework.image.BitmapImageBuilder;
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker;
import java.util.*;
import java.util.concurrent.*;

public class Main extends ComponentActivity implements SensorEventListener {
    GLSurfaceView view;
    Ui ui;
    SharedPreferences prefs;
    final ExecutorService camThread = Executors.newSingleThreadExecutor();
    final Handler main = new Handler(Looper.getMainLooper());
    final Runnable listen = this::listenNow;
    HandLandmarker hands;
    com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker faces;
    int frames;
    static final int[] FACE = {33,160,158,133,153,144, 362,385,387,263,373,380, 61,40,37,0,267,270,291,321,314,17,84,91, 468,473, 13,14};
    com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker pose;
    com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter cutter;
    final java.util.concurrent.ExecutorService cutThread = java.util.concurrent.Executors.newSingleThreadExecutor();
    volatile boolean cutting;

    void startPose() {
        if (pose != null) return;
        try {
            pose = com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker.createFromOptions(this,
                com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker.PoseLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker.task").build())
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setResultListener((res, img) -> {
                        if (res.landmarks().isEmpty()) return;
                        List<NormalizedLandmark> l = res.landmarks().get(0);
                        float[] pts = new float[18]; // shoulder, elbow, wrist for both arms
                        int[] id = {11, 13, 15, 12, 14, 16};
                        for (int i = 0; i < 6; i++) {
                            pts[i * 3] = l.get(id[i]).x(); pts[i * 3 + 1] = l.get(id[i]).y();
                            pts[i * 3 + 2] = l.get(id[i]).visibility().orElse(0f);
                        }
                        ui.poseAt = SystemClock.uptimeMillis();
                        ui.pose = pts;
                    }).build());
        } catch (Exception e) { ui.say("Arm tracking unavailable"); }
    }

    // cuts out only the object at the grip point
    void cutOut(Bitmap frame, float[] at, int line) {
        cutting = true;
        cutThread.execute(() -> {
            try {
                if (cutter == null) cutter = com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter.createFromOptions(this,
                    com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter.InteractiveSegmenterOptions.builder()
                        .setBaseOptions(BaseOptions.builder().setModelAssetPath("magic_touch.tflite").build())
                        .setOutputConfidenceMasks(true).setOutputCategoryMask(false).build());
                int w = 320, h = Math.max(1, frame.getHeight() * 320 / frame.getWidth());
                Bitmap small = Bitmap.createScaledBitmap(frame, w, h, true);
                List<com.google.mediapipe.framework.image.MPImage> masks = cutter.segment(new BitmapImageBuilder(small).build(),
                    com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter.RegionOfInterest.create(
                        com.google.mediapipe.tasks.components.containers.NormalizedKeypoint.create(at[0], at[1]))).confidenceMasks().get();
                com.google.mediapipe.framework.image.MPImage mask = masks.get(masks.size() - 1);
                java.nio.FloatBuffer m = com.google.mediapipe.framework.image.ByteBufferExtractor.extract(mask).asFloatBuffer();
                if (mask.getWidth() != w || mask.getHeight() != h) return;
                int[] in = new int[w * h], out = new int[w * h];
                small.getPixels(in, 0, w, 0, 0, w, h);
                int area = 0;
                for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
                    int i = y * w + x;
                    if (m.get(i) < .5f) continue;
                    area++;
                    boolean edge = m.get(i - 1) < .5f || m.get(i + 1) < .5f || m.get(i - w) < .5f || m.get(i + w) < .5f;
                    out[i] = edge ? line : 0xFF000000 | ((in[i] & 0xC0C0C0) + 0x202020);
                }
                // a huge area means it picked the background
                ui.cut = area > w * h * .4f ? null : Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888);
                ui.cutAt = SystemClock.uptimeMillis();
            } catch (Exception e) { ui.say("Copier unavailable"); }
            finally { cutting = false; }
        });
    }

    void startFace() {
        if (faces != null || prefs.getInt("face", 0) != 0) return;
        try {
            faces = com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker.createFromOptions(this,
                com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker.FaceLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setNumFaces(1)
                    .setResultListener((res, img) -> {
                        if (res.faceLandmarks().isEmpty()) return;
                        List<NormalizedLandmark> l = res.faceLandmarks().get(0);
                        float[] pts = new float[FACE.length * 2];
                        for (int i = 0; i < FACE.length; i++) { pts[i * 2] = l.get(FACE[i]).x(); pts[i * 2 + 1] = l.get(FACE[i]).y(); }
                        ui.faceAt = SystemClock.uptimeMillis();
                        ui.face = pts;
                    })
                    .build());
        } catch (Exception e) { ui.say("Face tracking unavailable"); }
    }
    SpeechRecognizer speech;
    boolean resumed;
    Net.Host host;
    Net.Pad pad;

    void startHost() { if (host == null) { host = new Net.Host(); host.start(); } }

    void askPad(int side) {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        in.setText(prefs.getString("code", ""));
        new android.app.AlertDialog.Builder(this).setTitle("Enter the code on the VR phone").setView(in)
            .setPositiveButton("Connect", (d, w) -> {
                stopVoice();
                prefs.edit().putString("code", in.getText().toString().trim()).apply();
                pad = new Net.Pad(this, side, in.getText().toString().trim());
                try { ProcessCameraProvider.getInstance(this).get().unbindAll(); } catch (Exception ignored) {}
                setContentView(pad);
            }).setNegativeButton("Cancel", null).show();
    }

    @Override public void onBackPressed() { if (pad != null) recreate(); else super.onBackPressed(); }
    android.webkit.WebView web;
    ImageAnalysis analysis;
    final Bitmap[] shots = new Bitmap[2];
    int shot;
    long downAt;
    final Runnable capture = new Runnable() { public void run() {
        shot ^= 1;
        if (shots[shot] == null) shots[shot] = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(shots[shot]);
        c.drawColor(Color.WHITE);
        c.translate(-web.getScrollX(), -web.getScrollY());
        web.draw(c);
        ui.page2d = shots[shot];
        main.postDelayed(this, 66);
    }};

    void openWeb(String src) {
        runOnUiThread(() -> {
            main.removeCallbacks(capture);
            ui.page2d = null;
            if (src.startsWith("http")) web.loadUrl(src);
            else web.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><body style='font:24px sans-serif;text-align:center'>" + src, "text/html", "utf-8", null);
            main.postDelayed(capture, 100);
        });
    }

    void scrollWeb(int by) { runOnUiThread(() -> web.scrollBy(0, by)); }

    void closeWeb() { runOnUiThread(() -> { main.removeCallbacks(capture); web.loadUrl("about:blank"); }); }

    void touchWeb(int action, float x, float y) {
        runOnUiThread(() -> {
            if (action == MotionEvent.ACTION_DOWN) { downAt = SystemClock.uptimeMillis(); web.requestFocus(); }
            MotionEvent e = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x, y, 0);
            web.dispatchTouchEvent(e);
            e.recycle();
        });
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        getWindow().getDecorView().setSystemUiVisibility(5894);
    }
    long lastTs;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("qux", 0);
        ui = new Ui(this);
        view = new GLSurfaceView(this);
        view.setEGLContextClientVersion(2);
        view.setRenderer(ui);
        view.setOnTouchListener((v, e) -> {
            int act = e.getActionMasked(); float x = e.getX(), y = e.getY();
            view.queueEvent(() -> ui.touch(act, x, y));
            return true;
        });
        web = new android.webkit.WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebViewClient(new android.webkit.WebViewClient());
        web.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        web.setInitialScale(150);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.addView(web, new android.widget.FrameLayout.LayoutParams(900, 600));
        root.addView(view);
        setContentView(root);
        new Thread(this::loadApps).start();
        requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, 1);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        super.onRequestPermissionsResult(c, p, r);
        if (checkSelfPermission(Manifest.permission.CAMERA) == 0) startCamera();
        else ui.say("Camera permission is required. Enable it in Settings.");
        startVoice();
    }

    void startCamera() {
        startFace();
        startPose();
        try {
            if (hands == null) hands = HandLandmarker.createFromOptions(this,
                HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task")
                        .setDelegate(prefs.getInt("gpu", 0) == 1 ? com.google.mediapipe.tasks.core.Delegate.GPU : com.google.mediapipe.tasks.core.Delegate.CPU).build())
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setMinHandDetectionConfidence(.4f)
                    .setMinHandPresenceConfidence(.3f)
                    .setMinTrackingConfidence(.3f)
                    .setNumHands(prefs.getInt("hands", 0) == 0 ? 2 : 1)
                    .setResultListener((res, img) -> {
                        float[][] out = new float[2][];
                        for (int h = 0; h < res.landmarks().size() && h < 2; h++) {
                            List<NormalizedLandmark> l = res.landmarks().get(h);
                            float[] pts = new float[42];
                            for (int i = 0; i < 21; i++) { pts[i * 2] = l.get(i).x(); pts[i * 2 + 1] = l.get(i).y(); }
                            int slot = res.handednesses().get(h).get(0).categoryName().equals("Left") ? 0 : 1;
                            if (out[slot] != null) slot = 1 - slot;
                            out[slot] = pts;
                        }
                        ui.detected = out;
                    })
                    .setErrorListener(e -> ui.say("Hand tracking error"))
                    .build());
        } catch (Exception e) { ui.say("Hand tracking unavailable. Touch still works."); }

        com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                boolean front = prefs.getInt("cam", 0) == 1;
                ImageAnalysis a = new ImageAnalysis.Builder()
                    .setTargetResolution(new android.util.Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetRotation(getWindowManager().getDefaultDisplay().getRotation())
                    .build();
                analysis = a;
                a.setAnalyzer(camThread, img -> {
                    try {
                        Bitmap raw = img.toBitmap();
                        Matrix m = new Matrix();
                        m.postRotate(img.getImageInfo().getRotationDegrees());
                        if (front) m.postScale(-1, 1);
                        Bitmap bmp = Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), raw.getHeight(), m, true);
                        ui.frame = bmp;
                        long ts = Math.max(lastTs + 1, SystemClock.uptimeMillis());
                        lastTs = ts;
                        if (hands != null) hands.detectAsync(new BitmapImageBuilder(bmp).build(), ts);
                        frames++;
                        if (faces != null && prefs.getInt("face", 0) == 0 && frames % 3 == 0) faces.detectAsync(new BitmapImageBuilder(bmp).build(), ts);
                        if (pose != null && prefs.getInt("avatar", 0) == 0 && prefs.getInt("bg", 0) != 0 && frames % 4 == 1) pose.detectAsync(new BitmapImageBuilder(bmp).build(), ts);
                        float[] at = ui.grip;
                        if (at != null && !cutting) cutOut(bmp, at, ui.lineColor());
                    } finally { img.close(); }
                });
                provider.unbindAll();
                provider.bindToLifecycle(this, front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA, a);
            } catch (Exception e) { ui.say("Camera could not start"); }
        }, ContextCompat.getMainExecutor(this));
    }

    void resetHands() {
        camThread.execute(() -> {
            if (hands != null) { hands.close(); hands = null; }
            runOnUiThread(this::startCamera);
        });
    }

    void feedback() {
        runOnUiThread(() -> {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            view.playSoundEffect(SoundEffectConstants.CLICK);
        });
    }

    void startVoice() {
        stopVoice();
        if (pad != null) return;
        if (!resumed || prefs.getInt("voice", 0) == 1 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) != 0) return;
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { ui.say("No speech service. Tap the screen with no button to open."); return; }
        speech = SpeechRecognizer.createSpeechRecognizer(this);
        speech.setRecognitionListener(new RecognitionListener() {
            public void onResults(Bundle b) { heard(b); again(); }
            public void onPartialResults(Bundle b) { if (heard(b)) again(); }
            public void onError(int e) { main.postDelayed(() -> mute(false), 300); again(); }
            public void onReadyForSpeech(Bundle b) { main.postDelayed(() -> mute(false), 300); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onEvent(int a, Bundle b) {}
        });
        listenNow();
    }

    void listenNow() {
        if (speech == null) return;
        mute(true);
        speech.cancel();
        speech.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5));
    }

    void again() { main.removeCallbacks(listen); main.postDelayed(listen, 500); }

    void stopVoice() {
        main.removeCallbacks(listen);
        if (speech != null) { speech.destroy(); speech = null; }
        mute(false);
    }

    void mute(boolean on) {
        ((AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(AudioManager.STREAM_MUSIC,
            on ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0);
    }

    // "Qux" is not a dictionary word, so accept what recognizers usually hear instead
    boolean heard(Bundle b) {
        ArrayList<String> list = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null) return false;
        for (String s : list) {
            String t = s.toLowerCase(Locale.US);
            if (t.contains("open menu") || t.contains("open apps")) { view.queueEvent(() -> ui.open(1)); return true; }
            if (!t.matches(".*\\b(qux|quux|kux|cux|cooks?|cox|quacks?|quix|quick|ques?|cues?|queue ?x|q ?x|box|books|bucks|ducks|crux)\\b.*")) continue;
            if (t.contains("open")) { view.queueEvent(() -> ui.open(1)); return true; }
            if (t.contains("close")) { view.queueEvent(() -> ui.open(0)); return true; }
        }
        return false;
    }

    void loadApps() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = getPackageManager().queryIntentActivities(i, 0);
        Collections.sort(found, new ResolveInfo.DisplayNameComparator(getPackageManager()));
        for (ResolveInfo r : found) {
            if (r.activityInfo.packageName.equals(getPackageName())) continue;
            Bitmap bmp = Ui.card(r.loadLabel(getPackageManager()).toString(), r.loadIcon(getPackageManager()));
            ComponentName cn = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
            ui.apps.add(new Ui.Btn("app", bmp, cn));
        }
        ui.dirty = true;
    }

    void launch(ComponentName cn) {
        runOnUiThread(() -> {
            try { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { ui.say("Can't open that app"); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        view.onResume();
        getWindow().getDecorView().setSystemUiVisibility(5894);
        SensorManager s = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor g = s.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        if (g == null) g = s.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR); // phones with no gyroscope
        if (g != null) s.registerListener(this, g, SensorManager.SENSOR_DELAY_GAME);
        startVoice();
    }

    @Override protected void onPause() {
        resumed = false;
        stopVoice();
        ((SensorManager) getSystemService(SENSOR_SERVICE)).unregisterListener(this);
        view.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (host != null) host.close();
        camThread.execute(() -> { if (hands != null) { hands.close(); hands = null; } });
        camThread.shutdown();
        super.onDestroy();
    }

    public void onSensorChanged(SensorEvent e) {
        float[] r = new float[9], out = new float[9];
        SensorManager.getRotationMatrixFromVector(r, e.values);
        int turn = getWindowManager().getDefaultDisplay().getRotation();
        if (analysis != null) analysis.setTargetRotation(turn);
        int x = turn == Surface.ROTATION_0 ? SensorManager.AXIS_X : turn == Surface.ROTATION_90 ? SensorManager.AXIS_Y
            : turn == Surface.ROTATION_180 ? SensorManager.AXIS_MINUS_X : SensorManager.AXIS_MINUS_Y;
        int y = turn == Surface.ROTATION_0 ? SensorManager.AXIS_Y : turn == Surface.ROTATION_90 ? SensorManager.AXIS_MINUS_X
            : turn == Surface.ROTATION_180 ? SensorManager.AXIS_MINUS_Y : SensorManager.AXIS_X;
        SensorManager.remapCoordinateSystem(r, x, y, out);
        float[] old = ui.rot;
        if (old != null && e.sensor.getType() == Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
            for (int i = 0; i < 9; i++) out[i] = old[i] + (out[i] - old[i]) * .12f;
        ui.rot = out;
    }

    public void onAccuracyChanged(Sensor s, int a) {}
}
