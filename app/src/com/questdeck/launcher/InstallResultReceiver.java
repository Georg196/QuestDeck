package com.questdeck.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Shows the result of a PackageInstaller session. */
public class InstallResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        String text;
        if (status == PackageInstaller.STATUS_SUCCESS) {
            text = "Приложение установлено";
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            text = "Установка отменена";
        } else if (status == PackageInstaller.STATUS_FAILURE_BLOCKED) {
            text = "Установка заблокирована системой";
        } else {
            text = "Ошибка установки" + (message != null && !message.isEmpty() ? ": " + message : "");
        }
        Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_LONG).show();
    }
}
