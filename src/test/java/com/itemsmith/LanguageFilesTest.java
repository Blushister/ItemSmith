package com.itemsmith;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The language files are data, and data written by scripts breaks silently.
 *
 * <p>A stray character after the closing brace is enough for Minecraft to refuse the whole
 * file, and the symptom is every string in the mod rendering as its own key. That looks like
 * a translation bug and sends you hunting through the keys rather than at the end of the
 * file, so the check belongs here where it costs nothing.</p>
 *
 * <p>The second half is the one that rots by itself: a key added to one language and not the
 * other only shows up for whoever plays in the language that lost.</p>
 */
class LanguageFilesTest {

    private static final Path LANG = Path.of("src/main/resources/assets/itemsmith/lang");

    private static JsonObject read(String file) throws IOException {
        Path path = LANG.resolve(file);
        assertTrue(Files.exists(path), file + " is missing");

        String raw = Files.readString(path);
        // parseString tolerates trailing rubbish; this is the part that actually bit.
        assertTrue(raw.stripTrailing().endsWith("}"),
                file + " has something after its closing brace, which Minecraft will refuse");

        return JsonParser.parseString(raw).getAsJsonObject();
    }

    @Test
    @DisplayName("both language files are well formed and end cleanly")
    void filesParse() throws IOException {
        for (String file : new String[]{"fr_fr.json", "en_us.json"}) {
            JsonObject json = read(file);
            assertFalse(json.isEmpty(), file + " is empty");
        }
    }

    @Test
    @DisplayName("neither language is missing a key the other has")
    void languagesAgree() throws IOException {
        Set<String> french = new HashSet<>(read("fr_fr.json").keySet());
        Set<String> english = new HashSet<>(read("en_us.json").keySet());

        Set<String> onlyFrench = new TreeSet<>(french);
        onlyFrench.removeAll(english);
        Set<String> onlyEnglish = new TreeSet<>(english);
        onlyEnglish.removeAll(french);

        assertTrue(onlyFrench.isEmpty(), "missing from English: " + onlyFrench);
        assertTrue(onlyEnglish.isEmpty(), "missing from French: " + onlyEnglish);
    }

    @Test
    @DisplayName("no translation is left blank")
    void nothingIsBlank() throws IOException {
        for (String file : new String[]{"fr_fr.json", "en_us.json"}) {
            JsonObject json = read(file);
            for (String key : json.keySet()) {
                assertFalse(json.get(key).getAsString().isBlank(), file + " has a blank " + key);
            }
        }
    }

    @Test
    @DisplayName("every key the code asks for is translated in both languages")
    void nothingAskedForIsMissing() throws IOException {
        JsonObject french = read("fr_fr.json");
        JsonObject english = read("en_us.json");

        // Only literals handed to a translation call, so permission nodes and the prefixes
        // that get a suffix appended at runtime are left out of it.
        Pattern asked = Pattern.compile("translat(?:able|e)\\(\"(itemsmith\\.[^\"]+)\"");
        Set<String> missing = new TreeSet<>();

        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                Matcher matcher = asked.matcher(Files.readString(file));
                while (matcher.find()) {
                    String key = matcher.group(1);
                    if (key.endsWith(".")) continue;            // built by concatenation
                    if (!french.has(key)) missing.add("fr_fr " + key);
                    if (!english.has(key)) missing.add("en_us " + key);
                }
            }
        }
        // A key with no translation renders as the key itself, in front of the player.
        assertTrue(missing.isEmpty(), "asked for but never translated: " + missing);
    }
}
