package com.pharmasmart.dto;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class UserForm {
    private Long id;
    @NotBlank(message = "Name is required") @Size(max = 100) private String fullName;
    @NotBlank(message = "Email is required") @Email @Size(max = 150) private String email;
    @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid phone number") private String phone;
    @Size(max = 100) private String password;   // required on create, optional on edit
    private List<String> roleNames = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public String getFullName() { return fullName; }
    public void setFullName(String v) { this.fullName = v; }
    public String getEmail() { return email; }
    public void setEmail(String v) { this.email = v; }
    public String getPhone() { return phone; }
    public void setPhone(String v) { this.phone = v; }
    public String getPassword() { return password; }
    public void setPassword(String v) { this.password = v; }
    public List<String> getRoleNames() { return roleNames; }
    public void setRoleNames(List<String> v) { this.roleNames = v; }
}
