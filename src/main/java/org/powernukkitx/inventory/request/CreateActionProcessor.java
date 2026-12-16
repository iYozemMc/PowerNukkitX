package org.powernukkitx.inventory.request;

import lombok.extern.slf4j.Slf4j;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CreateAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestActionType;
import org.powernukkitx.Player;
import org.powernukkitx.recipe.Recipe;

import static org.powernukkitx.inventory.request.CraftRecipeActionProcessor.CREATE_RECIPE_KEY;
import static org.powernukkitx.inventory.request.CraftRecipeActionProcessor.REMAINING_CREATES_KEY;

/**
 * Allay Project 2023/12/2
 *
 * @author daoge_cmd
 */
@Slf4j
public class CreateActionProcessor implements ItemStackRequestActionProcessor<CreateAction> {
    @Override
    public ItemStackRequestActionType getType() {
        return ItemStackRequestActionType.CREATE;
    }

    @Override
    public ActionResponse handle(CreateAction action, Player player, ItemStackRequestContext context) {
        Recipe recipe = context.get(CREATE_RECIPE_KEY);
        if (recipe == null) {
            log.debug("Rejecting create action from {} without a completed craft", player.getName());
            return context.error();
        }
        int resultsIndex = action.getResultsIndex();
        if (resultsIndex < 0 || resultsIndex >= recipe.getResults().size()) {
            log.warn("Result index {} is out of range for recipe {}", resultsIndex, recipe.getRecipeId());
            return context.error();
        }
        if (recipe.getResults().size() == 1) {
            return null;
        }
        int[] remainingCreates = context.get(REMAINING_CREATES_KEY);
        if (remainingCreates[resultsIndex] <= 0) {
            log.debug("Rejecting create action from {} for an already created result", player.getName());
            return context.error();
        }
        remainingCreates[resultsIndex]--;
        var output = recipe.getResults().get(resultsIndex);
        var createdOutput = player.getCreativeOutputInventory();
        createdOutput.setItem(0, output, false);
        return null;
    }
}
