package mj;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A visual passenger and its chair, both scoped to one viewer. */
record BotSeat(int chairId,int riderId,int seat,int side) implements CustomPacketPayload {
    static final Type<BotSeat> TYPE=new Type<>(Identifier.fromNamespaceAndPath("jade_mahjong","bot_seat"));
    static final StreamCodec<FriendlyByteBuf,BotSeat> CODEC=StreamCodec.ofMember(
        BotSeat::write,b->new BotSeat(b.readVarInt(),b.readVarInt(),b.readUnsignedByte(),b.readUnsignedByte()));
    private void write(FriendlyByteBuf b){
        b.writeVarInt(chairId);
        b.writeVarInt(riderId);
        b.writeByte(seat);
        b.writeByte(side);
    }
    float yaw(){return 180-90*side;}
    @Override public Type<BotSeat> type(){return TYPE;}
}
