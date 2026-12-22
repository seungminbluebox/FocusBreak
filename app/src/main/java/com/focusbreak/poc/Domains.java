package com.focusbreak.poc;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.function.Function;

final class Domains {
    enum Rule { PRODUCTIVE, WASTEFUL, UNREGISTERED }

    private Domains() {}

    static String hostFromAddressBar(CharSequence text) {
        if (text == null) {
            return null;
        }
        String address = text.toString().trim();
        boolean hasHttpScheme = address.regionMatches(true, 0, "https://", 0, 8)
                || address.regionMatches(true, 0, "http://", 0, 7);
        try {
            String authority = new URI(hasHttpScheme ? address : "https://" + address)
                    .getRawAuthority();
            if (authority == null || authority.indexOf('@') >= 0) {
                return null;
            }
            int colon = authority.indexOf(':');
            if (colon >= 0) {
                String port = authority.substring(colon + 1);
                if (!port.matches("[0-9]{1,5}") || Integer.parseInt(port) > 65_535) {
                    return null;
                }
                authority = authority.substring(0, colon);
            }
            return normalizeHost(authority);
        } catch (URISyntaxException e) {
            return null;
        }
    }

    static String normalizeHost(String text) {
        String host;
        try {
            host = IDN.toASCII(text.trim(), IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        int lastDot = host.lastIndexOf('.');
        if (host.length() > 253 || lastDot < 1 || lastDot == host.length() - 1) {
            return null;
        }
        char tldInitial = host.charAt(lastDot + 1);
        return tldInitial >= 'a' && tldInitial <= 'z' ? host : null;
    }

    static Rule ruleFor(String host, Function<String, Rule> lookup) {
        String candidate = host;
        int dot = candidate.indexOf('.');
        while (dot >= 0) {
            Rule rule = lookup.apply(candidate);
            if (rule != null) {
                return rule;
            }
            candidate = candidate.substring(dot + 1);
            dot = candidate.indexOf('.');
        }
        return Rule.UNREGISTERED;
    }
}
