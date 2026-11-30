package halisoncode.mixin;

import halisoncode.BuildArea;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Issue #481: a block placed where Allow, Deny or halisoncode:protect_world refuse it is not placed. The clicked
 * position here is where the block would go, not the block that was clicked. The server sends the client the real
 * blocks after every click, so the client's guess is put right.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;", at = @At("HEAD"), cancellable = true)
    private void halisoncode$buildArea(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (context.getPlayer() instanceof ServerPlayer player
                && BuildArea.refuses(player, context.getLevel(), context.getClickedPos(), ((BlockItem) (Object) this).getBlock())) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
