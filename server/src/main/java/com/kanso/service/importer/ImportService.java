package com.kanso.service.importer;

import com.kanso.domain.*;
import com.kanso.dto.ImportDtos.ImportReport;
import com.kanso.dto.ImportDtos.RowResult;
import com.kanso.repository.JiraRepository;
import com.kanso.repository.ProjectRepository;
import com.kanso.repository.UserRepository;
import com.kanso.repository.WorklogRepository;
import com.kanso.security.CurrentUser;
import com.kanso.service.AuditService;
import com.kanso.service.JiraService;
import com.kanso.service.importer.ImportMapping.Field;
import com.kanso.service.importer.TrackerRules.Derived;
import com.kanso.service.importer.TrackerRules.Log;
import com.kanso.service.importer.TrackerRules.LogEntry;
import com.kanso.service.importer.TrackerRules.People;
import com.kanso.service.importer.TrackerRules.Stage;
import com.kanso.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Validates and imports Jira tracking data from Excel or CSV. Rows are matched to existing Jira by their key:
 * unknown keys are created, known keys are updated with the non-empty cells (empty cells never clear data).
 * Rows with errors are skipped and reported; a dry run reports what would happen without saving anything.
 *
 * <p>Besides flat exports (one status column), it reads release trackers: every visible sheet of a workbook, repeated
 * header rows and section titles between tables, a second table with its own header, progress recorded per stage
 * (phase and progress are then worked out, see {@link TrackerRules}), free-text assignees and a dated comment log that
 * becomes the Jira timeline.
 */
@Service
@RequiredArgsConstructor
public class ImportService {

    public static final int MAX_ROWS = 5000;
    public static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final int HEADER_SEARCH_ROWS = 15;
    /** A later row only counts as a header when it names a key column and at least one more known column. */
    private static final int REPEATED_HEADER_MIN_COLUMNS = 2;
    private static final int MAX_TITLE = 255;
    private static final int MAX_TEXT = 4000;
    private static final int MAX_NOTE_VALUE = 300;

    private final JiraRepository jiras;
    private final ProjectRepository projects;
    private final UserRepository users;
    private final WorklogRepository worklogs;
    private final AuditService audit;
    private final JiraService jiraService;
    private final CurrentUser currentUser;

    @Transactional
    public ImportReport importJira(MultipartFile file, Long defaultProjectId, String defaultMonth, boolean dryRun) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Choose a file to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "The file is larger than 10 MB");
        }
        String fileName = cleanName(file.getOriginalFilename());
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("The file could not be read");
        }

        List<TabularReader.Sheet> sheets = TabularReader.read(fileName, bytes);
        Context ctx = context(defaultProjectId, defaultMonth);
        Scan scan = scan(sheets, ctx);
        if (!scan.headerFound) {
            return fileError(fileName, dryRun, "No header row found. One of the first rows must contain a Jira ID (or Key) column.");
        }
        if (scan.items.isEmpty()) {
            return fileError(fileName, dryRun, "The file has no data rows below the header row.");
        }
        if (scan.items.size() > MAX_ROWS) {
            return fileError(fileName, dryRun, "The file has " + scan.items.size() + " rows; the limit is " + MAX_ROWS + " per upload.");
        }

        User actor = currentUser.get();
        LocalDate today = LocalDate.now();
        boolean showSheet = sheets.size() > 1;
        Map<String, String> firstRowOfKey = new HashMap<>();
        List<RowResult> results = new ArrayList<>();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        int failed = 0;
        int warnings = 0;
        int entries = 0;

        for (Item item : scan.items) {
            TabularReader.Row row = item.row();
            String sheetName = showSheet ? item.sheet().name() : null;
            Parsed p = parse(item, ctx, today);
            if (p.key != null) {
                String first = firstRowOfKey.putIfAbsent(p.key, (showSheet ? item.sheet().name() + " " : "") + "row " + row.number());
                if (first != null) {
                    p.errors.add("Duplicate Jira ID (already used on " + first + ")");
                }
            }
            warnings += p.warnings.size();
            if (!p.errors.isEmpty()) {
                failed++;
                results.add(new RowResult(sheetName, row.number(), p.key, "ERROR", 0, p.errors, p.warnings, List.of()));
            } else if (p.existing == null) {
                created++;
                entries += p.log.size();
                Jira j = create(p, actor, fileName, ctx, dryRun);
                if (!dryRun) {
                    ctx.existing.put(p.key, j);
                }
                results.add(new RowResult(sheetName, row.number(), p.key, "CREATE", 0, List.of(), p.warnings, info(p, p.log.size())));
            } else {
                Applied applied = update(p, actor, dryRun);
                entries += applied.entries();
                if (applied.changes() == 0) {
                    unchanged++;
                    results.add(new RowResult(sheetName, row.number(), p.key, "UNCHANGED", 0, List.of(), p.warnings, List.of()));
                } else {
                    updated++;
                    results.add(new RowResult(sheetName, row.number(), p.key, "UPDATE", applied.changes(), List.of(), p.warnings, info(p, applied.entries())));
                }
            }
        }
        if (!ctx.unmatched.isEmpty()) {
            String names = ctx.unmatched.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .limit(40).map(e -> e.getKey() + " (" + e.getValue() + ")").collect(Collectors.joining(", "));
            scan.notes.add("People not matched to a user were left unassigned and kept in the Jira notes: " + names
                    + ". Add them under Users & projects (same first name and role) and import again to assign them.");
        }
        if (!dryRun) {
            audit.record(null, actor, "JIRA_IMPORT", "file", null,
                    fileName + ": " + created + " created, " + updated + " updated, " + failed + " failed, "
                            + entries + " timeline entries");
        }
        return new ImportReport(fileName, dryRun, scan.items.size(), created, updated, unchanged, failed, warnings,
                scan.ignoredRows, new ArrayList<>(scan.ignoredColumns), List.of(), scan.notes, results);
    }

    /** A CSV with every importable column and two example rows. */
    public byte[] template() {
        List<String> header = List.of("Jira ID", "Title", "Type", "Priority", "Status", "Project", "Month", "Sprint",
                "Release", "Client", "Business Info", "Estimation (h)", "Complexity", "Story Points", "Due Date",
                "Created Date", "Completed Date", "Progress %", "Business Analyst", "Developer", "Tester",
                "Business Validation", "Testing Status", "FSD Link", "Description");
        List<List<String>> samples = List.of(
                List.of("SC-1545", "Customer address validation", "Feature", "High", "Development", "Order Platform",
                        "2026-11", "Sprint 24", "R2026.4", "Acme Retail", "Validate delivery addresses before dispatch",
                        "16", "Medium", "5", "2026-12-15", "2026-11-02", "", "40", "Bruno Analyst", "Dev Kumar",
                        "Tara Tester", "Not started", "Not started", "", "Check postcode and country rules"),
                List.of("SC-1546", "Invoice PDF export", "Enhancement", "Medium", "Testing", "Order Platform",
                        "2026-11", "Sprint 24", "", "Acme Retail", "", "8", "Low", "3", "2026-11-30", "2026-11-05",
                        "", "80", "Beatrice Analyst", "Diana Coder", "Tara Tester", "In progress", "In progress", "", ""));
        StringBuilder csv = new StringBuilder("\uFEFF").append(csvLine(header));
        samples.forEach(row -> csv.append(csvLine(row)));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    // ---------- finding the tables in the file ----------

    /** The columns of one table. labels keep the header text so free-text columns can be quoted in the notes. */
    private record Header(int index, Map<Integer, Field> columns, Map<Integer, String> labels, List<String> ignored,
                          boolean defects) {

        int keyColumn() {
            return columns.entrySet().stream().filter(e -> e.getValue() == Field.KEY).map(Map.Entry::getKey).findFirst().orElse(-1);
        }

        boolean has(Field field) {
            return columns.containsValue(field);
        }

        boolean hasStages() {
            return has(Field.DESIGN_PROGRESS) || has(Field.DESIGN_VALIDATION) || has(Field.DEV_PROGRESS)
                    || has(Field.SIT_PROGRESS) || has(Field.UAT_PROGRESS) || has(Field.NRT_PROGRESS);
        }

        /** Release trackers and defect lists: tables where a Jira's state is read from stages and a comment log. */
        boolean tracker() {
            return hasStages() || has(Field.COMMENT) || defects;
        }

        String label(Field field) {
            return columns.entrySet().stream().filter(e -> e.getValue() == field).map(e -> labels.get(e.getKey()))
                    .findFirst().orElse(field.name());
        }
    }

    /** What the sheet name tells about its rows: the tracking month, and whether 7/20/2026 style dates are month first. */
    private record SheetInfo(String name, YearMonth month, boolean monthFirst) {}

    private record Item(SheetInfo sheet, TabularReader.Row row, Header header) {}

    private static final class Scan {
        final List<Item> items = new ArrayList<>();
        final Set<String> ignoredColumns = new LinkedHashSet<>();
        final List<String> notes = new ArrayList<>();
        boolean headerFound;
        int ignoredRows;
    }

    private Scan scan(List<TabularReader.Sheet> sheets, Context ctx) {
        Scan scan = new Scan();
        for (TabularReader.Sheet sheet : sheets) {
            List<TabularReader.Row> rows = sheet.rows();
            Header header = findHeader(rows);
            if (header == null) {
                if (sheets.size() > 1) {
                    scan.notes.add("Sheet '" + sheet.name() + "' was skipped: it has no Jira ID column.");
                }
                continue;
            }
            scan.headerFound = true;
            Iterable<String> cells = () -> rows.stream().flatMap(r -> r.cells().stream()).iterator();
            SheetInfo info = new SheetInfo(sheet.name(), TrackerRules.monthFromName(sheet.name(), ctx.defaultMonth.getYear()),
                    TrackerRules.monthFirst(cells));
            scan.ignoredColumns.addAll(header.ignored());
            int before = scan.items.size();
            for (int i = header.index() + 1; i < rows.size(); i++) {
                TabularReader.Row row = rows.get(i);
                if (row.isBlank()) {
                    continue;
                }
                Header next = headerOf(row.cells(), i);
                if (next != null && next.has(Field.KEY) && next.columns().size() >= REPEATED_HEADER_MIN_COLUMNS) {
                    header = next; // a repeated header row, or a second table with its own columns
                    scan.ignoredColumns.addAll(next.ignored());
                    scan.ignoredRows++;
                } else if (isSectionRow(row, header)) {
                    scan.ignoredRows++;
                } else {
                    scan.items.add(new Item(info, row, header));
                }
            }
            if (sheets.size() > 1) {
                scan.notes.add("Sheet '" + sheet.name() + "': " + (scan.items.size() - before) + " rows"
                        + (info.month() != null ? ", tracking month " + info.month() : ""));
            } else if (info.month() != null) {
                scan.notes.add("Tracking month " + info.month() + " was read from the file name (a Month column overrides it).");
            }
        }
        return scan;
    }

    private Header findHeader(List<TabularReader.Row> rows) {
        for (int i = 0; i < Math.min(rows.size(), HEADER_SEARCH_ROWS); i++) {
            Header header = headerOf(rows.get(i).cells(), i);
            if (header != null && header.has(Field.KEY)) {
                return header;
            }
        }
        return null;
    }

    /** Matches the cells of a row against the known column names; the Header says nothing about whether the row is one. */
    private static Header headerOf(List<String> cells, int index) {
        Map<Integer, Field> columns = new LinkedHashMap<>();
        Map<Integer, String> labels = new HashMap<>();
        List<String> ignored = new ArrayList<>();
        Set<Field> seen = EnumSet.noneOf(Field.class);
        for (int c = 0; c < cells.size(); c++) {
            String text = cells.get(c);
            if (text.isBlank()) {
                continue;
            }
            Field field = ImportMapping.fieldFor(text);
            if (field != null && (field == Field.NOTE || seen.add(field))) {
                columns.put(c, field);
                labels.put(c, text.trim());
            } else {
                ignored.add(text);
            }
        }
        // A tracker's "Description" column is the title; its long "Feature Delivery" text is the description.
        Integer description = columnOf(columns, Field.DESCRIPTION);
        Integer longText = columnOf(columns, Field.LONG_DESCRIPTION);
        if (!seen.contains(Field.TITLE) && description != null) {
            columns.put(description, Field.TITLE);
            description = null;
        }
        if (longText != null) {
            columns.put(longText, description == null ? Field.DESCRIPTION : Field.NOTE);
        }
        String keyLabel = columns.entrySet().stream().filter(e -> e.getValue() == Field.KEY)
                .map(e -> labels.get(e.getKey())).findFirst().orElse("");
        return new Header(index, columns, labels, ignored, ImportMapping.normalise(keyLabel).startsWith("defect"));
    }

    private static Integer columnOf(Map<Integer, Field> columns, Field field) {
        return columns.entrySet().stream().filter(e -> e.getValue() == field).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** A title or note line (at most two filled cells) without a Jira key, such as "Defect List" or a stray "]". */
    private static boolean isSectionRow(TabularReader.Row row, Header header) {
        long filled = row.cells().stream().filter(c -> !c.isBlank()).count();
        return filled <= 2 && TrackerRules.key(cell(row, header.keyColumn())) == null;
    }

    private static String cell(TabularReader.Row row, int index) {
        return index >= 0 && index < row.cells().size() ? row.cells().get(index).trim() : "";
    }

    // ---------- parsing and validation ----------

    private Parsed parse(Item item, Context ctx, LocalDate today) {
        TabularReader.Row row = item.row();
        Header header = item.header();
        Parsed p = new Parsed();
        Map<Field, String> v = new EnumMap<>(Field.class);
        List<String[]> extras = new ArrayList<>();
        header.columns().forEach((index, field) -> {
            String cell = cell(row, index);
            if (cell.isEmpty()) {
                return;
            }
            if (field == Field.NOTE) {
                extras.add(new String[]{header.labels().get(index), cell});
            } else {
                v.put(field, cell);
            }
        });

        String rawKey = v.get(Field.KEY);
        if (rawKey == null) {
            p.errors.add("Missing Jira ID");
            return p;
        }
        p.key = TrackerRules.key(rawKey);
        if (p.key == null || p.key.length() > 50) {
            p.key = null;
            p.errors.add("Invalid Jira ID '" + rawKey + "' (expected a key such as ABC-123)");
            return p;
        }
        if (!oneLine(rawKey).equalsIgnoreCase(p.key)) {
            p.autoNotes.add("Tracker reference: " + shorten(oneLine(rawKey), 200));
        }
        p.existing = ctx.existing.get(p.key);

        String monthText = v.get(Field.MONTH);
        if (monthText != null) {
            try {
                p.month = ImportMapping.parseMonth(monthText);
            } catch (RuntimeException e) {
                p.errors.add("Month '" + monthText + "' is not valid (use yyyy-MM, e.g. 2026-11)");
            }
        }
        String releaseText = v.get(Field.RELEASE);
        YearMonth fromRelease = releaseText == null ? null : TrackerRules.monthFromName(releaseText, ctx.defaultMonth.getYear());
        YearMonth tracking = p.month != null ? p.month
                : item.sheet().month() != null ? item.sheet().month()
                : fromRelease != null ? fromRelease : ctx.defaultMonth;
        p.tracking = tracking;
        p.trackingFromFile = p.month == null && (item.sheet().month() != null || fromRelease != null);

        p.title = title(v.get(Field.TITLE), p);
        if (p.existing == null && p.title == null && p.errors.isEmpty()) {
            if (header.tracker()) {
                p.title = p.key; // link rows of a defect list carry only the key
                p.remarks.add("no title in the sheet, the key is used");
            } else {
                p.errors.add("Missing title");
            }
        }
        p.description = lenient(v.get(Field.DESCRIPTION), MAX_TEXT);
        if (p.description == null && p.fullTitle != null) {
            p.description = shorten(p.fullTitle, MAX_TEXT);
        }
        p.sprint = text(v, Field.SPRINT, 255, "Sprint", p);
        p.release = release(releaseText, v.get(Field.VERSION));
        p.client = text(v, Field.CLIENT, 255, "Client", p);
        p.businessInfo = lenient(v.get(Field.BUSINESS_INFO), MAX_TEXT);
        p.fsdLink = text(v, Field.FSD_LINK, 1000, "FSD link", p);

        String typeText = v.get(Field.TYPE);
        if (typeText != null) {
            p.type = ImportMapping.lookup(ImportMapping.TYPES, typeText);
            if (p.type == null) {
                p.autoNotes.add("Category: " + shorten(oneLine(typeText), MAX_NOTE_VALUE)); // NCCS, Camper... are workstreams, not types
            }
        }
        if (p.type == null && header.defects()) {
            p.type = JiraType.BUG_FIX;
        }
        p.priority = mapped(v, Field.PRIORITY, ImportMapping.PRIORITIES, "priority", p);
        p.complexity = mapped(v, Field.COMPLEXITY, ImportMapping.COMPLEXITIES, "complexity", p);
        p.testStatus = mapped(v, Field.TEST_STATUS, ImportMapping.TEST_STATUSES, "testing status", p);
        p.validation = mapped(v, Field.VALIDATION, ImportMapping.VALIDATIONS, "business validation status", p);

        String phase = v.get(Field.PHASE);
        if (phase != null) {
            p.phase = ImportMapping.lookup(ImportMapping.PHASES, phase);
            Phase read = p.phase == null && header.tracker() ? TrackerRules.phaseFromText(phase) : null;
            if (read != null) {
                // Defect lists keep a dated note in the status column ("Fix delivered and closed").
                p.phase = read;
                p.phaseDerived = true;
                p.remarks.add("status read as " + label(read));
                p.autoNotes.add("Status (tracker): " + shorten(oneLine(phase), MAX_NOTE_VALUE));
            } else if (p.phase == null) {
                p.errors.add("Unrecognised status '" + phase + "'. Use Design, Development, Testing, UAT, Ready for deployment, "
                        + "Deployed or Closed (common Jira statuses such as In Progress or Done are also accepted)");
            }
        }

        String project = v.get(Field.PROJECT);
        if (project != null) {
            p.project = ctx.projects.get(project.toLowerCase(Locale.ROOT));
            if (p.project == null) {
                p.errors.add("Unknown project '" + project + "'. Create it first under Team & projects");
            }
        } else if (p.existing == null) {
            p.project = ctx.defaultProject;
            if (p.project == null) {
                p.errors.add("No project: add a Project column or choose a default project");
            }
        }

        p.estimation = number(v, Field.ESTIMATION, "Estimation", p);
        Double points = number(v, Field.STORY_POINTS, "Story points", p);
        if (points != null) {
            long rounded = Math.round(points);
            if (Math.abs(points - rounded) > 1e-9) {
                p.warnings.add("Story points " + v.get(Field.STORY_POINTS) + " rounded to " + rounded);
            }
            p.storyPoints = (int) rounded;
        }
        Double progress = number(v, Field.PROGRESS, "Progress", p);
        if (progress != null) {
            if (progress > 100) {
                p.errors.add("Progress must be between 0 and 100");
            } else {
                p.progress = (int) Math.round(progress);
            }
        }

        boolean monthFirst = item.sheet().monthFirst();
        p.dueDate = date(v, Field.DUE_DATE, "Due date", p, tracking, monthFirst);
        p.createdDate = date(v, Field.CREATED_DATE, "Created date", p, tracking, monthFirst);
        p.completedDate = date(v, Field.COMPLETED_DATE, "Completed date", p, tracking, monthFirst);

        p.ba = user(v, Field.BA, Role.BUSINESS_ANALYST, "Business analyst", ctx, p);
        p.developer = user(v, Field.DEVELOPER, Role.DEVELOPER, "Developer", ctx, p);
        p.tester = user(v, Field.TESTER, Role.TESTER, "Tester", ctx, p);

        stages(v, header, p, tracking, monthFirst, today);
        String assignee = v.get(Field.ASSIGNEE);
        if (assignee != null) {
            assign(assignee, ctx, p);
        }

        String parent = v.get(Field.PARENT);
        if (parent != null) {
            p.autoNotes.add("Parent Jira: " + shorten(oneLine(parent), MAX_NOTE_VALUE));
        }
        for (String[] extra : extras) {
            p.autoNotes.add(extra[0] + ": " + shorten(oneLine(extra[1]), MAX_NOTE_VALUE));
        }
        String comment = v.get(Field.COMMENT);
        if (comment != null) {
            Log log = TrackerRules.log(comment, tracking, today);
            p.log = log.entries().size() > TrackerRules.MAX_LOG_ENTRIES
                    ? log.entries().subList(log.entries().size() - TrackerRules.MAX_LOG_ENTRIES, log.entries().size())
                    : log.entries();
            if (log.entries().size() > p.log.size()) {
                p.warnings.add("Only the latest " + TrackerRules.MAX_LOG_ENTRIES + " dated comments were imported");
            }
            if (!log.undated().isEmpty()) {
                p.autoNotes.add("Note: " + shorten(oneLine(log.undated()), 600));
            }
            readPhaseFromLog(p, v, header);
        }
        if (p.phase == null && p.existing == null && header.tracker()) {
            p.remarks.add("no stage or comment to read the phase from, so it starts in Design");
        }
        return p;
    }

    /**
     * Rows without any readable stage column (defect lists) have their state only in the comments, so the latest
     * dated comment decides: "Retested and closed" is closed, "UAT in progress" is UAT. Nothing is guessed from a
     * comment that says nothing definite, and a status or stage column always wins.
     */
    private static void readPhaseFromLog(Parsed p, Map<Field, String> v, Header header) {
        if (p.phase != null || v.get(Field.PHASE) != null || !header.tracker() || p.log.isEmpty()) {
            return;
        }
        LogEntry latest = p.log.get(p.log.size() - 1);
        Phase read = TrackerRules.phaseFromText(latest.text());
        if (read == null) {
            return;
        }
        p.phase = read;
        p.phaseDerived = true;
        p.phaseFromComment = true;
        if (p.progress == null) {
            p.progress = TrackerRules.baseProgress(read);
            p.progressDerived = true;
        }
        if (read.isDone() && p.completedDate == null) {
            p.completedDate = latest.date();
        }
    }

    /** Reads the stage columns of a release tracker and works out phase, progress and section details from them. */
    private static void stages(Map<Field, String> v, Header header, Parsed p, YearMonth tracking, boolean monthFirst, LocalDate today) {
        LocalDate goLive = TrackerRules.looseDate(v.get(Field.GO_LIVE), tracking, monthFirst);
        LocalDate live = goLive != null ? goLive : TrackerRules.looseDate(v.get(Field.DELIVERY), tracking, monthFirst);
        if (p.dueDate == null) {
            p.dueDate = live;
        }
        p.designDate = TrackerRules.looseDate(v.get(Field.DESIGN_END), tracking, monthFirst);
        p.devDate = TrackerRules.looseDate(v.get(Field.DEV_END), tracking, monthFirst);
        p.testDate = TrackerRules.looseDate(v.get(Field.TEST_END), tracking, monthFirst);
        if (!header.hasStages()) {
            return;
        }
        Stage design = TrackerRules.stage(v.get(Field.DESIGN_PROGRESS));
        Stage designValidation = TrackerRules.stage(v.get(Field.DESIGN_VALIDATION));
        Stage dev = TrackerRules.stage(v.get(Field.DEV_PROGRESS));
        Stage sit = TrackerRules.stage(v.get(Field.SIT_PROGRESS));
        Stage uat = TrackerRules.stage(v.get(Field.UAT_PROGRESS));
        Stage nrt = TrackerRules.stage(v.get(Field.NRT_PROGRESS));
        List<String> unreadable = new ArrayList<>();
        for (Map.Entry<Field, Stage> e : Map.of(Field.DESIGN_PROGRESS, design, Field.DESIGN_VALIDATION, designValidation,
                Field.DEV_PROGRESS, dev, Field.SIT_PROGRESS, sit, Field.UAT_PROGRESS, uat, Field.NRT_PROGRESS, nrt).entrySet()) {
            if (e.getValue().unreadable()) {
                unreadable.add(header.label(e.getKey()));
            }
        }
        if (!unreadable.isEmpty()) {
            unreadable.sort(String::compareTo);
            p.warnings.add("Not a percentage or status, so ignored: " + String.join(", ", unreadable));
        }

        Derived derived = TrackerRules.derive(design, designValidation, dev, sit, uat, nrt, live, today);
        boolean readable = design.known() || designValidation.known() || dev.known() || sit.known() || uat.known() || nrt.known();
        if (readable && p.phase == null && v.get(Field.PHASE) == null) {
            p.phase = derived.phase();
            p.phaseDerived = true;
        }
        if (readable && p.progress == null) {
            p.progress = derived.progress();
            p.progressDerived = true;
        }
        if (p.validation == null) {
            p.validation = derived.validation();
            p.validationDerived = p.validation != null;
        }
        if (p.testStatus == null) {
            p.testStatus = derived.testStatus();
            p.testStatusDerived = p.testStatus != null;
        }
        if (sit.started()) {
            p.testCompletion = sit.percentage();
        }
        p.designDone = design.done() || designValidation.done();
        p.devDone = dev.done();
        p.testDone = sit.done();
        Stage review = TrackerRules.stage(v.get(Field.CODE_REVIEW));
        p.codeReview = review.done() ? CodeReviewStatus.APPROVED : review.started() ? CodeReviewStatus.IN_REVIEW : null;
        if (p.phaseDerived && p.phase == Phase.DEPLOYED && p.completedDate == null && live != null) {
            p.completedDate = live;
        }
    }

    /** A title is cut to the column length; the full text then becomes the description. */
    private static String title(String value, Parsed p) {
        if (value == null) {
            return null;
        }
        String title = oneLine(value);
        if (title.length() > MAX_TITLE) {
            p.fullTitle = title;
            return shorten(title, MAX_TITLE);
        }
        return title;
    }

    /** "May" and "2.26.26.16" become "May (2.26.26.16)"; several versions are joined with commas. */
    private static String release(String release, String version) {
        String name = release == null ? null : oneLine(release);
        String versions = version == null ? null : version.trim().replaceAll("\\s*[\\r\\n]+\\s*", ", ");
        String result = name != null && versions != null ? name + " (" + versions + ")" : name != null ? name : versions;
        return result == null ? null : shorten(result, 255);
    }

    private static String lenient(String value, int max) {
        return value == null ? null : shorten(value, max);
    }

    private static String text(Map<Field, String> v, Field field, int max, String label, Parsed p) {
        String value = v.get(field);
        if (value != null && value.length() > max) {
            p.errors.add(label + " is longer than " + max + " characters");
            return null;
        }
        return value;
    }

    private static <T> T mapped(Map<Field, String> v, Field field, Map<String, T> values, String label, Parsed p) {
        String value = v.get(field);
        if (value == null) {
            return null;
        }
        T result = ImportMapping.lookup(values, value);
        if (result == null) {
            p.warnings.add("Unrecognised " + label + " '" + value + "' - ignored");
        }
        return result;
    }

    private static Double number(Map<Field, String> v, Field field, String label, Parsed p) {
        String value = v.get(field);
        if (value == null) {
            return null;
        }
        try {
            double number = ImportMapping.parseDecimal(value);
            if (number < 0) {
                p.errors.add(label + " cannot be negative");
                return null;
            }
            return number;
        } catch (NumberFormatException e) {
            p.errors.add(label + " '" + value + "' is not a number");
            return null;
        }
    }

    private static LocalDate date(Map<Field, String> v, Field field, String label, Parsed p, YearMonth anchor, boolean monthFirst) {
        String value = v.get(field);
        if (value == null) {
            return null;
        }
        LocalDate date = TrackerRules.looseDate(value, anchor, monthFirst);
        if (date != null) {
            return date;
        }
        try {
            return ImportMapping.parseDate(value);
        } catch (RuntimeException e) {
            p.errors.add(label + " '" + value + "' is not a valid date (use yyyy-MM-dd or dd/MM/yyyy)");
            return null;
        }
    }

    // ---------- people ----------

    /** Users a name may stand for: an exact name or e-mail, else a first name that is unique (among the role when known). */
    private static List<User> candidates(String name, Role expected, Context ctx) {
        String key = name.trim().toLowerCase(Locale.ROOT);
        List<User> exact = ctx.users.getOrDefault(key, List.of());
        if (!exact.isEmpty() || key.contains(" ") || key.contains("@")) {
            return exact;
        }
        List<User> byFirstName = ctx.byFirstName.getOrDefault(key, List.of());
        return expected == null ? byFirstName : byFirstName.stream().filter(u -> u.getRole() == expected).toList();
    }

    private static User user(Map<Field, String> v, Field field, Role expected, String label, Context ctx, Parsed p) {
        String value = v.get(field);
        if (value == null) {
            return null;
        }
        List<User> matches = candidates(value, expected, ctx);
        if (matches.isEmpty()) {
            p.warnings.add(label + " '" + value + "' was not found - left unchanged");
            return null;
        }
        if (matches.size() > 1) {
            p.warnings.add(label + " '" + value + "' matches several users - use the e-mail address");
            return null;
        }
        User user = matches.get(0);
        if (user.getRole() != expected) {
            p.warnings.add("'" + value + "' is not a " + label.toLowerCase(Locale.ROOT) + " - left unchanged");
            return null;
        }
        return user;
    }

    /**
     * Fills the BA, developer and tester from a free-text assignee cell. Labelled names ("Dev: Bo") go to their role;
     * unlabelled names are placed by the role of the user they match. Names nobody matches are reported once per row
     * and kept in the notes, so the team is not lost when the people have no account yet.
     */
    private static void assign(String assignee, Context ctx, Parsed p) {
        People people = TrackerRules.people(assignee);
        List<String> unmatched = new ArrayList<>();
        User ba = pick(people.analysts(), Role.BUSINESS_ANALYST, ctx, unmatched);
        User developer = pick(people.developers(), Role.DEVELOPER, ctx, unmatched);
        User tester = pick(people.testers(), Role.TESTER, ctx, unmatched);
        for (String name : people.unlabelled()) {
            List<User> found = candidates(name, null, ctx);
            User user = found.size() == 1 ? found.get(0) : null;
            if (user == null) {
                unmatched.add(name);
            } else if (user.getRole() == Role.BUSINESS_ANALYST) {
                ba = ba == null ? user : ba;
            } else if (user.getRole() == Role.DEVELOPER) {
                developer = developer == null ? user : developer;
            } else if (user.getRole() == Role.TESTER) {
                tester = tester == null ? user : tester;
            } else {
                unmatched.add(name);
            }
        }
        p.ba = p.ba != null ? p.ba : ba;
        p.developer = p.developer != null ? p.developer : developer;
        p.tester = p.tester != null ? p.tester : tester;
        if (!unmatched.isEmpty()) {
            unmatched.forEach(name -> ctx.unmatched.merge(titleCase(name), 1, Integer::sum));
            p.autoNotes.add("Team (from tracker): " + shorten(oneLine(assignee), MAX_NOTE_VALUE));
        }
    }

    /** "RAJA" and "raja" are the same person, so names are counted in one spelling. */
    private static String titleCase(String name) {
        return java.util.Arrays.stream(name.trim().split("\\s+"))
                .map(w -> w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }

    private static User pick(List<String> names, Role role, Context ctx, List<String> unmatched) {
        User chosen = null;
        for (String name : names) {
            List<User> found = candidates(name, role, ctx);
            if (found.size() == 1 && found.get(0).getRole() == role) {
                chosen = chosen == null ? found.get(0) : chosen;
            } else {
                unmatched.add(name);
            }
        }
        return chosen;
    }

    // ---------- applying ----------

    private Jira create(Parsed p, User actor, String fileName, Context ctx, boolean dryRun) {
        if (dryRun) {
            return null;
        }
        ZoneId zone = ZoneId.systemDefault();
        Jira j = new Jira();
        j.setJiraKey(p.key);
        j.setTitle(p.title);
        j.setDescription(p.description);
        j.setProject(p.project);
        j.setSprint(p.sprint);
        j.setReleaseName(p.release);
        j.setClientName(p.client);
        j.setBusinessInfo(businessInfo(p));
        j.setFsdLink(p.fsdLink);
        j.setEstimationHours(p.estimation);
        j.setStoryPoints(p.storyPoints);
        j.setDueDate(p.dueDate);
        if (p.type != null) j.setType(p.type);
        if (p.priority != null) j.setPriority(p.priority);
        if (p.complexity != null) j.setComplexity(p.complexity);

        YearMonth month = p.tracking;
        j.setMonth(month.toString());
        j.setCreatedMonth(p.createdDate != null ? YearMonth.from(p.createdDate).toString() : month.toString());
        if (p.createdDate != null) {
            j.setCreatedAt(p.createdDate.atStartOfDay(zone).toInstant());
        } else if (month.isBefore(YearMonth.now())) {
            j.setCreatedAt(month.atDay(1).atStartOfDay(zone).toInstant()); // tracked in an earlier month, so not created today
        }

        Phase phase = p.phase != null ? p.phase : Phase.DESIGN;
        j.setPhase(phase);
        alignSections(j, phase);
        if (p.testStatus != null) j.setTestCaseStatus(p.testStatus);
        if (p.validation != null) j.setBusinessValidationStatus(p.validation);
        if (p.codeReview != null) j.setCodeReviewStatus(p.codeReview);
        if (p.testCompletion != null) j.setTestCompletionPercent(p.testCompletion);
        if (p.designDate != null) {
            if (p.designDone || phase.isAfter(Phase.DESIGN)) j.setDesignActualDate(p.designDate);
            else j.setDesignPlannedDate(p.designDate);
        }
        if (p.devDate != null) {
            if (p.devDone || phase.isAfter(Phase.DEVELOPMENT)) j.setDevActualDate(p.devDate);
            else j.setDevPlannedDate(p.devDate);
        }
        if (p.testDate != null) {
            if (p.testDone || phase.isAfter(Phase.TESTING)) j.setTestActualDate(p.testDate);
            else j.setTestPlannedDate(p.testDate);
        }
        j.setProgressPercent(p.progress != null ? p.progress : phase.isDone() ? 100 : 0);
        if (phase.isDone()) {
            j.setCompletedAt(p.completedDate != null ? p.completedDate.atStartOfDay(zone).toInstant() : Instant.now());
        }
        j.setAssignedBa(p.ba);
        j.setAssignedDeveloper(p.developer);
        j.setAssignedTester(p.tester);
        jiras.save(j);
        audit.record(j, actor, "CREATED", "source", null, "Import: " + fileName);
        saveLog(j, p.log, actor);
        return j;
    }

    /** The business info typed in a column, followed by the notes collected from the tracker's free-text columns. */
    private static String businessInfo(Parsed p) {
        List<String> parts = new ArrayList<>();
        if (p.businessInfo != null) {
            parts.add(p.businessInfo);
        }
        parts.addAll(p.autoNotes);
        return parts.isEmpty() ? null : shorten(String.join("\n", parts), MAX_TEXT);
    }

    /** Gives an imported Jira section statuses that match the phase it is already in. */
    private static void alignSections(Jira j, Phase phase) {
        if (phase == Phase.DESIGN) {
            j.setDesignStatus(WorkStatus.IN_PROGRESS);
        }
        if (phase.isAfter(Phase.DESIGN)) {
            j.setDesignStatus(WorkStatus.COMPLETED);
        }
        if (phase == Phase.DEVELOPMENT) {
            j.setDevStatus(WorkStatus.IN_PROGRESS);
        }
        if (phase.isAfter(Phase.DEVELOPMENT)) {
            j.setDevStatus(WorkStatus.COMPLETED);
            j.setCodeReviewStatus(CodeReviewStatus.APPROVED);
        }
        if (phase == Phase.TESTING) {
            j.setTestCaseStatus(TestStatus.IN_PROGRESS);
        }
        if (phase.isAfter(Phase.TESTING)) {
            j.setTestCaseStatus(TestStatus.PASSED);
        }
    }

    private record Applied(int changes, int entries) {}

    /**
     * Updates an existing Jira from the non-empty cells and returns how many fields changed. Values worked out from
     * stage columns never move a Jira backwards: the phase only advances and progress only grows, so what the team
     * recorded in Kanso is not undone by an older sheet.
     */
    private Applied update(Parsed p, User actor, boolean dryRun) {
        Jira j = p.existing;
        Changes c = new Changes(audit, j, actor, dryRun);

        Phase before = j.getPhase();
        boolean advance = p.phase != null && p.phase != before && (!p.phaseDerived || p.phase.isAfter(before));
        Phase resulting = advance ? p.phase : before;
        // An older sheet (its stages are behind the Jira) must not undo what the team recorded, so nothing worked
        // out from its stage columns is applied.
        boolean behind = p.phaseDerived && p.phase != null && before.isAfter(p.phase);
        if (advance) {
            c.count++;
            if (!dryRun) {
                jiraService.applyPhaseChange(j, p.phase, actor);
            }
        }
        c.set("title", j.getTitle(), p.title, j::setTitle);
        c.set("description", j.getDescription(), p.description, j::setDescription);
        c.set("type", j.getType(), p.type, j::setType);
        c.set("priority", j.getPriority(), p.priority, j::setPriority);
        c.set("complexity", j.getComplexity(), p.complexity, j::setComplexity);
        c.set("sprint", j.getSprint(), p.sprint, j::setSprint);
        c.set("release", j.getReleaseName(), p.release, j::setReleaseName);
        c.set("client", j.getClientName(), p.client, j::setClientName);
        c.set("businessInfo", j.getBusinessInfo(), p.businessInfo, j::setBusinessInfo);
        c.set("fsdLink", j.getFsdLink(), p.fsdLink, j::setFsdLink);
        c.set("estimationHours", j.getEstimationHours(), p.estimation, j::setEstimationHours);
        c.set("storyPoints", j.getStoryPoints(), p.storyPoints, j::setStoryPoints);
        c.set("dueDate", j.getDueDate(), p.dueDate, j::setDueDate);
        if (p.progress != null && (!p.progressDerived || (!behind && p.progress > j.getProgressPercent()))) {
            c.set("progressPercent", j.getProgressPercent(), p.progress, j::setProgressPercent);
        }
        if (!behind || !p.testStatusDerived) {
            c.set("testCaseStatus", j.getTestCaseStatus(), p.testStatus, j::setTestCaseStatus);
        }
        if (!behind || !p.validationDerived) {
            c.set("businessValidationStatus", j.getBusinessValidationStatus(), p.validation, j::setBusinessValidationStatus);
        }
        if (!behind) {
            c.set("codeReviewStatus", j.getCodeReviewStatus(), p.codeReview, j::setCodeReviewStatus);
            c.set("testCompletionPercent", j.getTestCompletionPercent(), p.testCompletion, j::setTestCompletionPercent);
            // A section date is an actual date once the section is over, otherwise a planned one (the same rule as on create).
            if (p.designDone || resulting.isAfter(Phase.DESIGN)) {
                c.set("designActualDate", j.getDesignActualDate(), p.designDate, j::setDesignActualDate);
            } else {
                c.set("designPlannedDate", j.getDesignPlannedDate(), p.designDate, j::setDesignPlannedDate);
            }
            if (p.devDone || resulting.isAfter(Phase.DEVELOPMENT)) {
                c.set("devActualDate", j.getDevActualDate(), p.devDate, j::setDevActualDate);
            } else {
                c.set("devPlannedDate", j.getDevPlannedDate(), p.devDate, j::setDevPlannedDate);
            }
            if (p.testDone || resulting.isAfter(Phase.TESTING)) {
                c.set("testActualDate", j.getTestActualDate(), p.testDate, j::setTestActualDate);
            } else {
                c.set("testPlannedDate", j.getTestPlannedDate(), p.testDate, j::setTestPlannedDate);
            }
        }
        if (p.month != null) {
            c.set("month", j.getMonth(), p.month.toString(), j::setMonth);
        }
        if (p.project != null && !p.project.getId().equals(j.getProject().getId())) {
            c.count++;
            if (!dryRun) {
                audit.record(j, actor, "UPDATED", "project", j.getProject().getName(), p.project.getName());
                j.setProject(p.project);
            }
        }
        assign(c, "assignedBa", j.getAssignedBa(), p.ba, j::setAssignedBa);
        assign(c, "assignedDeveloper", j.getAssignedDeveloper(), p.developer, j::setAssignedDeveloper);
        assign(c, "assignedTester", j.getAssignedTester(), p.tester, j::setAssignedTester);

        if (p.completedDate != null && resulting.isDone()) {
            Instant completed = p.completedDate.atStartOfDay(ZoneId.systemDefault()).toInstant();
            LocalDate current = j.getCompletedAt() == null ? null : j.getCompletedAt().atZone(ZoneId.systemDefault()).toLocalDate();
            if (!p.completedDate.equals(current)) {
                c.count++;
                if (!dryRun) {
                    j.setCompletedAt(completed);
                }
            }
        }

        List<LogEntry> missing = missingEntries(j, p.log);
        if (!missing.isEmpty()) {
            c.count++;
            if (!dryRun) {
                saveLog(j, missing, actor);
            }
        }
        return new Applied(c.count, missing.size());
    }

    private static void assign(Changes c, String field, User oldUser, User newUser, Consumer<User> setter) {
        if (newUser == null || (oldUser != null && oldUser.getId().equals(newUser.getId()))) {
            return;
        }
        c.count++;
        if (!c.dryRun) {
            setter.accept(newUser);
            c.audit.record(c.jira, c.actor, "ASSIGNED", field, oldUser == null ? null : oldUser.getName(), newUser.getName());
        }
    }

    /** Imported log lines the Jira does not have yet, so importing the same sheet again adds nothing. */
    private List<LogEntry> missingEntries(Jira j, List<LogEntry> log) {
        if (log.isEmpty()) {
            return List.of();
        }
        Set<LogEntry> known = new HashSet<>();
        for (WorklogEntry w : worklogs.findByJira(j.getId())) {
            if (w.getComments() != null) {
                known.add(new LogEntry(w.getEntryDate(), w.getComments()));
            }
        }
        return log.stream().filter(e -> !known.contains(e)).toList();
    }

    /** Entries are saved oldest first, so the newest one has the highest id and is the Jira's latest update. */
    private void saveLog(Jira j, List<LogEntry> entries, User actor) {
        for (LogEntry entry : entries) {
            WorklogEntry w = new WorklogEntry();
            w.setJira(j);
            w.setAuthor(actor);
            w.setAuthorRole(actor.getRole());
            w.setEntryDate(entry.date());
            w.setComments(entry.text());
            w.setImported(true);
            worklogs.save(w);
        }
    }

    // ---------- support ----------

    private Context context(Long defaultProjectId, String defaultMonth) {
        Context ctx = new Context();
        for (Project project : projects.findAll()) {
            ctx.projects.put(project.getName().trim().toLowerCase(Locale.ROOT), project);
        }
        if (defaultProjectId != null) {
            ctx.defaultProject = projects.findById(defaultProjectId)
                    .orElseThrow(() -> ApiException.badRequest("The default project does not exist"));
        }
        try {
            ctx.defaultMonth = defaultMonth == null || defaultMonth.isBlank() ? YearMonth.now() : YearMonth.parse(defaultMonth);
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("The default month must be formatted yyyy-MM");
        }
        for (User user : users.findAll()) {
            if (user.canSignIn()) {
                for (String label : List.of(user.getName(), user.getEmail())) {
                    ctx.users.computeIfAbsent(label.trim().toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(user);
                }
                String first = user.getName().trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
                ctx.byFirstName.computeIfAbsent(first, k -> new ArrayList<>()).add(user);
            }
        }
        for (Jira jira : jiras.findAll()) {
            ctx.existing.put(jira.getJiraKey().toUpperCase(Locale.ROOT), jira);
        }
        return ctx;
    }

    /** What the importer worked out for a row, shown under the row in the report. */
    private static List<String> info(Parsed p, int entries) {
        List<String> parts = new ArrayList<>();
        if (p.phaseDerived && p.phase != null) {
            parts.add("phase " + label(p.phase) + (p.phaseFromComment ? " from the latest comment" : " from the stage columns"));
        }
        if (p.progressDerived && p.progress != null) {
            parts.add(p.progress + "% progress");
        }
        if (p.dueDate != null) {
            parts.add("due " + p.dueDate);
        }
        if (p.trackingFromFile) {
            parts.add("month " + p.tracking);
        }
        if (entries > 0) {
            parts.add(entries + (entries == 1 ? " timeline entry" : " timeline entries"));
        }
        parts.addAll(p.remarks);
        return parts.isEmpty() ? List.of() : List.of(String.join(", ", parts));
    }

    private static String label(Phase phase) {
        return phase == Phase.UAT ? "UAT" : phase.name().charAt(0) + phase.name().substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private static String oneLine(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private static String shorten(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 3) + "...";
    }

    private static ImportReport fileError(String fileName, boolean dryRun, String message) {
        return new ImportReport(fileName, dryRun, 0, 0, 0, 0, 0, 0, 0, List.of(), List.of(message), List.of(), List.of());
    }

    /** Keeps only a plain file name (no path, no control characters) for audit entries and reports. */
    private static String cleanName(String original) {
        if (original == null || original.isBlank()) {
            return "upload";
        }
        String name = Path.of(original.replace('\\', '/')).getFileName().toString().replaceAll("\\p{Cntrl}", "");
        return name.length() > 120 ? name.substring(0, 120) : name;
    }

    private static String csvLine(List<String> cells) {
        return cells.stream()
                .map(c -> c.contains(",") || c.contains("\"") ? "\"" + c.replace("\"", "\"\"") + "\"" : c)
                .collect(Collectors.joining(",")) + "\r\n";
    }

    private static final class Parsed {
        String key;
        Jira existing;
        final List<String> errors = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();
        /** Lines for the notes of a new Jira: tracker reference, category, parent, free-text columns, unmatched team. */
        final List<String> autoNotes = new ArrayList<>();
        String title;
        String fullTitle;
        String description;
        String sprint;
        String release;
        String client;
        String businessInfo;
        String fsdLink;
        JiraType type;
        Priority priority;
        Complexity complexity;
        Phase phase;
        boolean phaseDerived;
        boolean phaseFromComment;
        /** What the importer inferred for this row, shown under it in the report. */
        final List<String> remarks = new ArrayList<>();
        Project project;
        YearMonth month;
        YearMonth tracking;
        boolean trackingFromFile;
        Double estimation;
        Integer storyPoints;
        Integer progress;
        boolean progressDerived;
        LocalDate dueDate;
        LocalDate createdDate;
        LocalDate completedDate;
        LocalDate designDate;
        LocalDate devDate;
        LocalDate testDate;
        boolean designDone;
        boolean devDone;
        boolean testDone;
        User ba;
        User developer;
        User tester;
        ValidationStatus validation;
        boolean validationDerived;
        TestStatus testStatus;
        boolean testStatusDerived;
        CodeReviewStatus codeReview;
        Integer testCompletion;
        List<LogEntry> log = List.of();
    }

    private static final class Context {
        final Map<String, Project> projects = new HashMap<>();
        final Map<String, List<User>> users = new HashMap<>();
        final Map<String, List<User>> byFirstName = new HashMap<>();
        final Map<String, Jira> existing = new HashMap<>();
        /** Names from assignee cells that match no user, with the number of Jira that mention them. */
        final Map<String, Integer> unmatched = new LinkedHashMap<>();
        Project defaultProject;
        YearMonth defaultMonth;
    }

    /** Counts field changes and, unless it is a dry run, applies them through the audit trail. */
    private static final class Changes {
        final AuditService audit;
        final Jira jira;
        final User actor;
        final boolean dryRun;
        int count;

        Changes(AuditService audit, Jira jira, User actor, boolean dryRun) {
            this.audit = audit;
            this.jira = jira;
            this.actor = actor;
            this.dryRun = dryRun;
        }

        <T> void set(String field, T oldValue, T newValue, Consumer<T> setter) {
            if (newValue == null || Objects.equals(oldValue, newValue)) {
                return;
            }
            count++;
            if (!dryRun) {
                audit.change(jira, actor, "UPDATED", field, oldValue, newValue, setter);
            }
        }
    }
}
