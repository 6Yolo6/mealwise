package com.mealwise.module.inventory;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.InventoryLog;
import com.mealwise.mapper.FoodItemMapper;
import com.mealwise.mapper.InventoryLogMapper;
import com.mealwise.mapper.InventoryMapper;
import com.mealwise.module.family.HouseholdService;
import com.mealwise.module.food.FoodItemService;
import com.mealwise.module.inventory.query.InventoryQueryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@Validated
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class InventoryServiceImpl implements InventoryService {
    static final int EXPIRING_DAYS = 2;

    private final InventoryMapper inventoryMapper;
    private final InventoryQueryMapper queries;
    private final InventoryLogMapper logMapper;
    private final FoodItemMapper foodItemMapper;
    private final FoodItemService foodItemService;
    private final HouseholdService households;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public InventoryOverview overview(Long userId) {
        var ownerId = households.inventoryOwner(userId);
        var today = LocalDate.now(clock);
        var soon = today.plusDays(EXPIRING_DAYS);
        var overview = queries.overview(ownerId, today, soon);
        var next = queries.pageForUser(new Page<>(1, 3, false), ownerId, 5, null, null, today, soon);
        overview.setItems(next.getRecords());
        return overview;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InventoryVO> list(Long userId, Integer status, String category, String keyword, int page, int size) {
        LocalDate today = LocalDate.now(clock);
        return queries.pageForUser(new Page<>(page, size), households.inventoryOwner(userId), status,
                category == null ? null : category.strip(), keyword == null ? null : keyword.strip(),
                today, today.plusDays(EXPIRING_DAYS));
    }

    @Override
    public List<Inventory> addBatch(Long userId, List<InventoryAddDTO> items) {
        return insertItems(userId, items, "manual", java.util.Collections.nCopies(items.size(), null));
    }

    @Override
    public List<Inventory> addFromPurchase(Long userId, List<InventoryAddDTO> items, List<Long> purchaseItemIds) {
        if (items.size() != purchaseItemIds.size()) throw new BizException(ErrorCode.INVALID_PARAM);
        return insertItems(userId, items, "purchase_item", purchaseItemIds);
    }

    @Override
    public List<Inventory> addFromRecognition(Long userId, Long logId, List<InventoryAddDTO> items) {
        return insertItems(userId, items, "ai_recognition", java.util.Collections.nCopies(items.size(), logId));
    }

    private List<Inventory> insertItems(Long userId, List<InventoryAddDTO> items, String refType, List<Long> refIds) {
        Long ownerId = households.inventoryOwner(userId);
        List<Long> ids = items.stream().map(InventoryAddDTO::foodId).filter(Objects::nonNull).distinct().toList();
        Map<Long, FoodItem> foods = ids.isEmpty() ? Map.of() : foodItemMapper.selectByIds(ids).stream()
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));
        if (foods.size() != ids.size()) {
            throw new BizException(ErrorCode.FOOD_NOT_FOUND);
        }
        LocalDate today = LocalDate.now(clock);
        List<Inventory> added = new ArrayList<>(items.size());
        for (InventoryAddDTO item : items) {
            Inventory entry = new Inventory();
            entry.setUserId(ownerId);
            entry.setFoodId(item.foodId());
            entry.setCustomName(customName(item.foodId(), item.customName()));
            entry.setPhoto(InventoryPhoto.validate(item.photo()));
            entry.setQuantity(item.quantity());
            entry.setUnit(item.unit().strip());
            entry.setStorageType(Objects.requireNonNullElse(item.storageType(), "fridge"));
            entry.setPurchaseDate(Objects.requireNonNullElse(item.purchaseDate(), today));
            entry.setExpireDate(item.expireDate() != null || item.foodId() == null ? item.expireDate()
                    : estimateExpiry(foods.get(item.foodId()), entry.getStorageType(), entry.getPurchaseDate()));
            entry.setPurchasePrice(item.purchasePrice());
            entry.setNote(item.note());
            entry.setStatus(status(entry.getQuantity(), entry.getExpireDate(), today));
            added.add(entry);
        }
        for (int index = 0; index < added.size(); index++) {
            Inventory entry = added.get(index);
            requireOne(inventoryMapper.insert(entry));
            recordChange(entry, "ADD", entry.getQuantity(), refType, refIds.get(index));
        }
        return added;
    }

    @Override
    public Inventory update(Long userId, Long id, InventoryUpdateDTO item) {
        userId = households.inventoryOwner(userId);
        Inventory before = lock(userId, id);
        LocalDate today = LocalDate.now(clock);
        boolean replaceFood = item.getFoodId() != null || item.getCustomName() != null;
        Long foodId = replaceFood ? item.getFoodId() : before.getFoodId();
        String name = replaceFood ? customName(foodId, item.getCustomName()) : before.getCustomName();
        String storage = Objects.requireNonNullElse(item.getStorageType(), before.getStorageType());
        BigDecimal quantity = Objects.requireNonNullElse(item.getQuantity(), before.getQuantity());
        LocalDate purchased = item.getPurchaseDate() == null ? before.getPurchaseDate() : item.getPurchaseDate();
        LocalDate expiry = item.isExpireDatePresent() ? item.getExpireDate() : before.getExpireDate();
        boolean estimate = item.isExpireDatePresent() && expiry == null;
        if (foodId != null && (estimate || !foodId.equals(before.getFoodId()))) {
            FoodItem food = foodItemService.detail(foodId);
            if (estimate) {
                expiry = estimateExpiry(food, storage, Objects.requireNonNullElse(purchased, today));
            }
        }
        var changes = Wrappers.<Inventory>lambdaUpdate()
                .eq(Inventory::getUserId, userId).eq(Inventory::getId, id)
                .set(Inventory::getFoodId, foodId)
                .set(Inventory::getCustomName, name)
                .set(item.getPhoto() != null, Inventory::getPhoto, InventoryPhoto.validate(item.getPhoto()))
                .set(Inventory::getQuantity, quantity)
                .set(Inventory::getUnit, Objects.requireNonNullElse(item.getUnit(), before.getUnit()).strip())
                .set(Inventory::getStorageType, storage)
                .set(Inventory::getPurchaseDate, purchased)
                .set(Inventory::getExpireDate, expiry)
                .set(item.isPurchasePricePresent(), Inventory::getPurchasePrice, item.getPurchasePrice())
                .set(item.getNote() != null, Inventory::getNote, item.getNote())
                .set(Inventory::getStatus, status(quantity, expiry, today));
        requireOne(inventoryMapper.update(changes));
        Inventory updated = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getUserId, userId).eq(Inventory::getId, id));
        recordChange(updated, "ADJUST", quantity.subtract(before.getQuantity()), "manual", null);
        return updated;
    }

    @Override
    public void delete(Long userId, Long id) {
        removeLot(households.inventoryOwner(userId), id);
    }

    @Override
    public void deleteBatch(Long userId, List<Long> ids) {
        Long ownerId = households.inventoryOwner(userId);
        ids.stream().distinct().sorted().forEach(id -> removeLot(ownerId, id));
    }

    private void removeLot(Long userId, Long id) {
        Inventory entry = lock(userId, id);
        requireOne(inventoryMapper.delete(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getUserId, userId).eq(Inventory::getId, id)));
        boolean expired = status(entry.getQuantity(), entry.getExpireDate(), LocalDate.now(clock)) == 3;
        BigDecimal delta = entry.getQuantity().negate();
        entry.setQuantity(BigDecimal.ZERO);
        recordChange(entry, expired ? "EXPIRE" : "ADJUST", delta, "manual", null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryVO> expiring(Long userId, int days) {
        LocalDate today = LocalDate.now(clock);
        return queries.expiring(households.inventoryOwner(userId), today, today.plusDays(EXPIRING_DAYS), today.plusDays(days));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<InventoryLog> logs(Long userId, Long inventoryId, int page, int size) {
        return logMapper.selectPage(new Page<>(page, size), Wrappers.<InventoryLog>lambdaQuery()
                .eq(InventoryLog::getUserId, households.inventoryOwner(userId))
                .eq(inventoryId != null, InventoryLog::getInventoryId, inventoryId)
                .orderByDesc(InventoryLog::getId));
    }

    private Inventory lock(Long userId, Long id) {
        Inventory result = inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getUserId, userId).eq(Inventory::getId, id).last("FOR UPDATE"));
        if (result == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "库存条目不存在");
        }
        return result;
    }

    private void recordChange(Inventory entry, String type, BigDecimal delta, String refType, Long refId) {
        InventoryLog change = new InventoryLog();
        change.setInventoryId(entry.getId());
        change.setUserId(entry.getUserId());
        change.setChangeType(type);
        change.setDelta(delta);
        change.setQuantityAfter(entry.getQuantity());
        change.setRefType(refType);
        change.setRefId(refId);
        change.setNote(entry.getNote());
        requireOne(logMapper.insert(change));
        if (delta.signum() < 0) {
            log.info("inventory_change userId={} inventoryId={} type={} delta={} remaining={}",
                    entry.getUserId(), entry.getId(), type, delta, entry.getQuantity());
        }
    }

    private static String customName(Long foodId, String name) {
        if (foodId != null && name == null) return null;
        if (foodId == null && name != null && !name.isBlank()) return name.strip();
        throw new BizException(ErrorCode.INVALID_PARAM, "请选择词典食材或输入自定义名称");
    }

    private static LocalDate estimateExpiry(FoodItem food, String storage, LocalDate purchased) {
        Integer days = switch (storage) {
            case "fresh" -> food.getShelfDays();
            case "fridge" -> food.getFridgeDays();
            case "freeze" -> food.getFreezeDays();
            default -> throw new BizException(ErrorCode.INVALID_PARAM, "存储方式无效");
        };
        return days == null ? null : purchased.plusDays(days);
    }

    private static int status(BigDecimal quantity, LocalDate expiry, LocalDate today) {
        if (quantity.signum() == 0) {
            return 4;
        }
        if (expiry == null || expiry.isAfter(today.plusDays(EXPIRING_DAYS))) {
            return 1;
        }
        return expiry.isBefore(today) ? 3 : 2;
    }

    private static void requireOne(int rows) {
        if (rows != 1) {
            throw new BizException(ErrorCode.CONFLICT, "库存写入失败，请刷新后重试");
        }
    }
}
