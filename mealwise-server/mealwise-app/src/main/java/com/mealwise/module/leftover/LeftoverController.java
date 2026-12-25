package com.mealwise.module.leftover;

import com.mealwise.common.result.R;
import com.mealwise.entity.Leftover;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/leftovers")
@RequiredArgsConstructor
public class LeftoverController {
    private final LeftoverService service;

    @GetMapping
    public R<List<LeftoverVO>> list(@AuthenticationPrincipal Long userId,
            @RequestParam(defaultValue = "active") @Pattern(regexp = "active|consumed|discarded") String status) {
        return R.ok(service.list(userId, status));
    }

    @PostMapping
    public R<Leftover> create(@AuthenticationPrincipal Long userId, @Valid @RequestBody LeftoverDTO input) {
        return R.ok(service.create(userId, input, null));
    }

    @PutMapping("/{id}/consume")
    public R<Leftover> consume(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id) {
        return R.ok(service.resolve(userId, id, true));
    }

    @PutMapping("/{id}/discard")
    public R<Leftover> discard(@AuthenticationPrincipal Long userId, @PathVariable @Positive Long id) {
        return R.ok(service.resolve(userId, id, false));
    }
}
