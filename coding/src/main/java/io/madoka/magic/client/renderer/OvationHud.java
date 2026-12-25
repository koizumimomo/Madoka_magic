package io.madoka.magic.client.renderer;

import io.madoka.magic.entity.MadokaWitchEntity;
import io.madoka.magic.entity.OvationPattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;

final class OvationHud {
    private OvationHud() {}

    static int draw(CustomizeGuiOverlayEvent.BossEventProgress event, int center, int top) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return 0;
        for (var witch : mc.level.getEntitiesOfClass(MadokaWitchEntity.class,
                mc.player.getBoundingBox().inflate(72), MadokaWitchEntity::isOvation)) {
            var state = witch.getArenaVisual();
            if (state.hasUUID("Bar") && event.getBossEvent().getId().equals(state.getUUID("Bar"))) {
                return row(event.getGuiGraphics(),center,top,state,mc);
            }
        }
        return 0;
    }

    private static int row(GuiGraphics g,int x,int y,CompoundTag tag,Minecraft mc) {
        var beat = OvationPattern.Beat.valueOf(tag.getString("Beat"));
        int fans = tag.getInt("Fans"), stolen = tag.getInt("Diverted");
        int lamps = OvationPattern.lights(tag.getInt("Cheer"));
        long age = mc.level.getGameTime()-tag.getLong("Since");
        long tenths = Math.max(0,tag.getLong("Until")-mc.level.getGameTime()+1)/2;
        boolean reflected = tag.getBoolean("Reflected");
        String text = switch (beat) {
            case CALL -> "call";
            case WAVES -> OvationPattern.returning(age) ? "return" : "waves";
            case PHOTO -> lamps > 0 ? "photo" : "empty";
            case CHANGE -> "change";
            case FOLLOW -> "aim";
            case LOCK -> "lock";
            case BOW -> reflected ? "break" : "bow";
        };
        int color = switch (beat) {
            case LOCK, PHOTO -> 0xffffa4a9;
            case BOW -> reflected ? 0xff81fff5 : 0xffffdd86;
            default -> 0xffffedcc;
        };
        g.fill(x-94,y,x+94,y+15,0xd01a0e25);
        g.fill(x-93,y+14,x+93,y+15,0xff9b5a72);
        for(int i=0;i<4;i++) {
            int tile = (fans & 1<<i)==0 ? 0 : (stolen & 1<<i)!=0 ? 2 : 1;
            icon(g,x-93+i*13,y,tile);
        }
        for(int i=0;i<3;i++) icon(g,x+50+i*14,y,i<lamps ? 4 : 3);
        Component status = line("time",line(text),tenths/10+"."+tenths%10);
        g.drawCenteredString(mc.font,status,x+3,y+3,color);
        Component detail = null;
        boolean ticket = false;
        if (beat == OvationPattern.Beat.CHANGE) {
            detail = line("weak");
        } else if (beat == OvationPattern.Beat.LOCK && reflected) {
            detail = line("hit");
        } else if (tag.hasUUID("Ticket") && beat != OvationPattern.Beat.BOW) {
            ticket = true;
            detail = tag.getUUID("Ticket").equals(mc.player.getUUID()) ? line("mine") : line("ticket",tag.getString("Name"));
        } else if (beat == OvationPattern.Beat.CALL || beat == OvationPattern.Beat.WAVES) {
            detail = beat == OvationPattern.Beat.CALL && age < OvationPattern.CALL - OvationPattern.PREVIEW
                    ? line("steal") : line("gap");
        }
        if (detail == null) return 16;
        int w = mc.font.width(detail), left = x-(w+(ticket ? 16 : 0))/2;
        g.fill(left-4,y+16,x+(x-left)+4,y+30,0xb51a0e25);
        if (ticket) icon(g,left,y+16,5);
        g.drawString(mc.font,detail,left+(ticket ? 16 : 0),y+19,0xffffeac4);
        return 30;
    }

    private static Component line(String key,Object... args) {
        return Component.translatable("hud.madoka_magic.ovation."+key,args);
    }

    private static void icon(GuiGraphics g,int x,int y,int index) {
        g.blit(OvationCallerRenderer.ICONS,x,y,14,14,index*32,0,32,32,192,32);
    }
}
