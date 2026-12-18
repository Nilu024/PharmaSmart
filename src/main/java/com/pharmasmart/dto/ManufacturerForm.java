package com.pharmasmart.dto;

import jakarta.validation.constraints.*;

public class ManufacturerForm {
    private Long id;

    @NotBlank(message = "Manufacturer name is required")
    @Size(max = 150, message = "Must be at most 150 characters")
    private String manufacturerName;

    @Size(max = 20, message = "Must be at most 20 characters")
    @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid format")
    private String contactNumber;

    @Size(max = 150, message = "Must be at most 150 characters")
    @Email(message = "Enter a valid email address")
    private String email;

    @Size(max = 2000, message = "Must be at most 2000 characters")
    private String address;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getManufacturerName() { return manufacturerName; }
    public void setManufacturerName(String manufacturerName) { this.manufacturerName = manufacturerName; }
    public String getContactNumber() { return contactNumber; }
    public void setContactNumber(String contactNumber) { this.contactNumber = contactNumber; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
