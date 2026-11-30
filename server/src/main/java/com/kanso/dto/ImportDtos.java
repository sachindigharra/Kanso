package com.kanso.dto;

import java.util.List;

public final class ImportDtos {

    private ImportDtos() {}

    /**
     * Outcome for one spreadsheet row. action is CREATE, UPDATE, UNCHANGED or ERROR; for a dry run it describes
     * what would happen. changes counts the fields an update touches. sheet is set for workbooks with several sheets,
     * notes say what the importer worked out (phase, progress, timeline entries) for tracker rows.
     */
    public record RowResult(String sheet, int row, String jiraKey, String action, int changes, List<String> errors,
                            List<String> warnings, List<String> notes) {}

    /** ignoredRows counts repeated header rows and section titles skipped between tables; notes are file-level remarks. */
    public record ImportReport(
            String fileName,
            boolean dryRun,
            int totalRows,
            int created,
            int updated,
            int unchanged,
            int failed,
            int warnings,
            int ignoredRows,
            List<String> ignoredColumns,
            List<String> fileErrors,
            List<String> notes,
            List<RowResult> rows) {}
}
