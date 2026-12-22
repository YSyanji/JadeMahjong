package mj;

import com.mojang.math.Transformation;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.lang.reflect.Method;
import java.util.*;

// Only the hit boxes live on the server. Each viewer receives their own display entities.
final class Scene {
    static Method setter(Class<?> owner,String name,Class<?> arg){
        try{
            Method m=owner.getDeclaredMethod(name,arg);
            m.setAccessible(true);
            return m;
        }catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    static final Method transform=setter(Display.class,"setTransformation",Transformation.class),
            state=setter(Display.BlockDisplay.class,"setBlockState",BlockState.class),
            stack=setter(Display.ItemDisplay.class,"setItemStack",ItemStack.class),
            text=setter(Display.TextDisplay.class,"setText",Component.class),
            bg=setter(Display.TextDisplay.class,"setBackgroundColor",int.class),
            width=setter(Interaction.class,"setWidth",float.class),
            height=setter(Interaction.class,"setHeight",float.class),
            response=setter(Interaction.class,"setResponse",boolean.class);
    static void set(Method m,Object target,Object value){
        try{m.invoke(target,value);}
        catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    record Piece(Vec3 pos,Block block,String model,String label,int color,float w,float h,float depth,int side,boolean flat,int bot){
        Display create(ServerLevel level){
            // Leave block and sky light unset so both vanilla and Iris sample the world.
            Display e;
            if(model!=null){
                e=new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY,level);
                ItemStack item=new ItemStack(Items.PAPER);
                item.set(DataComponents.ITEM_MODEL,Identifier.fromNamespaceAndPath("jade_mahjong",model));
                set(stack,e,item);
            }else if(block!=null){
                e=new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY,level);
                set(state,e,block.defaultBlockState());
            }else{
                e=new Display.TextDisplay(EntityTypes.TEXT_DISPLAY,level);
                set(text,e,Component.literal(label).withColor(color));
                set(bg,e,0);
            }
            set(transform,e,new Transformation(null,null,new Vector3f(w,h,depth),null));
            e.setPos(pos);
            return e;
        }
        Spawned spawn(ServerPlayer p){
            Display e=create(p.level());
            p.connection.send(new ClientboundAddEntityPacket(e.getId(),e.getUUID(),pos.x,pos.y,pos.z,
                    flat?-90:0,-90*side,e.getType(),0,Vec3.ZERO,0));
            p.connection.send(new ClientboundSetEntityDataPacket(e.getId(),e.getEntityData().getNonDefaultValues()));
            int rider=0;
            if(bot>=0&&ServerPlayNetworking.canSend(p,BotSeat.TYPE)){
                rider=p.level().getNextEntityId();
                ServerPlayNetworking.send(p,new BotSeat(e.getId(),rider,bot,side));
            }
            return new Spawned(e.getId(),rider);
        }
    }
    record Spawned(int display,int rider){
        void removeInto(List<Integer> removed){
            if(rider!=0)removed.add(rider);
            removed.add(display);
        }
    }
    static final class View {
        final Map<Piece,Spawned> ids=new HashMap<>();
        private HudState sent=HudState.HIDDEN;
        void hud(ServerPlayer player,HudState next){
            if(sent.equals(next)||!ServerPlayNetworking.canSend(player,HudState.TYPE))return;
            ServerPlayNetworking.send(player,next);
            sent=next;
        }
        void update(ServerPlayer p,Set<Piece> next){
            List<Integer> removed=new ArrayList<>();
            ids.entrySet().removeIf(e->{
                if(next.contains(e.getKey()))return false;
                e.getValue().removeInto(removed);
                return true;
            });
            if(!removed.isEmpty())p.connection.send(new ClientboundRemoveEntitiesPacket(
                    removed.stream().mapToInt(Integer::intValue).toArray()));
            for(Piece piece:next)ids.computeIfAbsent(piece,k->k.spawn(p));
        }
    }
    final Vec3 center;
    final Set<Piece> pieces=new LinkedHashSet<>();
    Scene(Vec3 center){this.center=center;}
    Vec3 at(int s,double x,double y,double z){
        return switch(s){
            case 0->center.add(x,y,z);
            case 1->center.add(z,y,-x);
            case 2->center.add(-x,y,-z);
            default->center.add(-z,y,x);
        };
    }
    void box(int s,double x,double y,double z,double w,double h,double d,Block b){
        if(s%2!=0){double tmp=w;w=d;d=tmp;}
        pieces.add(new Piece(at(s,x,y,z).add(-w/2,0,-d/2),b,null,null,0,(float)w,(float)h,(float)d,0,false,-1));
    }
    void label(int s,double x,double y,double z,String str,int color,float size,boolean flat){
        pieces.add(new Piece(at(s,x,y,z),null,null,str,color,size,size,size,s,flat,-1));
    }
    void model(int s,double x,double y,double z,String name,float sx,float sy,float sz,boolean flat){
        pieces.add(new Piece(at(s,x,y,z),null,name,null,0,sx,sy,sz,s,flat,-1));
    }
    void chair(int side,int bot){
        pieces.add(new Piece(at(side,0,.75,3.36),null,"chair",null,0,1,1,1,side,false,bot));
    }
}
