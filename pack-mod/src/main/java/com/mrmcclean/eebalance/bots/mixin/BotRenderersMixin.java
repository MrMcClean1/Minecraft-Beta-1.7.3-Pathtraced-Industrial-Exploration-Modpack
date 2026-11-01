package com.mrmcclean.eebalance.bots.mixin;

import com.mrmcclean.eebalance.bots.BotEntity;
import com.mrmcclean.eebalance.bots.BotRenderer;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(EntityRenderDispatcher.class)
public class BotRenderersMixin {
    @Shadow private Map renderers;

    @SuppressWarnings("unchecked")
    @Inject(method = "<init>", at = @At("TAIL"))
    private void classicbots$renderer(CallbackInfo ci) {
        EntityRenderer r = new BotRenderer();
        r.setDispatcher((EntityRenderDispatcher) (Object) this);
        renderers.put(BotEntity.class, r);
    }
}
