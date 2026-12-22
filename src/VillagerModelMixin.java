package mj.mixin;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerModel.class)
abstract class VillagerModelMixin {
    @Shadow @Final private ModelPart rightLeg;
    @Shadow @Final private ModelPart leftLeg;

    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)V",at=@At("TAIL"))
    private void jadeMahjong$sit(VillagerRenderState state,CallbackInfo ci){
        if(state.pose!=Pose.SITTING)return;
        rightLeg.xRot=leftLeg.xRot=-1.41f;
        rightLeg.yRot=.19f;
        leftLeg.yRot=-.19f;
    }
}
