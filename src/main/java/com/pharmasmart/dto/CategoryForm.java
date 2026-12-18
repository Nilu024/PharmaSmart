package com.pharmasmart.dto;

import jakarta.validation.constraints.*;

public class CategoryForm {
    private Long id;

    @NotBlank(message = "Category name is required")
    @Size(max = 100, message = "Must be at most 100 characters")
    private String categoryName;

    @Size(max = 255, message = "Must be at most 255 characters")
    private String description;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
