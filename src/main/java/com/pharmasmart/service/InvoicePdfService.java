package com.pharmasmart.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.pharmasmart.constants.SettingKeys;
import com.pharmasmart.entity.Payment;
import com.pharmasmart.entity.Sale;
import com.pharmasmart.entity.SaleItem;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.PaymentRepository;
import com.pharmasmart.repository.SaleItemRepository;
import com.pharmasmart.repository.SaleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** GST tax invoice as PDF. Amounts print as "Rs." because the built-in PDF fonts have no rupee glyph. */
@Service
public class InvoicePdfService {
    private static final Font H1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
    private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font TXT = FontFactory.getFont(FontFactory.HELVETICA, 9);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 8);
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm");
    private static final DateTimeFormatter EXP = DateTimeFormatter.ofPattern("MM/yy");

    private final SaleRepository sales;
    private final SaleItemRepository items;
    private final PaymentRepository payments;
    private final SystemSettingsService settings;

    public InvoicePdfService(SaleRepository sales, SaleItemRepository items, PaymentRepository payments, SystemSettingsService settings) {
        this.sales = sales; this.items = items; this.payments = payments; this.settings = settings;
    }

    private record Group(String medicine, String hsn, String unit, BigDecimal rate, BigDecimal taxRate,
                         List<String> batches, BigDecimal qty, BigDecimal discount, BigDecimal amount) { }

    @Transactional(readOnly = true)
    public byte[] generate(Long saleId) {
        Sale sale = sales.findById(saleId).orElseThrow(() -> new ResourceNotFoundException("Invoice " + saleId + " not found"));
        List<SaleItem> lines = items.findBySale(saleId);
        List<Payment> pays = payments.findBySaleId(saleId);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document doc = new Document(PageSize.A4, 30, 30, 30, 30);
        PdfWriter.getInstance(doc, out);
        doc.open();

        Paragraph shop = new Paragraph(settings.get(SettingKeys.PHARMACY_NAME, "Pharmacy"), H1);
        shop.setAlignment(Element.ALIGN_CENTER);
        doc.add(shop);
        center(doc, settings.get(SettingKeys.PHARMACY_ADDRESS, ""));
        center(doc, "GSTIN: " + settings.get(SettingKeys.PHARMACY_GSTIN, "-") + "   Drug licence: " + settings.get(SettingKeys.PHARMACY_DRUG_LICENCE, "-"));
        Paragraph title = new Paragraph("TAX INVOICE", BOLD);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingBefore(6); title.setSpacingAfter(6);
        doc.add(title);

        PdfPTable meta = new PdfPTable(2);
        meta.setWidthPercentage(100);
        meta.addCell(plain("Invoice no: " + sale.getInvoiceNumber() + "\nDate: " + sale.getSaleDate().format(DT)
                + "\nBilled by: " + sale.getCashier().getFullName()));
        String cust = sale.getCustomer() == null ? "Walk-in customer"
                : sale.getCustomer().getCustomerName() + (sale.getCustomer().getPhone() == null ? "" : "\n" + sale.getCustomer().getPhone())
                + (sale.getCustomer().getGstin() == null ? "" : "\nGSTIN: " + sale.getCustomer().getGstin());
        meta.addCell(plain("Customer: " + cust));
        meta.setSpacingAfter(8);
        doc.add(meta);

        // group batch slices of the same billed line back into one row
        Map<String, Group> groups = new LinkedHashMap<>();
        for (SaleItem i : lines) {
            String key = i.getMedicine().getId() + "|" + i.getUnitSold() + "|" + i.getUnitPrice();
            String batch = i.getBatch().getBatchNumber() + " (exp " + i.getBatch().getExpiryDate().format(EXP) + ") x" + i.getQuantity().stripTrailingZeros().toPlainString();
            Group g = groups.get(key);
            if (g == null) {
                String name = i.getMedicine().getMedicineName() + (i.getMedicine().getStrength() == null ? "" : " " + i.getMedicine().getStrength());
                groups.put(key, new Group(name, i.getHsnCode(), i.getUnitSold(), i.getUnitPrice(), i.getTaxRate(),
                        new ArrayList<>(List.of(batch)), i.getQuantity(), i.getDiscountAmount(), i.getTotalAmount()));
            } else {
                g.batches().add(batch);
                groups.put(key, new Group(g.medicine(), g.hsn(), g.unit(), g.rate(), g.taxRate(), g.batches(),
                        g.qty().add(i.getQuantity()), g.discount().add(i.getDiscountAmount()), g.amount().add(i.getTotalAmount())));
            }
        }
        PdfPTable t = new PdfPTable(new float[]{4, 14, 6, 15, 7, 7, 7, 5, 9});
        t.setWidthPercentage(100);
        for (String h : new String[]{"#", "Medicine", "HSN", "Batch / expiry", "Qty", "Rate", "Disc", "GST%", "Amount"}) { t.addCell(head(h)); }
        int n = 1;
        for (Group g : groups.values()) {
            t.addCell(cell(String.valueOf(n++), Element.ALIGN_LEFT));
            t.addCell(cell(g.medicine(), Element.ALIGN_LEFT));
            t.addCell(cell(g.hsn() == null ? "" : g.hsn(), Element.ALIGN_LEFT));
            t.addCell(cell(String.join("\n", g.batches()), Element.ALIGN_LEFT));
            t.addCell(cell(g.qty().stripTrailingZeros().toPlainString() + " " + g.unit(), Element.ALIGN_RIGHT));
            t.addCell(cell(g.rate().toPlainString(), Element.ALIGN_RIGHT));
            t.addCell(cell(g.discount().toPlainString(), Element.ALIGN_RIGHT));
            t.addCell(cell(g.taxRate().stripTrailingZeros().toPlainString(), Element.ALIGN_RIGHT));
            t.addCell(cell(g.amount().toPlainString(), Element.ALIGN_RIGHT));
        }
        doc.add(t);

        // GST summary by rate
        Map<BigDecimal, BigDecimal[]> byRate = new TreeMap<>();
        for (SaleItem i : lines) {
            BigDecimal tax = i.getCgstAmount().add(i.getSgstAmount()).add(i.getIgstAmount());
            BigDecimal[] a = byRate.computeIfAbsent(i.getTaxRate().stripTrailingZeros(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            a[0] = a[0].add(i.getTotalAmount().subtract(tax));
            a[1] = a[1].add(i.getCgstAmount()); a[2] = a[2].add(i.getSgstAmount()); a[3] = a[3].add(i.getIgstAmount());
        }
        PdfPTable g = new PdfPTable(5);
        g.setWidthPercentage(60); g.setHorizontalAlignment(Element.ALIGN_LEFT); g.setSpacingBefore(10);
        for (String h : new String[]{"GST %", "Taxable", "CGST", "SGST", "IGST"}) { g.addCell(head(h)); }
        byRate.forEach((rate, a) -> {
            g.addCell(cell(rate.toPlainString(), Element.ALIGN_RIGHT));
            for (BigDecimal v : a) { g.addCell(cell(v.toPlainString(), Element.ALIGN_RIGHT)); }
        });
        doc.add(g);

        PdfPTable totals = new PdfPTable(2);
        totals.setWidthPercentage(40); totals.setHorizontalAlignment(Element.ALIGN_RIGHT); totals.setSpacingBefore(8);
        row(totals, "Taxable value", sale.getSubtotal()); row(totals, "GST", sale.getTaxAmount());
        row(totals, "Discount given", sale.getDiscountAmount()); row(totals, "GRAND TOTAL (Rs.)", sale.getGrandTotal());
        doc.add(totals);

        StringBuilder p = new StringBuilder("Paid by: ");
        for (Payment pm : pays) { p.append(pm.getPaymentMethod()).append(" ").append(pm.getAmount().toPlainString()).append("   "); }
        Paragraph pp = new Paragraph(p.toString(), TXT);
        pp.setSpacingBefore(8);
        doc.add(pp);
        Paragraph note = new Paragraph("Prices are inclusive of GST. Please check batch and expiry before leaving the counter.", SMALL);
        note.setSpacingBefore(10);
        doc.add(note);
        doc.close();
        return out.toByteArray();
    }

    private static void center(Document d, String text) {
        if (text == null || text.isBlank()) { return; }
        Paragraph p = new Paragraph(text, TXT);
        p.setAlignment(Element.ALIGN_CENTER);
        d.add(p);
    }
    private static PdfPCell plain(String s) { PdfPCell c = new PdfPCell(new Phrase(s, TXT)); c.setBorder(Rectangle.NO_BORDER); return c; }
    private static PdfPCell head(String s) { PdfPCell c = new PdfPCell(new Phrase(s, BOLD)); c.setBackgroundColor(new java.awt.Color(230, 238, 236)); return c; }
    private static PdfPCell cell(String s, int align) { PdfPCell c = new PdfPCell(new Phrase(s, TXT)); c.setHorizontalAlignment(align); return c; }
    private static void row(PdfPTable t, String label, BigDecimal v) {
        PdfPCell a = new PdfPCell(new Phrase(label, BOLD)); a.setBorder(Rectangle.NO_BORDER);
        PdfPCell b = new PdfPCell(new Phrase(v.toPlainString(), BOLD)); b.setBorder(Rectangle.NO_BORDER); b.setHorizontalAlignment(Element.ALIGN_RIGHT);
        t.addCell(a); t.addCell(b);
    }
}
