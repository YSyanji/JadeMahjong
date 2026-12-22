package mj;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class MahjongClient implements ClientModInitializer {
    private static HudState state=HudState.HIDDEN;

    @Override public void onInitializeClient(){
        ClientPlayNetworking.registerGlobalReceiver(HudState.TYPE,(packet,context)->state=packet);
        ClientPlayNetworking.registerGlobalReceiver(BotSeat.TYPE,(packet,context)->SeatedVillager.spawn(context.client().level,packet));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->state=HudState.HIDDEN);
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,HudState.TYPE.id(),
                (graphics,delta)->draw(graphics,state));
    }

    private static void draw(GuiGraphicsExtractor g,HudState info){
        if(info.remaining()<0)return;
        var client=Minecraft.getInstance();
        if(client.player==null||client.level==null)return;
        var font=client.font;
        boolean card=info.tile()>=0&&info.tile()<34;
        boolean extra=!info.claim().isEmpty();
        String wall="余 "+info.remaining();
        int left=card?33:8;
        int textWidth=Math.max(font.width(info.turn())+14+font.width(wall),
                Math.max(font.width(info.latest()),font.width(info.claim())));
        int right=g.guiWidth()-7, x=right-left-8-Math.max(78,textWidth);
        int y=client.player.getActiveEffects().isEmpty()?7:56;
        int height=extra?45:card?37:21;
        g.fill(x,y,right,y+height,0xd5112422);
        g.fill(x,y,x+2,y+height,0xffcba561);
        if(card){
            int top=y+(height-29)/2;
            var texture=Identifier.fromNamespaceAndPath("jade_mahjong","textures/item/tile_"+info.tile()+".png");
            g.fill(x+7,top+1,x+27,top+31,0xff39917a);
            g.blit(RenderPipelines.GUI_TEXTURED,texture,x+7,top,0f,0f,20,29,64,96,128,128);
        }
        int line=y+(card&&!extra?7:6);
        g.text(font,info.turn(),x+left,line,0xffffdb8c,false);
        g.text(font,wall,right-7-font.width(wall),line,0xffabcec2,false);
        if(card)g.text(font,info.latest(),x+left,line+(extra?12:14),0xfffff9e9,false);
        if(extra)g.text(font,info.claim(),x+left,line+24,0xff94e3ce,false);
    }
}
