package mj;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.world.item.Items;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.level.ClipContext;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import static mj.Round.*;
import static net.minecraft.world.level.block.Blocks.*;

public final class Mahjong implements ModInitializer {
    static final List<Table> tables=new ArrayList<>();
    static Table seated(UUID id){
        for(Table t:tables)if(t.index(id)>=0)return t;
        return null;
    }
    @Override public void onInitialize(){
        PayloadTypeRegistry.clientboundPlay().register(HudState.TYPE,HudState.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BotSeat.TYPE,BotSeat.CODEC);
        UseBlockCallback.EVENT.register((player,level,hand,hit)->{
            if(hand!=InteractionHand.MAIN_HAND||!player.isShiftKeyDown()||player.isSpectator()
                    ||!player.getItemInHand(hand).is(Items.EMERALD)
                    ||!level.getBlockState(hit.getBlockPos()).is(CARPET.green()))return InteractionResult.PASS;
            if(player instanceof ServerPlayer p)place(p,Vec3.atBottomCenterOf(hit.getBlockPos()));
            return InteractionResult.SUCCESS;
        });
        CommandRegistrationCallback.EVENT.register((d,r,e)->d.register(Commands.literal("mj")
                .executes(c->place(c.getSource().getPlayerOrException()))
                .then(Commands.literal("sit").executes(c->sitNearby(c.getSource().getPlayerOrException())))
                .then(Commands.literal("close").executes(c->leave(c.getSource().getPlayerOrException(),true)))
                .then(Commands.literal("leave").executes(c->leave(c.getSource().getPlayerOrException(),false)))));
        ServerTickEvents.END_SERVER_TICK.register(server->tables.removeIf(Table::tick));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->tables.clear());
    }
    static int place(ServerPlayer p){
        Direction d=p.getDirection();
        return place(p,p.position().add(3.5*d.getStepX(),0,3.5*d.getStepZ()));
    }
    static int place(ServerPlayer p,Vec3 pos){
        if(p.isSpectator())return 0;
        if(seated(p.getUUID())!=null)return tell(p,"已入座。/mj leave 离座，桌主用 /mj close 收桌。");
        for(Table t:tables)if(t.level==p.level()&&t.center.distanceToSqr(pos)<81)
            return tell(p,"附近已有麻将桌，可右键桌沿入座。");
        tables.add(new Table(p.level(),p.getUUID(),pos,p.getDirection()));
        return tell(p,"右键东家椅子或输入 /mj sit 坐下，右键桌沿「开局」。按潜行键起身。潜行右键「收桌」可撤桌。");
    }
    static int sitNearby(ServerPlayer p){
        if(p.isSpectator())return 0;
        Table own=seated(p.getUUID()),nearest=null;
        int seat=-1;
        double best=9;
        for(Table t:tables)if(t.level==p.level()&&(own==null||own==t)){
            for(int s=0;s<4;s++){
                if(own!=null?t.index(p.getUUID())!=s:!t.lobby()||t.players[s]!=null)continue;
                double d=p.position().distanceToSqr(t.chairs[s].pos);
                if(d<best){nearest=t;seat=s;best=d;}
            }
        }
        if(nearest==null)return tell(p,own==null?"请靠近未开局的空椅。":"请靠近自己的"+wind(own.index(p.getUUID()))+"家椅子。");
        return nearest.sit(p,seat);
    }
    static int tell(ServerPlayer p,String s){p.sendSystemMessage(Component.literal("翠玉麻将 · "+s));return 1;}
    static int leave(ServerPlayer p,boolean close){
        Table t=seated(p.getUUID());
        if(t==null)return tell(p,"当前未入座。");
        if(close&&t.index(p.getUUID())!=0)return tell(p,"仅桌主可收桌。使用 /mj leave 离座。");
        if(t.index(p.getUUID())==0){t.clear();tables.remove(t);return tell(p,"已收桌。");}
        if(p.getVehicle() instanceof Hit h&&h.table==t)p.stopRiding();
        int s=t.index(p.getUUID());
        t.players[s]=null;t.history[s]=false;t.refresh();
        return tell(p,"已离座。");
    }
    record Target(int seat,int index,String action,Vec3 pos,float width,float height){}
    static final class Hit extends Interaction {
        final Table table;
        final Target key;
        Hit(Table table,Target key){
            super(EntityTypes.INTERACTION,table.level);
            this.table=table;this.key=key;
            Scene.set(Scene.width,this,key.width);
            Scene.set(Scene.height,this,key.height);
            Scene.set(Scene.response,this,true);
            setPos(key.pos);
        }
        @Override public boolean shouldBeSaved(){return false;}
        @Override public InteractionResult interact(Player player,InteractionHand hand,Vec3 loc){
            if(hand==InteractionHand.MAIN_HAND&&player instanceof ServerPlayer p&&!p.isSpectator()
                    &&table.hits.get(key)==this&&!isRemoved())table.click(p,key);
            return InteractionResult.SUCCESS_SERVER;
        }
    }
    static final class Table {
        static final int SEAT=-3,CHAIR_TOP=-5;
        final ServerLevel level;
        final Vec3 center;
        final int facing;
        final UUID[] players=new UUID[4];
        final Target[] chairs=new Target[4];
        final Target[] backs=new Target[4];
        final boolean[] history=new boolean[4];
        final Map<Target,Hit> hits=new HashMap<>();
        final Map<ServerPlayer,Scene.View> views=new HashMap<>();
        final Map<UUID,Integer> clicks=new HashMap<>();
        int selected=-1,age,absent,botMask;
        Round round;
        Table(ServerLevel level,UUID host,Vec3 center,Direction d){
            this.level=level;this.center=center;players[0]=host;
            facing=switch(d){case NORTH->0;case WEST->1;case SOUTH->2;default->3;};
            Scene layout=new Scene(center);
            for(int s=0;s<4;s++){
                Vec3 base=layout.at(side(s),0,0,3.36);
                chairs[s]=new Target(s,SEAT,"坐下",base,.88f,.64f);
                // The rider attaches to the top of the seat, not the top of the backrest.
                backs[s]=new Target(s,CHAIR_TOP,"靠背",layout.at(side(s),0,.64,3.51),.91f,.86f);
            }
            refresh();
        }
        int index(UUID id){return Arrays.asList(players).indexOf(id);}
        int side(int s){return (s+facing)%4;}
        ServerPlayer player(int s){
            if(players[s]!=null)for(ServerPlayer p:level.players())if(players[s].equals(p.getUUID()))return p;
            return null;
        }
        boolean near(ServerPlayer p){
            return p!=null&&p.level()==level&&!p.isRemoved()&&p.position().distanceToSqr(center)<144;
        }
        boolean lobby(){return round==null||round.done;}
        int computerSeats(){
            if(lobby())return 0;
            int mask=0;
            for(int s=0;s<4;s++){
                Hit chair=hits.get(chairs[s]);
                if(!near(player(s))&&(chair==null||!chair.isVehicle()))mask|=1<<s;
            }
            return mask;
        }
        void clear(){
            for(Hit h:hits.values()){h.ejectPassengers();h.discard();}
            hits.clear();
            views.forEach(this::hideView);
            views.clear();
        }
        boolean tick(){
            age++;
            for(int s=0;s<4;s++){
                Hit chair=hits.get(chairs[s]);
                if(chair!=null&&!chair.isRemoved()&&chair.isVehicle()==hits.containsKey(backs[s])){
                    refresh();break;
                }
            }
            boolean[] human=new boolean[4];
            for(int s=0;s<4;s++)human[s]=near(player(s));
            if(human[0]||human[1]||human[2]||human[3])absent=0;
            else if(++absent>=600){clear();return true;}
            if(!lobby()&&round.tick(human)){
                selected=-1;refresh();sound();
            }else if(!lobby()&&round.ticks%20==0){
                sync(!round.waiting&&human[round.turn]);
            }else if(age%10==0)sync(false);
            if(age%40==0&&(hits.values().stream().anyMatch(Entity::isRemoved)
                    ||Arrays.stream(chairs).anyMatch(k->!hits.containsKey(k))))refresh();
            return false;
        }
        void sound(){
            level.playSound(null,center.x,center.y+1,center.z,round!=null&&round.done?
                    SoundEvents.EXPERIENCE_ORB_PICKUP:SoundEvents.BAMBOO_WOOD_PLACE,SoundSource.BLOCKS,.65f,1.35f);
        }
        int sit(ServerPlayer p,int s){
            UUID id=p.getUUID();
            if(p.isShiftKeyDown())return tell(p,"先松开潜行键，再右键坐下。");
            if(p.isPassenger())return tell(p,"你已在乘坐中，按潜行键起身后再试。");
            boolean join=lobby()&&players[s]==null&&seated(id)==null;
            if(!join&&index(id)!=s){
                if(index(id)>=0)return tell(p,"你的座位是"+wind(index(id))+"家，请右键对应的椅子。");
                return tell(p,"座位已有玩家或牌局已开始，请选择未开局的空椅。");
            }
            Hit chair=hits.get(chairs[s]);
            if(chair==null||chair.isRemoved())return tell(p,"椅子正在恢复，请稍后再试。");
            if(chair.isVehicle())return tell(p,"这把椅子已有人坐下。");
            Vec3 base=chair.position();
            if(p.position().distanceToSqr(base)>12.25)return tell(p,"请走近椅子再坐下。");
            var ray=new ClipContext(p.getEyePosition(),base.add(0,.82,0),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p);
            if(level.clip(ray).getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)
                return tell(p,"玩家和椅子之间有方块阻挡。");
            Vec3 feet=chair.getPassengerRidingPosition(p).subtract(p.getVehicleAttachmentPoint(chair));
            if(!level.noCollision(p,p.getBoundingBox().move(feet.subtract(p.position()))))
                return tell(p,"椅子上方有障碍物。");
            if(!p.startRiding(chair,true,true))return tell(p,"未能坐下，请靠近椅子输入 /mj sit 重试。");
            if(join)players[s]=id;
            p.lookAt(EntityAnchorArgument.Anchor.EYES,new Scene(center).at(side(s),0,1.24,1.82));
            refresh();sound();
            return 1;
        }
        void click(ServerPlayer p,Target k){
            UUID id=p.getUUID();
            if(age-clicks.getOrDefault(id,-20)<5)return;
            clicks.put(id,age);
            int s=k.seat;
            if(k.index==-4){
                if(index(id)!=s||round==null)return;
                history[s]=!history[s];
                Scene.View v=views.get(p);
                if(v!=null)v.update(p,render(s,side(s)).pieces);
                return;
            }
            if(k.index==SEAT||k.index==CHAIR_TOP||k.action.equals("入座")){
                sit(p,s);return;
            }
            if(k.index==-2){
                if(index(id)!=s)return;
                if(!p.isShiftKeyDown()){tell(p,"潜行时右键确认"+k.action+"。");return;}
                leave(p,s==0);return;
            }
            if(lobby()){
                if(s==0&&index(id)==0){
                    for(int i=1;i<4;i++)if(!near(player(i)))players[i]=null;
                    round=new Round();selected=-1;Arrays.fill(history,false);
                }else{sit(p,s);return;}
            }else{
                if(index(id)!=s)return;
                if(k.index>=0){
                    selected=selected==k.index?-1:k.index;
                }else if(k.action.equals("出牌")){
                    if(selected<0)return;
                    round.discard(selected);selected=-1;
                }else{
                    round.act(s,k.action);selected=-1;
                }
            }
            refresh();sound();
        }
        double handX(int i,int count){
            return (i-(count-1)*.5)*.224+(i==count-1&&count%3==2?.065:0);
        }
        List<String> actions(int s){
            if(lobby())return List.of(s==0?(round==null?"开局":"再来"):players[s]==null?"入座":wind(s)+"家");
            if(players[s]==null)return List.of();
            var a=round.choices(s);
            if(!round.waiting&&s==round.turn)a.addFirst("出牌");
            return a;
        }
        double spacing(int count){return Math.min(.62,2.85/Math.max(count,1));}
        double buttonX(int i,int count){return (i-(count-1)*.5)*spacing(count);}
        double historyX(int count){return count>4?-1.76:count==4?-1.52:-1.24;}
        // Reserve the last slot for the timer when several actions share the rail.
        int railSlots(int actions){
            return actions>=3&&!lobby()&&!round.waiting?actions+1:actions;
        }
        void showClock(Scene g,int side,int actions){
            if(lobby()||(botMask&(1<<round.turn))!=0)return;
            int seconds=round.discardSeconds();
            if(seconds==0)return;
            int slots=railSlots(actions);
            double x=actions>=3?buttonX(actions,slots):actions==2?.99:.76;
            double width=Math.min(.58,spacing(slots)-.035);
            g.box(side,x,1.016,2.225,width,.032,.28,DARK_PRISMARINE);
            g.label(side,x,1.054,2.326,seconds+"秒",seconds<=10?0xff5343:0xffe4a0,
                    (float)Math.min(.87,width*1.7),true);
        }
        void refresh(){
            Scene layout=new Scene(center);
            Set<Target> active=new HashSet<>();
            for(int s=0;s<4;s++){
                int side=side(s);
                active.add(chairs[s]);
                Hit chair=hits.get(chairs[s]);
                if(chair==null||chair.isRemoved()||!chair.isVehicle())active.add(backs[s]);
                if(players[s]!=null)active.add(new Target(s,-2,s==0?"收桌":"离座",
                        layout.at(side,1.82,1.015,2.2),.43f,.115f));
                var a=actions(s);
                int slots=railSlots(a.size());
                if(round!=null&&players[s]!=null)active.add(new Target(s,-4,"牌河",
                        layout.at(side,historyX(slots),1.015,2.2),.49f,.125f));
                for(int i=0;i<a.size();i++)active.add(new Target(s,-1,a.get(i),
                        layout.at(side,buttonX(i,slots),1.015,2.2),(float)spacing(slots)-.045f,.125f));
                if(!lobby()&&!round.waiting&&s==round.turn&&players[s]!=null){
                    int n=round.seats[s].hand.size();
                    for(int i=0;i<n;i++)active.add(new Target(s,i,"",
                            layout.at(side,handX(i,n),1,1.82),.222f,i==selected?.54f:.42f));
                }
            }
            hits.entrySet().removeIf(e->{
                if(active.contains(e.getKey())&&!e.getValue().isRemoved())return false;
                e.getValue().discard();return true;
            });
            for(Target t:active)if(!hits.containsKey(t)){
                Hit h=new Hit(this,t);
                if(level.addFreshEntity(h))hits.put(t,h);
            }
            sync(true);
        }
        void hideView(ServerPlayer p,Scene.View v){
            if(!p.isRemoved()&&p.level()==level)v.update(p,Set.of());
            if(level.getServer().getPlayerList().getPlayer(p.getUUID())==p)v.hud(p,HudState.HIDDEN);
        }
        void sync(boolean changed){
            int bots=computerSeats();
            if(bots!=botMask){botMask=bots;changed=true;}
            views.entrySet().removeIf(e->{
                ServerPlayer p=e.getKey();
                if(near(p))return false;
                hideView(p,e.getValue());
                return true;
            });
            for(ServerPlayer p:level.players())if(near(p)){
                int seat=index(p.getUUID());
                Scene.View v=views.computeIfAbsent(p,k->new Scene.View());
                if(changed||v.ids.isEmpty()){
                    int view=seat>=0?side(seat):closest(p.position());
                    v.update(p,render(seat,view).pieces);
                }
                v.hud(p,HudState.forSeat(round,seat));
            }
        }
        int closest(Vec3 pos){
            Vec3 v=pos.subtract(center);
            return Math.abs(v.x)>Math.abs(v.z)?(v.x>0?1:3):(v.z>0?0:2);
        }
        void flatTile(Scene g,int side,double x,double z,int t,boolean latest,float scale){
            if(latest)g.box(side,x,1.001,z,.166*scale,.015,.216*scale,GOLD_BLOCK);
            g.model(side,x,latest?1.055:1.042,z,"tile_"+t,.225f*scale,.205f*scale,.18f,true);
        }
        void showDiscards(Scene g,int side,List<Integer> river,boolean highlight){
            // Each seat stays inside its own wedge (|x| < z), including the gold rim.
            // Four rows hold 6 + 8 + 10 + 12 tiles; extra rows fit the same footprint.
            int rows=4;
            while(rows*(rows+5)<river.size())rows++;
            float scale=4f/rows;
            int i=0;
            for(int row=0;i<river.size();row++){
                int columns=6+2*row;
                double z=.53+(row+.5)*.225*scale;
                for(int col=0;col<columns&&i<river.size();col++,i++){
                    double x=(col-(columns-1)*.5)*.17*scale;
                    flatTile(g,side,x,z,river.get(i),highlight&&i==river.size()-1,scale);
                }
            }
        }
        void showHistory(Scene g,int view){
            // A physical rack with one or more shelves per wind; wrap instead of dropping late discards.
            double y=1.455;
            for(int s=3;s>=0;s--){
                var river=round.seats[s].river;
                int rows=Math.max(1,(river.size()+19)/20);
                for(int row=rows-1;row>=0;row--){
                    g.box(view,0,y,0,3.98,.315,.085,DARK_OAK_PLANKS);
                    g.box(view,0,y,.09,3.98,.023,.15,WARPED_PLANKS);
                    g.label(view,-1.82,y+.064,.062,wind(s),0xffdf84,.92f,false);
                    for(int i=0;i<20&&20*row+i<river.size();i++){
                        int index=20*row+i;
                        g.model(view,-1.575+i*.181,y+.16,.114,"tile_"+river.get(index),.25f,.267f,.20f,false);
                    }
                    y+=.315;
                }
            }
            g.box(view,0,y,0,3.98,.022,.11,GOLD_BLOCK);
        }
        Scene render(int viewer,int view){
            Scene g=new Scene(center);
            float scale=16f/6.6f;
            g.model(0,0,.5,0,"table",scale,scale,scale,false);
            for(int s=0;s<4;s++)g.chair(side(s),(botMask&(1<<s))==0?-1:s);
            boolean reviewing=round!=null&&viewer>=0&&history[viewer];
            if(reviewing)showHistory(g,view);
            for(int s=0;s<4;s++){
                int side=side(s);
                var buttons=actions(s);
                int slots=railSlots(buttons.size());
                boolean mine=viewer==s;
                if(mine){
                    if(round!=null){
                        showClock(g,side,buttons.size());
                        double hx=historyX(slots);
                        g.box(side,hx,1.016,2.2,.50,.096,.31,WARPED_PLANKS);
                        g.label(side,hx,1.119,2.31,reviewing?"收起":"牌河",0xffecb4,.91f,true);
                    }
                    g.box(side,1.82,1.016,2.2,.43,.086,.3,CONCRETE.red());
                    g.label(side,1.82,1.11,2.29,s==0?"收桌":"离座",0xfff1d4,.74f,true);
                }
                if(lobby()||mine)for(int i=0;i<buttons.size();i++){
                    String a=buttons.get(i);
                    double x=buttonX(i,slots);
                    boolean hot=a.equals(WIN)||a.equals("出牌")&&selected>=0;
                    g.box(side,x,1.016,2.2,spacing(slots)-.045,.09,.31,hot?GOLD_BLOCK:SMOOTH_QUARTZ);
                    g.label(side,x,1.115,2.31,a,0x281807,a.length()>2?(float)Math.min(.58,spacing(slots)-.05):.88f,true);
                }
                String name=(botMask&(1<<s))!=0?"电脑":players[s]==null?"空位":player(s)==null?"离线":player(s).getName().getString();
                if(!mine||round==null||slots<=3)g.label(side,-1.81,1.026,2.29,wind(s),0xffe2a1,.78f,true);
                g.label(side,0,.725,2.42,wind(s)+" · "+name,0xffe8bf,.74f,false);
                if(round==null)continue;
                Seat seat=round.seats[s];
                boolean reveal=viewer<0||mine||round.done;
                int n=seat.hand.size();
                for(int i=0;i<n;i++){
                    double x=handX(i,n),y=1.005+(mine&&selected==i?.12:0);
                    int t=seat.hand.get(i);
                    String model="tile_"+(reveal?t:34);
                    g.model(side,x,y+.193,1.82,model,.308f,.386f,.35f,false);
                }
                if(!reviewing)showDiscards(g,side,seat.river,round.waiting&&s==round.turn);
                double x=-1.48;
                for(var group:seat.open){
                    for(int t:group){flatTile(g,side,x,1.56,t,false,1);x+=.17;}
                    x+=.057;
                }
            }
            return g;
        }
    }
}
