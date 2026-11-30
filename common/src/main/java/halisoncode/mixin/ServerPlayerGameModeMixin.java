package halisoncode.mixin;

import halisoncode.BuildArea;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Issue #481: a block that Allow, Deny or halisoncode:protect_world protect is not broken, by a player or by a robot
 * (its FakePlayer breaks through here too). False makes the game tell the client, which puts the block back.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow
    @Final
    protected ServerPlayer player;

    @Shadow
    protected ServerLevel level;

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void halisoncode$buildArea(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (BuildArea.refuses(player, level, pos, null)) cir.setReturnValue(false);
    }
}
