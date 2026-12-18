package com.pharmasmart.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;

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
import com.pharmasmart.dto.ReportData;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class ReportExporter {

    public byte[] toExcel(ReportData r) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet(r.title().length() > 30 ? r.title().substring(0, 30) : r.title());
            XSSFFont bold = wb.createFont();
            bold.setBold(true);
            CellStyle head = wb.createCellStyle();
            head.setFont(bold);
            int n = 0;
            sheet.createRow(n++).createCell(0).setCellValue(r.title());
            if (r.subtitle() != null) { sheet.createRow(n++).createCell(0).setCellValue(r.subtitle()); }
            Row h = sheet.createRow(n++);
            for (int c = 0; c < r.headers().size(); c++) { Cell cell = h.createCell(c); cell.setCellValue(r.headers().get(c)); cell.setCellStyle(head); }
            for (var row : r.rows()) {
                Row x = sheet.createRow(n++);
                for (int c = 0; c < row.size(); c++) {
                    String v = row.get(c);
                    if (isNumber(v)) { x.createCell(c).setCellValue(new BigDecimal(v).doubleValue()); } else { x.createCell(c).setCellValue(v); }
                }
            }
            for (String f : r.footer()) { sheet.createRow(n++).createCell(0).setCellValue(f); }
            for (int c = 0; c < r.headers().size(); c++) { sheet.autoSizeColumn(c); }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not build the Excel file", e);
        }
    }

    public byte[] toPdf(ReportData r) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4.rotate(), 24, 24, 24, 24);
        PdfWriter.getInstance(doc, out);
        doc.open();
        doc.add(new Paragraph(r.title(), FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14)));
        if (r.subtitle() != null) { doc.add(new Paragraph(r.subtitle(), FontFactory.getFont(FontFactory.HELVETICA, 9))); }
        Font hf = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8);
        Font tf = FontFactory.getFont(FontFactory.HELVETICA, 8);
        PdfPTable t = new PdfPTable(Math.max(1, r.headers().size()));
        t.setWidthPercentage(100);
        t.setSpacingBefore(8);
        t.setHeaderRows(1);
        for (String h : r.headers()) {
            PdfPCell c = new PdfPCell(new Phrase(h, hf));
            c.setBackgroundColor(new java.awt.Color(230, 238, 236));
            t.addCell(c);
        }
        for (var row : r.rows()) {
            for (String v : row) {
                PdfPCell c = new PdfPCell(new Phrase(v, tf));
                if (isNumber(v)) { c.setHorizontalAlignment(Element.ALIGN_RIGHT); }
                t.addCell(c);
            }
        }
        doc.add(t);
        for (String f : r.footer()) { Paragraph p = new Paragraph(f, hf); p.setSpacingBefore(6); doc.add(p); }
        doc.close();
        return out.toByteArray();
    }

    private static boolean isNumber(String v) { return v != null && v.matches("-?\\d+(\\.\\d+)?") && v.length() < 16 && !(v.length() > 1 && v.startsWith("0") && !v.startsWith("0.")); }
}
