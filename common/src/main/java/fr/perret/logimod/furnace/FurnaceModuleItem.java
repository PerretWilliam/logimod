package fr.perret.logimod.furnace;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModComponents;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/** A furnace module. Its tier is its material, like for blocks. */
public class FurnaceModuleItem extends Item {
    private final FurnaceModuleType type;

    public FurnaceModuleItem(FurnaceModuleType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public FurnaceModuleType type() {
        return type;
    }

    /** Effect of the stack on a furnace; empty if it is not a module or if its material does not define this one. */
    public static Optional<FurnaceStats> effect(ItemStack stack, HolderLookup.@Nullable Provider registries) {
        var material = stack.get(ModComponents.MATERIAL);
        if (!(stack.getItem() instanceof FurnaceModuleItem module) || material == null || registries == null) {
            return Optional.empty();
        }
        return registries
                .lookup(Material.REGISTRY)
                .flatMap(materials -> materials.get(material))
                .map(Holder::value)
                .map(value -> value.furnaceModules().get(module.type));
    }

    /** One line per value that differs from a vanilla furnace. */
    public static List<Component> describe(FurnaceStats stats) {
        List<Component> lines = new ArrayList<>();
        if (stats.speed() != 1.0F) {
            lines.add(line("speed", multiplier(stats.speed())));
        }
        if (stats.fuelMultiplier() != 1.0F) {
            lines.add(line("fuel", multiplier(stats.fuelMultiplier())));
        }
        if (stats.duplication() > 0.0F) {
            lines.add(line("duplication", Math.round(stats.duplication() * 100) + "%"));
        }
        return lines;
    }

    private static String multiplier(float value) {
        return String.format(Locale.ROOT, "×%.2f", value);
    }

    private static Component line(String key, String value) {
        return Component.translatable("tooltip.logimod.furnace." + key, value).withStyle(ChatFormatting.GRAY);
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
        effect(stack, context.registries()).map(FurnaceModuleItem::describe).ifPresent(tooltip::addAll);
    }
}
