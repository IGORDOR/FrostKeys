package dev.frostkeys.ime;

import android.content.res.Resources;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class WordSuggestions {
    private static final Locale RUSSIAN = Locale.forLanguageTag("ru");
    static final String PERSONAL_WORDS = "personal_words";
    static final int MAX_LENGTH = 47;
    private final Map<Character, List<Word>> personal = new HashMap<>();

    static boolean validEntry(String word) {
        return word.length() <= MAX_LENGTH && word.matches("[a-zA-Zа-яА-ЯёЁ]+('[a-zA-Zа-яА-ЯёЁ]+)*");
    }

    void setPersonalWords(java.util.Set<String> entries) {
        personal.clear();
        java.util.TreeSet<String> sorted = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        sorted.addAll(entries);
        for (String entry : sorted) {
            if (!validEntry(entry)) continue;
            String lookup = entry.toLowerCase(Locale.ROOT).replace('ё', 'е');
            personal.computeIfAbsent(lookup.charAt(0), key -> new ArrayList<>())
                    .add(new Word(entry, lookup, false));
        }
    }

    private static final int LIMIT = 8;
    private static final int VISIBLE_SUGGESTIONS = 3;

    private final Map<Character, List<Word>> russian;
    private final Map<Character, List<Word>> english;

    WordSuggestions(Resources resources) {
        Set<String> countries = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                resources.openRawResource(R.raw.country_names), StandardCharsets.UTF_8))) {
            for (String name = reader.readLine(); name != null; name = reader.readLine()) {
                countries.add(name);
            }
        } catch (IOException ignored) {
            // Keep ordinary word completion available.
        }
        russian = load(resources, R.raw.words_ru, true, countries);
        english = load(resources, R.raw.words_en, false, countries);
    }

    private static Map<Character, List<Word>> load(Resources resources, int resourceId,
            boolean useRussian, Set<String> countries) {
        Map<Character, List<Word>> words = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                resources.openRawResource(resourceId), StandardCharsets.UTF_8))) {
            for (String word = reader.readLine(); word != null; word = reader.readLine()) {
                if (word.isEmpty()) continue;
                String lookup = useRussian ? word.replace('ё', 'е') : word;
                words.computeIfAbsent(lookup.charAt(0), initial -> new ArrayList<>())
                        .add(new Word(word, lookup, countries.contains(word)));
            }
        } catch (IOException ignored) {
            // The input method can still type if the dictionary is unavailable.
        }
        return words;
    }

    List<String> find(String prefix, boolean useRussian, boolean capsLock) {
        Locale locale = useRussian ? RUSSIAN : Locale.ENGLISH;
        if (prefix.isEmpty()) {
            List<String> starters = useRussian
                    ? Arrays.asList("Привет", "Как", "Спасибо", "Да", "Нет", "Хорошо", "Пожалуйста", "Здравствуйте")
                    : Arrays.asList("I", "The", "Hello", "Thanks", "How", "Yes", "No", "Please");
            if (!capsLock) return starters;
            List<String> capitals = new ArrayList<>(starters.size());
            for (String word : starters) capitals.add(word.toUpperCase(locale));
            return capitals;
        }

        String lower = prefix.toLowerCase(locale).replace('’', '\'');
        String query = useRussian ? lower.replace('ё', 'е') : lower;
        List<Word> words = (useRussian ? russian : english).get(query.charAt(0));
        if (words == null) words = Collections.emptyList();

        List<String> matches = new ArrayList<>(LIMIT);
        boolean keepYo = lower.indexOf('ё') >= 0;
        for (Word word : words) {
            if (word.country && word.lookup.length() - query.length() > 2) continue;
            if (word.lookup.equals(query)) {
                if (word.text.equals(lower) && !matches.contains(lower)) {
                    matches.add(0, lower);
                    if (matches.size() > LIMIT) matches.remove(LIMIT);
                } else if (!keepYo && matches.size() < LIMIT && !matches.contains(word.text)) {
                    matches.add(word.text);
                }
            } else if (matches.size() < LIMIT && word.lookup.startsWith(query)) {
                String suggestion = keepYo ? lower + word.text.substring(lower.length()) : word.text;
                if (!matches.contains(suggestion)) matches.add(suggestion);
            }
        }

        if (query.length() >= 3 && matches.size() < VISIBLE_SUGGESTIONS) {
            for (Word word : words) {
                if (!word.country && oneEditAway(query, word.lookup) && !matches.contains(word.text)) {
                    matches.add(word.text);
                    if (matches.size() == VISIBLE_SUGGESTIONS) break;
                }
            }
        }

        int priority = 0;
        for (Word entry : personal.getOrDefault(query.charAt(0), Collections.emptyList())) {
            if (!entry.lookup.startsWith(query)) continue;
            if (keepYo && !entry.text.regionMatches(true, 0, lower, 0, lower.length())) continue;
            matches.removeIf(entry.text::equalsIgnoreCase);
            matches.add(priority++, entry.text);
            if (matches.size() > LIMIT) matches.remove(LIMIT);
            if (priority == LIMIT) break;
        }

        boolean uppercase = capsLock || prefix.length() > 1 && prefix.equals(prefix.toUpperCase(locale));
        boolean capitalize = Character.isUpperCase(prefix.charAt(0));
        for (int i = 0; i < matches.size(); i++) {
            String word = matches.get(i);
            if (uppercase) {
                matches.set(i, word.toUpperCase(locale));
            } else if (capitalize) {
                matches.set(i, word.substring(0, 1).toUpperCase(locale) + word.substring(1));
            }
        }
        return matches;
    }

    private static boolean oneEditAway(String first, String second) {
        if (Math.abs(first.length() - second.length()) > 1) return false;
        int shared = Math.min(first.length(), second.length());
        int index = 0;
        while (index < shared && first.charAt(index) == second.charAt(index)) index++;
        if (first.length() != second.length()) {
            String shorter = first.length() < second.length() ? first : second;
            String longer = first.length() < second.length() ? second : first;
            return shorter.regionMatches(index, longer, index + 1, shared - index);
        }
        if (index == shared) return false;
        if (first.regionMatches(index + 1, second, index + 1, shared - index - 1)) return true;
        return index + 1 < shared && first.charAt(index) == second.charAt(index + 1)
                && first.charAt(index + 1) == second.charAt(index)
                && first.regionMatches(index + 2, second, index + 2, shared - index - 2);
    }

    static boolean isWordCharacter(char character) {
        return Character.isLetter(character) || character == '\'' || character == '’';
    }

    private static final class Word {
        final String text;
        final String lookup;

        final boolean country;

        Word(String text, String lookup, boolean country) {
            this.country = country;
            this.text = text;
            this.lookup = lookup;
        }
    }
}
