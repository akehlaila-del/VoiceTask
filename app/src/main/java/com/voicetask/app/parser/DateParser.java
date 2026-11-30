package com.voicetask.app.parser;

import com.voicetask.app.util.TaskFormatter;

import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrait une date et une heure d'une phrase en français.
 *
 * <p>Exemples reconnus : « demain », « après-demain », « aujourd'hui »,
 * « lundi prochain », « le 12 mars », « 05/04 », « dans 3 jours », « dans 2 heures »,
 * « à 10 heures », « à 10h30 », « à 14:15 », « ce soir », « à midi ».</p>
 */
public final class DateParser {

    private DateParser() {
    }

    /** Résultat de l'analyse : date trouvée et texte restant. */
    public static final class Result {
        public long dueAt;
        public boolean hasDate;
        public boolean hasTime;
        public String remaining = "";
        public String dateLabel = "";
        public String timeLabel = "";
    }

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    private static final Pattern DURATION = Pattern.compile(
            "\\b(?:dans|sous|pendant)\\s+(\\d{1,2}|un|une|deux|trois|quatre|cinq|six|sept|huit|neuf|dix)\\s*"
                    + "(jours?|semaines?|heures?|minutes?|mois)\\b", FLAGS);

    private static final Pattern NEXT_WEEK = Pattern.compile("\\bla\\s+semaine\\s+prochaine\\b", FLAGS);
    private static final Pattern NEXT_MONTH = Pattern.compile("\\ble\\s+mois\\s+prochain\\b", FLAGS);
    private static final Pattern AFTER_TOMORROW = Pattern.compile("\\bapr[eè]s\\s*[- ]?\\s*demain\\b", FLAGS);
    private static final Pattern TOMORROW = Pattern.compile("\\bdemain\\b", FLAGS);
    private static final Pattern TODAY = Pattern.compile("\\baujourd['’]?hui\\b", FLAGS);

    private static final Pattern DAY_PART = Pattern.compile(
            "\\b(ce\\s+matin|cet\\s+apr[eè]s\\s*[- ]?\\s*midi|ce\\s+midi|cet?\\s+soir[ée]?|cette\\s+nuit)\\b", FLAGS);

    private static final Pattern DAY_WORD = Pattern.compile(
            "\\b(le\\s+)?(matin|apr[eè]s\\s*[- ]?\\s*midi|midi|soir[ée]?|nuit)\\b", FLAGS);

    private static final Pattern WEEKDAY = Pattern.compile(
            "\\b(lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche)\\b(?:\\s+prochain)?", FLAGS);

    private static final Pattern DAY_MONTH = Pattern.compile(
            "\\b(?:le\\s+)?(\\d{1,2})(?:er)?\\s+(janvier|f[ée]vrier|mars|avril|mai|juin|juillet|ao[uû]t|"
                    + "septembre|octobre|novembre|d[ée]cembre)\\b(?:\\s+(\\d{4}))?", FLAGS);

    private static final Pattern NUMERIC_DATE = Pattern.compile(
            "\\b(\\d{1,2})[/.\\-](\\d{1,2})(?:[/.\\-](\\d{2,4}))?\\b", FLAGS);

    private static final Pattern TIME = Pattern.compile(
            "(?:(?:(?<![\\p{L}])[àa]\\s+|\\bvers\\s+|\\bpour\\s+))?\\b(\\d{1,2})\\s*(?:h(?:eures?)?|:)\\s*(\\d{2})?\\b", FLAGS);

    private static final Pattern MIDDAY = Pattern.compile("\\bmidi\\b", FLAGS);
    private static final Pattern MIDNIGHT = Pattern.compile("\\bminuit\\b", FLAGS);

    public static Result parse(String input) {
        Result result = new Result();
        if (input == null) {
            return result;
        }

        String working = input.trim();
        int dayOffset = -1;
        Integer fixedDay = null;
        Integer fixedMonth = null;
        Integer fixedYear = null;
        Integer hour = null;
        int minute = 0;
        boolean hasDate = false;
        boolean hasTime = false;
        long durationAt = 0L;

        // 1. Durées relatives : « dans 2 heures », « dans 3 jours », « dans une semaine ».
        Matcher duration = DURATION.matcher(working);
        if (duration.find()) {
            int amount = toNumber(duration.group(1));
            String unit = stripAccents(duration.group(2).toLowerCase(Locale.FRENCH));
            if (amount > 0) {
                if (unit.startsWith("jour")) {
                    dayOffset = amount;
                    hasDate = true;
                } else if (unit.startsWith("semaine")) {
                    dayOffset = amount * 7;
                    hasDate = true;
                } else if (unit.startsWith("mois")) {
                    dayOffset = amount * 30;
                    hasDate = true;
                } else if (unit.startsWith("heure")) {
                    durationAt = System.currentTimeMillis() + amount * 60L * 60L * 1000L;
                    hasDate = true;
                    hasTime = true;
                } else if (unit.startsWith("minute")) {
                    durationAt = System.currentTimeMillis() + amount * 60L * 1000L;
                    hasDate = true;
                    hasTime = true;
                }
                working = working.replace(duration.group(), " ");
            }
        }

        // 2. Semaine / mois prochain.
        Matcher nextWeek = NEXT_WEEK.matcher(working);
        if (nextWeek.find()) {
            if (dayOffset < 0) {
                dayOffset = 7;
                hasDate = true;
            }
            working = working.replace(nextWeek.group(), " ");
        }

        Matcher nextMonth = NEXT_MONTH.matcher(working);
        if (nextMonth.find()) {
            if (dayOffset < 0) {
                dayOffset = 30;
                hasDate = true;
            }
            working = working.replace(nextMonth.group(), " ");
        }

        // 3. Moments de la journée : « ce matin », « cet après-midi », « ce soir ».
        Matcher part = DAY_PART.matcher(working);
        if (part.find()) {
            String value = stripAccents(part.group().toLowerCase(Locale.FRENCH));
            if (value.contains("matin")) {
                hour = 8;
                hasTime = true;
            } else if (value.contains("apres")) {
                hour = 14;
                hasTime = true;
            } else if (value.contains("midi")) {
                hour = 12;
                hasTime = true;
            } else if (value.contains("soir")) {
                hour = 19;
                hasTime = true;
            } else if (value.contains("nuit")) {
                hour = 22;
                hasTime = true;
            }
            if (dayOffset < 0 && fixedDay == null) {
                dayOffset = 0;
                hasDate = true;
            }
            working = working.replace(part.group(), " ");
        }

        // 4. Jours relatifs.
        if (dayOffset < 0 && fixedDay == null) {
            Matcher afterTomorrow = AFTER_TOMORROW.matcher(working);
            Matcher tomorrow = TOMORROW.matcher(working);
            Matcher today = TODAY.matcher(working);
            if (afterTomorrow.find()) {
                dayOffset = 2;
                hasDate = true;
                working = working.replace(afterTomorrow.group(), " ");
            } else if (tomorrow.find()) {
                dayOffset = 1;
                hasDate = true;
                working = working.replace(tomorrow.group(), " ");
            } else if (today.find()) {
                dayOffset = 0;
                hasDate = true;
                working = working.replace(today.group(), " ");
            }
        }

        // 5. Jours de la semaine : « lundi », « mercredi prochain ».
        Matcher weekday = WEEKDAY.matcher(working);
        if (weekday.find() && dayOffset < 0 && fixedDay == null) {
            int target = weekdayOf(weekday.group(1));
            if (target > 0) {
                Calendar now = Calendar.getInstance();
                int delta = (target - now.get(Calendar.DAY_OF_WEEK) + 7) % 7;
                if (delta == 0) {
                    delta = 7;
                }
                dayOffset = delta;
                hasDate = true;
                working = working.replace(weekday.group(), " ");
            }
        }

        // 6. Dates explicites : « le 12 mars 2026 », « 05/04 ».
        Matcher dayMonth = DAY_MONTH.matcher(working);
        if (dayMonth.find() && dayOffset < 0) {
            fixedDay = Integer.parseInt(dayMonth.group(1));
            fixedMonth = monthOf(dayMonth.group(2));
            if (dayMonth.group(3) != null) {
                fixedYear = Integer.parseInt(dayMonth.group(3));
            }
            if (fixedMonth != null) {
                hasDate = true;
            }
            working = working.replace(dayMonth.group(), " ");
        }

        Matcher numericDate = NUMERIC_DATE.matcher(working);
        if (numericDate.find() && dayOffset < 0 && fixedDay == null) {
            int day = Integer.parseInt(numericDate.group(1));
            int month = Integer.parseInt(numericDate.group(2));
            if (day >= 1 && day <= 31 && month >= 1 && month <= 12) {
                fixedDay = day;
                fixedMonth = month - 1;
                if (numericDate.group(3) != null) {
                    int year = Integer.parseInt(numericDate.group(3));
                    fixedYear = year < 100 ? 2000 + year : year;
                }
                hasDate = true;
            }
            working = working.replace(numericDate.group(), " ");
        }

        // 7. Heure explicite : « à 10 heures », « 10h30 », « 14:15 ».
        Matcher time = TIME.matcher(working);
        if (time.find()) {
            int parsedHour = Integer.parseInt(time.group(1));
            int parsedMinute = time.group(2) == null ? 0 : Integer.parseInt(time.group(2));
            if (parsedHour >= 0 && parsedHour <= 23 && parsedMinute >= 0 && parsedMinute <= 59) {
                hour = parsedHour;
                minute = parsedMinute;
                hasTime = true;
                working = working.replace(time.group(), " ");
            }
        }

        // 8. Midi / minuit.
        if (!hasTime) {
            Matcher midday = MIDDAY.matcher(working);
            if (midday.find()) {
                hour = 12;
                minute = 0;
                hasTime = true;
                working = working.replace(midday.group(), " ");
            }
        }
        if (!hasTime) {
            Matcher midnight = MIDNIGHT.matcher(working);
            if (midnight.find()) {
                hour = 0;
                minute = 0;
                hasTime = true;
                working = working.replace(midnight.group(), " ");
            }
        }

        // 9. « demain soir », « lundi matin » : le moment de la journée précise l'heure.
        if (!hasTime) {
            Matcher dayWord = DAY_WORD.matcher(working);
            if (dayWord.find()) {
                String value = stripAccents(dayWord.group().toLowerCase(Locale.FRENCH));
                if (value.contains("matin")) {
                    hour = 8;
                    hasTime = true;
                } else if (value.contains("apres")) {
                    hour = 14;
                    hasTime = true;
                } else if (value.contains("midi")) {
                    hour = 12;
                    hasTime = true;
                } else if (value.contains("soir")) {
                    hour = 19;
                    hasTime = true;
                } else if (value.contains("nuit")) {
                    hour = 22;
                    hasTime = true;
                }
                working = working.replace(dayWord.group(), " ");
            }
        }

        // Construction de la date finale.
        Calendar due = Calendar.getInstance();
        due.set(Calendar.SECOND, 0);
        due.set(Calendar.MILLISECOND, 0);

        if (fixedDay != null && fixedMonth != null) {
            Calendar fixed = Calendar.getInstance();
            fixed.clear();
            int year = fixedYear != null ? fixedYear : Calendar.getInstance().get(Calendar.YEAR);
            fixed.set(year, fixedMonth, fixedDay, 9, 0, 0);
            if (fixedYear == null && fixed.getTimeInMillis() < TaskFormatter.startOfDay(System.currentTimeMillis())) {
                fixed.add(Calendar.YEAR, 1);
            }
            due = fixed;
            hasDate = true;
        }

        if (dayOffset >= 0) {
            due.add(Calendar.DAY_OF_YEAR, dayOffset);
            hasDate = true;
        }

        if (hasTime && hour != null) {
            due.set(Calendar.HOUR_OF_DAY, hour);
            due.set(Calendar.MINUTE, minute);
        } else if (hasDate) {
            due.set(Calendar.HOUR_OF_DAY, 9);
            due.set(Calendar.MINUTE, 0);
        }

        if (hasTime && !hasDate) {
            // Heure seule déjà passée aujourd'hui : on vise le lendemain.
            if (due.getTimeInMillis() <= System.currentTimeMillis()) {
                due.add(Calendar.DAY_OF_YEAR, 1);
            }
        }

        if (durationAt > 0) {
            due.setTimeInMillis(durationAt);
            hasDate = true;
            hasTime = true;
        }

        result.hasDate = hasDate;
        result.hasTime = hasTime;
        result.dueAt = (hasDate || hasTime) ? due.getTimeInMillis() : 0L;
        result.dateLabel = result.dueAt > 0 ? TaskFormatter.dateLabel(result.dueAt) : "";
        result.timeLabel = result.dueAt > 0 ? TaskFormatter.timeLabel(result.dueAt) : "";
        result.remaining = working.replaceAll("\\s{2,}", " ").trim();
        return result;
    }

    /** La phrase contient-elle au moins une indication de date ou d'heure ? */
    public static boolean containsDateOrTime(String input) {
        return parse(input).dueAt > 0;
    }

    private static int weekdayOf(String name) {
        String value = stripAccents(name.toLowerCase(Locale.FRENCH));
        switch (value) {
            case "lundi":
                return Calendar.MONDAY;
            case "mardi":
                return Calendar.TUESDAY;
            case "mercredi":
                return Calendar.WEDNESDAY;
            case "jeudi":
                return Calendar.THURSDAY;
            case "vendredi":
                return Calendar.FRIDAY;
            case "samedi":
                return Calendar.SATURDAY;
            case "dimanche":
                return Calendar.SUNDAY;
            default:
                return -1;
        }
    }

    private static Integer monthOf(String name) {
        String value = stripAccents(name.toLowerCase(Locale.FRENCH));
        switch (value) {
            case "janvier":
                return Calendar.JANUARY;
            case "fevrier":
                return Calendar.FEBRUARY;
            case "mars":
                return Calendar.MARCH;
            case "avril":
                return Calendar.APRIL;
            case "mai":
                return Calendar.MAY;
            case "juin":
                return Calendar.JUNE;
            case "juillet":
                return Calendar.JULY;
            case "aout":
                return Calendar.AUGUST;
            case "septembre":
                return Calendar.SEPTEMBER;
            case "octobre":
                return Calendar.OCTOBER;
            case "novembre":
                return Calendar.NOVEMBER;
            case "decembre":
                return Calendar.DECEMBER;
            default:
                return null;
        }
    }

    private static int toNumber(String value) {
        String word = stripAccents(value.toLowerCase(Locale.FRENCH));
        try {
            return Integer.parseInt(word);
        } catch (NumberFormatException ignored) {
            // continue avec les nombres en lettres
        }
        switch (word) {
            case "un":
            case "une":
                return 1;
            case "deux":
                return 2;
            case "trois":
                return 3;
            case "quatre":
                return 4;
            case "cinq":
                return 5;
            case "six":
                return 6;
            case "sept":
                return 7;
            case "huit":
                return 8;
            case "neuf":
                return 9;
            case "dix":
                return 10;
            default:
                return -1;
        }
    }

    private static String stripAccents(String value) {
        return value.replace('à', 'a').replace('â', 'a').replace('ä', 'a')
                .replace('é', 'e').replace('è', 'e').replace('ê', 'e').replace('ë', 'e')
                .replace('î', 'i').replace('ï', 'i')
                .replace('ô', 'o').replace('ö', 'o')
                .replace('ù', 'u').replace('û', 'u').replace('ü', 'u')
                .replace('ç', 'c');
    }
}
