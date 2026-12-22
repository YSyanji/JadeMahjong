package mj;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

// No hand data or table coordinates are sent to the overlay.
record HudState(int tile,int remaining,String turn,String latest,String claim) implements CustomPacketPayload {
    static final Type<HudState> TYPE=new Type<>(Identifier.fromNamespaceAndPath("jade_mahjong","round_hud"));
    static final HudState HIDDEN=new HudState(-1,-1,"","","");
    static final StreamCodec<FriendlyByteBuf,HudState> CODEC=StreamCodec.ofMember(
            HudState::write,b->new HudState(b.readByte(),b.readByte(),b.readUtf(64),b.readUtf(64),b.readUtf(64)));
    private void write(FriendlyByteBuf b){
        b.writeByte(tile);
        b.writeByte(remaining);
        b.writeUtf(turn,64).writeUtf(latest,64).writeUtf(claim,64);
    }
    @Override public Type<HudState> type(){return TYPE;}

    static HudState forSeat(Round r,int seat){
        if(seat<0||r==null)return HIDDEN;
        String turn;
        if(r.done)turn=r.news;
        else if(r.waiting)turn=r.choices(seat).isEmpty()?"等待应牌":"请应牌  "+((219-r.ticks)/20)+" 秒";
        else turn=seat==r.turn?"请出牌":Round.wind(r.turn)+"家出牌";
        String latest=r.lastBy<0?"":Round.wind(r.lastBy)+"家打出 "+Round.tile(r.last);
        String claim=r.done||r.waiting||r.news.contains(" 打 ")?"":r.news;
        return new HudState(r.last,r.wall.size(),turn,latest,claim);
    }
}
