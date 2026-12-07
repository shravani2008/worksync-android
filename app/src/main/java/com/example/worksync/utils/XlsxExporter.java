package com.example.worksync.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import com.example.worksync.data.model.AttendanceRecord;
import com.example.worksync.data.model.PayrollRecord;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pure-Java OOXML (.xlsx) spreadsheet exporter with auto-fitted column widths,
 * wrapped text, dynamic row heights, frozen headers, and UTF-8 support.
 */
public final class XlsxExporter {

    private static final String XLSX_MIME =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private XlsxExporter() {}

    public static final class WorkbookResult {
        private final byte[] bytes;
        private final int[] columnWidths;

        public WorkbookResult(byte[] bytes, int[] columnWidths) {
            this.bytes = bytes;
            this.columnWidths = columnWidths;
        }

        public byte[] getBytes() { return bytes; }
        public int[] getColumnWidths() { return columnWidths; }
    }

    public static void exportAttendanceToXlsx(@NonNull Context context,
                                              @NonNull List<AttendanceRecord> records,
                                              @NonNull String fileName,
                                              @NonNull String periodTitle) {
        List<String> headers = Arrays.asList(
                "Attendance ID",
                "Intern ID",
                "Student Name",
                "Department",
                "Date",
                "Check-In Time",
                "Check-Out Time",
                "Working Minutes",
                "Working Hours",
                "Work Type",
                "Hourly Rate (₹)",
                "Daily Pay (₹)",
                "Status",
                "Manual Correction",
                "Correction Reason"
        );

        List<List<Object>> rows = new ArrayList<>();
        for (AttendanceRecord r : records) {
            double hrs = r.getTotalHours();
            double rate = r.getApplicableHourlyRate() > 0 ? r.getApplicableHourlyRate() : Constants.DEFAULT_HOURLY_RATE;
            double dailyPay = roundTwo(hrs * rate);
            rows.add(Arrays.asList(
                    nonNull(r.getAttendanceId()),
                    nonNull(r.getInternId()),
                    r.getInternName() != null ? r.getInternName() : "Student",
                    r.getDepartmentId() != null ? r.getDepartmentId() : "General",
                    nonNull(r.getDate()),
                    DateTimeUtils.formatTime(r.getCheckInTime()),
                    DateTimeUtils.formatTime(r.getCheckOutTime()),
                    r.getTotalMinutes(),
                    roundTwo(hrs),
                    r.getFormattedWorkSummary(),
                    roundTwo(rate),
                    dailyPay,
                    nonNull(r.getStatus()),
                    r.isCorrected() ? "Yes" : "No",
                    r.getCorrectionReason() != null && !r.getCorrectionReason().trim().isEmpty()
                            ? r.getCorrectionReason().trim() : "-"
            ));
        }

        String title = "Student Welfare Foundation • WorkSync Attendance Report (" + periodTitle + ")";
        WorkbookResult result = buildFormattedXlsx(
                "Attendance Log", title, headers, rows, new HashSet<>(Arrays.asList(7, 8, 10, 11)), null);

        saveAndShareXlsx(context, result.getBytes(), fileName, "Share Attendance Excel Report");
    }

    public static void exportPayrollToXlsx(@NonNull Context context,
                                           @NonNull List<PayrollRecord> records,
                                           @NonNull String fileName,
                                           @NonNull String periodTitle) {
        List<String> headers = Arrays.asList(
                "Payroll ID",
                "Intern ID",
                "Student Name",
                "Department",
                "Period",
                "Total Days Worked",
                "Total Hours Worked",
                "Avg Hours / Day",
                "Effective Rate (₹)",
                "Gross Earnings (₹)",
                "Adjustments (₹)",
                "Adjustment Reason",
                "Net Payable (₹)",
                "Payroll Status",
                "Payment Status",
                "Payment Reference",
                "Payment Date",
                "Work Type Breakdown"
        );

        int sumDays = 0;
        double sumHours = 0.0;
        double sumGross = 0.0;
        double sumAdj = 0.0;
        double sumNet = 0.0;

        List<List<Object>> rows = new ArrayList<>();
        for (PayrollRecord r : records) {
            int days = r.getTotalAttendanceDays();
            double hours = roundTwo(r.getTotalWorkingHours());
            double avgHrs = r.getAverageWorkingHoursPerDay();
            double rate = roundTwo(r.getHourlyRate());
            double gross = roundTwo(r.getGrossEarnings());
            double adj = roundTwo(r.getAdjustments());
            double net = roundTwo(r.getFinalPayableAmount());

            sumDays += days;
            sumHours += hours;
            sumGross += gross;
            sumAdj += adj;
            sumNet += net;

            String period = DateTimeUtils.getMonthName(r.getMonth()) + " " + r.getYear();
            String status = r.getStatus().name().replace("_", " ");
            String payDate = r.getPaymentDate() != null ? DateTimeUtils.formatDate(r.getPaymentDate()) : "-";

            rows.add(Arrays.asList(
                    nonNull(r.getPayrollId()),
                    nonNull(r.getInternId()),
                    r.getInternName() != null ? r.getInternName() : "Student",
                    r.getDepartmentName() != null ? r.getDepartmentName() : "Digital Team",
                    period,
                    days,
                    hours,
                    avgHrs,
                    rate,
                    gross,
                    adj,
                    r.getAdjustmentReason() != null && !r.getAdjustmentReason().trim().isEmpty()
                            ? r.getAdjustmentReason().trim() : "-",
                    net,
                    status,
                    r.getPaymentStatus() != null ? r.getPaymentStatus() : "UNPAID",
                    r.getPaymentReference() != null && !r.getPaymentReference().trim().isEmpty()
                            ? r.getPaymentReference().trim() : "-",
                    payDate,
                    r.getRateBreakdown() != null && !r.getRateBreakdown().trim().isEmpty()
                            ? r.getRateBreakdown().trim() : "-"
            ));
        }

        double avgTeamDaily = sumDays > 0 ? roundTwo(sumHours / sumDays) : 0.0;
        List<Object> totalsRow = Arrays.asList(
                "TOTAL",
                records.size() + " Students",
                "",
                "",
                periodTitle,
                sumDays,
                roundTwo(sumHours),
                avgTeamDaily,
                "",
                roundTwo(sumGross),
                roundTwo(sumAdj),
                "",
                roundTwo(sumNet),
                "",
                "",
                "",
                "",
                ""
        );

        String title = "Student Welfare Foundation • Monthly Stipend Payroll Statement (" + periodTitle + ")";
        WorkbookResult result = buildFormattedXlsx(
                "Payroll Statement",
                title,
                headers,
                rows,
                new HashSet<>(Arrays.asList(5, 6, 7, 8, 9, 10, 12)),
                totalsRow
        );

        saveAndShareXlsx(context, result.getBytes(), fileName, "Share Payroll Excel Report");
    }

    public static WorkbookResult buildFormattedXlsx(@NonNull String sheetName,
                                                    @Nullable String title,
                                                    @NonNull List<String> headers,
                                                    @NonNull List<List<Object>> rows,
                                                    @NonNull Set<Integer> numericCols,
                                                    @Nullable List<Object> totalsRow) {
        String safeSheet = sanitizeSheetName(sheetName);
        int colCount = headers.size();

        List<List<Object>> allRows = new ArrayList<>();
        allRows.add(new ArrayList<>(headers));
        allRows.addAll(rows);
        if (totalsRow != null) {
            allRows.add(totalsRow);
        }

        int[] columnWidths = new int[colCount];
        for (int c = 0; c < colCount; c++) {
            int maxLineLen = nonNull(headers.get(c)).length();
            for (List<Object> r : allRows) {
                if (c < r.size() && r.get(c) != null) {
                    String s = String.valueOf(r.get(c));
                    for (String line : s.split("\n")) {
                        if (line.length() > maxLineLen) {
                            maxLineLen = line.length();
                        }
                    }
                }
            }
            int capped = Math.min(48, maxLineLen);
            columnWidths[c] = Math.max(13, (int) Math.ceil(capped * 1.18 + 5));
        }

        StringBuilder colsXml = new StringBuilder();
        for (int c = 0; c < colCount; c++) {
            colsXml.append("<col min=\"").append(c + 1)
                    .append("\" max=\"").append(c + 1)
                    .append("\" width=\"").append(columnWidths[c])
                    .append("\" customWidth=\"1\"/>");
        }

        StringBuilder rowsXml = new StringBuilder();
        int rowNum = 1;
        String mergeXml = "";

        if (title != null && !title.trim().isEmpty()) {
            String endCol = colIndexToLetter(Math.max(0, colCount - 1));
            rowsXml.append("<row r=\"").append(rowNum).append("\" ht=\"30\" customHeight=\"1\">");
            for (int c = 0; c < colCount; c++) {
                String ref = colIndexToLetter(c) + rowNum;
                if (c == 0) {
                    rowsXml.append("<c r=\"").append(ref).append("\" t=\"inlineStr\" s=\"1\"><is><t>")
                            .append(escapeXml(title)).append("</t></is></c>");
                } else {
                    rowsXml.append("<c r=\"").append(ref).append("\" s=\"1\"/>");
                }
            }
            rowsXml.append("</row>");
            if (colCount > 1) {
                mergeXml = "<mergeCells count=\"1\"><mergeCell ref=\"A1:" + endCol + "1\"/></mergeCells>";
            }
            rowNum++;
        }

        int headerRowNum = rowNum;
        int headerMaxLines = 1;
        for (int c = 0; c < colCount; c++) {
            headerMaxLines = Math.max(headerMaxLines, estimateLines(headers.get(c), columnWidths[c]));
        }
        int headerHt = Math.max(28, headerMaxLines * 16 + 10);
        rowsXml.append("<row r=\"").append(rowNum).append("\" ht=\"").append(headerHt).append("\" customHeight=\"1\">");
        for (int c = 0; c < colCount; c++) {
            String ref = colIndexToLetter(c) + rowNum;
            rowsXml.append("<c r=\"").append(ref).append("\" t=\"inlineStr\" s=\"2\"><is><t>")
                    .append(escapeXml(headers.get(c))).append("</t></is></c>");
        }
        rowsXml.append("</row>");
        rowNum++;

        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            List<Object> row = rows.get(rIdx);
            boolean isAlt = (rIdx % 2 == 1);
            int maxLines = 1;
            StringBuilder cellsXml = new StringBuilder();

            for (int c = 0; c < colCount; c++) {
                Object val = c < row.size() ? row.get(c) : "";
                String ref = colIndexToLetter(c) + rowNum;
                boolean isNum = val instanceof Number && Double.isFinite(((Number) val).doubleValue());
                boolean isRight = isNum || numericCols.contains(c);
                int style = isAlt ? (isRight ? 5 : 4) : (isRight ? 3 : 0);

                maxLines = Math.max(maxLines, estimateLines(val != null ? String.valueOf(val) : "", columnWidths[c]));
                appendCellXml(cellsXml, ref, val, style, isNum);
            }

            int rowHt = Math.max(24, maxLines * 16 + 8);
            rowsXml.append("<row r=\"").append(rowNum).append("\" ht=\"").append(rowHt).append("\" customHeight=\"1\">")
                    .append(cellsXml).append("</row>");
            rowNum++;
        }

        if (totalsRow != null) {
            StringBuilder totalCells = new StringBuilder();
            for (int c = 0; c < colCount; c++) {
                Object val = c < totalsRow.size() ? totalsRow.get(c) : "";
                String ref = colIndexToLetter(c) + rowNum;
                boolean isNum = val instanceof Number && Double.isFinite(((Number) val).doubleValue());
                boolean isRight = isNum || numericCols.contains(c);
                int style = isRight ? 7 : 6;
                appendCellXml(totalCells, ref, val, style, isNum);
            }
            rowsXml.append("<row r=\"").append(rowNum).append("\" ht=\"28\" customHeight=\"1\">")
                    .append(totalCells).append("</row>");
        }

        String sheetXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheetViews><sheetView workbookViewId=\"0\">"
                + "<pane ySplit=\"" + headerRowNum + "\" topLeftCell=\"A" + (headerRowNum + 1) + "\" activePane=\"bottomLeft\" state=\"frozen\"/>"
                + "</sheetView></sheetViews>"
                + "<sheetFormatPr defaultRowHeight=\"24\" defaultColWidth=\"16\"/>"
                + "<cols>" + colsXml + "</cols>"
                + "<sheetData>" + rowsXml + "</sheetData>"
                + mergeXml
                + "</worksheet>";

        String contentTypesXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "</Types>";

        String relsXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";

        String workbookXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + escapeXml(safeSheet) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
                + "</workbook>";

        String workbookRelsXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>";

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeZipEntry(zos, "[Content_Types].xml", contentTypesXml);
            writeZipEntry(zos, "_rels/.rels", relsXml);
            writeZipEntry(zos, "xl/workbook.xml", workbookXml);
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml);
            writeZipEntry(zos, "xl/styles.xml", buildStylesXml());
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml);
            zos.finish();
            return new WorkbookResult(baos.toByteArray(), columnWidths);
        } catch (IOException e) {
            throw new RuntimeException("Failed to build XLSX workbook", e);
        }
    }

    private static void appendCellXml(StringBuilder sb, String ref, Object val, int style, boolean isNum) {
        if (isNum) {
            sb.append("<c r=\"").append(ref).append("\" s=\"").append(style).append("\"><v>")
                    .append(val).append("</v></c>");
        } else {
            sb.append("<c r=\"").append(ref).append("\" t=\"inlineStr\" s=\"").append(style)
                    .append("\"><is><t xml:space=\"preserve\">")
                    .append(escapeXml(val != null ? String.valueOf(val) : ""))
                    .append("</t></is></c>");
        }
    }

    private static void writeZipEntry(ZipOutputStream zos, String name, String xml) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zos.putNextEntry(entry);
        zos.write(xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String buildStylesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<fonts count=\"4\">"
                + "<font><sz val=\"11\"/><color rgb=\"FF0F172A\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"13\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FF15803D\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"5\">"
                + "<fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1E3A8A\"/></patternFill></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFF8FAFC\"/></patternFill></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFDCFCE7\"/></patternFill></fill>"
                + "</fills>"
                + "<borders count=\"2\">"
                + "<border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border>"
                + "<left style=\"thin\"><color rgb=\"FFCBD5E1\"/></left>"
                + "<right style=\"thin\"><color rgb=\"FFCBD5E1\"/></right>"
                + "<top style=\"thin\"><color rgb=\"FFCBD5E1\"/></top>"
                + "<bottom style=\"thin\"><color rgb=\"FFCBD5E1\"/></bottom>"
                + "<diagonal/>"
                + "</border>"
                + "</borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"8\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"2\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" applyFont=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"3\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"3\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"4\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"4\" borderId=\"1\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\" wrapText=\"1\"/></xf>"
                + "</cellXfs>"
                + "</styleSheet>";
    }

    private static void saveAndShareXlsx(Context context, byte[] bytes, String fileName, String chooserTitle) {
        File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir == null) dir = context.getCacheDir();
        File file = new File(dir, fileName + ".xlsx");

        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(bytes);
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(XLSX_MIME);
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(shareIntent, chooserTitle);
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Spreadsheet saved to " + file.getName(), Toast.LENGTH_LONG).show();
        } catch (IOException e) {
            Toast.makeText(context, "Failed to export XLSX: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static String sanitizeSheetName(String name) {
        if (name == null) return "Report";
        String cleaned = name.replaceAll("[\\\\/?*\\[\\]:]", " ").trim();
        if (cleaned.isEmpty()) return "Report";
        return cleaned.length() > 31 ? cleaned.substring(0, 31) : cleaned;
    }

    private static String colIndexToLetter(int index) {
        int n = index + 1;
        StringBuilder col = new StringBuilder();
        while (n > 0) {
            int rem = (n - 1) % 26;
            col.insert(0, (char) ('A' + rem));
            n = (n - 1) / 26;
        }
        return col.toString();
    }

    private static int estimateLines(String text, int colWidth) {
        if (text == null || text.isEmpty()) return 1;
        int usable = Math.max(8, colWidth - 3);
        int lines = 0;
        for (String line : text.split("\n", -1)) {
            lines += Math.max(1, (int) Math.ceil((double) line.length() / usable));
        }
        return lines;
    }

    private static String escapeXml(String value) {
        if (value == null) return "";
        String cleaned = value.replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]", "");
        return cleaned
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private static String nonNull(String s) {
        return s != null ? s : "";
    }

    private static double roundTwo(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
