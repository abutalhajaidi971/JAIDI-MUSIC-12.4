package com.jaidimusic.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.LruCache;
import android.view.KeyEvent;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.webkit.WebViewAssetLoader;

import com.jaidimusic.app.data.MediaScannerHelper;
import com.jaidimusic.app.model.SongItem;
import com.jaidimusic.app.service.MusicPlaybackService;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;
import org.jaudiotagger.tag.images.ArtworkFactory;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    public static final String PREFS_NAME = "jaidi_music_prefs";
    public static final String KEY_APP_THEME = "app_theme";
    public static final String KEY_SEEKBAR_STYLE = "seekbar_style";
    public static final String KEY_CACHED_SONGS = "cached_songs_json";

    private static final String HOST = "appassets.androidplatform.net";
    private static final String COVER_FILE = "user_cover.png";
    private static final String AVATAR_FILE = "avatar_saved.png";
    private static final int PERM_REQ_CODE = 2001;

    private WebView webView;
    private WebViewAssetLoader assetLoader;
    private SharedPreferences prefs;
    private AudioManager audioManager;
    private MusicPlaybackService musicService;
    private boolean serviceBound = false;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, byte[]> thumbCache = new LruCache<String, byte[]>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, byte[] value) { return value.length; }
    };
    private final LruCache<String, byte[]> fullArtCache = new LruCache<String, byte[]>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, byte[] value) { return value.length; }
    };

    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (serviceBound && musicService != null) {
                musicService.emitCurrentState();
            }
            mainHandler.postDelayed(this, 450);
        }
    };

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            MusicPlaybackService.LocalBinder binder = (MusicPlaybackService.LocalBinder) service;
            musicService = binder.getService();
            serviceBound = true;
            musicService.setListener((filePath, isPlaying, positionMs, durationMs, shuffle, repeatMode) -> {
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("filePath", filePath);
                    obj.put("isPlaying", isPlaying);
                    obj.put("positionMs", positionMs);
                    obj.put("durationMs", durationMs);
                    obj.put("shuffle", shuffle);
                    obj.put("repeatMode", repeatMode);
                    evalJs("window.__jaidiOnPlaybackUpdate && window.__jaidiOnPlaybackUpdate(" + obj + ");");
                } catch (Exception ignored) {}
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            serviceBound = false;
            musicService = null;
        }
    };

    private final ActivityResultLauncher<String> pickHomeImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                executor.execute(() -> {
                    try (InputStream is = getContentResolver().openInputStream(uri)) {
                        if (is == null) return;
                        Bitmap bmp = BitmapFactory.decodeStream(is);
                        if (bmp == null) return;
                        File outFile = new File(getFilesDir(), COVER_FILE);
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            bmp.compress(Bitmap.CompressFormat.PNG, 92, fos);
                        }
                        String url = "/home-cover?v=" + System.currentTimeMillis();
                        evalJs("window.__jaidiOnHomeImageChanged && window.__jaidiOnHomeImageChanged(" + JSONObject.quote(url) + ");");
                    } catch (Exception ignored) {}
                });
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        webView = findViewById(R.id.webView);

        String savedTheme = prefs.getString(KEY_APP_THEME, "default");
        applySystemTheme(savedTheme);

        final WebViewAssetLoader.AssetsPathHandler rawAssets =
                new WebViewAssetLoader.AssetsPathHandler(this);
        assetLoader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/", path -> {
                    String clean = path.startsWith("/") ? path.substring(1) : path;
                    if (clean.isEmpty()) clean = "index.html";
                    return rawAssets.handle("www/" + clean);
                })
                .build();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new JaidiBridge(), "JaidiNative");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String path = uri.getPath() != null ? uri.getPath() : "";
                if ("/jaidi-art".equals(path)) {
                    return serveArtwork(uri);
                }
                if ("/home-cover".equals(path)) {
                    return serveInternalFile(new File(getFilesDir(), COVER_FILE), "image/png");
                }
                if ("/profile-avatar".equals(path)) {
                    return serveInternalFile(new File(getFilesDir(), AVATAR_FILE), "image/png");
                }
                return assetLoader.shouldInterceptRequest(uri);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                String t = prefs.getString(KEY_APP_THEME, "default");
                evalJs("window.__jaidiApplyTheme && window.__jaidiApplyTheme(" + JSONObject.quote(t) + ");");
            }
        });

        requestAudioPermissionsIfNeeded();
        bindService(new Intent(this, MusicPlaybackService.class), serviceConnection, Context.BIND_AUTO_CREATE);
        webView.loadUrl("https://" + HOST + "/index.html");
        mainHandler.postDelayed(progressTicker, 500);
    }

    private void applySystemTheme(String rawTheme) {
        String theme = normalizeTheme(rawTheme);
        int bgColor;
        boolean lightIcons;
        if ("extra-black".equals(theme)) {
            bgColor = Color.parseColor("#000000");
            lightIcons = false;
        } else if ("white".equals(theme)) {
            bgColor = Color.parseColor("#FFFFFF");
            lightIcons = true;
        } else {
            bgColor = Color.parseColor("#0B1026");
            lightIcons = false;
        }

        mainHandler.post(() -> {
            Window window = getWindow();
            window.setStatusBarColor(bgColor);
            window.setNavigationBarColor(bgColor);
            WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(window, window.getDecorView());
            controller.setAppearanceLightStatusBars(lightIcons);
            controller.setAppearanceLightNavigationBars(lightIcons);
            findViewById(R.id.rootContainer).setBackgroundColor(bgColor);
            if (webView != null) webView.setBackgroundColor(bgColor);
        });
    }

    private String normalizeTheme(String t) {
        if ("extra-black".equals(t) || "white".equals(t) || "default".equals(t)) return t;
        return "default";
    }

    private WebResourceResponse serveArtwork(Uri uri) {
        String filePath = uri.getQueryParameter("path");
        String thumbFlag = uri.getQueryParameter("thumb");
        boolean isThumb = !"0".equals(thumbFlag);
        if (filePath == null || filePath.isEmpty()) return null;

        String cacheKey = filePath + "|" + (isThumb ? "t" : "f");
        LruCache<String, byte[]> cache = isThumb ? thumbCache : fullArtCache;
        byte[] bytes = cache.get(cacheKey);
        if (bytes == null) {
            byte[] raw = MediaScannerHelper.extractEmbeddedArt(filePath);
            if (raw != null && raw.length > 0) {
                if (isThumb) {
                    Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
                    if (bmp != null) {
                        int maxDim = 512;
                        float scale = Math.min(1f, (float) maxDim / Math.max(bmp.getWidth(), bmp.getHeight()));
                        Bitmap scaled = scale < 1f
                                ? Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * scale)), Math.max(1, Math.round(bmp.getHeight() * scale)), true)
                                : bmp;
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        scaled.compress(Bitmap.CompressFormat.JPEG, 84, bos);
                        bytes = bos.toByteArray();
                    }
                } else {
                    bytes = raw;
                }
                if (bytes != null) cache.put(cacheKey, bytes);
            }
        }
        if (bytes == null) return null;
        return new WebResourceResponse("image/jpeg", null, new ByteArrayInputStream(bytes));
    }

    private WebResourceResponse serveInternalFile(File f, String mime) {
        try {
            if (!f.exists()) return null;
            return new WebResourceResponse(mime, null, new FileInputStream(f));
        } catch (Exception ignored) {
            return null;
        }
    }

    private void requestAudioPermissionsIfNeeded() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_MEDIA_AUDIO);
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
        }
        if (!needed.isEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toArray(new String[0]), PERM_REQ_CODE);
        }
    }

    private void evalJs(String script) {
        mainHandler.post(() -> {
            if (webView != null) webView.evaluateJavascript(script, null);
        });
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (audioManager != null) {
                int dir = keyCode == KeyEvent.KEYCODE_VOLUME_UP ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0);
                int max = Math.max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                int pct = Math.round((cur * 100f) / max);
                evalJs("window.__jaidiOnVolumeChange && window.__jaidiOnVolumeChange(" + pct + ");");
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript("window.__jaidiHandleBackPress ? window.__jaidiHandleBackPress() : false;", value -> {
                if (!"true".equals(value)) {
                    MainActivity.super.onBackPressed();
                }
            });
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacks(progressTicker);
        if (serviceBound) {
            unbindService(serviceConnection);
            serviceBound = false;
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    public class JaidiBridge {
        @JavascriptInterface
        public boolean isNativeApp() {
            return true;
        }

        @JavascriptInterface
        public void scanMedia() {
            executor.execute(() -> {
                List<SongItem> songs = MediaScannerHelper.scanAudio(MainActivity.this);
                JSONArray arr = new JSONArray();
                for (SongItem item : songs) arr.put(item.toJson());
                String json = arr.toString();
                prefs.edit().putString(KEY_CACHED_SONGS, json).apply();
                evalJs("window.__jaidiOnSongsLoaded && window.__jaidiOnSongsLoaded(" + json + ");");
            });
        }

        @JavascriptInterface
        public String getCachedSongsJson() {
            return prefs.getString(KEY_CACHED_SONGS, "[]");
        }

        @JavascriptInterface
        public void playSong(String filePath, String queueJson, int index) {
            executor.execute(() -> {
                List<SongItem> q = new ArrayList<>();
                try {
                    JSONArray arr = new JSONArray(queueJson);
                    for (int i = 0; i < arr.length(); i++) {
                        q.add(SongItem.fromJson(arr.getJSONObject(i)));
                    }
                } catch (Exception ignored) {}
                mainHandler.post(() -> {
                    if (musicService != null) musicService.playSong(filePath, q, index);
                });
            });
        }

        @JavascriptInterface
        public void togglePlayPause() {
            mainHandler.post(() -> { if (musicService != null) musicService.togglePlayPause(); });
        }

        @JavascriptInterface
        public void playNext() {
            mainHandler.post(() -> { if (musicService != null) musicService.playNext(); });
        }

        @JavascriptInterface
        public void playPrevious() {
            mainHandler.post(() -> { if (musicService != null) musicService.playPrevious(); });
        }

        @JavascriptInterface
        public void seekTo(long positionMs) {
            mainHandler.post(() -> { if (musicService != null) musicService.seekTo(positionMs); });
        }

        @JavascriptInterface
        public void setShuffle(boolean enabled) {
            mainHandler.post(() -> { if (musicService != null) musicService.setShuffle(enabled); });
        }

        @JavascriptInterface
        public void setRepeatMode(String mode) {
            mainHandler.post(() -> { if (musicService != null) musicService.setRepeatMode(mode); });
        }

        @JavascriptInterface
        public void saveArtworkToGallery(String filePath, String title) {
            executor.execute(() -> {
                byte[] art = MediaScannerHelper.extractEmbeddedArt(filePath);
                if (art == null) {
                    showToast("No embedded artwork found");
                    return;
                }
                try {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.Images.Media.DISPLAY_NAME, (title != null ? title : "cover") + "_" + System.currentTimeMillis() + ".jpg");
                    cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/JAIDI MUSIC");
                    }
                    Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                    if (uri != null) {
                        try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                            if (os != null) os.write(art);
                        }
                        showToast("Artwork saved to Gallery");
                    }
                } catch (Exception e) {
                    showToast("Failed to save artwork");
                }
            });
        }

        @JavascriptInterface
        public void pickHomeImage() {
            mainHandler.post(() -> pickHomeImageLauncher.launch("image/*"));
        }

        @JavascriptInterface
        public String getHomeImageUrl() {
            File f = new File(getFilesDir(), COVER_FILE);
            return f.exists() ? "/home-cover?v=" + f.lastModified() : "";
        }

        @JavascriptInterface
        public void resetHomeImage() {
            File f = new File(getFilesDir(), COVER_FILE);
            if (f.exists()) f.delete();
            evalJs("window.__jaidiOnHomeImageChanged && window.__jaidiOnHomeImageChanged('');");
        }

        @JavascriptInterface
        public void saveProfileAvatarBase64(String base64Data) {
            executor.execute(() -> {
                try {
                    String payload = base64Data.contains(",") ? base64Data.substring(base64Data.indexOf(',') + 1) : base64Data;
                    byte[] bytes = Base64.decode(payload, Base64.DEFAULT);
                    File f = new File(getFilesDir(), AVATAR_FILE);
                    try (FileOutputStream fos = new FileOutputStream(f)) {
                        fos.write(bytes);
                    }
                    String url = "/profile-avatar?v=" + f.lastModified();
                    evalJs("window.__jaidiOnProfileAvatarChanged && window.__jaidiOnProfileAvatarChanged(" + JSONObject.quote(url) + ");");
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public String getProfileAvatarUrl() {
            File f = new File(getFilesDir(), AVATAR_FILE);
            return f.exists() ? "/profile-avatar?v=" + f.lastModified() : "";
        }

        @JavascriptInterface
        public void resetProfileAvatar() {
            File f = new File(getFilesDir(), AVATAR_FILE);
            if (f.exists()) f.delete();
            evalJs("window.__jaidiOnProfileAvatarChanged && window.__jaidiOnProfileAvatarChanged('');");
        }

        @JavascriptInterface
        public void savePermanentTag(String filePath, String title, String artist, String album, String newCoverBase64) {
            executor.execute(() -> {
                boolean ok = false;
                long lastMod = System.currentTimeMillis() / 1000L;
                try {
                    File audioFileObj = new File(filePath);
                    AudioFile af = AudioFileIO.read(audioFileObj);
                    Tag tag = af.getTagOrCreateAndSetDefault();
                    tag.setField(FieldKey.TITLE, title);
                    tag.setField(FieldKey.ARTIST, artist);
                    tag.setField(FieldKey.ALBUM, album);
                    if (newCoverBase64 != null && !newCoverBase64.isEmpty()) {
                        String payload = newCoverBase64.contains(",") ? newCoverBase64.substring(newCoverBase64.indexOf(',') + 1) : newCoverBase64;
                        byte[] imgBytes = Base64.decode(payload, Base64.DEFAULT);
                        File tmp = File.createTempFile("jaidi_cover_", ".jpg", getCacheDir());
                        try (FileOutputStream fos = new FileOutputStream(tmp)) {
                            fos.write(imgBytes);
                        }
                        Artwork art = ArtworkFactory.createArtworkFromFile(tmp);
                        tag.deleteArtworkField();
                        tag.setField(art);
                        tmp.delete();
                    }
                    af.commit();
                    thumbCache.remove(filePath + "|t");
                    fullArtCache.remove(filePath + "|f");
                    MediaScannerConnection.scanFile(MainActivity.this, new String[]{filePath}, null, null);
                    ok = true;
                } catch (Exception ignored) {}
                evalJs("window.__jaidiOnTagSaved && window.__jaidiOnTagSaved("
                        + JSONObject.quote(filePath) + "," + ok + ","
                        + JSONObject.quote(title) + "," + JSONObject.quote(artist) + ","
                        + JSONObject.quote(album) + "," + lastMod + ");");
            });
        }

        @JavascriptInterface
        public void showToast(String message) {
            mainHandler.post(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public void moveAudioFile(String filePath, String targetFolder) {
            executor.execute(() -> {
                try {
                    File src = new File(filePath);
                    File dstDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), targetFolder);
                    if (!dstDir.exists()) dstDir.mkdirs();
                    File dst = new File(dstDir, src.getName());
                    if (src.renameTo(dst)) {
                        MediaScannerConnection.scanFile(MainActivity.this, new String[]{src.getAbsolutePath(), dst.getAbsolutePath()}, null, null);
                        scanMedia();
                    }
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void copyAudioFile(String filePath, String targetFolder) {
            executor.execute(() -> {
                try {
                    File src = new File(filePath);
                    File dstDir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), targetFolder);
                    if (!dstDir.exists()) dstDir.mkdirs();
                    File dst = new File(dstDir, src.getName());
                    try (FileInputStream fis = new FileInputStream(src); FileOutputStream fos = new FileOutputStream(dst)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    MediaScannerConnection.scanFile(MainActivity.this, new String[]{dst.getAbsolutePath()}, null, null);
                    scanMedia();
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void deleteAudioFile(String filePath) {
            executor.execute(() -> {
                try {
                    File src = new File(filePath);
                    if (src.exists() && src.delete()) {
                        MediaScannerConnection.scanFile(MainActivity.this, new String[]{filePath}, null, null);
                        scanMedia();
                    }
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public String getSeekbarStyle() {
            return prefs.getString(KEY_SEEKBAR_STYLE, "welding");
        }

        @JavascriptInterface
        public void setSeekbarStyle(String style) {
            if ("waveform".equals(style) || "classic".equals(style) || "welding".equals(style)) {
                prefs.edit().putString(KEY_SEEKBAR_STYLE, style).apply();
            }
        }

        @JavascriptInterface
        public int getVolumePercent() {
            if (audioManager == null) return 75;
            int max = Math.max(1, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
            return Math.round((cur * 100f) / max);
        }

        @JavascriptInterface
        public void setVolumePercent(int percent) {
            if (audioManager == null) return;
            int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int target = Math.max(0, Math.min(max, Math.round((percent / 100f) * max)));
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            mainHandler.post(() -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public String getAppTheme() {
            return prefs.getString(KEY_APP_THEME, "default");
        }

        @JavascriptInterface
        public void setAppTheme(String theme) {
            String valid = normalizeTheme(theme);
            prefs.edit().putString(KEY_APP_THEME, valid).apply();
            applySystemTheme(valid);
            evalJs("window.__jaidiApplyTheme && window.__jaidiApplyTheme(" + JSONObject.quote(valid) + ");");
        }
    }
}
