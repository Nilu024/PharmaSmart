package com.pharmasmart.service;

import java.util.List;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.PrescriptionForm;
import com.pharmasmart.entity.Prescription;
import com.pharmasmart.entity.PrescriptionItem;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.*;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.util.Strings;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PrescriptionService {
    private final PrescriptionRepository prescriptions;
    private final PrescriptionItemRepository items;
    private final CustomerRepository customers;
    private final MedicineRepository medicines;
    private final UserRepository users;
    private final FileStorageService storage;
    private final SequenceService sequences;
    private final AuditService audit;

    public PrescriptionService(PrescriptionRepository prescriptions, PrescriptionItemRepository items, CustomerRepository customers,
                               MedicineRepository medicines, UserRepository users, FileStorageService storage, SequenceService sequences, AuditService audit) {
        this.prescriptions = prescriptions; this.items = items; this.customers = customers; this.medicines = medicines;
        this.users = users; this.storage = storage; this.sequences = sequences; this.audit = audit;
    }

    public record Detail(Prescription prescription, List<PrescriptionItem> items) { }

    @Transactional(readOnly = true)
    public Page<Prescription> search(String q, int page) {
        return prescriptions.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by(Sort.Direction.DESC, "id")));
    }

    @Transactional(readOnly = true)
    public Detail detail(Long id) {
        Prescription p = prescriptions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        if (p.getCustomer() != null) { p.getCustomer().getCustomerName(); }
        if (p.getVerifiedBy() != null) { p.getVerifiedBy().getFullName(); }
        return new Detail(p, items.findByPrescription(id));
    }

    @Transactional
    public Prescription create(PrescriptionForm f, MultipartFile document) {
        List<PrescriptionForm.Item> rows = f.getItems().stream().filter(i -> i.getMedicineId() != null).toList();
        if (rows.isEmpty()) { throw new BusinessRuleException("Add at least one prescribed medicine."); }
        Prescription p = new Prescription();
        p.setPrescriptionNumber(sequences.next(SequenceService.PRESCRIPTION));
        p.setCustomer(f.getCustomerId() == null ? null : customers.getReferenceById(f.getCustomerId()));
        p.setDoctorName(f.getDoctorName().trim());
        p.setDoctorRegistrationNumber(f.getDoctorRegistrationNumber().trim());
        p.setPrescriptionDate(f.getPrescriptionDate());
        p.setVerificationStatus(Statuses.PENDING);
        if (document != null && !document.isEmpty()) {
            FileStorageService.Stored s = storage.store(document);
            p.setDocumentPath(s.relativePath()); p.setDocumentContentType(s.contentType());
            p.setDocumentSizeBytes(s.size()); p.setDocumentSha256(s.sha256());
        }
        p = prescriptions.save(p);
        for (PrescriptionForm.Item r : rows) {
            PrescriptionItem i = new PrescriptionItem();
            i.setPrescription(p); i.setMedicine(medicines.findById(r.getMedicineId()).orElseThrow(() -> new BusinessRuleException("Medicine not found.")));
            i.setPrescribedQuantity(r.getPrescribedQuantity()); i.setDosageInstructions(Strings.blankToNull(r.getDosageInstructions())); i.setDuration(Strings.blankToNull(r.getDuration()));
            items.save(i);
        }
        audit.log("PRESCRIPTION_CREATED", "Prescription", p.getId(), null, Map.of("number", p.getPrescriptionNumber(), "doctor", p.getDoctorName(), "hasDocument", p.getDocumentPath() != null));
        return p;
    }

    /** Pharmacist verification. The doctor's name and registration number must be on record. */
    @Transactional
    public void verify(Long id, boolean approve) {
        Prescription p = prescriptions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        if (!Statuses.PENDING.equals(p.getVerificationStatus())) { throw new BusinessRuleException("This prescription has already been " + p.getVerificationStatus().toLowerCase() + "."); }
        p.setVerificationStatus(approve ? Statuses.VERIFIED : Statuses.REJECTED);
        p.setVerifiedBy(users.getReferenceById(CurrentUser.id()));
        audit.log(approve ? "PRESCRIPTION_VERIFIED" : "PRESCRIPTION_REJECTED", "Prescription", id, Map.of("status", Statuses.PENDING), Map.of("status", p.getVerificationStatus()));
    }

    /** Streams the stored document; every access is audited. */
    @Transactional
    public Map.Entry<String, Resource> document(Long id) {
        Prescription p = prescriptions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Prescription not found"));
        if (p.getDocumentPath() == null) { throw new ResourceNotFoundException("No document was uploaded for this prescription."); }
        audit.log("PRESCRIPTION_DOCUMENT_VIEWED", "Prescription", id, null, Map.of("number", p.getPrescriptionNumber()));
        return Map.entry(p.getDocumentContentType(), storage.load(p.getDocumentPath()));
    }
}
