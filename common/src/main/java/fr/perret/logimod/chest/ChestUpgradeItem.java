package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModComponents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/**
 * Turns a placed chest of the previous tier into one of its material, with its contents: sneak and use it on the chest.
 * One upgrade per chest: two for a double chest, and as many for the chests linked to it.
 */
public class ChestUpgradeItem extends Item {
    public ChestUpgradeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        // Without sneaking, the chest opens before this is called.
        if (player == null
                || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ChestBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            player.displayClientMessage(use(level, context.getClickedPos(), player, context.getItemInHand()), true);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    private static Component use(ServerLevel level, BlockPos pos, Player player, ItemStack stack) {
        ResourceKey<Material> key = stack.get(ModComponents.MATERIAL);
        var target = Material.of(stack, level.registryAccess()).flatMap(Material::chest);
        List<ChestBlockEntity> chests = ChestBlockEntity.connected(level, pos);
        if (target.isEmpty()
                || chests.stream()
                        .anyMatch(chest -> !target.get().upgradesFrom().contains(chest.materialKey()))) {
            return message(
                    "wrong_tier", target.map(ChestUpgradeItem::previousTiers).orElse(Component.empty()));
        }
        if (chests.stream().anyMatch(chest -> !chest.canOpen(player))) {
            return message("locked");
        }
        if (stack.getCount() < chests.size() && !player.hasInfiniteMaterials()) {
            return message("not_enough", chests.size());
        }
        ChestBlockEntity.upgrade(level.getServer(), chests, key, target.get());
        stack.consume(chests.size(), player);
        level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        return message("upgraded", Material.displayName(key));
    }

    private static Component message(String key, Object... args) {
        return Component.translatable("message.logimod.chest_upgrade." + key, args);
    }

    private static Component previousTiers(Material.Chest chest) {
        return ComponentUtils.formatList(chest.upgradesFrom(), Component.literal(" / "), Material::displayName);
    }

    @Override
    public Component getName(ItemStack stack) {
        var material = stack.get(ModComponents.MATERIAL);
        return material == null
                ? super.getName(stack)
                : Component.translatable(getDescriptionId() + ".material", Material.displayName(material));
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag tooltipFlag) {
        Material.of(stack, context.registries()).flatMap(Material::chest).ifPresent(chest -> {
            tooltip.add(Component.translatable(getDescriptionId() + ".from", previousTiers(chest))
                    .withStyle(ChatFormatting.GRAY));
            tooltip.add(
                    Component.translatable(getDescriptionId() + ".description").withStyle(ChatFormatting.DARK_GRAY));
        });
    }
}
