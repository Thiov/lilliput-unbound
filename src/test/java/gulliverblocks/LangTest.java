package gulliverblocks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The 15 languages (en_us and Gulliver's 14): every file has exactly en_us's keys, the same placeholders, and the mod's name. */
class LangTest {
    static final List<String> LANGUAGES = List.of("en_us", "de_de", "es_es", "fr_fr", "it_it", "ja_jp", "ko_kr", "nl_nl", "pl_pl", "pt_br",
            "ru_ru", "tr_tr", "uk_ua", "zh_cn", "zh_tw");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?[sd%]");

    private static Map<String, String> load(String language) throws Exception {
        try (InputStream in = LangTest.class.getResourceAsStream("/assets/gulliver_blocks/lang/" + language + ".json")) {
            assertNotNull(in, language + ".json is missing");
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, String> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : json.entrySet()) out.put(e.getKey(), e.getValue().getAsString());
            return out;
        }
    }

    private static List<String> placeholders(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) out.add(m.group().equals("%%") ? "%%" : "%s");
        out.sort(null);
        return out;
    }

    @Test
    void everyLanguageHasExactlyTheEnglishKeys() throws Exception {
        Map<String, String> english = load("en_us");
        assertFalse(english.isEmpty());
        for (String language : LANGUAGES) {
            Map<String, String> other = load(language);
            assertEquals(english.keySet(), other.keySet(), language + ": keys");
            for (Map.Entry<String, String> e : other.entrySet()) {
                assertFalse(e.getValue().isBlank(), language + ": " + e.getKey() + " is empty");
                assertEquals(placeholders(english.get(e.getKey())), placeholders(e.getValue()), language + ": placeholders of " + e.getKey());
            }
        }
    }

    @Test
    void translationsAreTranslations() throws Exception {
        Map<String, String> english = load("en_us");
        for (String language : LANGUAGES) {
            if (language.equals("en_us")) continue;
            Map<String, String> other = load(language);
            int same = 0;
            for (String key : english.keySet()) if (english.get(key).equals(other.get(key))) same++;
            // Only the mod's name is the same everywhere.
            assertTrue(same <= 1, language + ": " + same + " strings are still English");
        }
    }

    @Test
    void theModsNameIsNeverTranslated() throws Exception {
        for (String language : LANGUAGES) {
            Map<String, String> lang = load(language);
            assertEquals("Lilliput Unbound", lang.get("itemGroup.gulliver_blocks"), language);
            assertTrue(lang.get("config.gulliver_blocks.title").contains("Lilliput Unbound"), language + ": settings title");
        }
    }

    @Test
    void theTermsStayTheSameWithinALanguage() throws Exception {
        for (String language : LANGUAGES) {
            Map<String, String> lang = load(language);
            // The four chisels share their noun, at the start or the end of the name.
            List<String> names = new ArrayList<>();
            for (String tier : List.of("flint", "iron", "diamond", "netherite")) names.add(lang.get("item.gulliver_blocks." + tier + "_chisel"));
            int prefix = Integer.MAX_VALUE, suffix = Integer.MAX_VALUE;
            for (String name : names) {
                prefix = Math.min(prefix, common(names.get(0), name, false));
                suffix = Math.min(suffix, common(names.get(0), name, true));
            }
            assertTrue(Math.max(prefix, suffix) >= 1, language + ": the chisels share no word: " + names);
        }
    }

    /** Length of the common prefix (or suffix) of two names, ignoring case. */
    private static int common(String a, String b, boolean fromEnd) {
        a = a.toLowerCase(java.util.Locale.ROOT);
        b = b.toLowerCase(java.util.Locale.ROOT);
        int n = 0;
        while (n < a.length() && n < b.length()
                && (fromEnd ? a.charAt(a.length() - 1 - n) == b.charAt(b.length() - 1 - n) : a.charAt(n) == b.charAt(n))) n++;
        return n;
    }

    @Test
    void everySettingHasItsTexts() throws Exception {
        Map<String, String> english = load("en_us");
        for (GBConfig.Option option : GBConfig.OPTIONS) {
            assertTrue(english.containsKey("config.gulliver_blocks." + option.key()), option.key());
            assertTrue(english.containsKey("config.gulliver_blocks." + option.key() + ".tooltip"), option.key() + " tooltip");
            if (!option.toggle()) {
                assertEquals(List.of("%s"), placeholders(english.get("config.gulliver_blocks." + option.key())), option.key() + " shows its value");
            }
        }
        for (String key : List.of("title", "note.restart", "note.server", "reset", "randomTickBudgetMs.off")) {
            assertTrue(english.containsKey("config.gulliver_blocks." + key), key);
        }
    }
}
