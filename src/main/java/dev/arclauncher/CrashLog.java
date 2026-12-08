package dev.arclauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/** Saves the last crash to a file and shows it on the next launch, so problems can be reported. */
final class CrashLog {
    private static boolean installed;

    private CrashLog() {}

    static void install(Context c) {
        if (installed) return;
        installed = true;
        final File f = new File(c.getApplicationContext().getFilesDir(), "last-crash.txt");
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try (FileOutputStream out = new FileOutputStream(f)) {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String head = "Arc Home crashed on " + android.os.Build.MODEL + ", Android "
                            + android.os.Build.VERSION.RELEASE + "\n\n";
                    out.write((head + sw).getBytes(StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    /** Shows the saved crash, if any, then deletes it. */
    static void showIfAny(Activity a) {
        File f = new File(a.getFilesDir(), "last-crash.txt");
        if (!f.exists()) return;
        String text;
        try {
            text = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (Exception e) {
            text = "(couldn't read crash report)";
        }
        f.delete();
        if (text.length() > 3000) text = text.substring(0, 3000);
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Arc Home crashed last time")
                .setMessage("Please send a photo of this to get it fixed.\n\n" + text)
                .setPositiveButton("OK", null)
                .show();
    }
}
