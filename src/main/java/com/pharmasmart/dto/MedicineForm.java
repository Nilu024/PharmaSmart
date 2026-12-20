package com.pharmasmart.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.pharmasmart.constants.DrugSchedule;
import jakarta.validation.constraints.*;

public class MedicineForm {
    private Long id;
    @NotBlank(message = "Medicine name is required")
    @Size(max = 150)
    private String medicineName;
    @NotBlank
    @Size(max = 150)
    private String brandName;
    private Long categoryId;
    private Long manufacturerId;
    @NotBlank
    @Size(max = 50)
    private String dosageForm;
    @NotBlank
    @Size(max = 50)
    private String strength;
    @NotNull(message = "Select a schedule (OTC if unrestricted)")
    private DrugSchedule prescriptionCategory = DrugSchedule.OTC;
    @Pattern(regexp = "^$|^[0-9]{4,8}$", message = "HSN is 4 to 8 digits")
    private String hsnCode;
    @NotNull(message = "GST rate is required")
    @DecimalMin("0")
    @DecimalMax("100")
    private BigDecimal gstRate = new BigDecimal("12");
    @NotNull
    @Min(1)
    private Integer packSize;
    @NotNull
    @DecimalMin("0")
    private BigDecimal reorderLevel = BigDecimal.ZERO;
    @Size(max = 50)
    private String barcode;
    private List<UnitRow> units = new ArrayList<>();
    private List<IngredientRow> ingredients = new ArrayList<>();

    public static class UnitRow {
        private String unitName;
        private BigDecimal unitsPerBaseUnit;

        public String getUnitName() {
            return unitName;
        }

        public void setUnitName(String v) {
            this.unitName = v;
        }

        public BigDecimal getUnitsPerBaseUnit() {
            return unitsPerBaseUnit;
        }

        public void setUnitsPerBaseUnit(BigDecimal v) {
            this.unitsPerBaseUnit = v;
        }
    }

    public static class IngredientRow {
        private Long ingredientId;
        private BigDecimal strengthValue;
        private String strengthUnit;

        public Long getIngredientId() {
            return ingredientId;
        }

        public void setIngredientId(Long v) {
            this.ingredientId = v;
        }

        public BigDecimal getStrengthValue() {
            return strengthValue;
        }

        public void setStrengthValue(BigDecimal v) {
            this.strengthValue = v;
        }

        public String getStrengthUnit() {
            return strengthUnit;
        }

        public void setStrengthUnit(String v) {
            this.strengthUnit = v;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long v) {
        this.id = v;
    }

    public String getMedicineName() {
        return medicineName;
    }

    public void setMedicineName(String v) {
        this.medicineName = v;
    }

    public String getBrandName() {
        return brandName;
    }

    public void setBrandName(String v) {
        this.brandName = v;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(Long v) {
        this.categoryId = v;
    }

    public Long getManufacturerId() {
        return manufacturerId;
    }

    public void setManufacturerId(Long v) {
        this.manufacturerId = v;
    }

    public String getDosageForm() {
        return dosageForm;
    }

    public void setDosageForm(String v) {
        this.dosageForm = v;
    }

    public String getStrength() {
        return strength;
    }

    public void setStrength(String v) {
        this.strength = v;
    }

    public DrugSchedule getPrescriptionCategory() {
        return prescriptionCategory;
    }

    public void setPrescriptionCategory(DrugSchedule v) {
        this.prescriptionCategory = v;
    }

    public String getHsnCode() {
        return hsnCode;
    }

    public void setHsnCode(String v) {
        this.hsnCode = v;
    }

    public BigDecimal getGstRate() {
        return gstRate;
    }

    public void setGstRate(BigDecimal v) {
        this.gstRate = v;
    }

    public Integer getPackSize() {
        return packSize;
    }

    public void setPackSize(Integer v) {
        this.packSize = v;
    }

    public BigDecimal getReorderLevel() {
        return reorderLevel;
    }

    public void setReorderLevel(BigDecimal v) {
        this.reorderLevel = v;
    }

    public String getBarcode() {
        return barcode;
    }

    public void setBarcode(String v) {
        this.barcode = v;
    }

    public List<UnitRow> getUnits() {
        return units;
    }

    public void setUnits(List<UnitRow> v) {
        this.units = v;
    }

    public List<IngredientRow> getIngredients() {
        return ingredients;
    }

    public void setIngredients(List<IngredientRow> v) {
        this.ingredients = v;
    }
}
