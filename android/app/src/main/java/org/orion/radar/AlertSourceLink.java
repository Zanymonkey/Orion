package org.orion.radar;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Only explicit HTTPS links with a visible, conventional host are actionable. */
record AlertSourceLink(String url, String host) {
    private static final Pattern DOMAIN = Pattern.compile(
            "(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    static final int MAX_LINKS = 3;
    static final int MAX_FIELDS_TO_CHECK = 12;

    static AlertSourceLink parse(Object raw) {
        if (!(raw instanceof String)) return null;
        String url = (String) raw;
        if (url.length() > 2_048) return null;
        try {
            URI uri = new URI(url);
            String host = uri.getHost();
            if (!"https".equals(uri.getScheme()) || host == null || host.length() > 253
                    || !DOMAIN.matcher(host).matches() || uri.getRawUserInfo() != null
                    || uri.getPort() != -1) return null;
            // Do not accept a differently written authority than the host we display.
            if (!host.equals(uri.getRawAuthority())) return null;
            return new AlertSourceLink(url, host.toLowerCase(Locale.ROOT));
        } catch (URISyntaxException ignored) {
            return null;
        }
    }
}
