package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class DomainPresetsTest {
    @Test
    public void everyDefaultPresetHasAValidNormalizedHostAndExplicitCategory() {
        assertFalse(DomainPresets.all().isEmpty());
        for (DomainPresets.Preset preset : DomainPresets.all()) {
            assertEquals(preset.host(), Domains.normalizeHost(preset.host()));
            assertTrue(preset.rule() == Domains.Rule.PRODUCTIVE || preset.rule() == Domains.Rule.WASTEFUL);
        }
    }

    @Test
    public void applyingPresetsSkipsAlreadyRegisteredDomainsWithoutOverwriting() {
        Map<String, Domains.Rule> store = new HashMap<>();
        store.put("github.com", Domains.Rule.WASTEFUL);

        List<DomainPresets.Preset> available = DomainPresets.unregisteredPresets(store::get);
        assertEquals(DomainPresets.all().size() - 1, available.size());

        int added = DomainPresets.applySelected(DomainPresets.all(), store::get, store::put);
        assertEquals(DomainPresets.all().size() - 1, added);
        assertEquals(Domains.Rule.WASTEFUL, store.get("github.com"));
        assertNotNull(store.get("reddit.com"));
        assertEquals(Domains.Rule.WASTEFUL, store.get("reddit.com"));
        assertEquals(Domains.Rule.PRODUCTIVE, store.get("notion.so"));
    }
}
