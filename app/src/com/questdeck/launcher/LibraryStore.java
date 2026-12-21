package com.questdeck.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Persistent favorites, custom categories and per-package category assignments for the library. */
final class LibraryStore {
    private static final String PREFS = "questdeck_library";

    private final SharedPreferences prefs;
    private final Set<String> favorites = new LinkedHashSet<>();
    private final Set<String> hidden = new LinkedHashSet<>();
    private final LinkedHashSet<String> categories = new LinkedHashSet<>();
    private final Map<String, String> assignments = new LinkedHashMap<>();

    LibraryStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        favorites.clear();
        hidden.clear();
        categories.clear();
        assignments.clear();
        try {
            JSONArray fav = new JSONArray(prefs.getString("favorites", "[]"));
            for (int i = 0; i < fav.length(); i++) {
                String pkg = fav.optString(i, "");
                if (!pkg.isEmpty()) {
                    favorites.add(pkg);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            JSONArray hid = new JSONArray(prefs.getString("hidden", "[]"));
            for (int i = 0; i < hid.length(); i++) {
                String pkg = hid.optString(i, "");
                if (!pkg.isEmpty()) {
                    hidden.add(pkg);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            JSONArray cats = new JSONArray(prefs.getString("categories", "[]"));
            for (int i = 0; i < cats.length(); i++) {
                String name = cats.optString(i, "").trim();
                if (!name.isEmpty()) {
                    categories.add(name);
                }
            }
        } catch (Exception ignored) {
        }
        try {
            JSONObject map = new JSONObject(prefs.getString("assignments", "{}"));
            Iterator<String> keys = map.keys();
            while (keys.hasNext()) {
                String pkg = keys.next();
                String cat = map.optString(pkg, "").trim();
                if (!pkg.isEmpty() && !cat.isEmpty() && categories.contains(cat)) {
                    assignments.put(pkg, cat);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void save() {
        JSONArray fav = new JSONArray();
        for (String p : favorites) {
            fav.put(p);
        }
        JSONArray hid = new JSONArray();
        for (String p : hidden) {
            hid.put(p);
        }
        JSONArray cats = new JSONArray();
        for (String c : categories) {
            cats.put(c);
        }
        JSONObject map = new JSONObject();
        try {
            for (Map.Entry<String, String> en : assignments.entrySet()) {
                map.put(en.getKey(), en.getValue());
            }
        } catch (Exception ignored) {
        }
        prefs.edit()
                .putString("favorites", fav.toString())
                .putString("hidden", hid.toString())
                .putString("categories", cats.toString())
                .putString("assignments", map.toString())
                .apply();
    }

    boolean isFavorite(String pkg) {
        return pkg != null && favorites.contains(pkg);
    }

    void setFavorite(String pkg, boolean favorite) {
        if (pkg == null) {
            return;
        }
        boolean changed = favorite ? favorites.add(pkg) : favorites.remove(pkg);
        if (changed) {
            save();
        }
    }

    boolean isHidden(String pkg) {
        return pkg != null && hidden.contains(pkg);
    }

    void setHidden(String pkg, boolean hide) {
        if (pkg == null) {
            return;
        }
        boolean changed = hide ? hidden.add(pkg) : hidden.remove(pkg);
        if (changed) {
            save();
        }
    }

    String categoryOf(String pkg) {
        return pkg == null ? null : assignments.get(pkg);
    }

    void setCategory(String pkg, String category) {
        if (pkg == null) {
            return;
        }
        if (category == null || category.trim().isEmpty()) {
            if (assignments.remove(pkg) != null) {
                save();
            }
            return;
        }
        String name = category.trim();
        boolean changed = categories.add(name);
        if (!name.equals(assignments.get(pkg))) {
            assignments.put(pkg, name);
            changed = true;
        }
        if (changed) {
            save();
        }
    }

    List<String> categories() {
        return new ArrayList<>(categories);
    }

    boolean addCategory(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            return false;
        }
        if (categories.add(name)) {
            save();
            return true;
        }
        return false;
    }

    boolean renameCategory(String from, String toRaw) {
        String to = toRaw == null ? "" : toRaw.trim();
        if (from == null || to.isEmpty() || !categories.contains(from)) {
            return false;
        }
        if (from.equals(to)) {
            return true;
        }
        List<String> current = new ArrayList<>(categories);
        categories.clear();
        for (String c : current) {
            categories.add(c.equals(from) ? to : c);
        }
        for (Map.Entry<String, String> en : assignments.entrySet()) {
            if (from.equals(en.getValue())) {
                en.setValue(to);
            }
        }
        save();
        return true;
    }

    void deleteCategory(String name) {
        if (name == null || !categories.remove(name)) {
            return;
        }
        Iterator<Map.Entry<String, String>> it = assignments.entrySet().iterator();
        while (it.hasNext()) {
            if (name.equals(it.next().getValue())) {
                it.remove();
            }
        }
        save();
    }
}
