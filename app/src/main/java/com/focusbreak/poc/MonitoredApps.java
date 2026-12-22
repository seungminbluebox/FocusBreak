package com.focusbreak.poc;

import java.util.List;

final class MonitoredApps {
    static final String CHROME = "com.android.chrome";
    private static final List<String> YOUTUBE_PACKAGES = List.of(
            "com.google.android.youtube",
            "app.morphe.android.youtube",
            "app.revanced.android.youtube",
            "app.rvx.android.youtube"
    );

    private MonitoredApps() {}

    static boolean isYouTube(CharSequence packageName) {
        if (packageName == null) {
            return false;
        }
        String pkg = packageName.toString();
        return YOUTUBE_PACKAGES.contains(pkg);
    }

    static boolean isChrome(CharSequence packageName) {
        return packageName != null && CHROME.contentEquals(packageName);
    }

    static final String SAMSUNG = "com.sec.android.app.sbrowser";
    static final String EDGE = "com.microsoft.emmx";

    static String browserAddressBarId(String pkg) {
        if (SAMSUNG.equals(pkg)) return pkg + ":id/location_bar_edit_text";
        if (isChrome(pkg) || EDGE.equals(pkg)) return pkg + ":id/url_bar";
        return null;
    }

    static boolean isBrowser(CharSequence pkg) {
        return pkg != null && browserAddressBarId(pkg.toString()) != null;
    }

    static boolean isMonitored(CharSequence packageName) {
        return isYouTube(packageName) || isBrowser(packageName);
    }

    static List<String> youtubePackages() {
        return YOUTUBE_PACKAGES;
    }
}
