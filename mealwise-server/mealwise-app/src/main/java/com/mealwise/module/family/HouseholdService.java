package com.mealwise.module.family;

import java.time.LocalDateTime;
import java.util.List;

public interface HouseholdService {
    record Member(Long userId, String nickname, boolean owner) {}
    record Household(String name, boolean owner, List<Member> members) {}
    record Invite(String code, LocalDateTime expiresAt) {}

    Long inventoryOwner(Long userId);
    Household current(Long userId);
    Household create(Long userId, String name);
    Invite invite(Long userId);
    Household join(Long userId, String code);
    void leave(Long userId);
    void remove(Long userId, Long memberId);
}
