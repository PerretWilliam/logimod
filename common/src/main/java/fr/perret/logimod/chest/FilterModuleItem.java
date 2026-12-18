package fr.perret.logimod.chest;

import fr.perret.logimod.registry.ModComponents;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Lists the items that pipes and hoppers may put into the chest. Set like a bundle, so it needs no screen: right-click
 * the module with an item to add or remove it, sneak and use it in hand to clear it.
 */
public class FilterModuleItem extends ChestModuleItem {
    public static final int MAX_ITEMS = 18;

    public FilterModuleItem(Properties properties) {
        super(properties);
    }

    public static List<ResourceKey<Item>> filter(ItemStack module) {
        return module.getOrDefault(ModComponents.FILTER, List.of());
    }

    @Override
    public boolean overrideOtherStackedOnMe(
            ItemStack stack, ItemStack other, Slot slot, ClickAction action, Player player, SlotAccess access) {
        if (action != ClickAction.SECONDARY
                || other.isEmpty()
                || other.getItem() instanceof FilterModuleItem
                || !slot.allowModification(player)) {
            return false;
        }
        var item = BuiltInRegistries.ITEM.getResourceKey(other.getItem()).orElseThrow();
        List<ResourceKey<Item>> filter = new ArrayList<>(filter(stack));
        if (!filter.remove(item) && filter.size() < MAX_ITEMS) {
            filter.add(item);
        }
        set(stack, filter);
        slot.setChanged();
        return true;
    }

    /** An empty filter has no component, so that it stacks with new modules. */
    private static void set(ItemStack stack, List<ResourceKey<Item>> filter) {
        stack.set(ModComponents.FILTER, filter.isEmpty() ? null : List.copyOf(filter));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive() || filter(stack).isEmpty()) {
            return InteractionResultHolder.pass(stack);
        }
        set(stack, List.of());
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltip, tooltipFlag);
        tooltip.add(Component.translatable("tooltip.logimod.filter.edit").withStyle(ChatFormatting.DARK_GRAY));
        for (ResourceKey<Item> key : filter(stack)) {
            // An item of a removed mod keeps its id in the list.
            Component name = BuiltInRegistries.ITEM
                    .getOptional(key)
                    .map(Item::getDescription)
                    .orElseGet(() -> Component.literal(key.location().toString()));
            tooltip.add(Component.literal("- ").append(name).withStyle(ChatFormatting.GRAY));
        }
    }
}
