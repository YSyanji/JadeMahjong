package mj;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class Smoke {
    static class StubClient extends net.minecraft.client.multiplayer.ClientLevel {
        StubClient(){super(null,null,null,null,0,0,null,false,0,0);}
        java.util.Map<Integer,Entity> entities;
        @Override public boolean isClientSide(){return true;}
        @Override public long getGameTime(){return 0;}
        @Override public net.minecraft.world.attribute.EnvironmentAttributeSystem environmentAttributes(){
            return net.minecraft.world.attribute.EnvironmentAttributeSystem.builder().build();
        }
        @Override public Entity getEntity(int id){return entities.get(id);}
        @Override public void addEntity(Entity e){assert entities.putIfAbsent(e.getId(),e)==null;}
        @Override public net.minecraft.core.RegistryAccess registryAccess(){
            return net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        }
        @Override public net.minecraft.util.RandomSource getRandom(){return net.minecraft.util.RandomSource.create(42);}
    }
    // Isolate entity metadata tests from world generation and save I/O.
    static class StubLevel extends net.minecraft.server.level.ServerLevel {
        StubLevel(){super(null,null,null,null,null,null,false,0,null,false);}
        int id;
        @Override public int getNextEntityId(){return ++id;}
        @Override public boolean addFreshEntity(Entity e){return true;}
        @Override public void gameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event,
            Vec3 position,net.minecraft.world.level.gameevent.GameEvent.Context context){}
        @Override public java.util.List<net.minecraft.server.level.ServerPlayer> players(){return java.util.List.of();}
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        net.minecraft.client.renderer.item.ItemModels.bootstrap();
        var assets=java.nio.file.Path.of("resources/assets/jade_mahjong");
        for(int n=-2;n<=34;n++){
            String id=n==-2?"table":n==-1?"chair":"tile_"+n;
            try(var input=java.nio.file.Files.newBufferedReader(assets.resolve("models/item/"+id+".json"))){
                assert net.minecraft.client.resources.model.cuboid.CuboidModel.fromStream(input).geometry()!=null;
            }
            var json=com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(assets.resolve("items/"+id+".json")));
            net.minecraft.client.renderer.item.ClientItem.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow();
            assert java.nio.file.Files.isRegularFile(assets.resolve("textures/item/"+(n<0?"rosewood":id)+".png"));
        }
        System.out.println("37 Minecraft item definitions and cuboid models passed");
        var paper=net.minecraft.world.item.Items.PAPER.builtInRegistryHolder();
        if(!paper.areComponentsBound())paper.bindComponents(net.minecraft.core.component.DataComponentMap.EMPTY);
        var field=Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Object allocator=field.get(null);
        var level=(StubLevel)allocator.getClass().getMethod("allocateInstance",Class.class).invoke(allocator,StubLevel.class);
        var client=(StubClient)allocator.getClass().getMethod("allocateInstance",Class.class).invoke(allocator,StubClient.class);
        client.entities=new java.util.HashMap<>();
        for(int side=0;side<4;side++){
            var chair=new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY,client);
            chair.setId(10+side);
            chair.setPos(new Scene(Vec3.ZERO).at(side,0,.75,3.36));
            client.addEntity(chair);
            var packet=new BotSeat(chair.getId(),20+side,side,side);
            var buffer=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            BotSeat.CODEC.encode(buffer,packet);
            SeatedVillager.spawn(client,BotSeat.CODEC.decode(buffer));
            buffer.release();
            SeatedVillager.spawn(client,packet);
            var rider=(SeatedVillager)client.getEntity(packet.riderId());
            assert rider.getVehicle()==chair&&rider.getPose()==Pose.SITTING;
            assert chair.getPassengers().size()==1&&rider.isSilent()&&!rider.isPickable();
            assert Math.abs(rider.getY()-.06)<.001;
            assert Vec3.directionFromRotation(0,rider.getYRot()).dot(chair.position())<-3.35;
            rider.rideTick();
            var removed=new java.util.ArrayList<Integer>();
            new Scene.Spawned(chair.getId(),rider.getId()).removeInto(removed);
            assert removed.equals(java.util.List.of(rider.getId(),chair.getId()));
        }
        System.out.println("Seated villager client packet, pose, facing and cleanup tests passed");
        var brightness=Display.class.getDeclaredMethod("getPackedBrightnessOverride");
        brightness.setAccessible(true);
        Scene g=new Scene(Vec3.ZERO);
        g.box(0,0,0,0,.2,.4,.15,Blocks.SMOOTH_QUARTZ);
        g.label(1,0,0,0,"红\n中",0xff0000,.8f,false);
        for(var piece:g.pieces){
            Display d=piece.create(level);
            assert (int)brightness.invoke(d)==Display.NO_BRIGHTNESS_OVERRIDE;
            assert d.getEntityData().getNonDefaultValues().size()>=2;
        }
        Interaction i=new Interaction(EntityTypes.INTERACTION,level);
        Scene.set(Scene.width,i,.22f);
        Scene.set(Scene.height,i,.42f);
        Scene.set(Scene.response,i,true);
        assert Math.abs(i.getBoundingBox().getXsize()-.22)<.001;
        for(var facing:new net.minecraft.core.Direction[]{net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.WEST,net.minecraft.core.Direction.SOUTH,net.minecraft.core.Direction.EAST}){
            var table=new Mahjong.Table(level,java.util.UUID.randomUUID(),new Vec3(100,64,100),facing);
            assert table.botMask==0;
            assert table.hits.size()==13;
            for(int s=0;s<4;s++){
                var hit=table.hits.get(table.chairs[s]);
                var back=table.hits.get(table.backs[s]);
                assert Math.abs(hit.getPassengerRidingPosition(i).y-64.64)<.01:hit.getPassengerRidingPosition(i);
                Scene geometry=new Scene(table.center);
                assert back.getBoundingBox().contains(geometry.at(table.side(s),0,1.42,3.69));
                assert back.getBoundingBox().contains(geometry.at(table.side(s),.346,.92,3.38));
                assert i.startRiding(hit,true,false);
                table.tick();
                assert hit.hasPassenger(i)&&!table.hits.containsKey(table.backs[s]);
                table.refresh();
                assert table.hits.get(table.chairs[s])==hit&&i.isPassenger();
                i.stopRiding();
                table.tick();
                assert table.hits.containsKey(table.backs[s])&&!hit.isVehicle();
                assert i.startRiding(hit,true,false);
                i.stopRiding();
            }
            table.round=new Round();
            assert HudState.forSeat(null,0)==HudState.HIDDEN;
            assert HudState.forSeat(table.round,-1)==HudState.HIDDEN;
            assert HudState.forSeat(table.round,0).turn().equals("请出牌");
            assert HudState.forSeat(table.round,1).turn().equals("东家出牌");
            assert HudState.forSeat(table.round,0).remaining()==83;
            table.refresh();
            assert table.botMask==15; // No connected players in the stub world.
            table.botMask=14;
            assert table.render(0,table.side(0)).pieces.stream().filter(q->q.bot()>=0).count()==3;
            assert table.render(0,table.side(0)).pieces.stream().noneMatch(q->q.bot()==0);
            assert table.hits.keySet().stream().filter(k->k.index()>=0).count()==14;
            for(int seat=-1;seat<4;seat++){
                var scene=table.render(seat,table.side(Math.max(0,seat)));
                long faces=scene.pieces.stream().filter(q->q.model()!=null&&q.model().startsWith("tile_")&&!q.model().equals("tile_34")).count();
                assert scene.pieces.stream().filter(q->"chair".equals(q.model())).count()==4;
                assert scene.pieces.stream().filter(q->"table".equals(q.model())).count()==1;
                assert faces==(seat==-1?0:seat==0?14:13);
                for(var piece:scene.pieces){
                    var display=piece.create(level);
                    assert display.getEntityData().getNonDefaultValues()!=null;
                    assert (int)brightness.invoke(display)==Display.NO_BRIGHTNESS_OVERRIDE:piece;
                }
            }
            table.round.discard(0);
            table.refresh();
            assert table.hits.keySet().stream().noneMatch(k->k.index()>=0);
            assert table.hits.keySet().stream().anyMatch(k->k.index()==-4);
            for(int s=0;s<4;s++){
                int view=table.side(s);
                var scene=table.render(s,view);
                for(var piece:scene.pieces)assert (int)brightness.invoke(piece.create(level))==Display.NO_BRIGHTNESS_OVERRIDE:piece;
                assert scene.pieces.stream().noneMatch(q->q.pos().y>65.4);
                var state=HudState.forSeat(table.round,s);
                assert state.tile()==table.round.last;
                assert state.latest().equals("东家打出 "+Round.tile(table.round.last));
                var buf=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
                HudState.CODEC.encode(buf,state);
                assert HudState.CODEC.decode(buf).equals(state);
                assert buf.readableBytes()==0;
                buf.release();
            }
            table.round.resolve();
            assert table.round.turn==1&&table.round.lastBy==0;
            assert HudState.forSeat(table.round,1).turn().equals("请出牌");
            assert HudState.forSeat(table.round,1).latest().startsWith("东家打出");
            for(int j=0;j<24;j++)table.round.seats[0].river.add(j);
            table.history[0]=true;
            var rack=table.render(0,table.side(0));
            assert rack.pieces.stream().filter(q->q.model()!=null&&q.h()==.267f&&!q.flat()&&q.side()==table.side(0)).count()==25;
            assert table.render(1,table.side(1)).pieces.stream().noneMatch(q->q.h()==.267f);
            table.round.discard(0);
            table.refresh();
            assert !table.history[0]&&table.round.lastBy==1;
            table.round.seats[2].hand.add(table.round.last);
            table.round.seats[2].hand.add(table.round.last);
            table.round.ticks=100;
            assert HudState.forSeat(table.round,2).turn().contains("5 秒");
            table.round.act(2,"碰");
            table.round.resolve();
            assert HudState.forSeat(table.round,1).claim().contains("碰");
            table.round.done=true;
            table.refresh();
            assert table.botMask==0;
            table.clear();
            assert table.hits.isEmpty();
        }
        System.out.println("26.2 chair mounting, dismounting, re-seating, display, ambient lighting and HUD tests passed");
    }
}
