package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

public class PrescriptionForm {
    private Long customerId;
    @NotBlank(message = "Doctor name is required") @Size(max = 150) private String doctorName;
    @NotBlank(message = "Doctor registration number is required") @Size(max = 100) private String doctorRegistrationNumber;
    @NotNull(message = "Prescription date is required") @PastOrPresent(message = "Date cannot be in the future")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate prescriptionDate;
    private List<Item> items = new ArrayList<>();

    public static class Item {
        private Long medicineId;
        private BigDecimal prescribedQuantity;
        @Size(max = 2000) private String dosageInstructions;
        @Size(max = 50) private String duration;
        public Long getMedicineId() { return medicineId; }
        public void setMedicineId(Long v) { this.medicineId = v; }
        public BigDecimal getPrescribedQuantity() { return prescribedQuantity; }
        public void setPrescribedQuantity(BigDecimal v) { this.prescribedQuantity = v; }
        public String getDosageInstructions() { return dosageInstructions; }
        public void setDosageInstructions(String v) { this.dosageInstructions = v; }
        public String getDuration() { return duration; }
        public void setDuration(String v) { this.duration = v; }
    }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long v) { this.customerId = v; }
    public String getDoctorName() { return doctorName; }
    public void setDoctorName(String v) { this.doctorName = v; }
    public String getDoctorRegistrationNumber() { return doctorRegistrationNumber; }
    public void setDoctorRegistrationNumber(String v) { this.doctorRegistrationNumber = v; }
    public LocalDate getPrescriptionDate() { return prescriptionDate; }
    public void setPrescriptionDate(LocalDate v) { this.prescriptionDate = v; }
    public List<Item> getItems() { return items; }
    public void setItems(List<Item> v) { this.items = v; }
}
