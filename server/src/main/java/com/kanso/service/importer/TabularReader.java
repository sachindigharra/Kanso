package com.kanso.service.importer;

import com.kanso.web.ApiException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads an uploaded .csv or .xlsx file into rows of trimmed text cells. */
public final class TabularReader {

    /** A row with its 1-based position in the file, so messages match what the user sees in Excel. */
    public record Row(int number, List<String> cells) {
        public boolean isBlank() {
            return cells.stream().allMatch(String::isBlank);
        }
    }

    /** One worksheet. A CSV file is a single sheet named after the file (without its extension). */
    public record Sheet(String name, List<Row> rows) {}

    /** Hard stop for files with far more physical rows than the import accepts. */
    private static final int MAX_PHYSICAL_ROWS = 20_000;

    static {
        // Zip-bomb guard for workbooks: refuse any single part that expands beyond 200 MB.
        ZipSecureFile.setMaxEntrySize(200L * 1024 * 1024);
    }

    private TabularReader() {}

    public static List<Sheet> read(String fileName, byte[] content) {
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (name.endsWith(".xls")) {
            throw ApiException.badRequest("Legacy .xls files are not supported. Save the file as .xlsx or .csv and upload it again.");
        }
        boolean zip = content.length > 3 && content[0] == 'P' && content[1] == 'K' && content[2] == 3 && content[3] == 4;
        if (name.endsWith(".xlsx")) {
            if (!zip) {
                throw ApiException.badRequest("The file is not a valid .xlsx workbook");
            }
            return readXlsx(content);
        }
        if (name.endsWith(".csv")) {
            if (zip) {
                throw ApiException.badRequest("The file looks like an Excel workbook. Rename it to .xlsx");
            }
            return List.of(new Sheet(baseName(fileName), readCsv(content)));
        }
        throw ApiException.badRequest("Unsupported file type. Upload an .xlsx or .csv file.");
    }

    private static String baseName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    // ---------- CSV ----------

    private static List<Row> readCsv(byte[] content) {
        String text = decode(content);
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(detectDelimiter(text))
                .setIgnoreEmptyLines(false)
                .setTrim(true)
                .get();
        List<Row> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            for (CSVRecord record : parser) {
                List<String> cells = new ArrayList<>(record.size());
                record.forEach(cells::add);
                rows.add(new Row((int) record.getRecordNumber(), cells));
                if (rows.size() > MAX_PHYSICAL_ROWS) {
                    throw tooManyRows();
                }
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("The CSV file is malformed. Check quotes and delimiters.");
        }
        return rows;
    }

    /** UTF-8 (with or without BOM), falling back to Windows-1252 which is what Excel writes for "CSV (comma delimited)". */
    private static String decode(byte[] content) {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException e) {
            text = new String(content, Charset.forName("windows-1252"));
        }
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    /** Excel in many locales writes ';' or tab instead of ','. Picks the most frequent one in the first lines. */
    private static char detectDelimiter(String text) {
        int comma = 0;
        int semicolon = 0;
        int tab = 0;
        int lines = 0;
        boolean quoted = false;
        for (int i = 0; i < text.length() && lines < 5; i++) {
            char c = text.charAt(i);
            if (c == '"') {
                quoted = !quoted;
            } else if (!quoted) {
                switch (c) {
                    case ',' -> comma++;
                    case ';' -> semicolon++;
                    case '\t' -> tab++;
                    case '\n' -> lines++;
                    default -> { }
                }
            }
        }
        if (semicolon > comma && semicolon >= tab) {
            return ';';
        }
        if (tab > comma && tab > semicolon) {
            return '\t';
        }
        return ',';
    }

    // ---------- XLSX ----------

    private static List<Sheet> readXlsx(byte[] content) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            List<Sheet> sheets = new ArrayList<>();
            int total = 0;
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(i);
                if (workbook.isSheetHidden(i) || workbook.isSheetVeryHidden(i) || sheet.getPhysicalNumberOfRows() == 0) {
                    continue;
                }
                List<Row> rows = new ArrayList<>();
                for (org.apache.poi.ss.usermodel.Row row : sheet) {
                    int last = Math.max(row.getLastCellNum(), 0);
                    List<String> cells = new ArrayList<>(last);
                    for (int c = 0; c < last; c++) {
                        cells.add(cellText(row.getCell(c)));
                    }
                    rows.add(new Row(row.getRowNum() + 1, cells));
                    if (++total > MAX_PHYSICAL_ROWS) {
                        throw tooManyRows();
                    }
                }
                sheets.add(new Sheet(sheet.getSheetName(), rows));
            }
            return sheets;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("The Excel file could not be read. Make sure it is a valid, unprotected .xlsx workbook.");
        }
    }

    private static String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        return switch (type) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> numeric(cell);
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    /** Dates become ISO yyyy-MM-dd, percent-formatted cells become 0-100, and whole numbers lose the ".0". */
    private static String numeric(Cell cell) {
        if (DateUtil.isCellDateFormatted(cell)) {
            LocalDateTime date = cell.getLocalDateTimeCellValue();
            return date == null ? "" : date.toLocalDate().toString();
        }
        double value = cell.getNumericCellValue();
        String format = cell.getCellStyle().getDataFormatString();
        if (format != null && format.contains("%")) {
            value *= 100;
        }
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static ApiException tooManyRows() {
        return ApiException.badRequest("The file has too many rows. Split it into smaller files.");
    }
}
