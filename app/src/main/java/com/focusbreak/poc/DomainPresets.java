package com.focusbreak.poc;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

final class DomainPresets {
    record Preset(String host, Domains.Rule rule) {}

    private static final List<Preset> DEFAULT_PRESETS = List.of(
            new Preset("github.com", Domains.Rule.PRODUCTIVE),
            new Preset("developer.android.com", Domains.Rule.PRODUCTIVE),
            new Preset("stackoverflow.com", Domains.Rule.PRODUCTIVE),
            new Preset("docs.google.com", Domains.Rule.PRODUCTIVE),
            new Preset("notion.so", Domains.Rule.PRODUCTIVE),
            new Preset("wikipedia.org", Domains.Rule.PRODUCTIVE),
            new Preset("instagram.com", Domains.Rule.WASTEFUL),
            new Preset("x.com", Domains.Rule.WASTEFUL),
            new Preset("reddit.com", Domains.Rule.WASTEFUL),
            new Preset("dcinside.com", Domains.Rule.WASTEFUL),
            new Preset("fmkorea.com", Domains.Rule.WASTEFUL),
            new Preset("theqoo.net", Domains.Rule.WASTEFUL),
            new Preset("comic.naver.com", Domains.Rule.WASTEFUL)
    );

    private DomainPresets() {}

    static List<Preset> all() {
        return DEFAULT_PRESETS;
    }

    static List<Preset> unregisteredPresets(Function<String, Domains.Rule> exactRuleLookup) {
        List<Preset> available = new ArrayList<>();
        for (Preset preset : DEFAULT_PRESETS) {
            if (exactRuleLookup.apply(preset.host()) == null) {
                available.add(preset);
            }
        }
        return available;
    }

    static int applySelected(List<Preset> selected, Function<String, Domains.Rule> exactRuleLookup,
            BiConsumer<String, Domains.Rule> ruleWriter) {
        int added = 0;
        for (Preset preset : selected) {
            if (exactRuleLookup.apply(preset.host()) == null) {
                ruleWriter.accept(preset.host(), preset.rule());
                added++;
            }
        }
        return added;
    }
}
