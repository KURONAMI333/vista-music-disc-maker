package com.kuronami.mdmvista.mixin;

import com.kuronami.musicdiscmaker.block.GoldenJukeboxBlockEntity;
import net.mehvahdjukaar.vista.common.broadcast.BroadcastManager;
import net.mehvahdjukaar.vista.common.chunk_tracking.ServerCameraChunkManager;
import net.mehvahdjukaar.vista.common.tv.TVBlockEntity;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.BiPredicate;

/** Vista's source-chunk viewfinder is unnecessary for MDM Golden Jukebox broadcasts. */
@Mixin(ServerCameraChunkManager.class)
abstract class VistaMdmSourceChunkMixin {
    @Group(name = "mdmVista$skipMdmSourceChunk", min = 1)
    @Inject(
            method = "findViewFinderShownBy(Lnet/mehvahdjukaar/vista/common/tv/TVBlockEntity;Lnet/mehvahdjukaar/vista/common/broadcast/BroadcastManager;Lnet/minecraft/server/MinecraftServer;)Lnet/minecraft/core/GlobalPos;",
            at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void mdmVista$skipMdmSourceChunkLegacy(TVBlockEntity tv, BroadcastManager manager,
                                                          MinecraftServer server,
                                                          CallbackInfoReturnable<GlobalPos> cir) {
        mdmVista$skipManagedSource(tv, manager, cir);
    }

    @Group(name = "mdmVista$skipMdmSourceChunk", min = 1)
    @Inject(
            method = "findViewFinderToSend(Lnet/mehvahdjukaar/vista/common/tv/TVBlockEntity;Lnet/mehvahdjukaar/vista/common/broadcast/BroadcastManager;Lnet/minecraft/server/level/ServerLevel;Ljava/util/function/BiPredicate;)Lnet/minecraft/core/GlobalPos;",
            at = @At("RETURN"), cancellable = true, require = 0, remap = false)
    private static void mdmVista$skipMdmSourceChunk(TVBlockEntity tv, BroadcastManager manager,
                                                    ServerLevel level, BiPredicate<Integer, Integer> filter,
                                                    CallbackInfoReturnable<GlobalPos> cir) {
        mdmVista$skipManagedSource(tv, manager, cir);
    }

    @Unique
    private static void mdmVista$skipManagedSource(TVBlockEntity tv, BroadcastManager manager,
                                                   CallbackInfoReturnable<GlobalPos> cir) {
        if (cir.getReturnValue() == null || manager == null) return;
        var feedId = tv.getViewingFeedId();
        if (feedId == null) return;
        var source = manager.getBroadcast(feedId, false);
        if (source instanceof GoldenJukeboxBlockEntity
                || com.kuronami.mdmvista.network.MdmVistaServerSync.isLinked(feedId)) {
            cir.setReturnValue(null);
        }
    }
}
