package com.focusbreak.poc;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.StaticLayout;
import android.text.style.RelativeSizeSpan;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MainActivity extends AppCompatActivity {
    private static final String SELECTED_DAY = "statistics_day";
    private static final String SELECTED_BAR = "selected_bar";
    private static final String SELECTED_TAB = "selected_tab";
    private static final String CHART_MODE_SOURCE = "chart_mode_source";
    private static final Pattern DURATION_UNIT = Pattern.compile("[^0-9\\s]+");

    private UsageStore usageStore;
    private FocusSettings settings;
    private View statisticsPage;
    private View reflectPage;
    private View sectionTotal;
    private ViewGroup totalRightSlot;
    private FocusMascotView mascot;
    private View todayButton;
    private View sectionCategory;
    private View usageAccessBanner;
    private View detailPanel;
    private LinearLayout detailRows;
    private TextView statsSummary;
    private TextView statsLongest;
    private TextView statsClassifyFeedback;
    private int panelKey = -1;
    private DonutChartView categoryDonut;
    private View toggleThumb;
    private TextView toggleCategory;
    private TextView toggleSource;
    private View railContainer;
    private View categoryRail;
    private View sourceRail;
    private View railIndicator;
    private View[] categoryRailItems;
    private View[] sourceRailItems;
    private View navIndicator;
    private TextView monitoringStatus;
    private TextView statsDate;
    private TextView statsTotal;
    private TextView statsStatus;
    private TextView statsProductive;
    private TextView statsWasteful;
    private TextView statsUnclassified;
    private ReflectionController reflection;
    private View statsContent;
    private View previousDay;
    private View nextDay;
    private HybridDailyUsage lastHybrid;
    private StatisticsDate statisticsDate;
    private LocalDate displayedDay;
    private long displayedTotalMs = -1L;
    private boolean sourceMode;
    private List<SourceSlice> sources = List.of();
    private boolean entranceAnimated;
    private int selectedTabId = R.id.nav_today;
    private DatePickerDialog datePicker;
    private AlertDialog activeDialog;
    private BottomSheetDialog classifySheet;
    private ValueAnimator indicatorColorAnimator;
    private final Handler statisticsHandler = new Handler(Looper.getMainLooper());
    private final Runnable statisticsRefresh = this::refreshStatistics;
    private int statisticsGeneration;
    private boolean resumed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        ScreenUi.prepare(this, R.id.main_root);
        usageStore = UsageStore.get(this);
        settings = new FocusSettings(this);

        statisticsPage = findViewById(R.id.statistics_page);
        reflectPage = findViewById(R.id.reflect_page);
        sectionTotal = findViewById(R.id.section_total);
        totalRightSlot = findViewById(R.id.total_right_slot);
        mascot = findViewById(R.id.focus_mascot);
        sectionCategory = findViewById(R.id.section_category);
        usageAccessBanner = findViewById(R.id.usage_access_banner);
        detailPanel = findViewById(R.id.detail_panel);
        detailRows = findViewById(R.id.detail_rows);
        statsSummary = findViewById(R.id.stats_summary);
        statsLongest = findViewById(R.id.stats_longest);
        statsClassifyFeedback = findViewById(R.id.stats_classify_feedback);
        categoryDonut = findViewById(R.id.category_donut);
        toggleThumb = findViewById(R.id.toggle_thumb);
        toggleCategory = findViewById(R.id.toggle_category);
        toggleSource = findViewById(R.id.toggle_source);
        railContainer = findViewById(R.id.rail_container);
        categoryRail = findViewById(R.id.category_rail);
        sourceRail = findViewById(R.id.source_rail);
        railIndicator = findViewById(R.id.rail_indicator);
        categoryRailItems = new View[]{
                findViewById(R.id.rail_cat_0),
                findViewById(R.id.rail_cat_1),
                findViewById(R.id.rail_cat_2)
        };
        sourceRailItems = new View[]{
                findViewById(R.id.rail_src_0),
                findViewById(R.id.rail_src_1),
                findViewById(R.id.rail_src_2),
                findViewById(R.id.rail_src_3),
                findViewById(R.id.rail_src_4)
        };
        monitoringStatus = findViewById(R.id.monitoring_status);

        statsDate = findViewById(R.id.stats_date);
        statsTotal = findViewById(R.id.stats_total);
        // Reserve the wrapped height even while the displayed duration counts up from zero.
        long fullDay = 24 * 60 * 60 * 1000L;
        reserveTextHeight(statsTotal, styledDuration(fullDay));
        String summary = getString(R.string.total_summary, duration(fullDay), duration(fullDay));
        reserveTextHeight(statsSummary, getString(R.string.total_other, summary, 99));
        statsStatus = findViewById(R.id.stats_status);
        statsProductive = findViewById(R.id.stats_productive);
        statsWasteful = findViewById(R.id.stats_wasteful);
        statsUnclassified = findViewById(R.id.stats_unclassified);
        reflection = new ReflectionController(reflectPage, usageStore, this::duration, this::moveDay);
        statsContent = findViewById(R.id.stats_content);
        previousDay = findViewById(R.id.stats_previous);
        nextDay = findViewById(R.id.stats_next);

        statisticsDate = new StatisticsDate(state == null ? null : state.getString(SELECTED_DAY));
        selectedTabId = state == null ? R.id.nav_today : state.getInt(SELECTED_TAB, R.id.nav_today);
        sourceMode = state != null && state.getBoolean(CHART_MODE_SOURCE, false);

        if (state != null) reflection.restoreBar(state.getInt(SELECTED_BAR, 6));
        for (int id : new int[]{R.id.open_settings, R.id.reflect_open_settings}) {
            View gear = findViewById(id);
            Motion.attachPressFeedback(gear);
            gear.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        }

        findViewById(R.id.status_action).setOnClickListener(view -> {
            if (!ScreenUi.monitoringEnabled(this)) {
                dismissDialog();
                activeDialog = PrivacyDisclosureDialog.showForAccessibilitySettings(this);
            }
        });
        View usageAccessBannerBtn = findViewById(R.id.usage_access_banner_button);
        Motion.attachPressFeedback(usageAccessBannerBtn);
        usageAccessBannerBtn.setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));

        statsDate.setOnClickListener(view -> openDatePicker());
        previousDay.setOnClickListener(view -> moveDay(-1));
        nextDay.setOnClickListener(view -> moveDay(1));
        todayButton = findViewById(R.id.stats_today);
        todayButton.setOnClickListener(view -> selectDay(LocalDate.now()));
        View retryButton = findViewById(R.id.stats_retry);
        retryButton.setOnClickListener(view -> {
            showLoadingStatistics();
            reloadStatistics();
        });
        View helpButton = findViewById(R.id.stats_help);
        helpButton.setOnClickListener(view -> {
            dismissDialog();
            activeDialog = new AlertDialog.Builder(this).setTitle(R.string.statistics_help)
                    .setMessage(getString(R.string.stats_explanation) + "\n\n"
                            + getString(R.string.category_explanation) + "\n\n"
                            + getString(R.string.session_explanation))
                    .setPositiveButton(R.string.close_help, null).create();
            activeDialog.show();
        });
        Motion.attachPressFeedback(toggleCategory);
        Motion.attachPressFeedback(toggleSource);
        toggleCategory.setOnClickListener(view -> setChartMode(false, true));
        toggleSource.setOnClickListener(view -> setChartMode(true, true));

        for (int i = 0; i < categoryRailItems.length; i++) {
            int index = i;
            Motion.attachPressFeedback(categoryRailItems[i]);
            categoryRailItems[i].setOnClickListener(view -> categoryDonut.selectSegment(index, true));
        }
        for (int i = 0; i < sourceRailItems.length; i++) {
            int index = i;
            Motion.attachPressFeedback(sourceRailItems[i]);
            sourceRailItems[i].setOnClickListener(view -> categoryDonut.selectSegment(index, true));
        }
        categoryDonut.setOnSegmentSelectedListener(index -> {
            updateRailSelection(index, true);
            if (lastHybrid != null) renderPanel(lastHybrid, index, false);
        });
        findViewById(R.id.chart_mode_toggle).addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) positionThumb(false);
        });
        for (View rail : List.of(categoryRail, sourceRail)) {
            rail.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (v == (sourceMode ? sourceRail : categoryRail) && (r - l != or - ol || b - t != ob - ot)) {
                    updateRailSelection(categoryDonut.selectedIndex(), false);
                }
            });
        }

        Motion.attachPressFeedback(statsDate);
        Motion.attachPressFeedback(previousDay);
        Motion.attachPressFeedback(nextDay);
        Motion.attachPressFeedback(todayButton);
        Motion.attachPressFeedback(retryButton);
        Motion.attachPressFeedback(helpButton);

        setChartMode(sourceMode, false);

        navIndicator = findViewById(R.id.nav_indicator);
        for (int id : new int[]{R.id.nav_today, R.id.nav_reflect}) {
            View tab = findViewById(id);
            Motion.attachPressFeedback(tab);
            tab.setOnClickListener(v -> showTab(v.getId(), true));
        }
        showTab(selectedTabId, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        lastHybrid = null;
        statisticsHandler.post(statisticsRefresh);
    }

    @Override
    protected void onPause() {
        resumed = false;
        reflection.pause();
        statisticsGeneration++;
        statisticsHandler.removeCallbacks(statisticsRefresh);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        state.putString(SELECTED_DAY, statisticsDate.savedDay());
        state.putInt(SELECTED_TAB, selectedTabId);
        state.putInt(SELECTED_BAR, reflection.selectedBar());
        state.putBoolean(CHART_MODE_SOURCE, sourceMode);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (datePicker != null) datePicker.dismiss();
        dismissDialog();
        dismissClassifySheet();
        if (indicatorColorAnimator != null) indicatorColorAnimator.cancel();
        Motion.cancelValueAnimator(statsTotal);
        super.onDestroy();
    }

    private void setChartMode(boolean useSourceMode, boolean animate) {
        boolean changed = sourceMode != useSourceMode;
        sourceMode = useSourceMode;

        toggleCategory.setSelected(!sourceMode);
        toggleSource.setSelected(sourceMode);
        toggleCategory.setTextColor(getColor(sourceMode ? R.color.text_secondary : R.color.text_primary));
        toggleSource.setTextColor(getColor(sourceMode ? R.color.text_primary : R.color.text_secondary));

        positionThumb(animate);
        if (animate && changed) {
            Motion.switchPage(sourceMode ? categoryRail : sourceRail,
                    sourceMode ? sourceRail : categoryRail,
                    sourceMode ? 1 : -1);
        } else {
            categoryRail.setVisibility(sourceMode ? View.GONE : View.VISIBLE);
            sourceRail.setVisibility(sourceMode ? View.VISIBLE : View.GONE);
        }

        if (lastHybrid != null) {
            updateDonutSegments(lastHybrid, changed);
        }
    }

    private void positionThumb(boolean animate) {
        View track = (View) toggleThumb.getParent();
        int half = (track.getWidth() - track.getPaddingStart() - track.getPaddingEnd()) / 2;
        if (half <= 0) return;
        ViewGroup.LayoutParams params = toggleThumb.getLayoutParams();
        if (params.width != half) {
            params.width = half;
            toggleThumb.setLayoutParams(params);
        }
        float x = sourceMode ? half : 0f;
        toggleThumb.animate().cancel();
        if (animate && Motion.enabled()) {
            toggleThumb.animate().translationX(x).setDuration(260L)
                    .setInterpolator(new FastOutSlowInInterpolator()).start();
        } else {
            toggleThumb.setTranslationX(x);
        }
    }

    private String sourceName(SourceSlice slice, boolean compact) {
        return switch (slice.kind()) {
            case SHORTS -> getString(compact ? R.string.shorts_short : R.string.shorts_name);
            case WEB -> getString(compact ? R.string.source_web_short : R.string.chrome_name);
            case FIRST, SECOND -> slice.apps().get(0).displayName();
            case REGULAR -> getString(compact ? R.string.source_regular_short : R.string.youtube_regular_name);
            case OTHER -> getString(R.string.source_other_name);
        };
    }

    private int sourceColor(SourceSlice slice, boolean glow) {
        return getColor(switch (slice.kind()) {
            case SHORTS -> glow ? R.color.category_wasteful_glow : R.color.category_wasteful;
            case WEB -> glow ? R.color.source_chrome_glow : R.color.source_chrome;
            case FIRST -> glow ? R.color.source_app_first_glow : R.color.source_app_first;
            case SECOND -> glow ? R.color.source_app_second_glow : R.color.source_app_second;
            case REGULAR, OTHER -> glow ? R.color.source_other_glow : R.color.source_other;
        });
    }

    private void updateDonutSegments(HybridDailyUsage hybrid, boolean resetMode) {
        if (sourceMode) {
            sources = SourceSlice.build(hybrid);
            List<DonutChartView.Segment> segments = new ArrayList<>();
            for (int i = 0; i < sourceRailItems.length; i++) {
                View item = sourceRailItems[i];
                item.setVisibility(i < sources.size() ? View.VISIBLE : View.GONE);
                if (i >= sources.size()) continue;
                SourceSlice slice = sources.get(i);
                String name = sourceName(slice, false);
                int color = sourceColor(slice, false);
                TextView label = item.findViewById(R.id.source_label);
                label.setText(sourceName(slice, true));
                label.getCompoundDrawablesRelative()[0].mutate().setTint(color);
                ((TextView) item.findViewById(R.id.source_value)).setText(
                        getString(R.string.source_percent, hybrid.percentage(slice.ms())));
                item.setContentDescription(name + " " + categoryUsage(slice.ms(), hybrid));
                segments.add(new DonutChartView.Segment(name, slice.ms(), duration(slice.ms()),
                        color, sourceColor(slice, true)));
            }
            categoryDonut.setSegments(segments, resetMode);
        } else {
            categoryDonut.setSegments(List.of(
                    new DonutChartView.Segment(
                            getString(R.string.productive),
                            hybrid.productiveMs,
                            duration(hybrid.productiveMs),
                            getColor(R.color.category_productive),
                            getColor(R.color.category_productive_glow)),
                    new DonutChartView.Segment(
                            getString(R.string.wasteful),
                            hybrid.wastefulMs,
                            duration(hybrid.wastefulMs),
                            getColor(R.color.category_wasteful),
                            getColor(R.color.category_wasteful_glow)),
                    new DonutChartView.Segment(
                            getString(R.string.unclassified),
                            hybrid.unclassifiedMs,
                            duration(hybrid.unclassifiedMs),
                            getColor(R.color.category_unclassified),
                            getColor(R.color.category_unclassified_glow))
            ), resetMode);
        }
    }

    private void updateRailSelection(int selectedIndex, boolean animate) {
        View[] items = sourceMode ? sourceRailItems : categoryRailItems;
        int count = sourceMode ? sources.size() : 3;
        for (int i = 0; i < count; i++) {
            items[i].setSelected(i == selectedIndex);
        }

        if (selectedIndex < 0 || selectedIndex >= count) {
            railIndicator.setVisibility(View.INVISIBLE);
            return;
        }
        railIndicator.setVisibility(View.VISIBLE);

        int width = railContainer.getWidth();
        if (width <= 0) return;
        LinearLayout rail = (LinearLayout) (sourceMode ? sourceRail : categoryRail);
        boolean stacked = rail.getOrientation() == LinearLayout.VERTICAL;
        int segmentWidth = stacked ? width : width / count;
        ViewGroup.LayoutParams lp = railIndicator.getLayoutParams();
        if (lp.width != segmentWidth) {
            lp.width = segmentWidth;
            railIndicator.setLayoutParams(lp);
        }

        float targetX = stacked ? 0 : selectedIndex * (float) segmentWidth;
        float targetY = stacked ? items[selectedIndex].getBottom() - rail.getHeight() : 0;
        int targetColor = indicatorColorFor(selectedIndex);
        if (animate && Motion.enabled()) {
            railIndicator.animate().cancel();
            railIndicator.animate()
                    .translationX(targetX).translationY(targetY)
                    .setDuration(300L)
                    .setInterpolator(new FastOutSlowInInterpolator())
                    .start();
            animateIndicatorColor(targetColor);
        } else {
            railIndicator.animate().cancel();
            if (indicatorColorAnimator != null) indicatorColorAnimator.cancel();
            railIndicator.setTranslationX(targetX);
            railIndicator.setTranslationY(targetY);
            railIndicator.setBackgroundColor(targetColor);
        }
    }

    private void animateIndicatorColor(int targetColor) {
        if (indicatorColorAnimator != null) {
            indicatorColorAnimator.cancel();
        }
        int startColor = railIndicator.getBackground() instanceof ColorDrawable cd
                ? cd.getColor() : targetColor;
        if (startColor == targetColor) {
            railIndicator.setBackgroundColor(targetColor);
            return;
        }
        indicatorColorAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), startColor, targetColor);
        indicatorColorAnimator.setDuration(260L);
        indicatorColorAnimator.addUpdateListener(anim ->
                railIndicator.setBackgroundColor((int) anim.getAnimatedValue()));
        indicatorColorAnimator.start();
    }

    private int indicatorColorFor(int index) {
        if (sourceMode) return sourceColor(sources.get(index), false);
        if (index == 0) return getColor(R.color.category_productive);
        if (index == 1) return getColor(R.color.category_wasteful);
        return getColor(R.color.category_unclassified);
    }

    private void showTab(int tabId, boolean animate) {
        if (animate && tabId == selectedTabId) return;
        selectedTabId = tabId;
        boolean today = tabId == R.id.nav_today;
        findViewById(R.id.nav_today).setSelected(today);
        findViewById(R.id.nav_reflect).setSelected(!today);
        float offset = today ? 0 : getResources().getDimensionPixelSize(R.dimen.tab_width);
        if (navIndicator.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) offset = -offset;
        navIndicator.animate().cancel();
        if (animate && Motion.enabled()) {
            navIndicator.animate().translationX(offset).setDuration(260)
                    .setInterpolator(new FastOutSlowInInterpolator()).start();
        } else {
            navIndicator.setTranslationX(offset);
        }
        if (!animate) {
            statisticsPage.setVisibility(today ? View.VISIBLE : View.GONE);
            reflectPage.setVisibility(today ? View.GONE : View.VISIBLE);
            return;
        }
        if (today) {
            reflection.pause();
            categoryDonut.replayEntrance();
        }
        Motion.switchPage(today ? reflectPage : statisticsPage,
                today ? statisticsPage : reflectPage, today ? -1 : 1);
        reloadStatistics();
    }

    private void openDatePicker() {
        LocalDate date = statisticsDate.day(LocalDate.now());
        datePicker = new DatePickerDialog(this,
                (picker, year, month, day) -> selectDay(LocalDate.of(year, month + 1, day)),
                date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth());
        datePicker.getDatePicker().setMinDate(StatisticsDate.MIN_DAY.atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli());
        datePicker.getDatePicker().setMaxDate(System.currentTimeMillis());
        datePicker.show();
    }

    private void moveDay(int offset) {
        statisticsDate.move(offset, LocalDate.now());
        reloadStatistics();
    }

    private void selectDay(LocalDate day) {
        statisticsDate.select(day, LocalDate.now());
        reloadStatistics();
    }

    private void reloadStatistics() {
        statisticsGeneration++;
        statisticsHandler.removeCallbacks(statisticsRefresh);
        if (resumed) {
            refreshStatistics();
        }
    }

    private void refreshStatistics() {
        if (!resumed) {
            return;
        }
        if (selectedTabId == R.id.nav_reflect) {
            LocalDate now = LocalDate.now();
            reflection.load(statisticsDate.day(now));
            long untilMidnight = now.plusDays(1).atStartOfDay(ZoneId.systemDefault())
                    .toInstant().toEpochMilli() - System.currentTimeMillis();
            statisticsHandler.postDelayed(statisticsRefresh, Math.max(1000L, untilMidnight));
            return;
        }
        boolean xrayOn = ScreenUi.monitoringEnabled(this);
        boolean usageAccessOn = AppUsageReader.hasUsageAccess(this);
        boolean active = xrayOn || usageAccessOn;
        monitoringStatus.setText(active ? R.string.monitoring_on_short : R.string.monitoring_off_short);
        monitoringStatus.setTextColor(getColor(active ? R.color.text_primary : R.color.text_secondary));
        monitoringStatus.setBackgroundResource(active ? R.drawable.status_pill_on : R.drawable.status_pill_off);
        View action = findViewById(R.id.status_action);
        action.setClickable(!active);
        action.setFocusable(!active);
        usageAccessBanner.setVisibility(usageAccessOn ? View.GONE : View.VISIBLE);

        LocalDate today = LocalDate.now();
        LocalDate requestedDay = statisticsDate.day(today);
        statsDate.setText(getString(R.string.selected_date,
                requestedDay.getMonthValue(), requestedDay.getDayOfMonth()));
        statsDate.setContentDescription(getString(R.string.date_accessibility,
                requestedDay.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))));
        updateTotalSlot(requestedDay.equals(today));
        previousDay.setEnabled(requestedDay.isAfter(StatisticsDate.MIN_DAY));
        nextDay.setEnabled(requestedDay.isBefore(today));
        if (!requestedDay.equals(displayedDay)) {
            displayedDay = requestedDay;
            panelKey = -1;
            lastHybrid = null;
            statsClassifyFeedback.setVisibility(View.GONE);
            showLoadingStatistics();
        }
        int generation = statisticsGeneration;
        usageStore.loadDay(requestedDay, result -> {
            if (!resumed || generation != statisticsGeneration) {
                return;
            }
            if (!requestedDay.equals(statisticsDate.day(LocalDate.now()))) {
                reloadStatistics();
                return;
            }
            showStatisticsResult(result);
            statisticsHandler.postDelayed(statisticsRefresh, 1_000);
        });
    }

    private static void reserveTextHeight(TextView view, CharSequence sample) {
        view.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int width = r - l;
            if (width <= 0 || width == oldR - oldL) return;
            StaticLayout layout = StaticLayout.Builder.obtain(sample, 0, sample.length(), view.getPaint(), width)
                    .setLineSpacing(view.getLineSpacingExtra(), view.getLineSpacingMultiplier())
                    .setIncludePad(view.getIncludeFontPadding())
                    .build();
            view.setMinHeight(layout.getHeight());
        });
    }

    private void updateTotalSlot(boolean today) {
        if ((mascot.getVisibility() == View.VISIBLE) == today) return;
        TransitionManager.endTransitions(totalRightSlot);
        if (displayedDay != null && Motion.enabled()) {
            TransitionManager.beginDelayedTransition(totalRightSlot, new Fade().setDuration(160));
        }
        mascot.setVisibility(today ? View.VISIBLE : View.GONE);
        todayButton.setVisibility(today ? View.GONE : View.VISIBLE);
    }

    private void setStatisticsVisible(boolean visible) {
        statsTotal.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        statsSummary.setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        statsContent.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    void showLoadingStatistics() {
        setStatisticsVisible(false);
        statsStatus.setText(R.string.stats_loading);
        statsStatus.setVisibility(View.VISIBLE);
        findViewById(R.id.stats_retry).setVisibility(View.GONE);
    }

    void showStatisticsResult(UsageStore.Result result) {
        DailyUsage usage = result.usage();
        boolean wasHidden = statsContent.getVisibility() != View.VISIBLE;
        setStatisticsVisible(usage != null);
        HybridDailyUsage hybrid = usage == null ? null
                : new HybridDailyUsage(usage, result.osApps(), settings::appRuleFor);
        if (hybrid != null) {
            renderStatistics(hybrid);
            if (!entranceAnimated) {
                entranceAnimated = true;
                Motion.animateEntrance(sectionTotal, sectionCategory, detailPanel);
                if (mascot.isShown()) mascot.scheduleBlink();
            } else if (wasHidden && Motion.enabled()) {
                statsContent.setAlpha(0f);
                statsContent.animate().alpha(1f).setDuration(160).start();
            }
        }
        boolean failed = result.failed() || hybrid == null;
        findViewById(R.id.stats_retry).setVisibility(failed ? View.VISIBLE : View.GONE);
        if (failed) {
            statsStatus.setText(R.string.stats_error);
            statsStatus.setVisibility(View.VISIBLE);
        } else if (hybrid.totalMs() == 0) {
            statsStatus.setText(R.string.stats_empty);
            statsStatus.setVisibility(View.VISIBLE);
        } else {
            statsStatus.setVisibility(View.GONE);
        }
    }

    private void renderStatistics(HybridDailyUsage hybrid) {
        long targetTotalMs = hybrid.totalMs();
        long startTotalMs = displayedTotalMs < 0L ? 0L : displayedTotalMs;
        if (displayedTotalMs != targetTotalMs) {
            displayedTotalMs = targetTotalMs;
            Motion.animateDuration(statsTotal, startTotalMs, targetTotalMs, this::styledDuration);
        }
        String summary = getString(R.string.total_summary, duration(hybrid.shortsMs), duration(hybrid.chromeMs));
        int count = hybrid.otherApps.size();
        statsSummary.setText(count == 0 ? summary : getString(R.string.total_other, summary, count));
        statsProductive.setText(categoryUsage(hybrid.productiveMs, hybrid));
        statsWasteful.setText(categoryUsage(hybrid.wastefulMs, hybrid));
        statsUnclassified.setText(categoryUsage(hybrid.unclassifiedMs, hybrid));

        HybridDailyUsage old = lastHybrid;
        lastHybrid = hybrid;
        updateDonutSegments(hybrid, panelKey == -1);
        boolean changed = old == null || old.totalMs() != hybrid.totalMs()
                || old.room.rests != hybrid.room.rests || old.room.longestShortsMs != hybrid.room.longestShortsMs
                || !old.room.parts.equals(hybrid.room.parts) || !old.otherApps.equals(hybrid.otherApps)
                || old.regularRule != hybrid.regularRule || old.regularYoutubeMs != hybrid.regularYoutubeMs;
        if (changed) renderPanel(hybrid, categoryDonut.selectedIndex(), true);
    }

    private CharSequence styledDuration(long milliseconds) {
        SpannableString total = new SpannableString(duration(milliseconds));
        Matcher units = DURATION_UNIT.matcher(total);
        while (units.find()) {
            total.setSpan(new RelativeSizeSpan(0.50f), units.start(), units.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return total;
    }

    private void renderPanel(HybridDailyUsage day, int index, boolean refresh) {
        int key = index < 0 ? -2 : sourceMode ? index + 3 : index;
        boolean swap = panelKey != key;
        if (!swap && !refresh) return;
        panelKey = key;
        detailRows.removeAllViews();
        statsLongest.setVisibility(View.GONE);
        findViewById(R.id.shorts_metrics).setVisibility(View.GONE);
        if (index < 0) {
            statsLongest.setText(R.string.no_session_usage);
            detailPanel.setVisibility(View.GONE);
            return;
        }
        SourceSlice slice = sourceMode ? sources.get(index) : null;
        SourceSlice.Kind kind = sourceMode ? slice.kind() : null;
        TextView title = findViewById(R.id.detail_title);
        if (sourceMode) {
            title.setText(switch (kind) {
                case SHORTS -> getString(R.string.youtube_xray_title);
                case WEB -> getString(R.string.chrome_domain_usage_title);
                case OTHER -> getString(R.string.other_apps_title);
                default -> sourceName(slice, false);
            });
        } else {
            int[] headings = {R.string.productive_title, R.string.wasteful_title, R.string.unclassified_title};
            title.setText(headings[index]);
        }
        DailyUsage room = day.room;
        Domains.Rule filter = switch (index) {
            case 0 -> Domains.Rule.PRODUCTIVE;
            case 1 -> Domains.Rule.WASTEFUL;
            default -> Domains.Rule.UNREGISTERED;
        };
        if (kind == SourceSlice.Kind.SHORTS) {
            findViewById(R.id.shorts_metrics).setVisibility(View.VISIBLE);
            ((TextView) findViewById(R.id.shorts_longest)).setText(room.longestShortsMs > 0
                    ? duration(room.longestShortsMs) : getString(R.string.no_session_usage));
            ((TextView) findViewById(R.id.shorts_rests)).setText(getString(R.string.rest_counts, room.rests));
            ((TextView) findViewById(R.id.shorts_rests_title)).setText(LocalDate.now().equals(displayedDay)
                    ? R.string.rest_today : R.string.rest_date);
        } else if (!sourceMode && filter == Domains.Rule.WASTEFUL && day.shortsMs > 0) {
            View row = addRow(getString(R.string.shorts_name), day.shortsMs, filter, null);
            TextView chip = row.findViewById(R.id.usage_chip);
            chip.setText(R.string.shorts_fixed_badge);
            chip.setVisibility(View.VISIBLE);
            if (room.longestShortsMs > 0) {
                statsLongest.setText(getString(R.string.shorts_note, duration(room.longestShortsMs)));
                statsLongest.setVisibility(View.VISIBLE);
            }
        }

        SessionUsage longest = room.longestSession;
        if (kind == SourceSlice.Kind.WEB) {
            for (DailyUsage.DomainUsage domain : room.domains) {
                addRow(domain.host(), domain.durationMs(), settings.ruleFor(domain.host()),
                        () -> openClassifySheet(domain));
            }
            if (longest != null && longest.kind.equals("chrome")) showLongest(longest);
        } else if (!sourceMode) {
            for (DailyUsage.DomainPart part : room.parts) {
                if (part.rule() != filter) continue;
                addRow(part.host(), part.durationMs(), filter, () -> openClassifySheet(
                        new DailyUsage.DomainUsage(part.host(), part.durationMs(), filter == Domains.Rule.UNREGISTERED)));
                if (longest != null && longest.host.equals(part.host()) && statsLongest.getVisibility() == View.GONE) {
                    showLongest(longest);
                }
            }
        }

        if (day.unknownWebMs > 0 && (sourceMode ? kind == SourceSlice.Kind.WEB : filter == Domains.Rule.UNREGISTERED)) {
            addRow(getString(R.string.unknown_name), day.unknownWebMs, Domains.Rule.UNREGISTERED, null);
        }
        if (day.regularYoutubeMs > 0 && (sourceMode ? kind == SourceSlice.Kind.SHORTS || slice.includesRegular() : day.regularRule == filter)) {
            String label = getString(R.string.youtube_regular_name);
            addRow(kind == SourceSlice.Kind.REGULAR ? getString(R.string.change_rule) : label,
                    day.regularYoutubeMs, day.regularRule,
                    () -> openClassifyAppSheet(HybridDailyUsage.YOUTUBE_RULE_KEY, label));
        }
        for (HybridDailyUsage.AppEntry app : sourceMode ? slice.apps() : day.otherApps) {
            if (!sourceMode && app.rule() != filter) continue;
            boolean named = kind == SourceSlice.Kind.FIRST || kind == SourceSlice.Kind.SECOND;
            addRow(named ? getString(R.string.change_rule) : app.displayName(), app.totalMs(), app.rule(),
                    () -> openClassifyAppSheet(app.packageName(), app.displayName()));
        }
        if (swap) Motion.revealView(detailPanel);
    }

    private void showLongest(SessionUsage longest) {
        statsLongest.setText(getString(R.string.longest_note, longest.host, duration(longest.durationMs)));
        statsLongest.setVisibility(View.VISIBLE);
    }

    private View addRow(String name, long ms, Domains.Rule rule, Runnable action) {
        View row = getLayoutInflater().inflate(R.layout.usage_row, detailRows, false);
        ((TextView) row.findViewById(R.id.usage_name)).setText(name);
        ((TextView) row.findViewById(R.id.usage_value)).setText(duration(ms));
        View dot = row.findViewById(R.id.usage_dot);
        TextView chip = row.findViewById(R.id.usage_chip);
        applyRuleDotAndChip(dot, chip, rule, sourceMode);
        if (sourceMode) {
            dot.getBackground().mutate().setTint(sourceColor(sources.get(panelKey - 3), false));
            if (rule == Domains.Rule.UNREGISTERED) chip.setText(R.string.unclassified);
        }
        if (action == null) {
            row.setClickable(false);
            row.setFocusable(false);
            row.setForeground(null);
            chip.setVisibility(View.GONE);
        } else {
            Motion.attachPressFeedback(row);
            row.setOnClickListener(view -> action.run());
        }
        ScreenUi.adaptRows(row);
        detailRows.addView(row);
        return row;
    }

    private void applyRuleDotAndChip(View dot, TextView chip, Domains.Rule rule, boolean alwaysShowChip) {
        if (rule == Domains.Rule.PRODUCTIVE) {
            dot.setBackgroundResource(R.drawable.dot_productive);
        } else if (rule == Domains.Rule.WASTEFUL) {
            dot.setBackgroundResource(R.drawable.dot_wasteful);
        } else {
            dot.setBackgroundResource(R.drawable.dot_unclassified);
        }
        applyRuleChip(chip, rule, alwaysShowChip);
    }

    private void applyRuleChip(TextView chip, Domains.Rule rule, boolean alwaysShow) {
        if (rule == Domains.Rule.PRODUCTIVE) {
            chip.setVisibility(alwaysShow ? View.VISIBLE : View.GONE);
            chip.setText(R.string.productive);
            chip.setTextColor(getColor(R.color.category_productive));
        } else if (rule == Domains.Rule.WASTEFUL) {
            chip.setVisibility(alwaysShow ? View.VISIBLE : View.GONE);
            chip.setText(R.string.wasteful);
            chip.setTextColor(getColor(R.color.wasteful_text));
        } else {
            chip.setVisibility(View.VISIBLE);
            chip.setText(R.string.classify_chip_short);
            chip.setTextColor(getColor(R.color.unclassified_chip_text));
        }
    }

    private void openClassifyAppSheet(String packageName, String displayName) {
        dismissClassifySheet();
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        sheet.setContentView(R.layout.sheet_classify_domain);
        View content = sheet.findViewById(R.id.classify_sheet_root);
        if (content == null) {
            return;
        }
        ScreenUi.adaptRows(content);

        Domains.Rule currentRule = settings.appRuleFor(packageName);
        ((TextView) content.findViewById(R.id.classify_host)).setText(displayName);
        TextView status = content.findViewById(R.id.classify_status);
        if (currentRule == Domains.Rule.UNREGISTERED) {
            status.setText(R.string.classify_sheet_status_unclassified);
        } else {
            String label = getString(currentRule == Domains.Rule.PRODUCTIVE
                    ? R.string.productive : R.string.wasteful);
            status.setText(getString(R.string.classify_sheet_status_rule, label));
        }

        content.findViewById(R.id.classify_apply_today_container).setVisibility(View.GONE);
        View productiveBtn = content.findViewById(R.id.classify_productive);
        View wastefulBtn = content.findViewById(R.id.classify_wasteful);
        Motion.attachPressFeedback(productiveBtn);
        Motion.attachPressFeedback(wastefulBtn);

        productiveBtn.setOnClickListener(view -> {
            applyAppClassification(packageName, displayName, Domains.Rule.PRODUCTIVE);
            sheet.dismiss();
        });
        wastefulBtn.setOnClickListener(view -> {
            applyAppClassification(packageName, displayName, Domains.Rule.WASTEFUL);
            sheet.dismiss();
        });

        Button removeButton = content.findViewById(R.id.classify_remove);
        if (currentRule != Domains.Rule.UNREGISTERED) {
            removeButton.setVisibility(View.VISIBLE);
            Motion.attachPressFeedback(removeButton);
            removeButton.setOnClickListener(view -> {
                applyAppClassification(packageName, displayName, Domains.Rule.UNREGISTERED);
                sheet.dismiss();
            });
        }

        classifySheet = sheet;
        sheet.show();
    }

    private void applyAppClassification(String packageName, String displayName, Domains.Rule rule) {
        settings.setAppRule(packageName, rule);
        statsClassifyFeedback.setText(getString(
                rule == Domains.Rule.UNREGISTERED
                        ? R.string.classify_removed_feedback : R.string.classify_saved_feedback,
                displayName));
        Motion.revealView(statsClassifyFeedback);
        lastHybrid = null;
        reloadStatistics();
    }

    private void openClassifySheet(DailyUsage.DomainUsage entry) {
        dismissClassifySheet();
        BottomSheetDialog sheet = new BottomSheetDialog(this);
        sheet.setContentView(R.layout.sheet_classify_domain);
        View content = sheet.findViewById(R.id.classify_sheet_root);
        if (content == null) {
            return;
        }
        ScreenUi.adaptRows(content);

        String host = entry.host();
        Domains.Rule activeRule = settings.ruleFor(host);
        Domains.Rule exactRule = settings.exactRule(host);

        ((TextView) content.findViewById(R.id.classify_host)).setText(host);
        TextView status = content.findViewById(R.id.classify_status);
        if (activeRule == Domains.Rule.UNREGISTERED) {
            status.setText(R.string.classify_sheet_status_unclassified);
        } else {
            String label = getString(activeRule == Domains.Rule.PRODUCTIVE
                    ? R.string.productive : R.string.wasteful);
            status.setText(getString(R.string.classify_sheet_status_rule, label));
        }

        LocalDate today = LocalDate.now();
        boolean canApplyToday = activeRule == Domains.Rule.UNREGISTERED
                && entry.hasUnregistered()
                && today.equals(statisticsDate.day(today));
        View applyContainer = content.findViewById(R.id.classify_apply_today_container);
        CheckBox applyTodayCheck = content.findViewById(R.id.classify_apply_today);
        applyContainer.setVisibility(canApplyToday ? View.VISIBLE : View.GONE);

        View productiveBtn = content.findViewById(R.id.classify_productive);
        View wastefulBtn = content.findViewById(R.id.classify_wasteful);
        Motion.attachPressFeedback(productiveBtn);
        Motion.attachPressFeedback(wastefulBtn);

        productiveBtn.setOnClickListener(view -> {
            applyQuickClassification(host, Domains.Rule.PRODUCTIVE,
                    canApplyToday && applyTodayCheck.isChecked());
            sheet.dismiss();
        });
        wastefulBtn.setOnClickListener(view -> {
            applyQuickClassification(host, Domains.Rule.WASTEFUL,
                    canApplyToday && applyTodayCheck.isChecked());
            sheet.dismiss();
        });

        Button removeButton = content.findViewById(R.id.classify_remove);
        if (exactRule != null) {
            removeButton.setVisibility(View.VISIBLE);
            Motion.attachPressFeedback(removeButton);
            removeButton.setOnClickListener(view -> {
                sheet.dismiss();
                confirmQuickRemoval(host);
            });
        }

        classifySheet = sheet;
        sheet.show();
    }

    private void applyQuickClassification(String host, Domains.Rule rule, boolean applyToTodayUnregistered) {
        settings.setRule(host, rule);
        statsClassifyFeedback.setText(getString(R.string.classify_saved_feedback, host));
        Motion.revealView(statsClassifyFeedback);
        lastHybrid = null;
        if (applyToTodayUnregistered) {
            usageStore.reclassifyUnregisteredForDay(LocalDate.now(), host, rule, this::reloadStatistics);
        } else {
            reloadStatistics();
        }
    }

    private void confirmQuickRemoval(String host) {
        dismissDialog();
        activeDialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.confirm_remove_title, host))
                .setMessage(R.string.confirm_remove_body)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm_remove, (dialog, which) -> {
                    settings.setRule(host, Domains.Rule.UNREGISTERED);
                    statsClassifyFeedback.setText(getString(R.string.classify_removed_feedback, host));
                    Motion.revealView(statsClassifyFeedback);
                    lastHybrid = null;
                    reloadStatistics();
                })
                .create();
        activeDialog.show();
        activeDialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(getColor(R.color.danger));
    }

    private void dismissDialog() {
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
    }

    private void dismissClassifySheet() {
        if (classifySheet != null) {
            classifySheet.dismiss();
            classifySheet = null;
        }
    }

    private String categoryUsage(long durationMs, HybridDailyUsage hybrid) {
        return getString(R.string.category_usage, duration(durationMs), hybrid.percentage(durationMs));
    }

    private String duration(long milliseconds) {
        long seconds = milliseconds / 1_000;
        if (seconds >= 3_600) {
            return getString(R.string.hours_minutes, seconds / 3_600, seconds / 60 % 60);
        }
        if (seconds >= 60) {
            return getString(R.string.whole_minutes, seconds / 60);
        }
        return getString(R.string.duration_seconds, seconds);
    }
}
