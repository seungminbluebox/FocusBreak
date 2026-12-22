package com.focusbreak.poc;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

public final class FocusAccessibilityService extends AccessibilityService {
    static final String TAG = "FocusBreak";
    private static final String SHORTS = "shorts";
    private static UsageRecorder connectedRecorder;
    private LocalDate notifiedDay;
    private final Runnable goalCheck = this::checkGoal;
    private static final long MIN_SAMPLE_INTERVAL_MS = 200;
    private static final long POLL_INTERVAL_MS = 1_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable sampler = this::sampleActiveWindow;
    private final BroadcastReceiver screenChanges = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                BreakOverlayManager.clear();
                cancelSample();
                observe("screen_off", null, false);
            } else {
                scheduleSample(0);
            }
        }
    };

    private PowerManager power;
    private KeyguardManager keyguard;
    private FocusSettings settings;
    private UsageRecorder usageRecorder;
    private UsageStore usageStore;
    private boolean connected;
    private long lastSampleAt = -MIN_SAMPLE_INTERVAL_MS;
    private long scheduledAt = -1;
    private String lastObservation;

    @Override
    protected void onServiceConnected() {
        if (connected) {
            return;
        }
        power = getSystemService(PowerManager.class);
        keyguard = getSystemService(KeyguardManager.class);
        settings = new FocusSettings(this);
        usageRecorder = new UsageRecorder();
        usageStore = UsageStore.get(this);
        lastObservation = null;
        connectedRecorder = usageRecorder;
        handler.post(goalCheck);

        IntentFilter screenFilter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenFilter.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(screenChanges, screenFilter, Context.RECEIVER_NOT_EXPORTED);
        connected = true;
        Log.i(TAG, "service_connected atMs=" + SystemClock.elapsedRealtime());
        scheduleSample(0);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        int type = event.getEventType();
        CharSequence pkg = event.getPackageName();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOWS_CHANGED
                || MonitoredApps.isMonitored(pkg)) {
            scheduleSample(0);
        }
    }

    @Override
    public void onInterrupt() {
        scheduleSample(0);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        stopSampling();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        stopSampling();
        super.onDestroy();
    }

    private void stopSampling() {
        if (!connected) {
            return;
        }
        connected = false;
        BreakOverlayManager.clear();
        handler.removeCallbacks(goalCheck);
        if (connectedRecorder == usageRecorder) connectedRecorder = null;
        cancelSample();
        unregisterReceiver(screenChanges);
        observe("service_stopped", null, false);
    }

    private void scheduleSample(long delayMs) {
        if (!connected) {
            return;
        }
        long next = Math.max(SystemClock.uptimeMillis() + delayMs, lastSampleAt + MIN_SAMPLE_INTERVAL_MS);
        if (scheduledAt >= 0 && scheduledAt <= next) {
            return;
        }
        handler.removeCallbacks(sampler);
        scheduledAt = next;
        handler.postAtTime(sampler, next);
    }

    private void cancelSample() {
        handler.removeCallbacks(sampler);
        scheduledAt = -1;
    }

    private void sampleActiveWindow() {
        scheduledAt = -1;
        lastSampleAt = SystemClock.uptimeMillis();
        String blocked = blockedState();
        if (blocked != null) {
            observe(blocked, null, false);
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow(0);
        if (root == null) {
            observe("window_unconfirmed", null, false);
        } else {
            String pkg = String.valueOf(root.getPackageName());
            if (MonitoredApps.isYouTube(pkg)) {
                inspectYouTube(root, pkg + ":id/");
            } else if (MonitoredApps.isBrowser(pkg)) {
                inspectBrowser(root, pkg);
            } else {
                observe("other_app", null, false);
                return;
            }
        }
        scheduleSample(POLL_INTERVAL_MS);
    }

    private String blockedState() {
        if (!power.isInteractive()) {
            return "screen_off";
        }
        return keyguard.isKeyguardLocked() ? "locked" : null;
    }

    private void inspectYouTube(AccessibilityNodeInfo root, String idPrefix) {
        if (hasVisibleNode(root, idPrefix + "reel_watch_fragment_root")
                || hasVisibleNode(root, idPrefix + "reel_recycler")
                || hasVisibleNode(root, idPrefix + "reel_watch_player")) {
            observe("youtube_shorts", SHORTS, true);
        } else if (hasVisibleNode(root, idPrefix + "watch_player")
                || hasVisibleNode(root, idPrefix + "video_metadata_layout")) {
            observe("youtube_regular", null, false);
        } else {
            observe("youtube_unconfirmed", null, false);
        }
    }

    private boolean hasVisibleNode(AccessibilityNodeInfo root, String id) {
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByViewId(id)) {
            if (node.isVisibleToUser()) {
                return true;
            }
        }
        return false;
    }

    private void inspectBrowser(AccessibilityNodeInfo root, String pkg) {
        String host = null;
        for (AccessibilityNodeInfo bar : root.findAccessibilityNodeInfosByViewId(MonitoredApps.browserAddressBarId(pkg))) {
            if (!bar.isVisibleToUser()) {
                continue;
            }
            if (bar.isFocused()) {
                observe("chrome_editing", null, false);
                return;
            }
            String candidate = Domains.hostFromAddressBar(bar.getText());
            if (candidate == null || (host != null && !host.equals(candidate))) {
                observe("chrome_unconfirmed", null, false);
                return;
            }
            host = candidate;
        }
        if (host == null) {
            observe("chrome_unconfirmed", null, false);
            return;
        }
        Domains.Rule rule = settings.ruleFor(host);
        observe("chrome_" + rule.name().toLowerCase(Locale.ROOT), host, rule == Domains.Rule.WASTEFUL);
    }

    private void observe(String state, String target, boolean alertEligible) {
        if (target != null) {
            String blocked = blockedState();
            if (blocked != null) {
                state = blocked;
                target = null;
            }
        }
        long now = SystemClock.elapsedRealtime();
        String observation = target == null || SHORTS.equals(target) ? state : state + " host=" + target;
        boolean changed = !observation.equals(lastObservation);
        if (changed) {
            Log.i(TAG, "observe state=" + state + " atMs=" + now);
            lastObservation = observation;
        }
        SessionTracker.Session previous = usageRecorder.activeSession();
        recordUsage(state, target, now, changed);
        SessionTracker.Session current = usageRecorder.activeSession();
        if (previous != current) {
            if (previous != null) {
                logSession("pause", previous, now, " cause=" + state);
            }
            if (current != null) {
                if (current.pausedAt() < 0) {
                    logSession("start", current, now, "");
                } else {
                    logSession("resume", current, now, " gapMs=" + (now - current.pausedAt()));
                }
            }
        }
        if (current != null && alertEligible) {
            maybeNotify(current, now);
        }
    }

    private void recordUsage(String state, String target, long now, boolean changed) {
        UsageRecorder.Target usageTarget = null;
        if (SHORTS.equals(target)) {
            usageTarget = new UsageRecorder.Target("shorts", "", Domains.Rule.WASTEFUL.name());
        } else if (state.startsWith("chrome_")) {
            String host = target == null ? "" : target;
            Domains.Rule rule = host.isEmpty() ? Domains.Rule.UNREGISTERED : settings.ruleFor(host);
            usageTarget = new UsageRecorder.Target("chrome", host, rule.name());
        }
        usageStore.save(usageRecorder.observe(usageTarget, now, System.currentTimeMillis(),
                ZoneId.systemDefault()), changed);
    }

    private void logSession(String event, SessionTracker.Session session, long now, String detail) {
        Log.i(TAG, "session=" + event + " id=" + session.id
                + " atMs=" + now + " useMs=" + session.usageAt(now) + detail);
    }

    static void snooze(String sessionId, long delayMs) {
        // Both the receiver and service run on the app main thread.
        if (connectedRecorder != null) {
            connectedRecorder.snooze(sessionId, SystemClock.elapsedRealtime(), delayMs);
        }
    }

    private void checkGoal() {
        if (!connected) return;
        handler.postDelayed(goalCheck, 15_000);
        LocalDate today = LocalDate.now();
        if (!settings.goalEnabled() || today.equals(notifiedDay) || blockedState() != null) return;
        usageStore.checkGoal(today, settings, wastefulMs -> {
            if (!connected || !today.equals(LocalDate.now()) || today.equals(notifiedDay)) return;
            if (wastefulMs == null) {
                notifiedDay = today;
            } else if (FocusSettings.goalReached(settings.goalEnabled(), settings.goalMinutes(), wastefulMs)
                    && blockedState() == null
                    && BreakNotifications.goal(this, settings, usageRecorder.activeSession())) {
                notifiedDay = today;
            }
        });
    }

    private void maybeNotify(SessionTracker.Session session, long now) {
        if (session.alertDue(now, settings.firstAlertMs(), settings.repeatAlertMs())
                && BreakNotifications.session(this, settings, session, now)) {
            session.recordAlert(now);
            logSession("alert", session, now, "");
        }
    }
}
