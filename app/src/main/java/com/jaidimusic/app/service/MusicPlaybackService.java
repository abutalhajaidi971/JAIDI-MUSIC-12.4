package com.jaidimusic.app.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;

import com.jaidimusic.app.MainActivity;
import com.jaidimusic.app.R;
import com.jaidimusic.app.model.SongItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class MusicPlaybackService extends Service {
    public static final String CHANNEL_ID = "jaidi_music_playback";
    public static final int NOTIF_ID = 1201;

    public static final String ACTION_PLAY_PAUSE = "com.jaidimusic.app.ACTION_PLAY_PAUSE";
    public static final String ACTION_NEXT = "com.jaidimusic.app.ACTION_NEXT";
    public static final String ACTION_PREV = "com.jaidimusic.app.ACTION_PREV";

    public interface Listener {
        void onPlaybackUpdate(String filePath, boolean isPlaying, long positionMs, long durationMs, boolean shuffle, String repeatMode);
    }

    public class LocalBinder extends Binder {
        public MusicPlaybackService getService() {
            return MusicPlaybackService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private MediaPlayer mediaPlayer;
    private MediaSessionCompat mediaSession;
    private Listener listener;

    private List<SongItem> queue = new ArrayList<>();
    private int currentIndex = 0;
    private boolean shuffle = false;
    private String repeatMode = "all";
    private final Random random = new Random();

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        mediaSession = new MediaSessionCompat(this, "JaidiMusicSession");
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override
            public void onPlay() { togglePlayPause(); }
            @Override
            public void onPause() { togglePlayPause(); }
            @Override
            public void onSkipToNext() { playNext(); }
            @Override
            public void onSkipToPrevious() { playPrevious(); }
            @Override
            public void onSeekTo(long pos) { seekTo(pos); }
        });
        mediaSession.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            switch (intent.getAction()) {
                case ACTION_PLAY_PAUSE:
                    togglePlayPause();
                    break;
                case ACTION_NEXT:
                    playNext();
                    break;
                case ACTION_PREV:
                    playPrevious();
                    break;
            }
        }
        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void playSong(String filePath, List<SongItem> newQueue, int index) {
        if (newQueue != null && !newQueue.isEmpty()) {
            this.queue = new ArrayList<>(newQueue);
            this.currentIndex = Math.max(0, Math.min(index, queue.size() - 1));
        }
        releasePlayer();
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            mediaPlayer.setDataSource(filePath);
            mediaPlayer.setOnPreparedListener(mp -> {
                mp.start();
                updateForegroundNotification();
                notifyState();
            });
            mediaPlayer.setOnCompletionListener(mp -> handleCompletion());
            mediaPlayer.prepareAsync();
        } catch (Exception ignored) {
            notifyState();
        }
    }

    private void handleCompletion() {
        if ("one".equals(repeatMode)) {
            seekTo(0);
            if (mediaPlayer != null) mediaPlayer.start();
            notifyState();
            return;
        }
        if ("off".equals(repeatMode) && currentIndex >= queue.size() - 1 && !shuffle) {
            notifyState();
            return;
        }
        playNext();
    }

    public void togglePlayPause() {
        if (mediaPlayer == null) return;
        try {
            if (mediaPlayer.isPlaying()) mediaPlayer.pause();
            else mediaPlayer.start();
            updateForegroundNotification();
            notifyState();
        } catch (Exception ignored) {}
    }

    public void playNext() {
        if (queue.isEmpty()) return;
        if (shuffle && queue.size() > 1) {
            int next = random.nextInt(queue.size());
            if (next == currentIndex) next = (next + 1) % queue.size();
            currentIndex = next;
        } else {
            currentIndex = (currentIndex + 1) % queue.size();
        }
        playSong(queue.get(currentIndex).filePath, queue, currentIndex);
    }

    public void playPrevious() {
        if (queue.isEmpty()) return;
        if (mediaPlayer != null && mediaPlayer.getCurrentPosition() > 3500) {
            seekTo(0);
            return;
        }
        currentIndex = (currentIndex - 1 + queue.size()) % queue.size();
        playSong(queue.get(currentIndex).filePath, queue, currentIndex);
    }

    public void seekTo(long positionMs) {
        if (mediaPlayer == null) return;
        try {
            mediaPlayer.seekTo((int) Math.max(0, positionMs));
            notifyState();
        } catch (Exception ignored) {}
    }

    public void setShuffle(boolean enabled) {
        this.shuffle = enabled;
        notifyState();
    }

    public void setRepeatMode(String mode) {
        if ("off".equals(mode) || "all".equals(mode) || "one".equals(mode)) {
            this.repeatMode = mode;
        }
        notifyState();
    }

    public void emitCurrentState() {
        notifyState();
    }

    private SongItem getCurrentSong() {
        if (queue.isEmpty() || currentIndex < 0 || currentIndex >= queue.size()) return null;
        return queue.get(currentIndex);
    }

    private void notifyState() {
        SongItem song = getCurrentSong();
        boolean playing = false;
        long pos = 0L;
        long dur = song != null ? song.durationMs : 0L;
        try {
            if (mediaPlayer != null) {
                playing = mediaPlayer.isPlaying();
                pos = mediaPlayer.getCurrentPosition();
                int mpDur = mediaPlayer.getDuration();
                if (mpDur > 0) dur = mpDur;
            }
        } catch (Exception ignored) {}

        PlaybackStateCompat state = new PlaybackStateCompat.Builder()
                .setActions(PlaybackStateCompat.ACTION_PLAY_PAUSE
                        | PlaybackStateCompat.ACTION_SKIP_TO_NEXT
                        | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackStateCompat.ACTION_SEEK_TO)
                .setState(playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED, pos, 1f)
                .build();
        mediaSession.setPlaybackState(state);

        if (listener != null && song != null) {
            listener.onPlaybackUpdate(song.filePath, playing, pos, dur, shuffle, repeatMode);
        }
    }

    private void updateForegroundNotification() {
        SongItem song = getCurrentSong();
        String title = song != null ? song.title : "JAIDI MUSIC";
        String artist = song != null ? song.artist : "Ready";
        boolean playing = mediaPlayer != null && mediaPlayer.isPlaying();

        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent contentPi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification notif = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_headphones_logo)
                .setContentTitle(title)
                .setContentText(artist)
                .setContentIntent(contentPi)
                .setOngoing(playing)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(R.drawable.ic_prev_white, "Previous", actionPi(ACTION_PREV, 1))
                .addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play, playing ? "Pause" : "Play", actionPi(ACTION_PLAY_PAUSE, 2))
                .addAction(R.drawable.ic_next_white, "Next", actionPi(ACTION_NEXT, 3))
                .setStyle(new MediaStyle().setMediaSession(mediaSession.getSessionToken()).setShowActionsInCompactView(0, 1, 2))
                .build();

        startForeground(NOTIF_ID, notif);
    }

    private PendingIntent actionPi(String action, int reqCode) {
        Intent i = new Intent(this, MusicPlaybackService.class);
        i.setAction(action);
        return PendingIntent.getService(this, reqCode, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private void releasePlayer() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.reset();
                mediaPlayer.release();
            } catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    @Override
    public void onDestroy() {
        releasePlayer();
        if (mediaSession != null) mediaSession.release();
        super.onDestroy();
    }
}
