package com.voicetask.app.parser;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Transforme une phrase dictée en tâche structurée : titre, date et heure.
 */
public final class TaskParser {

    private TaskParser() {
    }

    /** Tâche issue de l'interprétation d'une phrase. */
    public static final class ParsedTask {
        public String title = "";
        public String rawText = "";
        public long dueAt;
        public boolean hasDate;
        public boolean hasTime;
        public String dateLabel = "";
        public String timeLabel = "";
    }

    /** Formules d'introduction à retirer du titre. */
    private static final Pattern LEADING = Pattern.compile(
            "^\\s*(?:(?:(?:rappelle|rappelez|rappeler)\\s*[-‑]?\\s*(?:moi|toi|nous|vous)?"
                    + "|pense[rz]?|penser|n['’]oublie\\s+pas|il\\s+faut|je\\s+dois|je\\s+voudrais"
                    + "|j['’]aimerais|ajoute[rz]?|ajouter|cr[ée]e[rz]?|cr[ée]er|note[rz]?|noter"
                    + "|programme[rz]?|programmer|planifie[rz]?|planifier|mets|mettre"
                    + "|nouvelle\\s+t[âa]che|t[âa]che|rappelle)"
                    + "\\b[\\s:,;]*(?:de\\s+|d['’]|à\\s+|a\\s+|une?\\s+|la\\s+|le\\s+|les\\s+|des\\s+|du\\s+)?)+",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern LEADING_CONNECTORS = Pattern.compile(
            "^\\s*(?:de|d['’]|à|a|pour|vers|le|la|les|un|une|du|des)\\s+",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[\\s,;:.!?…]+$");
    private static final Pattern TRAILING_PREPOSITION = Pattern.compile(
            "\\s+(?:à|a|le|la|les|de|du|des|pour|vers|et)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACES = Pattern.compile("\\s{2,}");

    /**
     * Analyse une phrase dictée.
     *
     * @param input texte reconnu par le moteur vocal
     * @return titre nettoyé et informations de date/heure
     */
    public static ParsedTask parse(String input) {
        ParsedTask result = new ParsedTask();
        if (input == null) {
            return result;
        }

        String text = SPACES.matcher(input.trim()).replaceAll(" ");
        result.rawText = text;
        if (text.isEmpty()) {
            return result;
        }

        DateParser.Result dates = DateParser.parse(text);
        result.dueAt = dates.dueAt;
        result.hasDate = dates.hasDate;
        result.hasTime = dates.hasTime;
        result.dateLabel = dates.dateLabel;
        result.timeLabel = dates.timeLabel;

        String title = dates.remaining;
        title = LEADING.matcher(title).replaceAll(" ");
        for (int i = 0; i < 2; i++) {
            title = LEADING_CONNECTORS.matcher(title).replaceAll("");
        }
        title = SPACES.matcher(title).replaceAll(" ").trim();
        title = TRAILING_PUNCTUATION.matcher(title).replaceAll("");
        title = TRAILING_PREPOSITION.matcher(title).replaceAll("");
        title = title.trim();

        if (title.isEmpty()) {
            title = SPACES.matcher(text).replaceAll(" ").trim();
        }

        result.title = capitalize(title);
        return result;
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String first = value.substring(0, 1).toUpperCase(Locale.FRENCH);
        return first + value.substring(1);
    }
}
