package com.questdeck.launcher;

import android.graphics.Bitmap;

/** One application card: either installed on the headset, an archive APK, or both. */
public class AppEntry {
    public static final int CAT_GAME = 1;
    public static final int CAT_PROGRAM = 2;
    public static final int CAT_SYSTEM = 3;

    public int cat = CAT_PROGRAM;
    public String packageName = "";
    public String label = "";
    public String versionName = "";
    public long versionCode = 0;
    public boolean isSystem = false;
    public boolean installed = false;
    public boolean archived = false;
    public String archivePath = null;
    public Bitmap icon = null;
    /** User cover art from the covers folder; null means fall back to the app icon. */
    public Bitmap cover = null;
    public boolean favorite = false;
    /** True when the user hid the app from the regular launcher and library views. */
    public boolean hidden = false;
    /** Custom library category name, or null when the package is not assigned. */
    public String category = null;

    /** True when the package is present in the QLoader catalog. */
    public boolean inCatalog = false;
    /** QLoader release name (used to locate the APK on Google Drive). */
    public String catalogRelease = null;
    /** Version code offered by the QLoader catalog. */
    public long catalogVersion = 0;
    /** APK size advertised by the QLoader catalog, in bytes (0 when unknown). */
    public long catalogSizeBytes = 0;
    /** True for entries that exist only in the QLoader catalog (not installed / not archived). */
    public boolean catalogOnly = false;
    /** Optional status line override drawn on the library card. */
    public String statusText = null;
    public int statusColor = 0;
    /** Download progress 0..100 for catalog downloads, or -1 when not downloading. */
    public int progress = -1;
}
