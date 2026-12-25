package com.mealwise.module.inventory;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class InventoryUpdateDTO {
    @Positive
    private Long foodId;
    @Size(max = 64)
    private String customName;
    @Size(max = 32768)
    private String photo;
    @PositiveOrZero @Digits(integer = 8, fraction = 2)
    private BigDecimal quantity;
    @Pattern(regexp = ".*\\S.*") @Size(max = 16)
    private String unit;
    @Pattern(regexp = "fresh|fridge|freeze")
    private String storageType;
    private LocalDate expireDate;
    private LocalDate purchaseDate;
    @PositiveOrZero @Digits(integer = 6, fraction = 2)
    private BigDecimal purchasePrice;
    @Size(max = 256)
    private String note;
    @JsonIgnore @Setter(AccessLevel.NONE)
    private boolean expireDatePresent;
    @JsonIgnore @Setter(AccessLevel.NONE)
    private boolean purchasePricePresent;

    public void setExpireDate(LocalDate expireDate) {
        this.expireDatePresent = true;
        this.expireDate = expireDate;
    }

    public void setPurchasePrice(BigDecimal purchasePrice) {
        this.purchasePricePresent = true;
        this.purchasePrice = purchasePrice;
    }
}
