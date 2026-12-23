package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.KeyguardManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.DatePicker;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class StatisticsScreenTest {
    @Before
    public void requireUnlockedDevice() {
        KeyguardManager keyguard = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getSystemService(KeyguardManager.class);
        assertFalse("Unlock the device before running screen tests", keyguard.isKeyguardLocked());
    }

    @Test
    public void emptyDateShowsZeroUsageAndSharesAfterRecreation() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            LocalDate emptyDay = LocalDate.of(1900, 1, 2);
            chooseDate(screen, emptyDay);
            awaitDay(screen, emptyDay);
            assertEmpty(screen);
            screen.recreate();
            awaitDay(screen, emptyDay);
            assertEmpty(screen);
            screen.onActivity(activity -> activity.findViewById(R.id.stats_previous).performClick());
            awaitDay(screen, LocalDate.of(1900, 1, 1));
            screen.onActivity(activity -> assertFalse(activity.findViewById(R.id.stats_previous).isEnabled()));
        }
    }

    @Test
    public void rapidDateChangesAndTodayReturnShowTheLatestDay() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            LocalDate today = LocalDate.now();
            awaitDay(screen, today);
            List<String> original = new ArrayList<>();
            screen.onActivity(activity -> original.addAll(values(activity)));
            chooseDate(screen, LocalDate.of(1900, 1, 2));
            awaitDay(screen, LocalDate.of(1900, 1, 2));
            screen.onActivity(activity -> {
                assertTrue(activity.findViewById(R.id.stats_today).isShown());
                assertEquals(View.GONE, activity.findViewById(R.id.focus_mascot).getVisibility());
                activity.findViewById(R.id.stats_next).performClick();
                activity.findViewById(R.id.stats_previous).performClick();
                assertTrue(activity.findViewById(R.id.stats_today).isShown());
                activity.findViewById(R.id.stats_today).performClick();
                activity.findViewById(R.id.stats_previous).performClick();
                activity.findViewById(R.id.stats_next).performClick();
            });
            awaitDay(screen, today);
            screen.onActivity(activity -> {
                assertEquals(original, values(activity));
                assertTrue(activity.findViewById(R.id.focus_mascot).isShown());
                assertEquals(View.GONE, activity.findViewById(R.id.stats_today).getVisibility());
                assertFalse(activity.findViewById(R.id.stats_next).isEnabled());
            });
        }
    }

    private void chooseDate(ActivityScenario<MainActivity> screen, LocalDate date) {
        screen.onActivity(activity -> {
            activity.findViewById(R.id.stats_date).performClick();
            DatePicker picker = null;
            View dialog = null;
            for (View root : WindowInspector.getGlobalWindowViews()) {
                picker = findPicker(root);
                if (picker != null) {
                    dialog = root;
                    break;
                }
            }
            assertNotNull("The date button must open a calendar", picker);
            picker.updateDate(date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
            dialog.findViewById(android.R.id.button1).performClick();
        });
    }

    @Test
    public void bottomTabsSwitchCleanlyAndKeepTheChosenDateAndSummary() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            LocalDate selected = LocalDate.of(1900, 1, 2);
            chooseDate(screen, selected);
            awaitDay(screen, selected);
            roundTripSettings(screen, R.id.open_settings);
            awaitDay(screen, selected);
            screen.onActivity(activity -> {
                View nav = activity.findViewById(R.id.bottom_navigation);
                assertTrue(nav.getTop() > activity.findViewById(R.id.main_root).getHeight() / 2);
                assertTrue(activity.findViewById(R.id.nav_today).isSelected());
                activity.findViewById(R.id.nav_reflect).performClick();
                assertTrue(activity.findViewById(R.id.nav_reflect).isSelected());
                assertFalse(activity.findViewById(R.id.nav_today).isSelected());
                assertEquals(View.GONE, activity.findViewById(R.id.statistics_page).getVisibility());
            });
            awaitReflection(screen);
            screen.onActivity(activity ->
                    ((ViewGroup) activity.findViewById(R.id.week_chart)).getChildAt(5).performClick());
            roundTripSettings(screen, R.id.reflect_open_settings);
            awaitReflection(screen);
            assertBarRestored(screen);
            screen.recreate();
            awaitReflection(screen);
            assertBarRestored(screen);
            screen.onActivity(activity -> activity.findViewById(R.id.nav_today).performClick());
            awaitDay(screen, selected);
            assertEmpty(screen);
        }
    }

    private void assertBarRestored(ActivityScenario<MainActivity> screen) {
        screen.onActivity(activity -> {
            assertTrue(activity.findViewById(R.id.nav_reflect).isSelected());
            assertTrue(((ViewGroup) activity.findViewById(R.id.week_chart)).getChildAt(5).isSelected());
            assertEquals("01월 01일 기록", text(activity, R.id.reflect_prompt));
        });
    }

    private void roundTripSettings(ActivityScenario<MainActivity> screen, int gear) {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var monitor = instrumentation.addMonitor(SettingsActivity.class.getName(), null, false);
        try {
            screen.onActivity(activity -> activity.findViewById(gear).performClick());
            var settings = instrumentation.waitForMonitorWithTimeout(monitor, 5000);
            assertNotNull(settings);
            instrumentation.runOnMainSync(() -> settings.findViewById(R.id.back_to_statistics).performClick());
            instrumentation.waitForIdleSync();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test
    public void loadingAndErrorHaveDistinctStatesAndRetryRecovers() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            awaitDay(screen, LocalDate.now());
            screen.onActivity(activity -> {
                activity.showLoadingStatistics();
                assertEquals(View.GONE, activity.findViewById(R.id.stats_content).getVisibility());
                assertEquals(activity.getString(R.string.stats_loading), text(activity, R.id.stats_status));
                activity.showStatisticsResult(new UsageStore.Result(null, true));
                assertEquals(activity.getString(R.string.stats_error), text(activity, R.id.stats_status));
                assertEquals(View.VISIBLE, activity.findViewById(R.id.stats_retry).getVisibility());
                activity.findViewById(R.id.stats_retry).performClick();
            });
            awaitDay(screen, LocalDate.now());
            screen.onActivity(activity -> assertEquals(View.GONE,
                    activity.findViewById(R.id.stats_retry).getVisibility()));
        }
    }

    @Test
    public void pastBarsShowDetailsAndRestsWithoutChangingSavedTags() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        LocalDate end = LocalDate.of(1900, 1, 8);
        String day = end.minusDays(5).toString();
        var db = androidx.room.Room.databaseBuilder(context, UsageDatabase.class, "focusbreak-usage.db")
                .addMigrations(UsageDatabase.MIGRATION_1_2, UsageDatabase.MIGRATION_2_3).build();
        String id = java.util.UUID.randomUUID().toString();
        long stamp = System.currentTimeMillis();
        try {
            var dao = db.usage();
            var original = dao.reflectionOn(day);
            var last = dao.reflectionOn(end.toString());
            try {
                dao.saveReflection(new DailyReflection(day, "tired,pause,search", "old", 0));
                dao.saveReflection(new DailyReflection(end.toString(), "habit", "", 0));
                dao.insertEvent(new BreakEvent(day, stamp, "SESSION", "shorts", "", "RESTED"));
                dao.insertEvent(new BreakEvent(day, stamp, "SESSION", "shorts", "", "NOTIFIED"));
                dao.save(List.of(new UsageEntry(id, day, "shorts", "", "WASTEFUL", 120_000, id)));
                verifyReflection(end);
                DailyReflection saved = dao.reflectionOn(day);
                assertEquals("old", saved.note);
                assertEquals("tired,pause,search", saved.tags);
                assertEquals(0, saved.updatedAtMs);
                assertEquals("habit", dao.reflectionOn(end.toString()).tags);
            } finally {
                var sql = db.getOpenHelper().getWritableDatabase();
                sql.execSQL("DELETE FROM usage_entries WHERE segmentId = ?", new Object[]{id});
                sql.execSQL("DELETE FROM break_events WHERE day = ? AND timestampMs = ?", new Object[]{day, stamp});
                sql.execSQL("DELETE FROM daily_reflections WHERE day IN (?, ?)", new Object[]{day, end.toString()});
                if (original != null) dao.saveReflection(original);
                if (last != null) dao.saveReflection(last);
            }
        } finally {
            db.close();
        }
    }

    @Test
    public void todayTagsToggleAndPersistWithoutLosingTheNote() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String day = LocalDate.now().toString();
        var db = androidx.room.Room.databaseBuilder(context, UsageDatabase.class, "focusbreak-usage.db")
                .addMigrations(UsageDatabase.MIGRATION_1_2, UsageDatabase.MIGRATION_2_3).build();
        try {
            var dao = db.usage();
            var original = dao.reflectionOn(day);
            try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
                dao.saveReflection(new DailyReflection(day, "", "note", 0));
                screen.onActivity(activity -> activity.findViewById(R.id.nav_reflect).performClick());
                awaitReflection(screen);
                screen.onActivity(activity -> {
                    ViewGroup tags = activity.findViewById(R.id.reflect_tags);
                    for (int i = 0; i < 4; i++) assertTrue(tags.getChildAt(i).isEnabled());
                    tags.getChildAt(0).performClick();
                    assertTag(tags, 0);
                    tags.getChildAt(2).performClick();
                    assertTag(tags, 2);
                    tags.getChildAt(2).performClick();
                    assertTag(tags, -1);
                    tags.getChildAt(3).performClick();
                    assertTag(tags, 3);
                    ViewGroup chart = activity.findViewById(R.id.week_chart);
                    chart.getChildAt(5).performClick();
                    assertFalse(tags.getChildAt(3).isEnabled());
                    chart.getChildAt(6).performClick();
                    assertTrue(tags.getChildAt(3).isEnabled());
                    assertTag(tags, 3);
                });
                screen.recreate();
                awaitReflection(screen);
                screen.onActivity(activity -> assertTag(activity.findViewById(R.id.reflect_tags), 3));
                assertEquals("balance", dao.reflectionOn(day).tags);
                assertEquals("note", dao.reflectionOn(day).note);
            } finally {
                if (original != null) dao.saveReflection(original);
                else db.getOpenHelper().getWritableDatabase().execSQL(
                        "DELETE FROM daily_reflections WHERE day = ?", new Object[]{day});
            }
        } finally {
            db.close();
        }
    }

    private void assertTag(ViewGroup tags, int selected) {
        assertEquals(4, tags.getChildCount());
        for (int i = 0; i < 4; i++) {
            assertEquals(i == selected, ((android.widget.Checkable) tags.getChildAt(i)).isChecked());
        }
    }

    private void verifyReflection(LocalDate selected) {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            chooseDate(screen, selected);
            awaitDay(screen, selected);
            screen.onActivity(activity -> {
                assertEquals("기록", text(activity, R.id.nav_reflect));
                activity.findViewById(R.id.nav_reflect).performClick();
            });
            awaitReflection(screen);
            screen.onActivity(activity -> {
                ViewGroup chart = activity.findViewById(R.id.week_chart);
                ViewGroup tags = activity.findViewById(R.id.reflect_tags);
                assertEquals(7, chart.getChildCount());
                assertTrue(chart.getChildAt(6).isSelected());
                assertTag(tags, 0);
                assertEquals("기록 없음", text(activity, R.id.day_top));
                assertEquals("선택일 0번 · 주간 누적 1번", text(activity, R.id.rest_counts));
                for (int i = 6; i >= 0; i--) {
                    chart.getChildAt(i).performClick();
                    assertEquals(activity.getString(R.string.reflect_prompt, 1, i + 2),
                            text(activity, R.id.reflect_prompt));
                }
                chart.getChildAt(1).performClick();
                assertTrue(chart.getChildAt(1).isSelected());
                assertEquals("01월 03일 기록", text(activity, R.id.reflect_prompt));
                assertEquals("1월 3일 · 총 2분", text(activity, R.id.week_day));
                assertTrue(text(activity, R.id.day_breakdown).contains("소모적 2분"));
                assertTrue(text(activity, R.id.day_top).contains("YouTube"));
                assertEquals("선택일 1번 · 주간 누적 1번", text(activity, R.id.rest_counts));
                assertTag(tags, 1);
                assertEquals("지난 날짜는 수정할 수 없어요", text(activity, R.id.reflect_caption));
                for (int i = 0; i < 4; i++) {
                    assertFalse(tags.getChildAt(i).isEnabled());
                    tags.getChildAt(i).performClick();
                    assertTag(tags, 1);
                }
                chart.getChildAt(2).performClick();
                assertTag(tags, -1);
                assertEquals("이날 남긴 기록이 없어요", text(activity, R.id.reflect_caption));
                chart.getChildAt(1).performClick();
                assertTag(tags, 1);
                activity.findViewById(R.id.week_previous).performClick();
            });
            awaitReflection(screen);
            screen.onActivity(activity -> {
                assertFalse(activity.findViewById(R.id.week_previous).isEnabled());
                activity.findViewById(R.id.week_next).performClick();
            });
            awaitReflection(screen);
            screen.recreate();
            awaitReflection(screen);
            screen.onActivity(activity -> {
                ViewGroup tags = activity.findViewById(R.id.reflect_tags);
                assertTag(tags, 0);
                ((ViewGroup) activity.findViewById(R.id.week_chart)).getChildAt(1).performClick();
                assertTag(tags, 1);
                activity.findViewById(R.id.nav_today).performClick();
            });
            awaitDay(screen, selected);
        }
    }

    @Test
    public void sourceRailTracksNamedAppsRemainderAndShorts() {
        try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
            awaitDay(screen, LocalDate.now());
            screen.onActivity(activity -> {
                var usage = new DailyUsage(LocalDate.now().toString(), List.of(
                        new UsageTotal("shorts", "", "WASTEFUL", 120000),
                        new UsageTotal("chrome", "example.com", "PRODUCTIVE", 300000)), null);
                activity.showStatisticsResult(new UsageStore.Result(usage, List.of(
                        new AppUsageReader.OsAppUsage("a", "Notion", 240000),
                        new AppUsageReader.OsAppUsage("b", "Messages", 120000),
                        new AppUsageReader.OsAppUsage("c", "Clock", 60000)), false));
                activity.findViewById(R.id.rail_cat_1).performClick();
                assertEquals(activity.getString(R.string.wasteful_title), text(activity, R.id.detail_title));
                activity.findViewById(R.id.toggle_source).performClick();
                assertEquals(activity.getString(R.string.chrome_domain_usage_title), text(activity, R.id.detail_title));
                activity.findViewById(R.id.rail_src_2).performClick();
                assertEquals("Notion", text(activity, R.id.detail_title));
                assertEquals(1, ((ViewGroup) activity.findViewById(R.id.detail_rows)).getChildCount());
                activity.findViewById(R.id.rail_src_4).performClick();
                assertEquals("Clock", text(activity, R.id.usage_name));
                assertEquals(1, ((ViewGroup) activity.findViewById(R.id.detail_rows)).getChildCount());
                ((DonutChartView) activity.findViewById(R.id.category_donut)).selectSegment(0, true);
                assertEquals(activity.getString(R.string.youtube_xray_title), text(activity, R.id.detail_title));
                activity.findViewById(R.id.nav_reflect).performClick();
                assertFalse(activity.findViewById(R.id.week_next).isEnabled());
            });
        }
    }

    private void awaitReflection(ActivityScenario<MainActivity> screen) {
        AtomicBoolean loaded = new AtomicBoolean();
        long deadline = SystemClock.elapsedRealtime() + 5_000;
        do {
            screen.onActivity(activity -> loaded.set(activity.findViewById(R.id.memo_card).isShown()));
            if (loaded.get()) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue("Reflection must finish loading", loaded.get());
    }

    private DatePicker findPicker(View view) {
        if (view instanceof DatePicker picker) {
            return picker;
        }
        if (view instanceof ViewGroup group) {
            for (int index = 0; index < group.getChildCount(); index++) {
                DatePicker found = findPicker(group.getChildAt(index));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void awaitDay(ActivityScenario<MainActivity> screen, LocalDate day) {
        AtomicBoolean loaded = new AtomicBoolean();
        long deadline = SystemClock.elapsedRealtime() + 5_000;
        do {
            screen.onActivity(activity -> {
                String expectedDate = activity.getString(R.string.selected_date,
                        day.getMonthValue(), day.getDayOfMonth());
                Object animation = activity.findViewById(R.id.stats_total).getTag(R.id.tag_value_animator);
                loaded.set(!(animation instanceof android.animation.ValueAnimator running && running.isRunning())
                        && expectedDate.equals(text(activity, R.id.stats_date))
                        && activity.findViewById(R.id.stats_content).getVisibility() == View.VISIBLE);
            });
            if (loaded.get()) {
                return;
            }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue("Statistics must finish loading for " + day, loaded.get());
    }

    private void assertEmpty(ActivityScenario<MainActivity> screen) {
        screen.onActivity(activity -> {
            String zero = activity.getString(R.string.duration_seconds, 0);
            assertEquals(zero, text(activity, R.id.stats_total));
            assertEquals(activity.getString(R.string.no_session_usage), text(activity, R.id.stats_longest));
            assertEquals(activity.getString(R.string.stats_empty), text(activity, R.id.stats_status));
            assertEquals(View.VISIBLE, activity.findViewById(R.id.stats_status).getVisibility());
            int[] views = {R.id.stats_productive, R.id.stats_wasteful, R.id.stats_unclassified};
            for (int index = 0; index < views.length; index++) {
                assertEquals(activity.getString(R.string.category_usage,
                        zero, 0.0), text(activity, views[index]));
            }
        });
    }

    private List<String> values(MainActivity activity) {
        return List.of(text(activity, R.id.stats_total), text(activity, R.id.stats_longest), text(activity, R.id.stats_productive),
                text(activity, R.id.stats_wasteful), text(activity, R.id.stats_unclassified));
    }

    private String text(MainActivity activity, int id) {
        return ((TextView) activity.findViewById(id)).getText().toString();
    }
}
