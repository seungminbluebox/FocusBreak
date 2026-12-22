package com.focusbreak.poc;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class MonitoredAppsTest {
    @Test
    public void officialAndMajorRevancedYouTubePackagesAreRecognized() {
        assertTrue(MonitoredApps.isYouTube("com.google.android.youtube"));
        assertTrue(MonitoredApps.isYouTube("app.morphe.android.youtube"));
        assertTrue(MonitoredApps.isYouTube("app.revanced.android.youtube"));
        assertTrue(MonitoredApps.isYouTube("app.rvx.android.youtube"));
        assertFalse(MonitoredApps.isYouTube("com.android.chrome"));
        assertFalse(MonitoredApps.isYouTube("com.example.other"));
        assertFalse(MonitoredApps.isYouTube(null));
    }

    @Test
    public void chromeAndMonitoredChecksMatchOnlySupportedPackages() {
        assertTrue(MonitoredApps.isChrome("com.android.chrome"));
        assertFalse(MonitoredApps.isChrome("com.google.android.youtube"));
        assertFalse(MonitoredApps.isChrome(null));

        assertTrue(MonitoredApps.isMonitored("com.google.android.youtube"));
        assertTrue(MonitoredApps.isMonitored("app.morphe.android.youtube"));
        assertTrue(MonitoredApps.isMonitored("com.android.chrome"));
        assertFalse(MonitoredApps.isMonitored("com.android.settings"));
        assertFalse(MonitoredApps.isMonitored(null));
    }

    @Test
    public void mapsOnlySupportedBrowserIds() {
        for (String pkg : List.of("com.android.chrome", "com.microsoft.emmx", "com.sec.android.app.sbrowser")) {
            assertTrue(MonitoredApps.isBrowser(new StringBuilder(pkg)));
            assertTrue(MonitoredApps.isMonitored(pkg));
            String id = pkg.endsWith("sbrowser") ? "location_bar_edit_text" : "url_bar";
            org.junit.Assert.assertEquals(pkg + ":id/" + id, MonitoredApps.browserAddressBarId(pkg));
        }
        assertFalse(MonitoredApps.isBrowser(null));
        assertFalse(MonitoredApps.isBrowser("com.microsoft.emmx.beta"));
    }
}
