package com.mealwise.module.family;

import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class HouseholdServiceImpl implements HouseholdService {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    @Override
    @Transactional(readOnly = true)
    public Long inventoryOwner(Long userId) {
        return jdbc.queryForObject("SELECT COALESCE((SELECT owner_id FROM kitchen_member WHERE user_id=?), ?)",
                Long.class, userId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public Household current(Long userId) {
        Long owner = inventoryOwner(userId);
        List<String> names = jdbc.queryForList("SELECT name FROM kitchen_household WHERE owner_id=?", String.class, owner);
        if (names.isEmpty()) return new Household(null, false, List.of());
        var members = jdbc.query("""
                SELECT member.user_id, account.nickname FROM kitchen_member member
                JOIN app_user account ON account.id=member.user_id
                WHERE member.owner_id=? ORDER BY member.joined_at,member.user_id
                """, (row, index) -> new Member(row.getLong(1), row.getString(2), row.getLong(1) == owner), owner);
        return new Household(names.getFirst(), owner.equals(userId), members);
    }

    @Override
    public Household create(Long userId, String name) {
        try {
            jdbc.update("INSERT INTO kitchen_household(owner_id,name) VALUES(?,?)", userId, name.strip());
            addMember(userId, userId);
        } catch (DuplicateKeyException duplicate) {
            throw new BizException(ErrorCode.CONFLICT, "已拥有共享厨房");
        }
        return current(userId);
    }

    private void addMember(Long userId, Long owner) {
        try {
            jdbc.update("INSERT INTO kitchen_member(user_id,owner_id) VALUES(?,?)", userId, owner);
        } catch (DuplicateKeyException duplicate) {
            throw new BizException(ErrorCode.CONFLICT, "请先退出当前厨房");
        }
    }

    @Override
    public Invite invite(Long userId) {
        byte[] bytes = new byte[8];
        random.nextBytes(bytes);
        String code = HexFormat.of().withUpperCase().formatHex(bytes);
        var expiry = LocalDateTime.now(clock).plusMinutes(30).withNano(0);
        int changed = jdbc.update("UPDATE kitchen_household SET invite_hash=UNHEX(SHA2(?,256)),invite_until=? WHERE owner_id=?",
                code, expiry, userId);
        if (changed != 1) throw new BizException(ErrorCode.FORBIDDEN, "仅创建人可发出邀请");
        return new Invite(code, expiry);
    }

    @Override
    public Household join(Long userId, String code) {
        List<Long> owners = jdbc.queryForList("""
                SELECT owner_id FROM kitchen_household
                WHERE invite_hash=UNHEX(SHA2(?,256)) AND invite_until>? FOR UPDATE
                """, Long.class, code.strip().toUpperCase(Locale.ROOT), LocalDateTime.now(clock));
        if (owners.isEmpty()) throw new BizException(ErrorCode.INVALID_PARAM, "邀请码无效或已过期");
        Long owner = owners.getFirst();
        addMember(userId, owner);
        jdbc.update("UPDATE kitchen_household SET invite_hash=NULL,invite_until=NULL WHERE owner_id=?", owner);
        return current(userId);
    }

    @Override
    public void leave(Long userId) {
        if (jdbc.update("DELETE FROM kitchen_household WHERE owner_id=?", userId) == 0) {
            jdbc.update("DELETE FROM kitchen_member WHERE user_id=?", userId);
        }
    }

    @Override
    public void remove(Long userId, Long memberId) {
        if (userId.equals(memberId) || jdbc.update("DELETE FROM kitchen_member WHERE owner_id=? AND user_id=?",
                userId, memberId) != 1) throw new BizException(ErrorCode.FORBIDDEN);
    }
}
