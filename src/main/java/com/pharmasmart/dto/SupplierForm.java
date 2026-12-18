package com.pharmasmart.dto;

import jakarta.validation.constraints.*;

public class SupplierForm {
    private Long id;

    @NotBlank(message = "Supplier name is required")
    @Size(max = 150, message = "Must be at most 150 characters")
    private String supplierName;

    @Size(max = 100, message = "Must be at most 100 characters")
    private String contactPerson;

    @Size(max = 20, message = "Must be at most 20 characters")
    @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid format")
    private String phone;

    @Size(max = 150, message = "Must be at most 150 characters")
    @Email(message = "Enter a valid email address")
    private String email;

    @Size(max = 30, message = "Must be at most 30 characters")
    @Pattern(regexp = "^$|^[0-9A-Za-z]{15}$", message = "Invalid format")
    private String gstNumber;

    @Size(max = 2000, message = "Must be at most 2000 characters")
    private String address;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSupplierName() { return supplierName; }
    public void setSupplierName(String supplierName) { this.supplierName = supplierName; }
    public String getContactPerson() { return contactPerson; }
    public void setContactPerson(String contactPerson) { this.contactPerson = contactPerson; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getGstNumber() { return gstNumber; }
    public void setGstNumber(String gstNumber) { this.gstNumber = gstNumber; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
