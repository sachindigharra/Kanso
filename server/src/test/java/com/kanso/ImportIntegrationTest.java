package com.kanso;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:kanso-test-import;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
class ImportIntegrationTest extends ApiTestSupport {

    private static final String URL = "/api/imports/jira";

    /** Semicolon separated like Excel in French locales; covers every kind of row the importer must judge. */
    private static final String TRACKER = """
            Jira ID;Title;Type;Priority;Status;Project;Month;Due Date;Progress %;Developer;Business Validation
            SC-1545;Customer address validation;Feature;High;In Progress;Order Platform;2026-11;15/12/2026;40%;Dev Kumar;Not started
            SC-1546;Invoice export;Bug;P2;Testing;Order Platform;2026-11;2026-11-30;80;Diana Coder;In progress
            ORD-101;;;;Development;;;;50;;
            SC-1547;Bad status row;Task;Low;Waiting for client;Order Platform;;;;;
            SC-1548;Unknown project;Task;Low;Design;Atlantis;;;;;
            SC-1545;Duplicate key;Task;Low;Design;Order Platform;;;;;
            SC-1549;Bad date;Task;Low;Design;Order Platform;;31/02/2026;;;
            ../../etc;Path key;Task;Low;Design;Order Platform;;;;;
            SC-1550;Unknown dev;Task;Low;Design;Order Platform;;;;Nobody;
            """;

    private JsonNode importCsv(String token, String csv, boolean dryRun, String... extraParams) throws Exception {
        String[] params = new String[2 + extraParams.length];
        params[0] = "dryRun";
        params[1] = String.valueOf(dryRun);
        System.arraycopy(extraParams, 0, params, 2, extraParams.length);
        String response = upload(token, URL, "tracker.csv", csv.getBytes(StandardCharsets.UTF_8), params)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    private Map<String, JsonNode> jirasByKey(String token) throws Exception {
        Map<String, JsonNode> result = new HashMap<>();
        getJson(token, "/api/jiras").forEach(j -> result.put(j.get("jiraKey").asText(), j));
        return result;
    }

    private static JsonNode row(JsonNode report, int number) {
        for (JsonNode row : report.get("rows")) {
            if (row.get("row").asInt() == number) {
                return row;
            }
        }
        throw new AssertionError("No result for row " + number);
    }

    @Test
    void dryRunReportsEveryRowAndSavesNothing() throws Exception {
        String admin = login("admin@kanso.io");
        JsonNode report = importCsv(admin, TRACKER, true);

        assertTrue(report.get("dryRun").asBoolean());
        assertEquals(9, report.get("totalRows").asInt());
        assertEquals(3, report.get("created").asInt());
        assertEquals(1, report.get("updated").asInt());
        assertEquals(5, report.get("failed").asInt());
        assertEquals(1, report.get("warnings").asInt());
        assertEquals(0, report.get("ignoredColumns").size(), "every header of the file is recognised");

        assertEquals("CREATE", row(report, 2).get("action").asText());
        assertEquals("UPDATE", row(report, 4).get("action").asText());
        assertEquals(2, row(report, 4).get("changes").asInt());
        assertTrue(row(report, 5).get("errors").toString().contains("Unrecognised status 'Waiting for client'"));
        assertTrue(row(report, 6).get("errors").toString().contains("Unknown project 'Atlantis'"));
        assertTrue(row(report, 7).get("errors").toString().contains("already used on row 2"));
        assertTrue(row(report, 8).get("errors").toString().contains("31/02/2026"));
        assertTrue(row(report, 9).get("errors").toString().contains("Invalid Jira ID"));
        assertTrue(row(report, 10).get("warnings").toString().contains("Nobody"));

        Map<String, JsonNode> jiras = jirasByKey(admin);
        assertFalse(jiras.containsKey("SC-1545"), "a dry run must not create anything");
        assertEquals("DESIGN", jiras.get("ORD-101").get("phase").asText());
        assertEquals(25, jiras.get("ORD-101").get("progressPercent").asInt());
    }

    @Test
    void importCreatesAndUpdatesJiraAndIsRepeatable() throws Exception {
        String admin = login("admin@kanso.io");
        JsonNode report = importCsv(admin, TRACKER, false);
        assertFalse(report.get("dryRun").asBoolean());
        assertEquals(3, report.get("created").asInt());
        assertEquals(1, report.get("updated").asInt());

        Map<String, JsonNode> jiras = jirasByKey(admin);
        JsonNode created = jiras.get("SC-1545");
        assertEquals("FEATURE", created.get("type").asText());
        assertEquals("HIGH", created.get("priority").asText());
        assertEquals("DEVELOPMENT", created.get("phase").asText());
        assertEquals(40, created.get("progressPercent").asInt());
        assertEquals("2026-12-15", created.get("dueDate").asText());
        assertEquals("Dev Kumar", created.get("assignedDeveloper").get("name").asText());
        assertEquals("IN_PROGRESS", created.get("devStatus").asText(), "section statuses follow the imported phase");

        JsonNode second = jiras.get("SC-1546");
        assertEquals("BUG_FIX", second.get("type").asText());
        assertEquals("HIGH", second.get("priority").asText(), "P2 maps to High");
        assertEquals("TESTING", second.get("phase").asText());
        assertEquals("IN_PROGRESS", second.get("businessValidationStatus").asText());
        assertEquals("Diana Coder", second.get("assignedDeveloper").get("name").asText());

        JsonNode updated = jiras.get("ORD-101");
        assertEquals("DEVELOPMENT", updated.get("phase").asText());
        assertEquals(50, updated.get("progressPercent").asInt());
        assertEquals("Customer address validation", updated.get("title").asText(), "empty cells never clear data");
        assertFalse(jiras.containsKey("SC-1547") || jiras.containsKey("SC-1548") || jiras.containsKey("SC-1549"));

        String trail = getJson(admin, "/api/jiras/" + updated.get("id").asLong() + "/audit").toString();
        assertTrue(trail.contains("PHASE_CHANGED") && trail.contains("progressPercent"), "imported changes are audited");
        assertTrue(getJson(admin, "/api/audit?limit=50").toString().contains("JIRA_IMPORT"));

        JsonNode again = importCsv(admin, TRACKER, false);
        assertEquals(0, again.get("created").asInt());
        assertEquals(0, again.get("updated").asInt());
        assertEquals(4, again.get("unchanged").asInt());
        assertEquals(5, again.get("failed").asInt());
    }

    @Test
    void templateIsAcceptedByTheImporter() throws Exception {
        String admin = login("admin@kanso.io");
        byte[] template = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get(URL + "/template.csv").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn().getResponse().getContentAsByteArray();

        JsonNode report = json.readTree(upload(admin, URL, "template.csv", template, "dryRun", "true")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(0, report.get("ignoredColumns").size(), report.get("ignoredColumns").toString());
        assertEquals(0, report.get("failed").asInt(), report.toString());
        assertEquals(2, report.get("created").asInt());
        assertEquals(0, report.get("warnings").asInt());
    }

    @Test
    void onlyAdminsCanImport() throws Exception {
        String dev = login("dev@kanso.io");
        upload(dev, URL, "tracker.csv", TRACKER.getBytes(StandardCharsets.UTF_8)).andExpect(status().isForbidden());
        getRaw(dev, URL + "/template.csv").andExpect(status().isForbidden());
        upload(null, URL, "tracker.csv", TRACKER.getBytes(StandardCharsets.UTF_8)).andExpect(status().isUnauthorized());
    }

    @Test
    void unsupportedOrBrokenFilesAreRejected() throws Exception {
        String admin = login("admin@kanso.io");
        byte[] ole = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, 0, 0, 0, 0};
        upload(admin, URL, "old.xls", ole).andExpect(status().isBadRequest());
        upload(admin, URL, "notes.txt", "Jira ID\nSC-1".getBytes(StandardCharsets.UTF_8)).andExpect(status().isBadRequest());
        upload(admin, URL, "fake.xlsx", "Jira ID;Title".getBytes(StandardCharsets.UTF_8)).andExpect(status().isBadRequest());
        upload(admin, URL, "empty.csv", new byte[0]).andExpect(status().isBadRequest());
        upload(admin, URL, "tracker.csv", TRACKER.getBytes(StandardCharsets.UTF_8), "month", "2026-13").andExpect(status().isBadRequest());
        mvc.perform(multipart(URL).header("Authorization", admin)).andExpect(status().isBadRequest());
    }

    @Test
    void fileWithoutAJiraIdColumnIsReportedAsFileError() throws Exception {
        String admin = login("admin@kanso.io");
        JsonNode report = importCsv(admin, "Title;Status\nSomething;Design\n", false);
        assertEquals(1, report.get("fileErrors").size());
        assertEquals(0, report.get("created").asInt());
    }

    @Test
    void defaultProjectAndMonthFillGapsInTheFile() throws Exception {
        String admin = login("admin@kanso.io");
        String csv = "Key,Summary,Status\nSC-3000,No project column,Design\n";
        JsonNode missing = importCsv(admin, csv, true);
        assertTrue(missing.get("rows").get(0).get("errors").toString().contains("No project"));

        long project = getJson(admin, "/api/projects").get(0).get("id").asLong();
        JsonNode report = importCsv(admin, csv, false, "projectId", String.valueOf(project), "month", "2026-12");
        assertEquals(1, report.get("created").asInt());
        JsonNode jira = jirasByKey(admin).get("SC-3000");
        assertEquals("2026-12", jira.get("month").asText());
        assertEquals("Order Platform", jira.get("project").get("name").asText());
    }

    @Test
    void windows1252CsvFromExcelIsDecodedCorrectly() throws Exception {
        String admin = login("admin@kanso.io");
        String csv = "Jira ID;Title;Status;Project\nSC-4000;Évaluation des coûts;Design;Order Platform\n";
        String response = upload(admin, URL, "excel.csv", csv.getBytes(Charset.forName("windows-1252")), "dryRun", "false")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, json.readTree(response).get("created").asInt());
        assertEquals("Évaluation des coûts", jirasByKey(admin).get("SC-4000").get("title").asText());
    }

    @Test
    void excelWorkbookIsImportedWithDatesPercentagesAndTitleRows() throws Exception {
        String admin = login("admin@kanso.io");
        byte[] workbook;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Tracker");
            sheet.createRow(0).createCell(0).setCellValue("Delivery tracker - December");
            Row header = sheet.createRow(2);
            String[] titles = {"Jira ID", "Title", "Due Date", "Progress %", "Story Points", "Project", "Status"};
            for (int i = 0; i < titles.length; i++) {
                header.createCell(i).setCellValue(titles[i]);
            }
            CellStyle date = wb.createCellStyle();
            date.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            CellStyle percent = wb.createCellStyle();
            percent.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("0%"));
            Row data = sheet.createRow(3);
            data.createCell(0).setCellValue("SC-2001");
            data.createCell(1).setCellValue("Imported from Excel");
            data.createCell(2).setCellValue(LocalDate.of(2026, 12, 31));
            data.getCell(2).setCellStyle(date);
            data.createCell(3).setCellValue(0.6);
            data.getCell(3).setCellStyle(percent);
            data.createCell(4).setCellValue(5);
            data.createCell(5).setCellValue("Order Platform");
            data.createCell(6).setCellValue("Testing");
            wb.write(out);
            workbook = out.toByteArray();
        }
        String response = mvc.perform(multipart(URL)
                        .file(new MockMultipartFile("file", "tracker.xlsx", MediaType.APPLICATION_OCTET_STREAM_VALUE, workbook))
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode report = json.readTree(response);
        assertEquals(1, report.get("created").asInt(), response);

        JsonNode jira = jirasByKey(admin).get("SC-2001");
        assertEquals("2026-12-31", jira.get("dueDate").asText());
        assertEquals(60, jira.get("progressPercent").asInt());
        assertEquals(5, jira.get("storyPoints").asInt());
        assertEquals("TESTING", jira.get("phase").asText());
    }

    // ---------- release trackers ----------

    /**
     * A release tracker as teams keep it in Excel: stage columns instead of a status, free-text people, a dated comment
     * log, a section title and repeated header between tables, an annotated key, a link row and a second table.
     */
    private static final String RELEASE_TRACKER = """
            WO,Jira Type,JIRA,Description,Feature Delivery,CRITICAL,Version,Release,RAG,SFD % Prgoress,Dev Completion %,SIT %,UAT %,NRT%,Go Live,Assignee,Comment
            CAP-1,Defect,TRK-101,Totals are wrong,Rounding is applied twice,Major,2.1.0,May,Amber,100%,100%,100%,100%,100%,20-May,"BA: Bruno
            Dev: Dev Kumar
            Tester: Tara","18/05: NRT completed
            13-05: Final build pending
            - retest needed
            05/05: UAT started"
            ,NCCS WISE,TRK-102 (Legal),Rounding check,,Minor,,May,,NA,NA,NA,NA,NA,,"Diana, Zed",10/05: UAT in progress
            Defect List
            WO,Jira Type,JIRA,Description,Feature Delivery,CRITICAL,Version,Release,RAG,SFD % Prgoress,Dev Completion %,SIT %,UAT %,NRT%,Go Live,Assignee,Comment
            ,,https://jira.example.test/browse/TRK-103,,,,,,,100%,40%
            Defect ID,Defect Description,Parent Jira,Version,Status,Comments
            TRK-201,Rounding defect,TRK-101,2.1.1,Fix delivered and closed,Deployed in pp2 on the 4th
            """;

    /** The year in the file name keeps every date in the past, so the outcome does not depend on the day the test runs. */
    private static final String TRACKER_FILE = "Release tracker (May Release 2020).csv";

    private JsonNode importNamed(String token, String fileName, String csv, boolean dryRun, String... extraParams) throws Exception {
        String[] params = new String[2 + extraParams.length];
        params[0] = "dryRun";
        params[1] = String.valueOf(dryRun);
        System.arraycopy(extraParams, 0, params, 2, extraParams.length);
        String response = upload(token, URL, fileName, csv.getBytes(StandardCharsets.UTF_8), params)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    private String projectId(String token) throws Exception {
        return getJson(token, "/api/projects").get(0).get("id").asText();
    }

    @Test
    void releaseTrackerIsReadFromStageColumnsPeopleAndCommentLog() throws Exception {
        String admin = login("admin@kanso.io");
        String project = projectId(admin);

        JsonNode check = importNamed(admin, TRACKER_FILE, RELEASE_TRACKER, true, "projectId", project);
        assertEquals(0, check.get("fileErrors").size(), check.toString());
        assertEquals(4, check.get("totalRows").asInt(), check.toString());
        assertEquals(4, check.get("created").asInt(), check.toString());
        assertEquals(0, check.get("failed").asInt(), check.toString());
        assertEquals(3, check.get("ignoredRows").asInt(), "a section title, a repeated header and the header of a second table");
        assertTrue(check.get("notes").toString().contains("2020-05"), "the tracking month comes from the file name");
        assertTrue(check.get("notes").toString().contains("Zed"), "people nobody matches are named once for the whole file");
        assertFalse(jirasByKey(admin).containsKey("TRK-101"), "a check saves nothing");

        importNamed(admin, TRACKER_FILE, RELEASE_TRACKER, false, "projectId", project);
        Map<String, JsonNode> jiras = jirasByKey(admin);

        JsonNode first = jiras.get("TRK-101");
        assertEquals("Totals are wrong", first.get("title").asText(), "Description is the title when there is no Title column");
        assertEquals("Rounding is applied twice", first.get("description").asText());
        assertEquals("HIGH", first.get("priority").asText(), "CRITICAL: Major");
        assertEquals("BUG_FIX", first.get("type").asText());
        assertEquals("May (2.1.0)", first.get("releaseName").asText());
        assertEquals("2020-05", first.get("month").asText());
        assertEquals("DEPLOYED", first.get("phase").asText(), "every stage is done and the go-live date has passed");
        assertEquals(100, first.get("progressPercent").asInt());
        assertEquals("2020-05-20", first.get("dueDate").asText());
        assertEquals("VALIDATED", first.get("businessValidationStatus").asText());
        assertEquals("Bruno Analyst", first.get("assignedBa").get("name").asText());
        assertEquals("Dev Kumar", first.get("assignedDeveloper").get("name").asText());
        assertEquals("Tara Tester", first.get("assignedTester").get("name").asText());
        assertTrue(first.get("businessInfo").asText().contains("RAG: Amber"));

        JsonNode second = jiras.get("TRK-102");
        assertEquals("Rounding check", second.get("title").asText(), "the key is taken out of 'TRK-102 (Legal)'");
        assertEquals("LOW", second.get("priority").asText(), "CRITICAL: Minor");
        assertEquals("UAT", second.get("phase").asText(), "no stage is readable, so the latest comment decides");
        assertEquals(70, second.get("progressPercent").asInt());
        assertEquals("Diana Coder", second.get("assignedDeveloper").get("name").asText(), "a first name that belongs to one developer");
        String notes = second.get("businessInfo").asText();
        assertTrue(notes.contains("Category: NCCS WISE") && notes.contains("TRK-102 (Legal)") && notes.contains("Zed"), notes);

        JsonNode link = jiras.get("TRK-103");
        assertEquals("TRK-103", link.get("title").asText(), "a link row without a title uses its key");
        assertEquals("DEVELOPMENT", link.get("phase").asText());
        assertEquals(32, link.get("progressPercent").asInt());

        JsonNode defect = jiras.get("TRK-201");
        assertEquals("Rounding defect", defect.get("title").asText(), "the second table is read with its own header");
        assertEquals("BUG_FIX", defect.get("type").asText());
        assertEquals("CLOSED", defect.get("phase").asText(), "'Fix delivered and closed' is read as closed");
        assertEquals("2.1.1", defect.get("releaseName").asText());
        assertTrue(defect.get("businessInfo").asText().contains("Parent Jira: TRK-101"));

        JsonNode history = getJson(admin, "/api/jiras/" + first.get("id").asLong() + "/worklogs");
        assertEquals(3, history.size());
        assertEquals("2020-05-18", history.get(0).get("entryDate").asText(), "newest first");
        assertEquals("NRT completed", history.get(0).get("comments").asText());
        assertEquals("Final build pending\n- retest needed", history.get(1).get("comments").asText());
        assertEquals("2020-05-05", history.get(2).get("entryDate").asText());
        history.forEach(entry -> assertTrue(entry.get("imported").asBoolean()));
        assertEquals(1, getJson(admin, "/api/jiras/" + second.get("id").asLong() + "/worklogs").size());
    }

    @Test
    void importingTheSameTrackerAgainChangesNothingAndAddsNoTimelineEntries() throws Exception {
        String admin = login("admin@kanso.io");
        String project = projectId(admin);
        String csv = RELEASE_TRACKER.replace("TRK-", "RPT-");
        importNamed(admin, TRACKER_FILE, csv, false, "projectId", project);
        long id = jiraId(admin, "RPT-101");
        int entries = getJson(admin, "/api/jiras/" + id + "/worklogs").size();
        assertEquals(3, entries);

        JsonNode again = importNamed(admin, TRACKER_FILE, csv, false, "projectId", project);
        assertEquals(0, again.get("created").asInt(), again.toString());
        assertEquals(0, again.get("updated").asInt(), again.toString());
        assertEquals(4, again.get("unchanged").asInt(), again.toString());
        assertEquals(entries, getJson(admin, "/api/jiras/" + id + "/worklogs").size());

        String newer = csv.replace("18/05: NRT completed", "19/05: Released\n18/05: NRT completed");
        JsonNode grown = importNamed(admin, TRACKER_FILE, newer, false, "projectId", project);
        assertEquals(1, grown.get("updated").asInt(), "a new comment line is picked up");
        assertEquals(entries + 1, getJson(admin, "/api/jiras/" + id + "/worklogs").size());
    }

    @Test
    void importedHistoryIsNotRecentActivityAndCreditsNobody() throws Exception {
        String admin = login("admin@kanso.io");
        importNamed(admin, TRACKER_FILE, RELEASE_TRACKER.replace("TRK-", "ACT-"), false, "projectId", projectId(admin));

        assertFalse(getJson(admin, "/api/worklogs/recent").toString().contains("ACT-"), "history is not recent activity");
        JsonNode summary = getJson(admin, "/api/reports/monthly?month=2020-05").get("summary");
        assertTrue(summary.get("updates").asInt() >= 4, summary.toString());
        assertEquals(0, summary.get("activeContributors").asInt(), "the importing admin is not credited with the imported history");
        assertEquals("Imported", jirasByKey(admin).get("ACT-101").get("latestUpdate").get("author").asText());
    }

    @Test
    void everySheetOfAWorkbookIsReadAndNamesItsTrackingMonth() throws Exception {
        String admin = login("admin@kanso.io");
        byte[] workbook;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String[][] sheets = {{"March Release 2020", "WBK-1", "First sheet"}, {"April Release 2020", "WBK-2", "Second sheet"}};
            for (String[] s : sheets) {
                Sheet sheet = wb.createSheet(s[0]);
                String[] titles = {"Jira", "Description", "Dev Completion %"};
                Row header = sheet.createRow(0);
                for (int i = 0; i < titles.length; i++) {
                    header.createCell(i).setCellValue(titles[i]);
                }
                Row data = sheet.createRow(1);
                data.createCell(0).setCellValue(s[1]);
                data.createCell(1).setCellValue(s[2]);
                data.createCell(2).setCellValue("100%");
            }
            wb.createSheet("Summary").createRow(0).createCell(0).setCellValue("Totals only");
            wb.write(out);
            workbook = out.toByteArray();
        }
        String response = mvc.perform(multipart(URL)
                        .file(new MockMultipartFile("file", "tracker.xlsx", MediaType.APPLICATION_OCTET_STREAM_VALUE, workbook))
                        .param("projectId", projectId(admin))
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode report = json.readTree(response);
        assertEquals(2, report.get("created").asInt(), response);
        assertTrue(report.get("notes").toString().contains("'Summary' was skipped"), response);
        assertEquals("March Release 2020", row(report, 2).get("sheet").asText());

        Map<String, JsonNode> jiras = jirasByKey(admin);
        assertEquals("2020-03", jiras.get("WBK-1").get("month").asText());
        assertEquals("2020-04", jiras.get("WBK-2").get("month").asText());
        assertEquals("TESTING", jiras.get("WBK-1").get("phase").asText(), "development finished, testing not started");
    }

    @Test
    void valuesWorkedOutFromStagesNeverMoveAJiraBackwards() throws Exception {
        String admin = login("admin@kanso.io");
        String project = projectId(admin);
        String header = "Jira,Description,Dev Completion %,SIT %,UAT %\n";
        importCsv(admin, header + "BWD-1,Backwards check,100%,100%,50%\n", false, "projectId", project);
        JsonNode first = jirasByKey(admin).get("BWD-1");
        assertEquals("UAT", first.get("phase").asText());
        assertEquals(80, first.get("progressPercent").asInt());

        JsonNode older = importCsv(admin, header + "BWD-1,Backwards check,100%,40%,\n", false, "projectId", project);
        assertEquals(1, older.get("unchanged").asInt(), "an older sheet changes nothing: " + older);
        JsonNode kept = jirasByKey(admin).get("BWD-1");
        assertEquals("UAT", kept.get("phase").asText());
        assertEquals(80, kept.get("progressPercent").asInt());
        assertEquals("PASSED", kept.get("testCaseStatus").asText());

        importCsv(admin, header + "BWD-1,Backwards check,100%,100%,100%\n", false, "projectId", project);
        assertEquals("READY_FOR_DEPLOYMENT", jirasByKey(admin).get("BWD-1").get("phase").asText(), "moving forward still works");
    }
}
