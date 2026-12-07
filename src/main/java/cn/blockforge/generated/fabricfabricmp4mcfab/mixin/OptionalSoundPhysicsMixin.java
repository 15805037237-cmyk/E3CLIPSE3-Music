package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import cn.blockforge.generated.fabricfabricmp4mcfab.LocalMusicSound;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leave local streams to our explicit room sampler instead of evaluating their relative coordinates. */
@Pseudo
@Mixin(targets = "com.sonicether.soundphysics.SoundPhysics", remap = false)
abstract class OptionalSoundPhysicsMixin {
    @Inject(method = "processSound(IDDDLnet/minecraft/sounds/SoundSource;Lnet/minecraft/resources/Identifier;F)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void custommusic$skipRelativeSource(int source, double x, double y, double z, SoundSource category,
                                                       Identifier id, float directGain, CallbackInfoReturnable<Vec3> result) {
        if (LocalMusicSound.skipAutomaticPhysics(source, id)) result.setReturnValue(null);
    }
}
