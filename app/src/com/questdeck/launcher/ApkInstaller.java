package com.questdeck.launcher;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Starts a PackageInstaller session; Android shows its own confirmation dialog to the user. */
public final class ApkInstaller {
    public static final String ACTION_INSTALL_RESULT = "com.questdeck.launcher.INSTALL_RESULT";

    private ApkInstaller() {}

    public static void install(Context ctx, File apk) throws Exception {
        PackageInstaller installer = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setSize(apk.length());

        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(sessionId);
        try {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                out.flush();
                session.fsync(out);
            }

            Intent intent = new Intent(ctx, InstallResultReceiver.class);
            intent.setAction(ACTION_INSTALL_RESULT);
            PendingIntent pi = PendingIntent.getBroadcast(
                    ctx,
                    sessionId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            session.commit(pi.getIntentSender());
        } catch (Exception e) {
            try {
                installer.abandonSession(sessionId);
            } catch (Exception ignored) {
            }
            throw e;
        } finally {
            try {
                session.close();
            } catch (Exception ignored) {
            }
        }
    }
}
