package com.questdeck.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Loads and stores portrait cover art for library entries. */
final class Covers {
    private static final int MAX_EDGE = 480;
    private static final String[] EXTS = {".jpg", ".jpeg", ".png", ".webp"};

    private final File dir;
    private final Map<String, Bitmap> cache = new HashMap<>();
    private Map<String, File> index = null;

    Covers(File baseDir) {
        dir = new File(baseDir, "covers");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
    }

    File dir() {
        return dir;
    }

    synchronized void reload() {
        cache.clear();
        index = null;
    }

    synchronized Bitmap get(String pkg, String label) {
        String key = pkg + "|" + (label == null ? "" : label);
        if (cache.containsKey(key)) {
            return cache.get(key);
        }
        File f = findFile(pkg, label);
        Bitmap bmp = f == null ? null : decodeFile(f);
        cache.put(key, bmp);
        return bmp;
    }

    private synchronized Map<String, File> index() {
        if (index != null) {
            return index;
        }
        Map<String, File> map = new LinkedHashMap<>();
        File[] list = dir.listFiles();
        if (list != null) {
            Arrays.sort(list, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File f : list) {
                if (!f.isFile()) {
                    continue;
                }
                String n = f.getName().toLowerCase(Locale.ROOT);
                int dot = n.lastIndexOf('.');
                if (dot <= 0) {
                    continue;
                }
                String ext = n.substring(dot);
                boolean ok = false;
                for (String e : EXTS) {
                    if (e.equals(ext)) {
                        ok = true;
                        break;
                    }
                }
                if (!ok) {
                    continue;
                }
                String base = n.substring(0, dot);
                if (!map.containsKey(base)) {
                    map.put(base, f);
                }
                String norm = normalize(base);
                if (!norm.isEmpty() && !map.containsKey("~" + norm)) {
                    map.put("~" + norm, f);
                }
            }
        }
        index = map;
        return map;
    }

    private File findFile(String pkg, String label) {
        Map<String, File> idx = index();
        if (pkg != null) {
            File f = idx.get(pkg.toLowerCase(Locale.ROOT));
            if (f != null) {
                return f;
            }
            String normPkg = normalize(pkg);
            if (!normPkg.isEmpty()) {
                f = idx.get("~" + normPkg);
                if (f != null) {
                    return f;
                }
            }
        }
        if (label != null) {
            String normLabel = normalize(label);
            if (!normLabel.isEmpty()) {
                File f = idx.get("~" + normLabel);
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    private static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String lower = s.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static Bitmap decodeFile(File f) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            if (w <= 0 || h <= 0) {
                return null;
            }
            int sample = 1;
            while (w / sample > MAX_EDGE || h / sample > MAX_EDGE) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
        } catch (Throwable t) {
            return null;
        }
    }

    synchronized boolean saveFromUri(Context ctx, Uri uri, String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        try {
            Bitmap bmp = decodeUri(ctx, uri);
            if (bmp == null) {
                return false;
            }
            return writeCover(pkg, bmp);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Saves a downloaded cover image (e.g. from the Meta Store metadata) for the package. */
    synchronized boolean saveBytes(String pkg, byte[] data) {
        if (pkg == null || pkg.isEmpty() || data == null || data.length == 0) {
            return false;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            if (w <= 0 || h <= 0) {
                return false;
            }
            int sample = 1;
            while (w / sample > MAX_EDGE || h / sample > MAX_EDGE) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            if (bmp == null) {
                return false;
            }
            return writeCover(pkg, bmp);
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean writeCover(String pkg, Bitmap bmp) throws Exception {
        String safe = pkg.replaceAll("[^A-Za-z0-9._-]", "_");
        for (String ext : EXTS) {
            File old = new File(dir, safe + ext);
            if (old.exists()) {
                //noinspection ResultOfMethodCallIgnored
                old.delete();
            }
        }
        File out = new File(dir, safe + ".jpg");
        try (OutputStream os = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, os);
        }
        reload();
        return true;
    }

    private static Bitmap decodeUri(Context ctx, Uri uri) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int w = bounds.outWidth;
        int h = bounds.outHeight;
        if (w <= 0 || h <= 0) {
            return null;
        }
        int sample = 1;
        while (w / sample > MAX_EDGE || h / sample > MAX_EDGE) {
            sample *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                return null;
            }
            return BitmapFactory.decodeStream(in, null, opts);
        }
    }
}
