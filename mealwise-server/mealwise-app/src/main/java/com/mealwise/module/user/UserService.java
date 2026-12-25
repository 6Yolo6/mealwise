package com.mealwise.module.user;

import com.mealwise.entity.UserAppliance;
import java.util.List;

public interface UserService {
    record StatsVO(String month, long availableLots, long mealsCooked, long expiredLots) {}

    UserProfileVO profile(Long userId);

    StatsVO stats(Long userId, String month);

    UserPreferenceVO preference(Long userId);

    UserPreferenceVO updatePreference(Long userId, UserPreferenceDTO input);

    List<UserAppliance> appliances(Long userId);

    UserAppliance addAppliance(Long userId, ApplianceDTO input);

    void deleteAppliance(Long userId, Long id);
}
