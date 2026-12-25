package com.mealwise.module.leftover;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.mealwise.entity.Leftover;

public record LeftoverVO(@JsonUnwrapped Leftover leftover, String recipeName, String coverImg) {
}
