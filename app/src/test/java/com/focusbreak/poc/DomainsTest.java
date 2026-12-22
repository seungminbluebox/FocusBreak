package com.focusbreak.poc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Map;
import org.junit.Test;

public class DomainsTest {
    @Test
    public void chromeAddressBarMayOmitTheScheme() {
        assertEquals("example.com", Domains.hostFromAddressBar("example.com"));
        assertEquals("developer.android.com",
                Domains.hostFromAddressBar("developer.android.com/studio?hl=ko"));
    }

    @Test
    public void addressBarReturnsOnlyCanonicalHost() {
        assertEquals("www.example.com",
                Domains.hostFromAddressBar("HTTPS://WWW.Example.COM.:443/path?a=b#section"));
        assertEquals("xn--bcher-kva.de", Domains.hostFromAddressBar("bücher.de/"));
    }

    @Test
    public void searchAndInternalPagesDoNotProduceHosts() {
        for (String address : new String[]{"", "example.com tutorial", "chrome://newtab/",
                "javascript:example.com", "about:blank", "127.0.0.1", "example..com",
                "https://example.com:70000", "https://example.com@different.com"}) {
            assertNull(address, Domains.hostFromAddressBar(address));
        }
    }

    @Test
    public void ruleRegistrationTakesOnlyADomain() {
        assertEquals("docs.google.com", Domains.normalizeHost(" Docs.Google.COM. "));
        assertNull(Domains.normalizeHost("https://docs.google.com"));
        assertNull(Domains.normalizeHost("google.com/search"));
        assertNull(Domains.normalizeHost("localhost"));
    }

    @Test
    public void mostSpecificDomainRuleWinsAtLabelBoundaries() {
        Map<String, Domains.Rule> rules = Map.of("google.com", Domains.Rule.PRODUCTIVE,
                "docs.google.com", Domains.Rule.WASTEFUL);
        assertEquals(Domains.Rule.WASTEFUL, Domains.ruleFor("docs.google.com", rules::get));
        assertEquals(Domains.Rule.WASTEFUL, Domains.ruleFor("a.docs.google.com", rules::get));
        assertEquals(Domains.Rule.PRODUCTIVE, Domains.ruleFor("mail.google.com", rules::get));
        assertEquals(Domains.Rule.UNREGISTERED, Domains.ruleFor("notgoogle.com", rules::get));
        assertEquals(Domains.Rule.UNREGISTERED, Domains.ruleFor("google.com.example", rules::get));
    }
}
