package fr.perret.logimod.crafting;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Tells a crafting table what to craft. Used in hand, it opens a grid that assigns its recipe. */
public class RecipeModuleItem extends Item {
    public RecipeModuleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            player.openMenu(new SimpleMenuProvider(
                    (containerId, inventory, user) -> RecipeModuleMenu.server(containerId, inventory, hand),
                    Component.translatable(getDescriptionId())));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        return RecipePattern.of(stack)
                .filter(recipe -> !recipe.result().isEmpty())
                .<Component>map(recipe -> Component.translatable(
                        getDescriptionId() + ".assigned", recipe.result().getHoverName()))
                .orElseGet(() -> super.getName(stack));
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag tooltipFlag) {
        RecipePattern.of(stack)
                .ifPresentOrElse(
                        recipe -> {
                            for (ItemStack ingredient : recipe.ingredients()) {
                                tooltip.add(line(ingredient).withStyle(ChatFormatting.GRAY));
                            }
                            tooltip.add(
                                    recipe.result().isEmpty()
                                            ? Component.translatable("tooltip.logimod.recipe.invalid")
                                                    .withStyle(ChatFormatting.RED)
                                            : Component.literal("→ ")
                                                    .append(line(recipe.result()))
                                                    .withStyle(ChatFormatting.WHITE));
                        },
                        () -> tooltip.add(Component.translatable(getDescriptionId() + ".description")
                                .withStyle(ChatFormatting.GRAY)));
    }

    public static MutableComponent line(ItemStack stack) {
        return Component.translatable("tooltip.logimod.recipe.line", stack.getCount(), stack.getHoverName());
    }
}
