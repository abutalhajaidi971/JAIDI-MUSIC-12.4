package com.jaidimusic.app.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.provider.MediaStore;

import com.jaidimusic.app.model.SongItem;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class MediaScannerHelper {
    private MediaScannerHelper() {}

    public static List<SongItem> scanAudio(Context context) {
        List<SongItem> songs = new ArrayList<>();
        ContentResolver resolver = context.getContentResolver();
        String[] projection = new String[] {
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DATE_MODIFIED
        };

        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        String sortOrder = MediaStore.Audio.Media.DATE_ADDED + " DESC";

        Cursor cursor = null;
        try {
            cursor = resolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    null,
                    sortOrder
            );
            if (cursor != null && cursor.moveToFirst()) {
                int dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA);
                int titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                int albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
                int durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
                int addedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED);
                int modCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED);

                do {
                    String path = cursor.getString(dataCol);
                    if (path == null || path.isEmpty()) continue;
                    File f = new File(path);
                    if (!f.exists()) continue;

                    String folder = f.getParentFile() != null ? f.getParentFile().getName() : "Music";
                    String title = cursor.getString(titleCol);
                    String artist = cursor.getString(artistCol);
                    String album = cursor.getString(albumCol);
                    long dur = cursor.getLong(durCol);
                    long added = cursor.getLong(addedCol);
                    long mod = cursor.getLong(modCol);
                    if (mod == 0L) mod = f.lastModified() / 1000L;

                    songs.add(new SongItem(
                            path,
                            title != null && !title.isEmpty() ? title : f.getName(),
                            artist != null && !artist.isEmpty() ? artist : "Unknown Artist",
                            album != null && !album.isEmpty() ? album : "Unknown Album",
                            folder,
                            dur,
                            added,
                            0,
                            mod,
                            true
                    ));
                } while (cursor.moveToNext());
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return songs;
    }

    public static byte[] extractEmbeddedArt(String filePath) {
        if (filePath == null || filePath.isEmpty()) return null;
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(filePath);
            return retriever.getEmbeddedPicture();
        } catch (Exception ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {}
        }
    }
}
