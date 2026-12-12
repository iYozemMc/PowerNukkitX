package org.powernukkitx.inventory.request;


import lombok.extern.slf4j.Slf4j;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftResultsDeprecatedAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestActionType;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.InputInventory;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.ItemID;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.nbt.tag.ListTag;
import org.powernukkitx.nbt.tag.NumberTag;
import org.powernukkitx.nbt.tag.Tag;
import org.powernukkitx.recipe.Recipe;
import org.powernukkitx.recipe.RecipeType;

import java.util.List;
import java.util.Set;

import static org.powernukkitx.inventory.request.CraftRecipeActionProcessor.MULTI_CRAFTS_KEY;
import static org.powernukkitx.inventory.request.CraftRecipeActionProcessor.MULTI_INPUT_KEY;
import static org.powernukkitx.inventory.request.CraftRecipeActionProcessor.MULTI_RESULT_KEY;
import static org.powernukkitx.inventory.request.CraftRecipeActionProcessor.RECIPE_DATA_KEY;

/**
 * Allay Project 2023/12/2
 *
 * @author daoge_cmd | CoolLoong
 */
@Slf4j
public class CraftResultDeprecatedActionProcessor implements ItemStackRequestActionProcessor<CraftResultsDeprecatedAction> {
    public static final String NO_RESPONSE_DESTROY_KEY = "noResponseForDestroyAction";
    private static final Set<String> MUTABLE_TAGS = Set.of("generation", "customColor", "map_scale", "map_uuid", "map_is_scaling", "map_name_index");
    private static final Set<String> ROCKET_TAGS = Set.of("Fireworks");
    private static final Set<String> FIREWORKS_TAGS = Set.of("Flight", "Explosions");
    private static final Set<String> STAR_TAGS = Set.of("FireworksItem", "customColor");

    @Override
    public ItemStackRequestActionType getType() {
        return ItemStackRequestActionType.CRAFT_RESULTS;
    }

    @Override
    public ActionResponse handle(CraftResultsDeprecatedAction action, Player player, ItemStackRequestContext context) {
        if (context.has(RECIPE_DATA_KEY) && ((Recipe) context.get(RECIPE_DATA_KEY)).getType() == RecipeType.MULTI) {
            Item resultItem = context.get(MULTI_RESULT_KEY);
            if (resultItem == null || resultItem.isNull()) {
                var resultItems = action.getResultItemsDeprecated();
                if (resultItems == null || resultItems.length == 0) {
                    log.warn("Multi recipe result is missing!");
                    return context.error();
                }
                resultItem = Item.fromNetwork(resultItems[0]);
                if (resultItem.isNull() || resultItem.getCount() <= 0 || resultItem.getCount() > resultItem.getMaxStackSize()) {
                    log.warn("Invalid multi recipe result {}!", resultItem);
                    return context.error();
                }
                List<Item> inputs = context.get(MULTI_INPUT_KEY);
                Integer crafts = context.get(MULTI_CRAFTS_KEY);
                if (inputs == null || crafts == null || !isResultBackedByInput(inputs, crafts, resultItem)) {
                    log.warn("Multi recipe result {} is not backed by the crafting input!", resultItem);
                    return context.error();
                }
            }
            var createdOutput = player.getCreativeOutputInventory();
            resultItem.autoAssignStackNetworkId();
            createdOutput.setItem(0, resultItem, false);
            return null;
        }
        // The destroy actions that follow a craft only clear leftovers of slots the server already
        // emptied. Without such a craft in this request there is nothing to swallow, so the key stays
        // unset and DestroyActionProcessor validates the destroy for real.
        if (context.hasServerConsumed()) {
            context.put(NO_RESPONSE_DESTROY_KEY, true);
        }
        return null;
    }

    static boolean isResultBackedByInput(List<Item> inputs, int crafts, Item result) {
        if (crafts < 1 || inputs.isEmpty() || result.hasEnchantments()) {
            return false;
        }
        String id = result.getId();
        if (id.equals(ItemID.SHIELD)) {
            return false;
        }
        if (id.equals(ItemID.FIREWORK_ROCKET)) {
            return isValidFireworkRocket(inputs, crafts, result);
        }
        if (id.equals(ItemID.FIREWORK_STAR)) {
            return isValidFireworkStar(inputs, crafts, result);
        }
        if (result.getCount() > crafts * inputs.size()) {
            return false;
        }
        CompoundTag resultTag = stripMutableTags(result.getNbt());
        for (Item ingredient : inputs) {
            if (ingredient.getId().equals(id) && resultTag.equals(stripMutableTags(ingredient.getNbt()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValidFireworkRocket(List<Item> inputs, int crafts, Item result) {
        int paper = 0;
        int gunpowder = 0;
        int stars = 0;
        for (Item ingredient : inputs) {
            switch (ingredient.getId()) {
                case ItemID.PAPER -> paper++;
                case ItemID.GUNPOWDER -> gunpowder++;
                case ItemID.FIREWORK_STAR -> stars++;
                default -> {
                    return false;
                }
            }
        }

        if (paper != 1 || gunpowder < 1 || gunpowder > 3 || result.getCount() > 3 * crafts) {
            return false;
        }
        CompoundTag tag = result.getNbt();
        if (tag == null) {
            return true;
        }
        if (!ROCKET_TAGS.containsAll(tag.getTags().keySet())) {
            return false;
        }
        Tag fireworksTag = tag.getTags().get("Fireworks");
        if (fireworksTag == null) {
            return true;
        }
        if (!(fireworksTag instanceof CompoundTag fireworks) || !FIREWORKS_TAGS.containsAll(fireworks.getTags().keySet())) {
            return false;
        }
        Tag flightTag = fireworks.getTags().get("Flight");
        int flight = flightTag == null ? 0 : flightTag instanceof NumberTag<?> number ? number.getData().intValue() : -1;
        Tag explosionsTag = fireworks.getTags().get("Explosions");
        int explosions = explosionsTag == null ? 0 : explosionsTag instanceof ListTag<?> list ? list.size() : Integer.MAX_VALUE;
        return flight >= 0 && flight <= gunpowder && explosions <= stars;
    }

    private static boolean isValidFireworkStar(List<Item> inputs, int crafts, Item result) {
        int gunpowder = 0;
        int stars = 0;
        for (Item ingredient : inputs) {
            if (ingredient.getId().equals(ItemID.GUNPOWDER)) {
                gunpowder++;
            } else if (ingredient.getId().equals(ItemID.FIREWORK_STAR)) {
                stars++;
            }
        }
        if (gunpowder + stars != 1 || result.getCount() > crafts) {
            return false;
        }
        CompoundTag tag = result.getNbt();
        return tag == null || STAR_TAGS.containsAll(tag.getTags().keySet());
    }

    private static CompoundTag stripMutableTags(CompoundTag tag) {
        CompoundTag copy = tag == null ? new CompoundTag() : tag.copy();
        for (String key : MUTABLE_TAGS) {
            copy.remove(key);
        }
        return copy;
    }
}
