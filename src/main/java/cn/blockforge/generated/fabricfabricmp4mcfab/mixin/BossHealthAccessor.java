package cn.blockforge.generated.fabricfabricmp4mcfab.mixin;

import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

@Mixin(BossHealthOverlay.class)
public interface BossHealthAccessor {
    @Accessor("events") Map<UUID, LerpingBossEvent> custommusic$events();
}
