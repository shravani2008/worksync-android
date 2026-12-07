package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.utils.XlsxExporter;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;

public class XlsxExporterTest {

    @Test
    public void testXlsxGenerationValidZipAndAutoFittedWidths() throws Exception {
        List<String> headers = Arrays.asList(
                "Student Name", "Department", "Total Days Worked", "Avg Hours / Day", "Net Payable (₹)");
        List<List<Object>> rows = Collections.singletonList(
                Arrays.asList("Shravani Patil (WS-2026-0001)", "Digital Marketing & Social Media", 22, 7.25, 11165.50));
        List<Object> totals = Arrays.asList("TOTAL", "1 Students", 22, 7.25, 11165.50);

        XlsxExporter.WorkbookResult result = XlsxExporter.buildFormattedXlsx(
                "Payroll Statement",
                "Monthly Stipend Payroll Statement",
                headers,
                rows,
                new HashSet<>(Arrays.asList(2, 3, 4)),
                totals
        );

        byte[] bytes = result.getBytes();
        assertNotNull(bytes);
        assertTrue(bytes.length > 500);

        // Verify auto-fitted widths exceed widest content cleanly
        int[] widths = result.getColumnWidths();
        assertEquals(5, widths.length);
        assertTrue(widths[0] >= "Shravani Patil (WS-2026-0001)".length() + 5);
        assertTrue(widths[1] >= "Digital Marketing & Social Media".length() + 5);
        assertTrue(widths[2] >= "Total Days Worked".length() + 5);

        // Verify valid ZIP entries & well-formed XML
        Map<String, String> entries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"));
        assertTrue(entries.containsKey("_rels/.rels"));
        assertTrue(entries.containsKey("xl/workbook.xml"));
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"));
        assertTrue(entries.containsKey("xl/styles.xml"));
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"));

        assertTrue(entries.get("xl/styles.xml").contains("wrapText=\"1\""));
        assertTrue(entries.get("xl/worksheets/sheet1.xml").contains("customWidth=\"1\""));
        assertTrue(entries.get("xl/worksheets/sheet1.xml").contains("₹"));

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        for (String xml : entries.values()) {
            dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        }
    }
}
