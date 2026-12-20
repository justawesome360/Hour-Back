package com.justawesome360.comingsoon;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Apps {
    private Apps() {}

    static Set<String> protectedPackages(Context context) {
        Set<String> excluded = new HashSet<>();
        excluded.add(context.getPackageName());
        excluded.add("android");
        excluded.add("com.android.settings");
        excluded.add("com.android.systemui");
        excluded.add("com.android.phone");
        excludeHandlers(context, excluded, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        excludeHandlers(context, excluded, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:")));
        return excluded;
    }

    private static void excludeHandlers(Context context, Set<String> packages, Intent intent) {
        for (ResolveInfo result : context.getPackageManager().queryIntentActivities(intent, 0)) {
            packages.add(result.activityInfo.packageName);
        }
    }

    static Map<String, String> selectable(Context context) {
        PackageManager manager = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> excluded = protectedPackages(context);
        Map<String, String> labels = new LinkedHashMap<>();
        List<ResolveInfo> items = new ArrayList<>(manager.queryIntentActivities(launcher, 0));
        Collator collator = Collator.getInstance();
        Collections.sort(items, (first, second) -> collator.compare(first.loadLabel(manager).toString(), second.loadLabel(manager).toString()));
        for (ResolveInfo item : items) {
            String name = item.activityInfo.packageName;
            if (!excluded.contains(name) && !labels.containsKey(name)) {
                labels.put(name, item.loadLabel(manager).toString());
            }
        }
        return labels;
    }
}
