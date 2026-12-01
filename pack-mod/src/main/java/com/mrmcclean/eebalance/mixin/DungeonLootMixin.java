package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.WorldGenAmounts;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.gen.feature.DungeonFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * World amounts, dungeon loot: once a dungeon is made, its chests' stacks are thinned (below 100%: each stack stays
 * with that chance) or copied into the chest's empty slots (above: 200% doubles what's there).
 */
@Mixin(DungeonFeature.class)
public abstract class DungeonLootMixin {
    @Inject(method = "generate", at = @At("RETURN"))
    private void eebalance$loot(World world, Random random, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || world == null || world.isRemote) return;
        com.mrmcclean.eebalance.PackModFixes.nctDungeonDiscs(world, random, x, y, z);
        float m = WorldGenAmounts.of(world)[WorldGenAmounts.LOOT];
        if (m == 1f) return;
        Random own = new Random(world.getSeed() ^ (x * 341873128712L + z * 132897987541L + y * 1000003L));
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = 0; dy <= 1; dy++) {
            if (!(world.getBlockEntity(x + dx, y + dy, z + dz) instanceof ChestBlockEntity chest)) continue;
            List<ItemStack> have = new ArrayList<>();
            for (int i = 0; i < chest.size(); i++) {
                ItemStack s = chest.getStack(i);
                if (s == null) continue;
                if (m < 1f && own.nextFloat() >= m) chest.setStack(i, null);
                else have.add(s);
            }
            if (m <= 1f || have.isEmpty()) continue;
            int extra = Math.round(have.size() * (m - 1f));
            for (int i = 0, slot = 0; i < extra; i++) {
                while (slot < chest.size() && chest.getStack(slot) != null) slot++;
                if (slot >= chest.size()) break;
                chest.setStack(slot, have.get(own.nextInt(have.size())).copy());
            }
        }
    }
}
