package fr.perret.logimod.chest;

import fr.perret.logimod.registry.ModComponents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Links two chests, used on one then on the other: they then share their contents. Used up by the link. */
public class LinkingToolItem extends Item {
    public LinkingToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null
                || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ChestBlockEntity)) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            String message = use(level, context.getClickedPos(), player, context.getItemInHand());
            player.displayClientMessage(Component.translatable("message.logimod.linking_tool." + message), true);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    /** Sneak and use in the air to forget the first chest, which may be far away. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive() || stack.remove(ModComponents.LINK_START) == null) {
            return InteractionResultHolder.pass(stack);
        }
        player.displayClientMessage(Component.translatable("message.logimod.linking_tool.cancelled"), true);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** @return the end of the translation key that tells the player what happened */
    private static String use(ServerLevel level, BlockPos pos, Player player, ItemStack stack) {
        List<ChestBlockEntity> target = halves(level, pos);
        if (target.stream().anyMatch(half -> !half.canOpen(player))) {
            return "locked";
        }
        if (target.stream().anyMatch(ChestBlockEntity::isLinked)) {
            return "already_linked";
        }
        GlobalPos start = stack.get(ModComponents.LINK_START);
        if (start == null) {
            stack.set(ModComponents.LINK_START, GlobalPos.of(level.dimension(), pos));
            return "start";
        }
        // Loads the chunk of the first chest for this click only: it may be in another dimension.
        ServerLevel startLevel = level.getServer().getLevel(start.dimension());
        List<ChestBlockEntity> source = startLevel == null ? List.of() : halves(startLevel, start.pos());
        if (source.isEmpty() || source.stream().anyMatch(ChestBlockEntity::isLinked)) {
            stack.remove(ModComponents.LINK_START);
            return "missing";
        }
        if (source.contains(target.getFirst())) {
            stack.remove(ModComponents.LINK_START);
            return "cancelled";
        }
        if (!ChestBlockEntity.canLink(source, target)) {
            return "different";
        }
        if (source.stream().anyMatch(ChestBlockEntity::hasContents)
                && target.stream().anyMatch(ChestBlockEntity::hasContents)) {
            return "not_empty";
        }
        for (int i = 0; i < source.size(); i++) {
            ChestBlockEntity.link(level.getServer(), source.get(i), target.get(i));
        }
        stack.remove(ModComponents.LINK_START);
        stack.consume(1, player);
        level.playSound(null, pos, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 1.2F);
        return "linked";
    }

    /** Both halves of a double chest, in the order of their slots; nothing if there is no chest. */
    private static List<ChestBlockEntity> halves(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
            return List.of();
        }
        var state = chest.getBlockState();
        var side = ChestBlock.partnerSide(state);
        // Unlike ChestBlockEntity.partner, loads the other half if it is in the next chunk.
        if (side == null || !(level.getBlockEntity(pos.relative(side)) instanceof ChestBlockEntity other)) {
            return List.of(chest);
        }
        return state.getValue(ChestBlock.TYPE) == ChestType.RIGHT ? List.of(chest, other) : List.of(other, chest);
    }

    /** Glows once the first chest is chosen. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ModComponents.LINK_START) || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(
            ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag tooltipFlag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".description").withStyle(ChatFormatting.GRAY));
        GlobalPos start = stack.get(ModComponents.LINK_START);
        if (start != null) {
            tooltip.add(Component.translatable(
                            "tooltip.logimod.link_start",
                            start.pos().toShortString(),
                            start.dimension().location().toString())
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
