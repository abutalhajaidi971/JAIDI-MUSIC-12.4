package com.jaidimusic.app.model;

import org.json.JSONException;
import org.json.JSONObject;

public class SongItem {
    public String filePath;
    public String title;
    public String artist;
    public String album;
    public String folder;
    public long durationMs;
    public long dateAddedSec;
    public int playCount;
    public long lastModified;
    public boolean hasArt;

    public SongItem() {}

    public SongItem(
            String filePath,
            String title,
            String artist,
            String album,
            String folder,
            long durationMs,
            long dateAddedSec,
            int playCount,
            long lastModified,
            boolean hasArt
    ) {
        this.filePath = filePath;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.folder = folder;
        this.durationMs = durationMs;
        this.dateAddedSec = dateAddedSec;
        this.playCount = playCount;
        this.lastModified = lastModified;
        this.hasArt = hasArt;
    }

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("filePath", filePath != null ? filePath : "");
            obj.put("title", title != null ? title : "Unknown Title");
            obj.put("artist", artist != null ? artist : "Unknown Artist");
            obj.put("album", album != null ? album : "Unknown Album");
            obj.put("folder", folder != null ? folder : "Music");
            obj.put("durationMs", durationMs);
            obj.put("dateAddedSec", dateAddedSec);
            obj.put("playCount", playCount);
            obj.put("lastModified", lastModified);
            obj.put("hasArt", hasArt);
        } catch (JSONException ignored) {}
        return obj;
    }

    public static SongItem fromJson(JSONObject obj) {
        return new SongItem(
                obj.optString("filePath", ""),
                obj.optString("title", "Unknown Title"),
                obj.optString("artist", "Unknown Artist"),
                obj.optString("album", "Unknown Album"),
                obj.optString("folder", "Music"),
                obj.optLong("durationMs", 0L),
                obj.optLong("dateAddedSec", 0L),
                obj.optInt("playCount", 0),
                obj.optLong("lastModified", 0L),
                obj.optBoolean("hasArt", false)
        );
    }
}
