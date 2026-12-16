package fr.perret.logimod.chest;

import fr.perret.logimod.material.Material;
import fr.perret.logimod.registry.ModComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Named after its material: "Iron Chest", "Coffre en fer". */
public class ChestItem extends BlockItem {
    public ChestItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        var material = stack.get(ModComponents.MATERIAL);
        return material == null ? super.getName(stack) : name(material);
    }

    public static Component name(ResourceKey<Material> material) {
        return Component.translatable("block.logimod.chest.material", Material.displayName(material));
    }
}
