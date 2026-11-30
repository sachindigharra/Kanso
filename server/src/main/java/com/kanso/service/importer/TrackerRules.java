package com.kanso.service.importer;

import com.kanso.domain.Phase;
import com.kanso.domain.TestStatus;
import com.kanso.domain.ValidationStatus;
import com.kanso.service.importer.ImportMapping.Field;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands how release trackers are kept in Excel: progress recorded stage by stage (specification, development,
 * SIT, UAT, non-regression) instead of one status column, people written as free text, a dated daily log inside a
 * single cell, and dates that often have no year. Everything here is a pure function, so it is tested without a database.
 */
final class TrackerRules {

    private static final int CI = Pattern.CASE_INSENSITIVE;

    private TrackerRules() {}

    // ---------- stages ----------

    enum State { UNKNOWN, NOT_APPLICABLE, NOT_STARTED, IN_PROGRESS, DONE, UNREADABLE }

    /** How far one stage of the work has got, read from cells such as "100%", "Done", "NA" or "Not started". */
    record Stage(State state, Integer percent) {
        static final Stage UNKNOWN = new Stage(State.UNKNOWN, null);

        boolean started() {
            return state == State.IN_PROGRESS || state == State.DONE;
        }

        /** True when the cell carried a usable value (a percentage or a status), as opposed to blank, "NA" or free text. */
        boolean known() {
            return state == State.NOT_STARTED || started();
        }

        boolean done() {
            return state == State.DONE;
        }

        boolean unreadable() {
            return state == State.UNREADABLE;
        }

        int percentage() {
            return switch (state) {
                case DONE -> 100;
                case IN_PROGRESS -> percent != null ? percent : 50;
                default -> 0;
            };
        }
    }

    private static final Pattern PLAIN_PERCENT = Pattern.compile("^(\\d{1,3}(?:[.,]\\d+)?)\\s*(%)?$");
    private static final Pattern EMBEDDED_PERCENT = Pattern.compile("(?<![\\d./])(\\d{1,3}(?:[.,]\\d+)?)\\s*%");
    private static final Pattern NOT_APPLICABLE = Pattern.compile("^(?:n/?a|n/?r|not (?:required|applicable)|none|-+|/)$", CI);
    private static final Pattern DONE = Pattern.compile("^(?:done|dona|completed?|finished|ok|yes|passed|validated|approved|signed off|delivered|closed)$", CI);
    private static final Pattern NOT_STARTED = Pattern.compile("^(?:not (?:yet )?(?:started|done)|no|pending|to ?do|tbd|tbc|waiting|to be started)$", CI);
    private static final Pattern IN_PROGRESS = Pattern.compile("^(?:in[ -]?progress|ongoing|started|wip|partial)$", CI);
    private static final Pattern DONE_ANYWHERE = Pattern.compile("\\b(?:done|completed?)\\b", CI);
    private static final Pattern NEGATION = Pattern.compile("\\b(?:not|no|pending|tbd|tbc)\\b|\\bto be\\b", CI);

    static Stage stage(String text) {
        if (text == null || text.isBlank()) {
            return Stage.UNKNOWN;
        }
        String value = text.trim().replaceAll("\\s+", " ");
        if (NOT_APPLICABLE.matcher(value).matches()) {
            return new Stage(State.NOT_APPLICABLE, null);
        }
        Matcher plain = PLAIN_PERCENT.matcher(value);
        if (plain.matches()) {
            return fromPercent(plain.group(1), plain.group(2) != null);
        }
        if (DONE.matcher(value).matches()) {
            return new Stage(State.DONE, 100);
        }
        if (NOT_STARTED.matcher(value).matches()) {
            return new Stage(State.NOT_STARTED, 0);
        }
        if (IN_PROGRESS.matcher(value).matches()) {
            return new Stage(State.IN_PROGRESS, null);
        }
        Matcher embedded = EMBEDDED_PERCENT.matcher(value);
        if (embedded.find()) {
            return fromPercent(embedded.group(1), true);
        }
        if (DONE_ANYWHERE.matcher(value).find() && !NEGATION.matcher(value).find()) {
            return new Stage(State.DONE, 100);
        }
        return new Stage(State.UNREADABLE, null);
    }

    private static Stage fromPercent(String number, boolean hasSign) {
        double value = Double.parseDouble(number.replace(',', '.'));
        if (!hasSign && value > 0 && value <= 1 && number.matches(".*[.,].*")) {
            value *= 100; // 0.85 written without a percent sign is a fraction
        }
        if (value > 100) {
            return new Stage(State.UNREADABLE, null);
        }
        int percent = (int) Math.round(value);
        if (percent >= 100) {
            return new Stage(State.DONE, 100);
        }
        return percent <= 0 ? new Stage(State.NOT_STARTED, 0) : new Stage(State.IN_PROGRESS, percent);
    }

    /** The phase, progress and statuses that follow from the stage columns of one tracker row. */
    record Derived(Phase phase, int progress, ValidationStatus validation, TestStatus testStatus) {}

    /**
     * The furthest stage that has started decides the phase: non-regression or UAT done means ready for deployment (or
     * deployed once the go-live date has passed), UAT or non-regression running is UAT, SIT running or development
     * finished is testing, development running or the specification finished is development, otherwise design.
     * Progress is spread over the phases (design 0-20, development 20-50, testing 50-70, UAT 70-90) using the
     * percentage of the stage the Jira is in.
     */
    static Derived derive(Stage design, Stage designValidation, Stage dev, Stage sit, Stage uat, Stage nrt,
                          LocalDate liveDate, LocalDate today) {
        boolean live = liveDate != null && !liveDate.isAfter(today);
        Phase phase;
        if (nrt.done() || (uat.done() && !nrt.started())) {
            phase = live ? Phase.DEPLOYED : Phase.READY_FOR_DEPLOYMENT;
        } else if (uat.started() || nrt.started()) {
            phase = Phase.UAT;
        } else if (sit.started() || dev.done()) {
            phase = Phase.TESTING;
        } else if (dev.started() || design.done() || designValidation.done()) {
            phase = Phase.DEVELOPMENT;
        } else {
            phase = Phase.DESIGN;
        }
        int progress = switch (phase) {
            case DESIGN -> scale(0, 20, design.percentage());
            case DEVELOPMENT -> scale(20, 50, dev.percentage());
            case TESTING -> scale(50, 70, sit.percentage());
            case UAT -> scale(70, 90, uat.percentage());
            case READY_FOR_DEPLOYMENT -> 95;
            case DEPLOYED, CLOSED -> 100;
        };
        ValidationStatus validation = uat.done() ? ValidationStatus.VALIDATED : uat.started() ? ValidationStatus.IN_PROGRESS : null;
        TestStatus test = sit.done() ? TestStatus.PASSED : sit.started() ? TestStatus.IN_PROGRESS : null;
        return new Derived(phase, progress, validation, test);
    }

    private static int scale(int from, int to, int percent) {
        return from + (int) Math.round((to - from) * percent / 100.0);
    }

    /** Progress to show for a phase that was read from text instead of stage percentages. */
    static int baseProgress(Phase phase) {
        return switch (phase) {
            case DESIGN -> 0;
            case DEVELOPMENT -> 20;
            case TESTING -> 50;
            case UAT -> 70;
            case READY_FOR_DEPLOYMENT -> 95;
            case DEPLOYED, CLOSED -> 100;
        };
    }

    private static final Pattern NEGATION_WORDS = Pattern.compile(
            "\\b(?:not (?:yet )?(?:done|started|completed?|closed|deployed|tested|ready|available|fixed)|not yet|no .* yet|to be|will be"
                    + "|yet to|to start|to do|pending|waiting|once|until|before|after|if|should|needs? to)\\b", CI);
    private static final Pattern SIGNAL_CLOSED = Pattern.compile(
            "\\b(?:closed|resolved|not a bug|no code fix|cancell?ed|rejected|duplicate)\\b", CI);
    private static final Pattern SIGNAL_DEPLOYED = Pattern.compile(
            "\\b(?:deployed (?:in|on|to) prod\\w*|in production|live in prod\\w*|deployment (?:is )?done|go[- ]?live (?:done|completed)|released)\\b", CI);
    private static final Pattern SIGNAL_READY = Pattern.compile(
            "\\bnrt\\b.*\\b(?:done|completed?)\\b|\\bready for (?:deployment|release|prod\\w*)\\b", CI);
    private static final Pattern SIGNAL_UAT = Pattern.compile("\\buat\\b", CI);
    private static final Pattern SIGNAL_TESTING = Pattern.compile(
            "\\b(?:sit|tested|testing|retest\\w*|test (?:in progress|completed?|done)|fix (?:is )?(?:ready|delivered)|deployed in pp\\d?|code is deploy\\w*|available in pp\\d?)\\b", CI);
    private static final Pattern SIGNAL_DEVELOPMENT = Pattern.compile(
            "\\b(?:fix in progress|code (?:committed|changes)|in development|development in progress|dev in progress|analysis in progress|implementation)\\b", CI);

    /**
     * The phase that a free-text status or comment points to ("Fix delivered and closed", "UAT in progress"), or null
     * when it says nothing definite. A fragment that is negated ("JIRA to be closed", "UAT to start") is ignored, and
     * when several fragments point to a phase the furthest one wins.
     */
    static Phase phaseFromText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Phase best = null;
        for (String fragment : text.split("[.;,\\r\\n]+|\\s-\\s")) {
            if (fragment.isBlank() || NEGATION_WORDS.matcher(fragment).find()) {
                continue;
            }
            Phase found = SIGNAL_CLOSED.matcher(fragment).find() ? Phase.CLOSED
                    : SIGNAL_DEPLOYED.matcher(fragment).find() ? Phase.DEPLOYED
                    : SIGNAL_READY.matcher(fragment).find() ? Phase.READY_FOR_DEPLOYMENT
                    : SIGNAL_UAT.matcher(fragment).find() ? Phase.UAT
                    : SIGNAL_TESTING.matcher(fragment).find() ? Phase.TESTING
                    : SIGNAL_DEVELOPMENT.matcher(fragment).find() ? Phase.DEVELOPMENT : null;
            if (found != null && (best == null || found.isAfter(best))) {
                best = found;
            }
        }
        return best;
    }

    // ---------- keys ----------

    private static final Pattern KEY_TOKEN = Pattern.compile("(?<![A-Za-z0-9_])([A-Za-z][A-Za-z0-9_]*-\\d+)(?![A-Za-z0-9_])");
    private static final Pattern PLAIN_KEY = Pattern.compile("^[A-Z0-9][A-Z0-9_.\\-]{0,49}$");

    /**
     * The Jira key in a cell that may carry annotations, e.g. "ABC-1489 (Legal UK)" or a browse URL. Returns null when the
     * cell holds no key, and for the repeated header cell ("JIRA") that trackers print above every table.
     */
    static String key(String cell) {
        if (cell == null) {
            return null;
        }
        String upper = cell.trim().toUpperCase(Locale.ROOT);
        if (upper.isEmpty() || ImportMapping.fieldFor(upper) == Field.KEY) {
            return null;
        }
        if (PLAIN_KEY.matcher(upper).matches()) {
            return upper;
        }
        Matcher token = KEY_TOKEN.matcher(cell);
        return token.find() ? token.group(1).toUpperCase(Locale.ROOT) : null;
    }

    // ---------- people ----------

    /** Names found in an assignee cell, grouped by the role label written next to them ("BA:", "Dev:", "Tester:"). */
    record People(List<String> analysts, List<String> developers, List<String> testers, List<String> unlabelled) {
        boolean isEmpty() {
            return analysts.isEmpty() && developers.isEmpty() && testers.isEmpty() && unlabelled.isEmpty();
        }

        List<String> all() {
            List<String> names = new ArrayList<>(analysts);
            names.addAll(developers);
            names.addAll(testers);
            names.addAll(unlabelled);
            return names;
        }
    }

    private static final Pattern ROLE_LABEL = Pattern.compile(
            "(?<![a-z])(?:(ba|business analyst|analyst)|(dev|developer|development)|(test|tester|testing|qa|uat)|(?:primary|secondary|backup))"
                    + "(?:\\s+(?:primary|secondary|backup|lead))?\\s*[:;\\-\\u2013\\u2014]", CI);
    /** Placeholders and role words that are not a person's name ("NA", "TBD", a label left without a name). */
    private static final Pattern NO_NAME = Pattern.compile(
            "^(?:na|n/a|nr|tbd|tbc|none|nil|x|\\?|ba|dev|developer|tester|test|qa|uat|analyst|lead|primary|secondary|backup)$", CI);

    /**
     * Reads "BA: Ana / Dev: Bo / Tester: Cy", "BA Primary- Ana, Secondary: Dee", "Dev-Bo" and plain lists such as
     * "Bo/Cy". Names written without a label are returned separately; a "Secondary:" label continues the previous role.
     */
    static People people(String text) {
        List<String> analysts = new ArrayList<>();
        List<String> developers = new ArrayList<>();
        List<String> testers = new ArrayList<>();
        List<String> unlabelled = new ArrayList<>();
        if (text != null && !text.isBlank()) {
            Matcher label = ROLE_LABEL.matcher(text);
            List<String> target = unlabelled;
            int start = 0;
            while (label.find()) {
                addNames(target, text.substring(start, label.start()));
                if (label.group(1) != null) {
                    target = analysts;
                } else if (label.group(2) != null) {
                    target = developers;
                } else if (label.group(3) != null) {
                    target = testers;
                }
                start = label.end();
            }
            addNames(target, text.substring(start));
        }
        return new People(analysts, developers, testers, unlabelled);
    }

    private static void addNames(List<String> into, String segment) {
        for (String raw : segment.split("[/,;&+\\r\\n]+|\\band\\b")) {
            String name = raw.replaceAll("\\(.*?\\)|\\[.*?\\]", " ")
                    .replaceAll("^[\\s:\\-\\u2013\\u2014.]+|[\\s:\\-\\u2013\\u2014.]+$", "")
                    .replaceAll("\\s+", " ");
            if (name.isEmpty() || name.length() > 60 || NO_NAME.matcher(name).matches()
                    || into.stream().anyMatch(n -> n.equalsIgnoreCase(name))) {
                continue;
            }
            into.add(name);
        }
    }

    // ---------- the dated comment log ----------

    record LogEntry(LocalDate date, String text) {}

    /** The dated entries of a comment cell (oldest first) and any text that carries no date. */
    record Log(List<LogEntry> entries, String undated) {}

    public static final int MAX_LOG_ENTRIES = 200;
    private static final int MAX_LOG_TEXT = 4000;

    private static final Pattern LOG_LINE = Pattern.compile(
            "^\\s*(\\d{1,2})\\s*[/.\\-]\\s*(\\d{1,2})(?:\\s*[/.\\-]\\s*(\\d{4}|\\d{2}))?\\s*(?::|[-\\u2013\\u2014]|$)\\s*(.*)$");

    /**
     * Splits a cell such as "18/05: NRT completed / 13-05: build pending / - detail" into dated entries. A date opens an
     * entry only when it is followed by ':' or '-' or stands alone on its line, so "3/5 scenarios passed" stays text.
     * Dates without a year get the year of the tracking month (the previous year when that would be far ahead of it).
     */
    static Log log(String text, YearMonth anchor, LocalDate today) {
        List<LogEntry> entries = new ArrayList<>();
        List<String> undated = new ArrayList<>();
        if (text != null && !text.isBlank()) {
            LocalDate date = null;
            List<String> lines = new ArrayList<>();
            for (String line : text.split("\\r?\\n")) {
                Matcher m = LOG_LINE.matcher(line);
                LocalDate found = m.matches() ? logDate(m, anchor, today) : null;
                if (found != null) {
                    flush(entries, undated, date, lines);
                    date = found;
                    lines = new ArrayList<>();
                    lines.add(m.group(4));
                } else {
                    lines.add(line);
                }
            }
            flush(entries, undated, date, lines);
        }
        entries.sort((a, b) -> a.date().compareTo(b.date()));
        return new Log(entries, String.join("\n", undated).trim());
    }

    private static void flush(List<LogEntry> entries, List<String> undated, LocalDate date, List<String> lines) {
        String text = String.join("\n", lines).replaceAll("(?m)^[ \\t]+|[ \\t]+$", "").replaceAll("\\n{3,}", "\n\n").trim();
        if (text.isEmpty()) {
            return;
        }
        if (date == null) {
            undated.add(text);
        } else {
            LogEntry entry = new LogEntry(date, text.length() > MAX_LOG_TEXT ? text.substring(0, MAX_LOG_TEXT - 3) + "..." : text);
            if (!entries.contains(entry)) {
                entries.add(entry);
            }
        }
    }

    private static LocalDate logDate(Matcher m, YearMonth anchor, LocalDate today) {
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        if (m.group(3) != null) {
            int year = Integer.parseInt(m.group(3));
            return safe(year < 100 ? 2000 + year : year, month, day);
        }
        LocalDate date = withYear(anchor, month, day, 2);
        return date != null && date.isAfter(today) ? date.minusYears(1) : date;
    }

    // ---------- dates ----------

    private static final Pattern DATE_TOKEN = Pattern.compile(
            "(?<!\\d)(\\d{4})-(\\d{1,2})-(\\d{1,2})(?!\\d)"
                    + "|(?<!\\d)(\\d{1,2})[/.\\-](\\d{1,2})[/.\\-](\\d{4}|\\d{2})(?!\\d)"
                    + "|(?<!\\d)(\\d{1,2})[ \\-]?([A-Za-z]{3,9})\\.?(?:[\\-'\\u2019](\\d{4}|\\d{2})|[ ,]+(\\d{4}))?(?!\\d)"
                    + "|(?<!\\d)(\\d{1,2})[/\\-](\\d{1,2})(?![\\d/\\-])");

    /**
     * The last date written in a cell: 2026-12-31, 31/12/2026, 12/31/2026, 31-Dec-26, 16-Sep, 27-05 or several dates
     * such as "9/3/2026 23/03/2026" (a revised date follows the original). Ambiguous numbers such as 9/4/2026 follow
     * monthFirst; a part above 12 always decides. Dates without a year take the year of the anchor month. Returns null
     * when the cell holds no date ("NA", "TBC", "Not started").
     */
    static LocalDate looseDate(String text, YearMonth anchor, boolean monthFirst) {
        if (text == null || text.isBlank()) {
            return null;
        }
        LocalDate last = null;
        Matcher m = DATE_TOKEN.matcher(text);
        while (m.find()) {
            LocalDate date;
            if (m.group(1) != null) {
                date = safe(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            } else if (m.group(4) != null) {
                int a = Integer.parseInt(m.group(4));
                int b = Integer.parseInt(m.group(5));
                int year = Integer.parseInt(m.group(6));
                boolean dayFirst = a > 12 || (b <= 12 && !monthFirst);
                date = safe(m.group(6).length() == 2 ? 2000 + year : year, dayFirst ? b : a, dayFirst ? a : b);
            } else if (m.group(7) != null) {
                int month = monthNumber(m.group(8));
                String year = m.group(9) != null ? m.group(9) : m.group(10);
                if (month == 0) {
                    continue;
                }
                int day = Integer.parseInt(m.group(7));
                date = year == null ? withYear(anchor, month, day, 6)
                        : safe(year.length() == 2 ? 2000 + Integer.parseInt(year) : Integer.parseInt(year), month, day);
            } else {
                int a = Integer.parseInt(m.group(11));
                int b = Integer.parseInt(m.group(12));
                boolean dayFirst = a > 12 || (b <= 12 && !monthFirst);
                date = withYear(anchor, dayFirst ? b : a, dayFirst ? a : b, 6);
            }
            if (date != null) {
                last = date;
            }
        }
        return last;
    }

    private static final Pattern NUMERIC_TRIPLE = Pattern.compile("(?<![\\d/])(\\d{1,2})/(\\d{1,2})/(\\d{4}|\\d{2})(?![\\d/])");

    /** True when the cells contain more month-first dates (7/20/2026) than day-first ones (20/07/2026). */
    static boolean monthFirst(Iterable<String> cells) {
        int dayFirst = 0;
        int monthFirst = 0;
        for (String cell : cells) {
            Matcher m = NUMERIC_TRIPLE.matcher(cell);
            while (m.find()) {
                if (Integer.parseInt(m.group(1)) > 12) {
                    dayFirst++;
                } else if (Integer.parseInt(m.group(2)) > 12) {
                    monthFirst++;
                }
            }
        }
        return monthFirst > dayFirst;
    }

    private static LocalDate safe(int year, int month, int day) {
        try {
            return LocalDate.of(year, month, day);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The date in the anchor's year, moved to the previous year when it would fall more than monthsAhead after the anchor month. */
    private static LocalDate withYear(YearMonth anchor, int month, int day, int monthsAhead) {
        LocalDate date = safe(anchor.getYear(), month, day);
        return date != null && date.isAfter(anchor.atEndOfMonth().plusMonths(monthsAhead)) ? date.minusYears(1) : date;
    }

    private static final Pattern MONTH_NAME = Pattern.compile(
            "(?<![a-z])(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
                    + "(?![a-z])(?:[\\s\\-'\\u2019]*(\\d{4}|\\d{2})(?!\\d))?", CI);
    private static final Pattern YEAR = Pattern.compile("(?<!\\d)(20\\d{2})(?!\\d)");
    private static final String MONTH_PREFIXES = "janfebmaraprmayjunjulaugsepoctnovdec";

    /**
     * The month named in a sheet or file name ("March Release 2026", "OCT Release 2- 2026") or a release cell ("Mar-26",
     * "Sept"). The year comes from the text, else fallbackYear. Returns null when no month is named.
     */
    static YearMonth monthFromName(String text, int fallbackYear) {
        if (text == null) {
            return null;
        }
        Matcher m = MONTH_NAME.matcher(text);
        if (!m.find()) {
            return null;
        }
        int month = monthNumber(m.group(1));
        int year;
        if (m.group(2) != null) {
            int value = Integer.parseInt(m.group(2));
            year = m.group(2).length() == 2 ? 2000 + value : value;
        } else {
            Matcher y = YEAR.matcher(text);
            year = y.find() ? Integer.parseInt(y.group(1)) : fallbackYear;
        }
        return YearMonth.of(year, month);
    }

    /** 1-12 for a month name or abbreviation, 0 when the word is not a month. */
    private static int monthNumber(String word) {
        String name = word.toLowerCase(Locale.ROOT);
        if (name.length() < 3 || !MONTH_NAME.matcher(name).matches()) {
            return 0;
        }
        int index = MONTH_PREFIXES.indexOf(name.substring(0, 3));
        return index < 0 || index % 3 != 0 ? 0 : index / 3 + 1;
    }
}
