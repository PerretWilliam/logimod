package fr.perret.logimod.material;

import fr.perret.logimod.registry.ModComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Named after its material: "Iron Chest", "Coffre en fer". */
public class MaterialBlockItem extends BlockItem {
    public MaterialBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        var material = stack.get(ModComponents.MATERIAL);
        return material == null ? super.getName(stack) : name(getBlock(), material);
    }

    public static Component name(Block block, ResourceKey<Material> material) {
        return Component.translatable(block.getDescriptionId() + ".material", Material.displayName(material));
    }
}
