package com.moneytracker.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.moneytracker.report.Report.Column;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

/** Writes any {@link Report} as CSV or PDF. */
@Component
public class ReportExporter {

    public byte[] csv(Report report) {
        StringWriter out = new StringWriter();
        try (CSVPrinter csv = new CSVPrinter(out, CSVFormat.DEFAULT)) {
            csv.printRecord(report.columns().stream().map(Column::label).toList());
            for (Map<String, Object> row : report.rows()) {
                csv.printRecord(report.columns().stream().map(c -> text(row.get(c.key()))).toList());
            }
            if (!report.totals().isEmpty()) {
                csv.printRecord(report.columns().stream().map(c -> text(report.totals().get(c.key()))).toList());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // BOM so Excel opens UTF-8 (₹, accented payees) correctly.
        return ("﻿" + out).getBytes(StandardCharsets.UTF_8);
    }

    public byte[] pdf(Report report) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean wide = report.columns().size() > 5;
        Document doc = new Document(wide ? PageSize.A4.rotate() : PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(doc, out);
        doc.open();
        Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
        Font small = FontFactory.getFont(FontFactory.HELVETICA, 9);
        Font head = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
        doc.add(new Paragraph(report.title(), title));
        doc.add(new Paragraph(report.from() + " to " + report.to() + "  ·  amounts in " + report.currency(), small));
        doc.add(new Paragraph(" "));

        PdfPTable table = new PdfPTable(report.columns().size());
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (Column c : report.columns()) {
            table.addCell(cell(c.label(), head, c.money(), true));
        }
        for (Map<String, Object> row : report.rows()) {
            for (Column c : report.columns()) {
                table.addCell(cell(text(row.get(c.key())), small, c.money() || isNumber(row.get(c.key())), false));
            }
        }
        if (!report.totals().isEmpty()) {
            for (Column c : report.columns()) {
                Object v = report.totals().get(c.key());
                table.addCell(cell(text(v), head, c.money() || isNumber(v), true));
            }
        }
        if (report.rows().isEmpty()) {
            doc.add(new Paragraph("No data for this period.", small));
        } else {
            doc.add(table);
        }
        doc.close();
        return out.toByteArray();
    }

    private static PdfPCell cell(String text, Font font, boolean right, boolean shaded) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(right ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        cell.setPadding(4);
        if (shaded) {
            cell.setGrayFill(0.92f);
        }
        return cell;
    }

    private static boolean isNumber(Object v) {
        return v instanceof Number;
    }

    static String text(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof BigDecimal b) {
            return b.toPlainString();
        }
        return v.toString();
    }
}
