package dev.arclauncher;

import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

/** One launchable app activity. */
final class AppEntry {
    final ComponentName component;
    final String label;
    private final ResolveInfo info;
    private Drawable icon;

    AppEntry(ResolveInfo info, PackageManager pm) {
        this.info = info;
        this.component = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
        CharSequence l = info.loadLabel(pm);
        this.label = l == null ? info.activityInfo.packageName : l.toString().trim();
    }

    String key() {
        return component.flattenToString();
    }

    Drawable icon(PackageManager pm) {
        if (icon == null) icon = info.loadIcon(pm);
        return icon;
    }
}
