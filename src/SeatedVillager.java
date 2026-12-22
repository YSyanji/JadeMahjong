package mj;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.Vec3;

/** Client scenery only. No server mob, trading, AI, saved data or clickable hitbox. */
final class SeatedVillager extends Villager {
    private SeatedVillager(ClientLevel level,BotSeat seat){
        super(EntityTypes.VILLAGER,level);
        setId(seat.riderId());
        setNoAi(true);
        setSilent(true);
        setNoGravity(true);
        noPhysics=true;
        var profession=switch(seat.seat()){
            case 0->VillagerProfession.CLERIC;
            case 1->VillagerProfession.FARMER;
            case 2->VillagerProfession.LIBRARIAN;
            default->VillagerProfession.CARTOGRAPHER;
        };
        setVillagerData(getVillagerData().withProfession(level.registryAccess(),profession));
        setYRot(seat.yaw());
        yBodyRot=yBodyRotO=yHeadRot=yHeadRotO=seat.yaw();
        setXRot(12);
    }
    static void spawn(ClientLevel level,BotSeat seat){
        if(level==null||seat.seat()>3||seat.side()>3||seat.riderId()<=0||level.getEntity(seat.riderId())!=null)return;
        if(!(level.getEntity(seat.chairId()) instanceof Display.ItemDisplay chair)||chair.isVehicle())return;
        var rider=new SeatedVillager(level,seat);
        rider.setPos(chair.position().subtract(rider.getVehicleAttachmentPoint(chair)));
        rider.setOldPosAndRot();
        if(!rider.startRiding(chair,true,false))return;
        rider.setPose(Pose.SITTING);
        level.addEntity(rider);
    }
    @Override public Vec3 getVehicleAttachmentPoint(Entity chair){
        // Chair model origin 0.75, cushion 0.64. Leave room for the bent thighs.
        return new Vec3(0,.69,0);
    }
    @Override public boolean isPickable(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isAttackable(){return false;}
    @Override public boolean canBeHitByProjectile(){return false;}
    @Override public void rideTick(){
        if(getVehicle()==null||getVehicle().isRemoved()){discard();return;}
        yHeadRotO=yHeadRot;
        yHeadRot=yBodyRot+3f*(float)Math.sin((tickCount+getId())*.045);
    }
    @Override public void tick(){if(!isPassenger())discard();}
}
