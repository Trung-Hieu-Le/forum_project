package com.forum.shared.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

public final class HtmlSanitizer {

    private static final Safelist SAFELIST = Safelist.relaxed()
        .addTags("h2", "h3")
        .addAttributes("a", "href", "target", "rel");

    private HtmlSanitizer() {
        throw new AssertionError("Utility class");
    }

    public static String sanitize(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String cleaned = Jsoup.clean(html, SAFELIST);
        Document doc = Jsoup.parseBodyFragment(cleaned);
        for (Element link : doc.select("a[target=_blank]")) {
            link.attr("rel", "noopener noreferrer");
        }
        return doc.body().html();
    }

    /** True when sanitized HTML has no visible text. */
    public static boolean isBlankContent(String html) {
        if (html == null || html.isBlank()) {
            return true;
        }
        return Jsoup.parseBodyFragment(html).text().isBlank();
    }
}
