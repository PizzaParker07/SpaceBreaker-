package com.pizzaparker07.spacebreaker.client.ui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextFitTest {
    private static final Path WIDTHS = Path.of("src/main/resources/assets/spacebreaker/ui/flight_widths.json");
    private static final Path LANG = Path.of("src/generated/resources/assets/spacebreaker/lang");

    /** Every character 10 wide, a space 4: easy arithmetic. */
    private static final TextFit.Widths TEN = s -> (float) s.codePoints().map(c -> c == ' ' ? 4 : 10).sum();

    @Test
    void fitsAsItIs() {
        TextFit.Fit f = TextFit.fit("YAKIT", 60, TEN);
        assertEquals("YAKIT", f.text());
        assertEquals(1F, f.scale());
    }

    @Test
    void shrinksALittle() {
        TextFit.Fit f = TextFit.fit("DESTEKLER", 80, TEN); // 90 wide
        assertEquals("DESTEKLER", f.text());
        assertTrue(f.scale() < 1F && f.scale() >= TextFit.MIN_SCALE);
        assertTrue(TEN.width(f.text()) * f.scale() <= 80.001F);
    }

    @Test
    void shortensWithAnEllipsis() {
        TextFit.Fit f = TextFit.fit("İNİŞ TAKIMI AÇIK", 60, TEN);
        assertTrue(f.shortened());
        assertEquals(TextFit.MIN_SCALE, f.scale());
        assertTrue(TEN.width(f.text()) * f.scale() <= 60.001F);
        assertFalse(f.text().contains(" " + TextFit.ELLIPSIS), "no space before the ellipsis");
    }

    @Test
    void neverWiderThanTheBox() {
        TextFit.Widths w = table();
        String[] samples = {"DÜŞÜK YAKIT", "İNİŞ TAKIMI", "DESTEK", "ACİL DÖNÜŞ", "EMERGENCY RETURN", "Δv 2.054 m/s", "384.400 km"};
        for (String s : samples) {
            for (float box = 4; box <= 140; box += 3) {
                TextFit.Fit f = TextFit.fit(s, box, w);
                assertTrue(w.width(f.text()) * f.scale() <= box + 0.001F, s + " in " + box);
            }
        }
    }

    /** The real labels, in both languages, fit their boxes without being cut short (at most a little smaller). */
    @Test
    void cockpitLabelsFitTheirBoxes() throws IOException {
        TextFit.Widths w = table();
        for (String lang : new String[]{"en_us", "tr_tr"}) {
            Map<String, String> strings = lang(lang);
            for (String key : CockpitLayout.LAMPS) {
                check(strings, key, CockpitLayout.LAMP_LABEL_W, w, lang);
            }
            for (String key : CockpitLayout.TITLES) {
                check(strings, key, CockpitLayout.TITLE_W, w, lang);
            }
            for (String key : CockpitLayout.HUD_LABELS) {
                check(strings, key, CockpitLayout.HUD_LABEL_W, w, lang);
            }
        }
    }

    private static void check(Map<String, String> strings, String key, float box, TextFit.Widths w, String lang) {
        assertTrue(strings.containsKey(key), lang + " has " + key);
        String text = strings.get(key);
        TextFit.Fit f = TextFit.fit(text, box, w);
        assertFalse(f.shortened(), lang + " " + key + " '" + text + "' (" + w.width(text) + " px) is cut short in a box of " + box);
    }

    @Test
    void widthTableCoversTurkishAndSigns() {
        TextFit.Widths w = table();
        for (String s : new String[]{"İ", "ı", "Ş", "ş", "Ğ", "ğ", "Ü", "ü", "Ö", "ö", "Ç", "ç", "Δ", "°", "%", "…", "→"}) {
            assertTrue(w.width(s) > 1, s);
        }
        // digits are one width, so numbers do not jump as they change
        float zero = w.width("0");
        for (char c = '1'; c <= '9'; c++) {
            assertEquals(zero, w.width(String.valueOf(c)), "digit " + c);
        }
    }

    private static TextFit.Widths table() {
        Map<String, String> flat = flat(read(WIDTHS));
        Map<Integer, Float> adv = new HashMap<>();
        flat.forEach((k, v) -> {
            if (k.codePointCount(0, k.length()) == 1) {
                adv.put(k.codePointAt(0), Float.parseFloat(v));
            }
        });
        return TextFit.table(adv, adv.get((int) '?'));
    }

    private static Map<String, String> lang(String lang) throws IOException {
        return flat(read(LANG.resolve(lang + ".json")));
    }

    private static String read(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Every "key": value pair of a JSON text, nesting ignored (enough for the width table and the lang files). */
    static Map<String, String> flat(String json) {
        Map<String, String> out = new HashMap<>();
        int i = 0, n = json.length();
        String pendingKey = null;
        while (i < n) {
            char c = json.charAt(i);
            if (c == '"') {
                StringBuilder sb = new StringBuilder();
                i++;
                while (json.charAt(i) != '"') {
                    char d = json.charAt(i);
                    if (d == '\\') {
                        char e = json.charAt(++i);
                        switch (e) {
                            case 'n' -> sb.append('\n');
                            case 't' -> sb.append('\t');
                            case 'u' -> {
                                sb.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16));
                                i += 4;
                            }
                            default -> sb.append(e);
                        }
                    } else {
                        sb.append(d);
                    }
                    i++;
                }
                i++;
                int j = i;
                while (j < n && Character.isWhitespace(json.charAt(j))) {
                    j++;
                }
                if (j < n && json.charAt(j) == ':') {
                    pendingKey = sb.toString();
                    i = j + 1;
                } else if (pendingKey != null) {
                    out.put(pendingKey, sb.toString());
                    pendingKey = null;
                }
            } else if (pendingKey != null && (Character.isDigit(c) || c == '-')) {
                int j = i;
                while (j < n && "0123456789.-eE+".indexOf(json.charAt(j)) >= 0) {
                    j++;
                }
                out.put(pendingKey, json.substring(i, j));
                pendingKey = null;
                i = j;
            } else {
                if (c == '{' || c == '[') {
                    pendingKey = null;
                }
                i++;
            }
        }
        return out;
    }
}
