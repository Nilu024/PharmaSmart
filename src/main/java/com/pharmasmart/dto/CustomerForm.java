package com.pharmasmart.dto;

import jakarta.validation.constraints.*;

public class CustomerForm {
    private Long id;

    @NotBlank(message = "Customer name is required")
    @Size(max = 150, message = "Must be at most 150 characters")
    private String customerName;

    @Size(max = 20, message = "Must be at most 20 characters")
    @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid format")
    private String phone;

    @Size(max = 150, message = "Must be at most 150 characters")
    @Email(message = "Enter a valid email address")
    private String email;

    @Size(max = 2, message = "Must be at most 2 characters")
    @Pattern(regexp = "^$|^[0-9]{2}$", message = "Invalid format")
    private String stateCode;

    @Size(max = 15, message = "Must be at most 15 characters")
    @Pattern(regexp = "^$|^[0-9A-Za-z]{15}$", message = "Invalid format")
    private String gstin;

    @Size(max = 2000, message = "Must be at most 2000 characters")
    private String address;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getStateCode() { return stateCode; }
    public void setStateCode(String stateCode) { this.stateCode = stateCode; }
    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
