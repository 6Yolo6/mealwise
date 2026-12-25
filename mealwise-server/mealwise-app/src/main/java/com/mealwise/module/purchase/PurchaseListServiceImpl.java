package com.mealwise.module.purchase;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import com.mealwise.entity.FoodItem;
import com.mealwise.entity.Inventory;
import com.mealwise.entity.PurchaseItem;
import com.mealwise.entity.PurchaseList;
import com.mealwise.mapper.FoodItemMapper;
import com.mealwise.mapper.PurchaseItemMapper;
import com.mealwise.mapper.PurchaseListMapper;
import com.mealwise.module.inventory.InventoryAddDTO;
import com.mealwise.module.inventory.InventoryService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class PurchaseListServiceImpl implements PurchaseListService {
    private static final int MAX_ITEMS = 100;
    private final PurchaseListMapper lists;
    private final PurchaseItemMapper items;
    private final FoodItemMapper foods;
    private final InventoryService inventory;
    private final PurchaseShortages shortages;

    @Override
    @Transactional(readOnly = true)
    public List<PurchaseListVO> lists(Long userId, String status) {
        var owned = lists.selectList(Wrappers.<PurchaseList>lambdaQuery()
                .eq(PurchaseList::getUserId, userId).eq(PurchaseList::getStatus, status)
                .orderByDesc(PurchaseList::getId));
        if (owned.isEmpty()) return List.of();
        var ids = owned.stream().map(PurchaseList::getId).toList();
        var grouped = views(findItems(userId, ids)).stream().collect(Collectors.groupingBy(PurchaseListVO.Item::listId));
        return owned.stream().map(list -> PurchaseListVO.from(list, grouped.getOrDefault(list.getId(), List.of())))
                .toList();
    }

    @Override
    public PurchaseListVO create(Long userId, PurchaseDTO.ListInfo info) {
        var list = new PurchaseList();
        list.setUserId(userId);
        list.setStatus("active");
        list.setTitle(title(info));
        list.setTargetDate(info == null ? null : info.targetDate());
        list.setTotalEstPrice(BigDecimal.ZERO);
        requireOne(lists.insert(list));
        return PurchaseListVO.from(list, List.of());
    }

    @Override
    public PurchaseListVO rename(Long userId, Long listId, PurchaseDTO.ListInfo info) {
        var list = active(userId, listId);
        list.setTitle(title(info));
        list.setTargetDate(info.targetDate());
        requireOne(lists.update(Wrappers.<PurchaseList>lambdaUpdate()
                .eq(PurchaseList::getUserId, userId).eq(PurchaseList::getId, listId)
                .set(PurchaseList::getTitle, list.getTitle()).set(PurchaseList::getTargetDate, list.getTargetDate())));
        return PurchaseListVO.from(list, views(findItems(userId, List.of(listId))));
    }

    @Override
    public void delete(Long userId, Long listId) {
        active(userId, listId);
        items.delete(Wrappers.<PurchaseItem>lambdaQuery().eq(PurchaseItem::getUserId, userId)
                .eq(PurchaseItem::getListId, listId));
        requireOne(lists.delete(Wrappers.<PurchaseList>lambdaQuery().eq(PurchaseList::getUserId, userId)
                .eq(PurchaseList::getId, listId)));
    }

    @Override
    public PurchaseListVO.Item addItem(Long userId, Long listId, PurchaseDTO.AddItem input) {
        active(userId, listId);
        long count = items.selectCount(Wrappers.<PurchaseItem>lambdaQuery().eq(PurchaseItem::getUserId, userId)
                .eq(PurchaseItem::getListId, listId));
        checkLimit(count + 1);
        var view = insert(userId, listId, input, foods.selectById(input.foodId()), "manual");
        recalculate(userId, listId);
        return view;
    }

    @Override
    public PurchaseListVO.Item editItem(Long userId, Long listId, Long itemId, PurchaseDTO.EditItem input) {
        active(userId, listId);
        var item = items.selectOne(Wrappers.<PurchaseItem>lambdaQuery().eq(PurchaseItem::getUserId, userId)
                .eq(PurchaseItem::getListId, listId).eq(PurchaseItem::getId, itemId));
        if (item == null) throw new BizException(ErrorCode.NOT_FOUND, "采购条目不存在");
        var food = foods.selectById(item.getFoodId());
        if (input.getUnit() != null) item.setUnit(input.getUnit().strip());
        validateUnit(food, item.getUnit());
        if (input.getQuantity() != null) item.setQuantity(input.getQuantity());
        if (input.isEstimatePresent()) item.setEstPrice(input.getEstPrice());
        if (input.isActualPresent()) item.setActualPrice(input.getActualPrice());
        if (input.getNote() != null) item.setNote(input.getNote().strip());
        if (input.getIsChecked() != null) item.setIsChecked(input.getIsChecked());
        requireOne(items.update(Wrappers.<PurchaseItem>lambdaUpdate().eq(PurchaseItem::getUserId, userId)
                .eq(PurchaseItem::getListId, listId).eq(PurchaseItem::getId, itemId)
                .set(PurchaseItem::getQuantity, item.getQuantity()).set(PurchaseItem::getUnit, item.getUnit())
                .set(PurchaseItem::getEstPrice, item.getEstPrice()).set(PurchaseItem::getActualPrice, item.getActualPrice())
                .set(PurchaseItem::getNote, item.getNote()).set(PurchaseItem::getIsChecked, item.getIsChecked())));
        if (input.isEstimatePresent()) recalculate(userId, listId);
        return PurchaseListVO.Item.from(item, food);
    }

    @Override
    public void deleteItem(Long userId, Long listId, Long itemId) {
        active(userId, listId);
        if (items.delete(Wrappers.<PurchaseItem>lambdaQuery().eq(PurchaseItem::getUserId, userId)
                .eq(PurchaseItem::getListId, listId).eq(PurchaseItem::getId, itemId)) != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "采购条目不存在");
        }
        recalculate(userId, listId);
    }

    @Override
    public PurchaseListVO fromRecommendations(Long userId, PurchaseDTO.Recipes input) {
        var plan = shortages.plan(userId, input);
        checkLimit(plan.missing().size());
        var dictionary = dictionary(plan.missing().keySet().stream().map(PurchaseShortages.FoodUnit::foodId).toList());
        var list = create(userId, new PurchaseDTO.ListInfo(plan.title(), null));
        var added = new ArrayList<PurchaseListVO.Item>();
        plan.missing().forEach((key, quantity) -> {
            var item = new PurchaseDTO.AddItem(key.foodId(), quantity, key.unit(), null, null, null);
            added.add(insert(userId, list.id(), item, dictionary.get(key.foodId()), "recommend"));
        });
        return new PurchaseListVO(list.id(), list.title(), list.status(), list.targetDate(), list.totalEstPrice(), added);
    }

    @Override
    public List<Inventory> importToInventory(Long userId, Long listId) {
        var list = findList(userId, listId, true);
        if ("done".equals(list.getStatus())) return List.of();
        requireActive(list);
        var lines = findItems(userId, List.of(listId));
        if (lines.isEmpty() || lines.stream().anyMatch(item -> !Integer.valueOf(1).equals(item.getIsChecked()))) {
            throw new BizException(ErrorCode.CONFLICT, "请勾选全部已购食材后再入库");
        }
        var dictionary = dictionary(lines.stream().map(PurchaseItem::getFoodId).toList());
        var batch = lines.stream().map(item -> {
            var food = dictionary.get(item.getFoodId());
            validateUnit(food, item.getUnit());
            String storage = food.getFridgeDays() == null && food.getShelfDays() != null ? "fresh" : "fridge";
            return new InventoryAddDTO(item.getFoodId(), item.getQuantity(), item.getUnit(), storage,
                    null, null, item.getActualPrice(), item.getNote());
        }).toList();
        var added = inventory.addFromPurchase(userId, batch, lines.stream().map(PurchaseItem::getId).toList());
        requireOne(lists.update(Wrappers.<PurchaseList>lambdaUpdate().eq(PurchaseList::getUserId, userId)
                .eq(PurchaseList::getId, listId).eq(PurchaseList::getStatus, "active").set(PurchaseList::getStatus, "done")));
        return added;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MarketGateway.Item> pendingItems(Long userId, Long listId) {
        requireActive(findList(userId, listId, false));
        var pending = views(findItems(userId, List.of(listId))).stream().filter(item -> item.isChecked() == 0)
                .map(item -> {
                    if (!item.unitOptions().contains(item.unit())) throw new BizException(ErrorCode.FOOD_NOT_FOUND);
                    return new MarketGateway.Item(item.foodName(), item.quantity(), item.unit());
                }).toList();
        if (pending.isEmpty()) throw new BizException(ErrorCode.INVALID_PARAM, "当前没有待购食材");
        return pending;
    }

    private PurchaseListVO.Item insert(Long userId, Long listId, PurchaseDTO.AddItem input, FoodItem food, String source) {
        validateUnit(food, input.unit().strip());
        var item = new PurchaseItem();
        item.setListId(listId);
        item.setUserId(userId);
        item.setFoodId(input.foodId());
        item.setQuantity(input.quantity());
        item.setUnit(input.unit().strip());
        item.setEstPrice(input.estPrice());
        item.setActualPrice(input.actualPrice());
        item.setNote(input.note() == null ? null : input.note().strip());
        item.setIsChecked(0);
        item.setSource(source);
        requireOne(items.insert(item));
        return PurchaseListVO.Item.from(item, food);
    }

    private PurchaseList active(Long userId, Long listId) {
        var list = findList(userId, listId, true);
        requireActive(list);
        return list;
    }

    private PurchaseList findList(Long userId, Long listId, boolean lock) {
        var list = lists.selectOne(Wrappers.<PurchaseList>lambdaQuery().eq(PurchaseList::getUserId, userId)
                .eq(PurchaseList::getId, listId).last(lock, "FOR UPDATE"));
        if (list == null) throw new BizException(ErrorCode.NOT_FOUND, "采购清单不存在");
        return list;
    }

    private List<PurchaseItem> findItems(Long userId, List<Long> ids) {
        return items.selectList(Wrappers.<PurchaseItem>lambdaQuery().eq(PurchaseItem::getUserId, userId)
                .in(PurchaseItem::getListId, ids).orderByAsc(PurchaseItem::getId));
    }

    private Map<Long, FoodItem> dictionary(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return foods.selectByIds(ids.stream().distinct().toList()).stream()
                .collect(Collectors.toMap(FoodItem::getId, Function.identity()));
    }

    private List<PurchaseListVO.Item> views(List<PurchaseItem> entries) {
        var dictionary = dictionary(entries.stream().map(PurchaseItem::getFoodId).toList());
        return entries.stream().map(item -> PurchaseListVO.Item.from(item, dictionary.get(item.getFoodId()))).toList();
    }

    private void recalculate(Long userId, Long listId) {
        var total = items.selectList(Wrappers.<PurchaseItem>lambdaQuery().select(PurchaseItem::getEstPrice)
                        .eq(PurchaseItem::getUserId, userId).eq(PurchaseItem::getListId, listId)
                        .isNotNull(PurchaseItem::getEstPrice)).stream()
                .map(PurchaseItem::getEstPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        requireOne(lists.update(Wrappers.<PurchaseList>lambdaUpdate().eq(PurchaseList::getUserId, userId)
                .eq(PurchaseList::getId, listId).set(PurchaseList::getTotalEstPrice, total)));
    }

    private static String title(PurchaseDTO.ListInfo info) {
        return info == null || info.title() == null || info.title().isBlank() ? "本周采购" : info.title().strip();
    }

    private static void requireActive(PurchaseList list) {
        if (!"active".equals(list.getStatus())) throw new BizException(ErrorCode.CONFLICT, "采购清单已经结束");
    }

    private static void requireOne(int rows) {
        if (rows != 1) throw new BizException(ErrorCode.CONFLICT);
    }

    private static void checkLimit(long size) {
        if (size > MAX_ITEMS) throw new BizException(ErrorCode.INVALID_PARAM, "每张清单最多 100 项，请分批采购");
    }

    private static void validateUnit(FoodItem food, String unit) {
        if (food == null) throw new BizException(ErrorCode.FOOD_NOT_FOUND);
        if (!Objects.equals(food.getUnitDefault(), unit)
                && (food.getUnitOptions() == null || !food.getUnitOptions().contains(unit))) {
            throw new BizException(ErrorCode.INVALID_PARAM, "请选择“" + food.getName() + "”支持的单位");
        }
    }
}
