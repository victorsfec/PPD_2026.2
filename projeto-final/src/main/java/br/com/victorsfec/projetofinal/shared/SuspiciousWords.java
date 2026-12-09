package br.com.victorsfec.projetofinal.shared;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Usa os mesmos limites de palavra e a mesma normalização Unicode do Projeto 3. */
public final class SuspiciousWords {
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}_]+");
    public static final int MAX_WORDS = 100;
    private static final int MAX_WORD_LENGTH = 64;

    private SuspiciousWords() { }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    public static List<String> parse(String input) {
        Set<String> words = new LinkedHashSet<>();
        for (String part : input.split("[,;\\r\\n]+")) {
            String word = normalize(part.strip());
            if (word.isEmpty()) continue;
            if (word.length() > MAX_WORD_LENGTH || !WORD.matcher(word).matches()) {
                throw new IllegalArgumentException("Informe palavras isoladas de até " + MAX_WORD_LENGTH + " caracteres.");
            }
            words.add(word);
        }
        if (words.size() > MAX_WORDS) throw new IllegalArgumentException("Informe até " + MAX_WORDS + " palavras.");
        return List.copyOf(words);
    }

    public static List<String> find(String text, Set<String> configured) {
        Set<String> matches = new LinkedHashSet<>();
        var matcher = WORD.matcher(normalize(text));
        while (matcher.find()) {
            String word = matcher.group();
            if (configured.contains(word)) matches.add(word);
        }
        return List.copyOf(matches);
    }
}
