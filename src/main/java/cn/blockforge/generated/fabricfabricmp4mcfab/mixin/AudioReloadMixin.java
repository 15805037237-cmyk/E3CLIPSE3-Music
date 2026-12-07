package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import cn.blockforge.generated.fabricfabricmp4mcfab.GeneratedMod;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundEngine.class)
abstract class AudioReloadMixin {
    @Inject(method = "reload", at = @At("HEAD"))
    private void custommusic$beforeReload(CallbackInfo info) {
        GeneratedMod.checkpointMusic();
    }
}
