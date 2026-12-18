package com.pharmasmart.dto;

import jakarta.validation.constraints.*;

public class ActiveIngredientForm {
    private Long id;

    @NotBlank(message = "Ingredient name is required")
    @Size(max = 150, message = "Must be at most 150 characters")
    private String ingredientName;

    @Size(max = 150, message = "Must be at most 150 characters")
    private String standardName;

    @Size(max = 2000, message = "Must be at most 2000 characters")
    private String description;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getIngredientName() { return ingredientName; }
    public void setIngredientName(String ingredientName) { this.ingredientName = ingredientName; }
    public String getStandardName() { return standardName; }
    public void setStandardName(String standardName) { this.standardName = standardName; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
