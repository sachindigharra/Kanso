package com.kanso.service.importer;

import com.kanso.domain.*;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Column headers and cell values the Jira importer understands. Headers and values are matched ignoring case, spaces and punctuation. */
final class ImportMapping {

    enum Field {
        KEY, TITLE, DESCRIPTION, LONG_DESCRIPTION, TYPE, PRIORITY, PHASE, PROJECT, MONTH, SPRINT, RELEASE, VERSION, CLIENT,
        BUSINESS_INFO, ESTIMATION, COMPLEXITY, STORY_POINTS, DUE_DATE, CREATED_DATE, COMPLETED_DATE, PROGRESS, BA,
        DEVELOPER, TESTER, VALIDATION, TEST_STATUS, FSD_LINK,
        // Release trackers follow work stage by stage instead of in one status column; see TrackerRules.
        ASSIGNEE, PARENT, COMMENT, NOTE, DESIGN_PROGRESS, DESIGN_VALIDATION, DESIGN_END, DEV_PROGRESS, DEV_END,
        CODE_REVIEW, SIT_PROGRESS, UAT_PROGRESS, NRT_PROGRESS, TEST_END, GO_LIVE, DELIVERY
    }

    private static final Map<String, Field> HEADERS = new HashMap<>();
    static final Map<String, Phase> PHASES = new HashMap<>();
    static final Map<String, JiraType> TYPES = new HashMap<>();
    static final Map<String, Priority> PRIORITIES = new HashMap<>();
    static final Map<String, Complexity> COMPLEXITIES = new HashMap<>();
    static final Map<String, TestStatus> TEST_STATUSES = new HashMap<>();
    static final Map<String, ValidationStatus> VALIDATIONS = new HashMap<>();

    static {
        header(Field.KEY, "jira", "jiraid", "jirakey", "key", "issuekey", "issueid", "ticket", "ticketid", "ticketnumber", "id", "jiranumber", "jiraref", "defectid");
        header(Field.TITLE, "title", "summary", "jiratitle", "jirasummary", "name", "subject", "defectdescription", "shortdescription");
        header(Field.DESCRIPTION, "description", "details", "jiradetails", "detaileddescription", "discription");
        header(Field.LONG_DESCRIPTION, "featuredelivery", "longdescription", "functionaldescription");
        header(Field.TYPE, "type", "jiratype", "issuetype", "category");
        header(Field.PRIORITY, "priority", "prio", "critical", "criticality", "severity");
        header(Field.PHASE, "status", "phase", "stage", "currentstatus", "jirastatus", "workflowstatus", "currentphase");
        header(Field.PROJECT, "project", "projectname");
        header(Field.MONTH, "month", "trackingmonth", "reportingmonth");
        header(Field.SPRINT, "sprint", "sprintname", "iteration");
        header(Field.RELEASE, "release", "releasename", "fixversion", "targetrelease", "releaseversion");
        header(Field.VERSION, "version", "buildversion", "targetversion");
        header(Field.CLIENT, "client", "clientname", "customer", "customername");
        header(Field.BUSINESS_INFO, "businessinfo", "businessinformation", "businesscontext", "businessneed");
        header(Field.ESTIMATION, "estimation", "estimate", "estimationh", "estimationhours", "estimatehours", "estimatedhours", "effort", "efforth", "efforthours");
        header(Field.COMPLEXITY, "complexity");
        header(Field.STORY_POINTS, "storypoints", "storypoint", "points", "sp");
        header(Field.DUE_DATE, "duedate", "due", "deadline", "targetdate", "enddate", "plannedenddate");
        header(Field.CREATED_DATE, "created", "createddate", "creationdate", "startdate");
        header(Field.COMPLETED_DATE, "completeddate", "completiondate", "closeddate", "resolveddate", "deployeddate", "completedon", "closedon", "resolvedon");
        header(Field.PROGRESS, "progress", "progresspercent", "progresspct", "completion", "completionpercent", "percentcomplete", "percentdone");
        header(Field.BA, "ba", "baname", "businessanalyst", "analyst");
        header(Field.DEVELOPER, "developer", "developername", "dev");
        header(Field.TESTER, "tester", "testername", "qa", "qaengineer");
        header(Field.VALIDATION, "businessvalidation", "businessvalidationstatus", "validation", "validationstatus");
        header(Field.TEST_STATUS, "teststatus", "testingstatus", "testing", "qastatus");
        header(Field.FSD_LINK, "fsdlink", "fsd", "fsdurl");

        header(Field.ASSIGNEE, "assignee", "assigned", "assignedto", "owner", "team", "resources", "resource");
        header(Field.PARENT, "parentjira", "parent", "parentkey", "parentid", "parentissue");
        header(Field.COMMENT, "comment", "comments", "dailyupdate", "dailyupdates", "update", "updates", "latestupdate", "remarks", "notes", "statusupdate", "worklog");
        header(Field.DESIGN_PROGRESS, "sfdprogress", "sfdprgoress", "fsdprogress", "designprogress");
        header(Field.DESIGN_VALIDATION, "sfdvalidation", "fsdvalidation", "designvalidation");
        header(Field.DESIGN_END, "sfdend", "fsdend", "designend");
        header(Field.DEV_PROGRESS, "devcompletion", "devprogress", "developmentprogress", "developmentcompletion");
        header(Field.DEV_END, "devenddate", "devend", "developmentend");
        header(Field.CODE_REVIEW, "codereview", "technicalreview", "codereviewstatus");
        header(Field.SIT_PROGRESS, "sit", "sitprogress", "sitcompletion");
        header(Field.UAT_PROGRESS, "uat", "uatprogress", "uatcompletion");
        header(Field.NRT_PROGRESS, "nrt", "nrtprogress", "nonregression", "nonregressiontest");
        header(Field.TEST_END, "testenddate", "testend");
        header(Field.GO_LIVE, "golive", "golivedate");
        header(Field.DELIVERY, "delivery", "dlivery", "deliverydate");
        // Free-text tracker columns that have no Kanso field; their content is kept in the notes of a new Jira.
        header(Field.NOTE, "wo", "workorder", "countryinscope", "country", "impactedfeature", "parameter", "prodchanges",
                "batchimpacted", "evnlot", "rag", "gonogo");

        values(PHASES, Phase.DESIGN, "design", "analysis", "requirement", "requirements", "requirementanalysis",
                "requirementclarification", "backlog", "todo", "open", "new", "created", "planning", "specification",
                "refinement", "ba", "intake");
        values(PHASES, Phase.DEVELOPMENT, "development", "dev", "indev", "indevelopment", "inprogress", "coding",
                "implementation", "wip", "workinprogress", "codereview", "inreview", "rework", "readyfordev",
                "readyfordevelopment", "reopened");
        values(PHASES, Phase.TESTING, "testing", "test", "intest", "intesting", "qa", "inqa", "readyfortest",
                "readyfortesting", "readyforqa", "verification", "sit", "systemtesting", "qatesting", "fixed",
                "readyforretest", "retest", "retesting");
        values(PHASES, Phase.UAT, "uat", "inuat", "readyforuat", "useracceptance", "useracceptancetesting",
                "businessvalidation", "inbusinessvalidation", "customervalidation", "clientvalidation");
        values(PHASES, Phase.READY_FOR_DEPLOYMENT, "readyfordeployment", "readyfordeploy", "readyforrelease",
                "readyforprod", "readyforproduction", "releasecandidate", "deploymentpending", "awaitingdeployment",
                "approvedforrelease");
        values(PHASES, Phase.DEPLOYED, "deployed", "released", "live", "inproduction", "deployedtoprod",
                "deployedtoproduction", "shipped");
        values(PHASES, Phase.CLOSED, "closed", "done", "completed", "complete", "resolved", "finished", "cancelled",
                "canceled", "rejected", "wontdo", "duplicate", "abandoned", "retestedclosed", "retestedandclosed", "verified");

        values(TYPES, JiraType.FEATURE, "feature", "newfeature", "story", "userstory", "epic");
        values(TYPES, JiraType.ENHANCEMENT, "enhancement", "improvement", "changerequest", "cr", "evolution");
        values(TYPES, JiraType.BUG_FIX, "bugfix", "bug", "defect", "fix");
        values(TYPES, JiraType.PRODUCTION_ISSUE, "productionissue", "prodissue", "incident", "productionbug", "hotfix", "production", "support");
        values(TYPES, JiraType.TASK, "task", "subtask", "chore", "technicaltask", "spike");

        values(PRIORITIES, Priority.CRITICAL, "critical", "blocker", "highest", "urgent", "p0", "p1", "sev1", "showstopper");
        values(PRIORITIES, Priority.HIGH, "high", "major", "p2", "sev2", "important");
        values(PRIORITIES, Priority.MEDIUM, "medium", "normal", "moderate", "p3", "sev3", "standard", "default");
        values(PRIORITIES, Priority.LOW, "low", "minor", "trivial", "lowest", "p4", "p5", "sev4");

        values(COMPLEXITIES, Complexity.LOW, "low", "simple", "easy", "s", "xs", "small");
        values(COMPLEXITIES, Complexity.MEDIUM, "medium", "moderate", "normal", "m");
        values(COMPLEXITIES, Complexity.HIGH, "high", "complex", "hard", "difficult", "l", "xl", "large");

        values(TEST_STATUSES, TestStatus.NOT_STARTED, "notstarted", "todo", "pending", "none", "na", "notrun", "tobetested", "notdone");
        values(TEST_STATUSES, TestStatus.IN_PROGRESS, "inprogress", "ongoing", "executing", "running", "started", "partial", "wip");
        values(TEST_STATUSES, TestStatus.PASSED, "passed", "pass", "ok", "done", "completed", "signedoff", "success", "successful");
        values(TEST_STATUSES, TestStatus.FAILED, "failed", "fail", "failing", "ko");

        values(VALIDATIONS, ValidationStatus.NOT_STARTED, "notstarted", "pending", "todo", "na", "notrequired", "none", "waiting");
        values(VALIDATIONS, ValidationStatus.IN_PROGRESS, "inprogress", "ongoing", "inreview", "started", "underreview");
        values(VALIDATIONS, ValidationStatus.VALIDATED, "validated", "approved", "accepted", "done", "ok", "passed", "signedoff", "complete", "completed");
        values(VALIDATIONS, ValidationStatus.REJECTED, "rejected", "failed", "notaccepted", "changesrequested", "refused", "ko");

        for (Phase v : Phase.values()) PHASES.putIfAbsent(normalise(v.name()), v);
        for (JiraType v : JiraType.values()) TYPES.putIfAbsent(normalise(v.name()), v);
        for (Priority v : Priority.values()) PRIORITIES.putIfAbsent(normalise(v.name()), v);
        for (Complexity v : Complexity.values()) COMPLEXITIES.putIfAbsent(normalise(v.name()), v);
        for (TestStatus v : TestStatus.values()) TEST_STATUSES.putIfAbsent(normalise(v.name()), v);
        for (ValidationStatus v : ValidationStatus.values()) VALIDATIONS.putIfAbsent(normalise(v.name()), v);
    }

    private ImportMapping() {}

    private static void header(Field field, String... names) {
        for (String name : names) {
            HEADERS.put(name, field);
        }
    }

    private static <T> void values(Map<String, T> map, T value, String... names) {
        for (String name : names) {
            map.put(name, value);
        }
    }

    static String normalise(String text) {
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    static Field fieldFor(String header) {
        String key = normalise(header);
        Field field = HEADERS.get(key);
        if (field != null) {
            return field;
        }
        // "Preprod Environment of <product>" names the product, and "VCO JIRA" or "NRM Jira" name a tracker's own key column.
        if (key.startsWith("preprodenvironment")) {
            return Field.NOTE;
        }
        return key.length() <= 20 && (key.endsWith("jira") || key.endsWith("jiraid") || key.endsWith("jirakey")) ? Field.KEY : null;
    }

    static <T> T lookup(Map<String, T> map, String text) {
        return map.get(normalise(text));
    }

    // ---------- dates and numbers ----------

    private static final Pattern ISO_DATE_PREFIX = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}.*");
    private static final Pattern ISO_MONTH = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private static final List<DateTimeFormatter> DATE_FORMATS = Stream.of(
                    "d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "d/M/uu", "d-MMM-uuuu", "d MMM uuuu", "d MMMM uuuu",
                    "MMM d, uuuu", "MMMM d, uuuu", "uuuu/M/d", "uuuu.M.d")
            .map(ImportMapping::formatter).toList();

    private static final List<DateTimeFormatter> MONTH_FORMATS = Stream.of(
                    "M/uuuu", "uuuu/M", "MMM uuuu", "MMMM uuuu", "MMM-uuuu", "MMMM-uuuu", "MMM-uu", "uuuu-M")
            .map(ImportMapping::formatter).toList();

    private static DateTimeFormatter formatter(String pattern) {
        return new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern)
                .toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    }

    /** ISO (yyyy-MM-dd) first, then day-first formats such as 31/12/2026 and 31-Dec-2026. */
    static LocalDate parseDate(String text) {
        String value = text.trim();
        if (ISO_DATE_PREFIX.matcher(value).matches()) {
            return LocalDate.parse(value.substring(0, 10));
        }
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, format);
            } catch (RuntimeException ignored) {
                // try the next format
            }
        }
        throw new IllegalArgumentException("Unrecognised date: " + text);
    }

    static YearMonth parseMonth(String text) {
        String value = text.trim();
        if (ISO_MONTH.matcher(value).matches()) {
            return YearMonth.parse(value);
        }
        for (DateTimeFormatter format : MONTH_FORMATS) {
            try {
                return YearMonth.parse(value, format);
            } catch (RuntimeException ignored) {
                // try the next format
            }
        }
        return YearMonth.from(parseDate(value));
    }

    /** Accepts "2,5", "12h" and "60%". Throws NumberFormatException for anything else. */
    static double parseDecimal(String text) {
        String value = text.replace("%", "").replace("h", "").replace("H", "").replace(" ", "").replace("\u00a0", "");
        value = value.indexOf(',') >= 0 && value.indexOf('.') < 0 ? value.replace(',', '.') : value.replace(",", "");
        double number = Double.parseDouble(value);
        if (!Double.isFinite(number)) {
            throw new NumberFormatException("Not a finite number: " + text);
        }
        return number;
    }
}
