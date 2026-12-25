package com.mealwise.module.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApplianceDTO(@NotBlank @Size(max = 64) String appliance,
                           @Size(max = 64) String brand, @Size(max = 64) String model) {}
