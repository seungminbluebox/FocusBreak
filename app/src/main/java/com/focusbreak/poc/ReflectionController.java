package com.focusbreak.poc;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.TextView;
import com.google.android.material.button.MaterialButton;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.LongFunction;

final class ReflectionController {
    private final View page;
    private final Context context;
    private final UsageStore store;
    private final LongFunction<String> duration;
    private final View weekCard;
    private final View restCard;
    private final View memoCard;
    private final TextView date;
    private final TextView status;
    private final View retry;
    private final WeeklyBarChartView chart;
    private final GridLayout tags;
    private final Map<String, DailyReflection> pending = new HashMap<>();
    private final View previous;
    private final View next;
    private final TextView feedback;
    private final Runnable hideFeedback;
    private UsageStore.ReflectionResult loaded;
    private LocalDate weekEnd;
    private String editing;
    private int generation;
    private int selectedBar = 6;

    ReflectionController(View page, UsageStore store, LongFunction<String> duration, IntConsumer move) {
        this.page = page;
        context = page.getContext();
        this.store = store;
        this.duration = duration;
        weekCard = page.findViewById(R.id.week_card);
        restCard = page.findViewById(R.id.rest_card);
        memoCard = page.findViewById(R.id.memo_card);
        date = page.findViewById(R.id.reflect_date);
        status = page.findViewById(R.id.reflect_status);
        retry = page.findViewById(R.id.reflect_retry);
        chart = page.findViewById(R.id.week_chart);
        tags = page.findViewById(R.id.reflect_tags);
        feedback = page.findViewById(R.id.reflect_feedback);
        hideFeedback = () -> {
            if (Motion.enabled()) feedback.animate().alpha(0f).setDuration(200).start();
            else feedback.setVisibility(View.INVISIBLE);
        };
        previous = page.findViewById(R.id.week_previous);
        next = page.findViewById(R.id.week_next);
        Motion.attachPressFeedback(previous);
        Motion.attachPressFeedback(next);
        Motion.attachPressFeedback(retry);
        previous.setOnClickListener(v -> move.accept(-7));
        next.setOnClickListener(v -> move.accept(7));
        WeekScrollView scroll = page.findViewById(R.id.week_scroll);
        scroll.setOnWeekSwipe(days -> {
            if ((days < 0 ? previous : next).isEnabled()) move.accept(days);
        });
        int[][] states = {{android.R.attr.state_checked}, {}};
        for (int i = 0; i < tags.getChildCount(); i++) {
            MaterialButton button = (MaterialButton) tags.getChildAt(i);
            String key = DailyReflection.TAGS.get(i);
            button.setTextColor(new ColorStateList(states, new int[]{
                    context.getColor(R.color.page_background), context.getColor(R.color.text_primary)}));
            button.setBackgroundTintList(new ColorStateList(states, new int[]{
                    context.getColor(R.color.accent), context.getColor(R.color.surface_background)}));
            Motion.attachPressFeedback(button);
            button.setOnClickListener(view -> {
                if (editing == null) return;
                if (!LocalDate.parse(editing).equals(LocalDate.now())) {
                    bindTags();
                    return;
                }
                save(current().toggle(key));
                if (Motion.enabled()) {
                    button.setAlpha(.8f);
                    button.animate().alpha(1f).setDuration(150).start();
                }
            });
        }
    }

    int selectedBar() {
        return selectedBar;
    }

    void restoreBar(int index) {
        selectedBar = index;
    }

    void pause() {
        generation++;
        feedback.removeCallbacks(hideFeedback);
    }

    void load(LocalDate end) {
        int direction = weekEnd == null ? 0 : end.compareTo(weekEnd);
        if (direction != 0) selectedBar = 6;
        boolean refreshing = direction == 0 && loaded != null && weekCard.getVisibility() == View.VISIBLE;
        weekEnd = end;
        pending.clear();
        int request = ++generation;
        LocalDate start = end.minusDays(6);
        date.setText(start.getMonth() == end.getMonth()
                ? context.getString(R.string.week_short, start.getMonthValue(), start.getDayOfMonth(), end.getDayOfMonth())
                : context.getString(R.string.week_range, start.getMonthValue(), start.getDayOfMonth(),
                        end.getMonthValue(), end.getDayOfMonth()));
        previous.setEnabled(end.isAfter(StatisticsDate.MIN_DAY));
        next.setEnabled(end.isBefore(LocalDate.now()));
        clearFeedback();
        if (!refreshing) {
            weekCard.setVisibility(View.GONE);
            restCard.setVisibility(View.GONE);
            memoCard.setVisibility(View.GONE);
            status.setText(R.string.stats_loading);
            status.setVisibility(View.VISIBLE);
        }
        retry.setVisibility(View.GONE);
        retry.setOnClickListener(view -> load(end));
        store.loadWeek(end, result -> {
            if (request != generation) return;
            if (result == null) {
                weekCard.setVisibility(View.GONE);
                restCard.setVisibility(View.GONE);
                memoCard.setVisibility(View.GONE);
                status.setVisibility(View.VISIBLE);
                status.setText(R.string.stats_error);
                retry.setVisibility(View.VISIBLE);
                return;
            }
            status.setVisibility(View.GONE);
            weekCard.setVisibility(View.VISIBLE);
            restCard.setVisibility(View.VISIBLE);
            memoCard.setVisibility(View.VISIBLE);
            editing = null;
            loaded = result;
            bindWeek(result.week());
            if (refreshing) return;
            if (direction == 0) Motion.animateEntrance(weekCard, restCard, memoCard);
            else {
                for (View card : List.of(weekCard, restCard, memoCard)) {
                    card.setTranslationY(0);
                    card.animate().setStartDelay(0);
                    Motion.switchPage(null, card, Integer.signum(direction));
                }
            }
        });
    }

    private void bindWeek(WeeklyUsage week) {
        text(R.id.week_summary).setText(week.totalMs == 0 ? context.getString(R.string.week_empty)
                : context.getString(R.string.week_summary, duration.apply(week.totalMs), week.wastefulPercent));
        TextView trend = text(R.id.week_trend);
        trend.setVisibility(week.totalMs == 0 ? View.GONE : View.VISIBLE);
        long delta = week.changeMs;
        trend.setTextColor(context.getColor(delta < 0 ? R.color.accent : R.color.text_secondary));
        if (week.days.get(5).totalMs() == 0 || week.days.get(6).totalMs() == 0) {
            trend.setText(R.string.week_missing);
        } else if (Math.abs(delta) < 1000) {
            trend.setText(R.string.week_same);
        } else {
            trend.setText(context.getString(delta > 0 ? R.string.week_more : R.string.week_less,
                    duration.apply(Math.abs(delta))));
        }
        String[] descriptions = new String[7];
        for (int i = 0; i < descriptions.length; i++) {
            HybridDailyUsage day = week.days.get(i);
            descriptions[i] = dayLabel(day);
        }
        chart.bind(week, descriptions, selectedBar, index -> {
            selectedBar = index;
            selectDay(week.days.get(index));
        });
        HorizontalScrollView scroll = page.findViewById(R.id.week_scroll);
        scroll.post(() -> {
            View bar = chart.getChildAt(selectedBar);
            scroll.scrollTo(bar.getLeft() - (scroll.getWidth() - bar.getWidth()) / 2, 0);
        });
    }

    private String dayLabel(HybridDailyUsage day) {
        LocalDate date = LocalDate.parse(day.room.day);
        return context.getString(R.string.week_day, date.getMonthValue(), date.getDayOfMonth(),
                duration.apply(day.totalMs())) + "\n" + breakdown(day) + "\n" + highlight(day);
    }

    private String breakdown(HybridDailyUsage day) {
        return context.getString(R.string.day_breakdown, duration.apply(day.productiveMs),
                duration.apply(day.wastefulMs), duration.apply(day.unclassifiedMs));
    }

    private String highlight(HybridDailyUsage day) {
        if (day.apps.isEmpty()) return context.getString(R.string.donut_empty_label);
        var top = day.apps.get(0);
        String name = top.xrayKind() == HybridDailyUsage.XrayKind.CHROME
                ? context.getString(R.string.source_web_short) : top.displayName();
        return context.getString(R.string.day_top, name, duration.apply(top.totalMs()));
    }

    private void selectDay(HybridDailyUsage day) {
        if (day.room.day.equals(editing)) return;
        boolean animate = editing != null;
        editing = day.room.day;
        clearFeedback();
        LocalDate date = LocalDate.parse(editing);
        text(R.id.week_day).setText(context.getString(R.string.week_day,
                date.getMonthValue(), date.getDayOfMonth(), duration.apply(day.totalMs())));
        text(R.id.day_breakdown).setText(breakdown(day));
        text(R.id.day_top).setText(highlight(day));
        text(R.id.rest_counts).setText(context.getString(R.string.rest_caption,
                loaded.rests().getOrDefault(editing, 0), loaded.restedWeek()));
        text(R.id.reflect_prompt).setText(context.getString(R.string.reflect_prompt,
                date.getMonthValue(), date.getDayOfMonth()));
        bindTags();
        if (animate) {
            for (View view : List.of(page.findViewById(R.id.day_detail), restCard, memoCard)) {
                view.animate().setStartDelay(0);
                view.setTranslationX(0);
                Motion.revealView(view);
            }
        }
    }

    private TextView text(int id) {
        return page.findViewById(id);
    }

    private DailyReflection current() {
        if (pending.containsKey(editing)) return pending.get(editing);
        return loaded.reflections().getOrDefault(editing, new DailyReflection(editing, "", "", 0));
    }

    private void bindTags() {
        String selected = current().selectedTag();
        boolean editable = LocalDate.parse(editing).equals(LocalDate.now());
        TextView caption = text(R.id.reflect_caption);
        caption.setVisibility(editable ? View.GONE : View.VISIBLE);
        caption.setText(selected.isEmpty() ? R.string.reflect_empty : R.string.reflect_locked);
        for (int i = 0; i < tags.getChildCount(); i++) {
            MaterialButton button = (MaterialButton) tags.getChildAt(i);
            // MaterialButton ignores setChecked while disabled.
            button.setEnabled(true);
            button.setChecked(DailyReflection.TAGS.get(i).equals(selected));
            button.setEnabled(editable);
        }
    }

    private void clearFeedback() {
        feedback.removeCallbacks(hideFeedback);
        feedback.animate().cancel();
        feedback.setVisibility(View.INVISIBLE);
    }

    private void save(DailyReflection value) {
        clearFeedback();
        pending.put(value.day, value);
        bindTags();
        int request = generation;
        store.saveReflection(value, success -> {
            if (request != generation) return;
            if (success) loaded.reflections().put(value.day, value);
            if (!pending.remove(value.day, value) || !value.day.equals(editing)) return;
            if (!success) bindTags();
            feedback.setText(success ? R.string.reflect_saved : R.string.reflect_failed);
            feedback.setTextColor(context.getColor(success ? R.color.accent : R.color.danger));
            Motion.revealView(feedback);
            if (success) feedback.postDelayed(hideFeedback, 1100);
        });
    }
}
