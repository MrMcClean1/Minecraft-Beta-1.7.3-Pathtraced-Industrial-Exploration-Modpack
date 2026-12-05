package com.mrmcclean.eebalance.mixin;

import com.mrmcclean.eebalance.EEBalance;
import net.minecraft.block.Block;
import net.minecraft.client.render.block.BlockRenderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Guards Apron's ModLoader.RenderInvBlock against null-renderer NPEs in classic ModLoader mods
 * (specifically mod_RedPowerCore.RenderInvBlock calling RenderCustomBlock.renderInvBlock without a null
 * check when Always More Items or an inventory renders a block metadata that has no entry in RenderLib).
 */
@Pseudo
@Mixin(targets = "modloader.ModLoader", remap = false)
public abstract class ModLoaderRenderInvGuardMixin {
    @Unique private static boolean eebalance$init;
    @Unique private static Field eebalance$blockModels;
    @Unique private static Method eebalance$renderInv;
    @Unique private static final Set<Long> eebalance$logged = Collections.synchronizedSet(new HashSet<>());

    @Unique
    private static void eebalance$ensureInit() {
        if (eebalance$init) return;
        eebalance$init = true;
        try {
            Class<?> ml = Class.forName("modloader.ModLoader");
            Field f = ml.getDeclaredField("blockModels");
            f.setAccessible(true);
            Class<?> bm = Class.forName("modloader.BaseMod");
            Method m = bm.getMethod("RenderInvBlock", BlockRenderManager.class, Block.class, int.class, int.class);
            eebalance$blockModels = f;
            eebalance$renderInv = m;
        } catch (Throwable t) {
            EEBalance.LOG.warn("ModLoaderRenderInvGuardMixin init skipped: {}", t.toString());
        }
    }

    @Inject(method = "RenderInvBlock", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void eebalance$guardRenderInvBlock(BlockRenderManager rb, Block block, int meta, int modelId, CallbackInfo ci) {
        eebalance$ensureInit();
        if (eebalance$blockModels == null || eebalance$renderInv == null) return;
        ci.cancel();
        try {
            @SuppressWarnings("unchecked")
            Map<Integer, Object> models = (Map<Integer, Object>) eebalance$blockModels.get(null);
            if (models == null) return;
            Object mod = models.get(modelId);
            if (mod == null) return;
            eebalance$renderInv.invoke(mod, rb, block, meta, modelId);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            int bid = block != null ? block.id : -1;
            long k = ((long) bid << 32) | (meta & 0xFFFFFFFFL);
            if (eebalance$logged.add(k)) {
                EEBalance.LOG.warn("Skipped broken ModLoader RenderInvBlock for block {} meta {} (model {}): {}",
                        bid, meta, modelId, cause.toString());
            }
        }
    }
}
