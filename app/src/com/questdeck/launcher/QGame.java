package com.questdeck.launcher;

import org.json.JSONObject;

/** One game from the QLoader catalog (Quest Games/FFA.txt on Google Drive). */
final class QGame {
    String name = "";
    String releaseName = "";
    String packageName = "";
    long versionCode = 0;
    String updated = "";
    double sizeMb = 0;
    String developer = "";
    String description = "";
    String coverUrl = "";
    double rating = 0;
    int ratingCount = 0;

    long sizeBytes() {
        return sizeMb > 0 ? Math.round(sizeMb * 1024.0 * 1024.0) : 0L;
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("name", name);
            o.put("release", releaseName);
            o.put("package", packageName);
            o.put("versionCode", versionCode);
            o.put("updated", updated);
            o.put("sizeMb", sizeMb);
            o.put("developer", developer);
            o.put("description", description);
            o.put("coverUrl", coverUrl);
            o.put("rating", rating);
            o.put("ratingCount", ratingCount);
        } catch (Exception ignored) {
        }
        return o;
    }

    static QGame fromJson(JSONObject o) {
        QGame g = new QGame();
        g.name = o.optString("name", "");
        g.releaseName = o.optString("release", "");
        g.packageName = o.optString("package", "");
        g.versionCode = o.optLong("versionCode", 0);
        g.updated = o.optString("updated", "");
        g.sizeMb = o.optDouble("sizeMb", 0);
        g.developer = o.optString("developer", "");
        g.description = o.optString("description", "");
        g.coverUrl = o.optString("coverUrl", "");
        g.rating = o.optDouble("rating", 0);
        g.ratingCount = o.optInt("ratingCount", 0);
        if (Double.isNaN(g.rating) || Double.isInfinite(g.rating)) {
            g.rating = 0;
        }
        if (Double.isNaN(g.sizeMb) || Double.isInfinite(g.sizeMb)) {
            g.sizeMb = 0;
        }
        return g;
    }
}
