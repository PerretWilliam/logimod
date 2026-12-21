package fr.perret.logimod.network;

import fr.perret.logimod.LogiMod;
import fr.perret.logimod.central.CentralMenu;
import fr.perret.logimod.material.Material;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What changed in an open terminal since the last update. A part that did not change is empty. */
public record CentralUpdatePayload(
        int containerId,
        List<Change> changes,
        Optional<Inventories> inventories,
        Optional<List<Furnace>> furnaces,
        Optional<List<Craft>> crafts)
        implements CustomPacketPayload {
    public static final Type<CentralUpdatePayload> TYPE = new Type<>(LogiMod.id("central_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CentralUpdatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            CentralUpdatePayload::containerId,
            Change.STREAM_CODEC.apply(ByteBufCodecs.list()),
            CentralUpdatePayload::changes,
            ByteBufCodecs.optional(Inventories.STREAM_CODEC),
            CentralUpdatePayload::inventories,
            ByteBufCodecs.optional(Furnace.STREAM_CODEC.apply(ByteBufCodecs.list())),
            CentralUpdatePayload::furnaces,
            ByteBufCodecs.optional(Craft.STREAM_CODEC.apply(ByteBufCodecs.list())),
            CentralUpdatePayload::crafts,
            CentralUpdatePayload::new);

    /**
     * @param id identifies the item while the screen is open
     * @param stack the item, only the first time it is sent
     * @param count 0 when none is left
     */
    public record Change(int id, ItemStack stack, long count) {
        static final StreamCodec<RegistryFriendlyByteBuf, Change> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                Change::id,
                ItemStack.OPTIONAL_STREAM_CODEC,
                Change::stack,
                ByteBufCodecs.VAR_LONG,
                Change::count,
                Change::new);
    }

    /** A connected block, as the screen shows it. */
    public record Source(Component name, Item item, Optional<ResourceKey<Material>> material, BlockPos pos) {
        static final StreamCodec<RegistryFriendlyByteBuf, Source> STREAM_CODEC = StreamCodec.composite(
                ComponentSerialization.TRUSTED_STREAM_CODEC,
                Source::name,
                ByteBufCodecs.registry(Registries.ITEM),
                Source::item,
                ByteBufCodecs.optional(ResourceKey.streamCodec(Material.REGISTRY)),
                Source::material,
                BlockPos.STREAM_CODEC,
                Source::pos,
                Source::new);
    }

    /**
     * @param selected index of the only inventory shown, -1 for all of them
     * @param full whether inventories are left out because of the limit
     */
    public record Inventories(List<Source> sources, int selected, int limit, boolean full) {
        static final StreamCodec<RegistryFriendlyByteBuf, Inventories> STREAM_CODEC = StreamCodec.composite(
                Source.STREAM_CODEC.apply(ByteBufCodecs.list()),
                Inventories::sources,
                ByteBufCodecs.VAR_INT,
                Inventories::selected,
                ByteBufCodecs.VAR_INT,
                Inventories::limit,
                ByteBufCodecs.BOOL,
                Inventories::full,
                Inventories::new);
    }

    /**
     * @param progress of the current item, in percent
     * @param burn what is left of the current fuel, in percent
     */
    public record Furnace(Source source, ItemStack input, ItemStack fuel, ItemStack result, int progress, int burn) {
        static final StreamCodec<RegistryFriendlyByteBuf, Furnace> STREAM_CODEC = StreamCodec.composite(
                Source.STREAM_CODEC,
                Furnace::source,
                ItemStack.OPTIONAL_STREAM_CODEC,
                Furnace::input,
                ItemStack.OPTIONAL_STREAM_CODEC,
                Furnace::fuel,
                ItemStack.OPTIONAL_STREAM_CODEC,
                Furnace::result,
                ByteBufCodecs.VAR_INT,
                Furnace::progress,
                ByteBufCodecs.VAR_INT,
                Furnace::burn,
                Furnace::new);

        /** Item stacks do not define {@code equals}. */
        public boolean matches(Furnace other) {
            return source.equals(other.source)
                    && progress == other.progress
                    && burn == other.burn
                    && ItemStack.matches(input, other.input)
                    && ItemStack.matches(fuel, other.fuel)
                    && ItemStack.matches(result, other.result);
        }
    }

    /**
     * A recipe of a crafting table.
     *
     * @param slot of its module in the table
     * @param ingredients of one craft, one stack per item
     * @param ordered crafts still to do
     */
    public record Craft(Source table, int slot, ItemStack result, List<ItemStack> ingredients, int ordered) {
        static final StreamCodec<RegistryFriendlyByteBuf, Craft> STREAM_CODEC = StreamCodec.composite(
                Source.STREAM_CODEC,
                Craft::table,
                ByteBufCodecs.VAR_INT,
                Craft::slot,
                ItemStack.STREAM_CODEC,
                Craft::result,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()),
                Craft::ingredients,
                ByteBufCodecs.VAR_INT,
                Craft::ordered,
                Craft::new);

        public boolean matches(Craft other) {
            return table.equals(other.table)
                    && slot == other.slot
                    && ordered == other.ordered
                    && ItemStack.matches(result, other.result)
                    && ItemStack.listMatches(ingredients, other.ingredients);
        }
    }

    @Override
    public Type<CentralUpdatePayload> type() {
        return TYPE;
    }

    /** On the client thread. */
    public void handle(Player player) {
        if (player.containerMenu instanceof CentralMenu menu && menu.containerId == containerId) {
            menu.receive(this);
        }
    }
}
