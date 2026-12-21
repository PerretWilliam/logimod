package fr.perret.logimod.network;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.ByIdMap;
import net.minecraft.world.entity.player.Player;

/**
 * A click in the screen of a terminal. The server decides what it does.
 *
 * @param target id of an item entry, index of an inventory for {@link Action#SELECT}, or index of a recipe for the crafts;
 *     -1 for none
 */
public record CentralActionPayload(int containerId, Action action, int target) implements CustomPacketPayload {
    public static final Type<CentralActionPayload> TYPE = new Type<>(LogiMod.id("central_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CentralActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            CentralActionPayload::containerId,
            ByteBufCodecs.idMapper(
                    ByIdMap.continuous(Action::ordinal, Action.values(), ByIdMap.OutOfBoundsStrategy.ZERO),
                    Action::ordinal),
            CentralActionPayload::action,
            ByteBufCodecs.VAR_INT,
            CentralActionPayload::target,
            CentralActionPayload::new);

    public enum Action {
        /** Shows every inventory or a single one. */
        SELECT,
        /** A stack to the cursor. */
        TAKE,
        TAKE_HALF,
        TAKE_TO_INVENTORY,
        /** The stack of the cursor into the network. */
        INSERT,
        INSERT_ONE,
        /** Orders crafts from a table: one, or enough for a stack. */
        CRAFT,
        CRAFT_STACK,
        CANCEL_CRAFT
    }

    @Override
    public Type<CentralActionPayload> type() {
        return TYPE;
    }

    /** On the server thread. */
    public void handle(Player player) {
        if (player.containerMenu instanceof CentralMenu menu
                && menu.containerId == containerId
                && !player.isSpectator()
                && menu.stillValid(player)) {
            menu.act(player, action, target);
        }
    }
}
