package net.mistersecret312.aperture_innovations.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.mistersecret312.aperture_innovations.multitool.Color;

/** Sized action control using the MultiTool's existing nine-slice button skin. */
public final class MultiToolButton extends Button {
    private final MultiToolScreen screen;

    public MultiToolButton(MultiToolScreen screen, int x, int y, int width, Component label, OnPress action) {
        super(x,y,width,22,label,action,DEFAULT_NARRATION);
        this.screen = screen;
    }

    @Override protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        Color color = Color.fromInt(screen.mainColor);
        float shade = !active ? .55f : isHoveredOrFocused() ? .85f : 1;
        graphics.setColor(color.getRed()*shade,color.getGreen()*shade,color.getBlue()*shade,1);
        screen.renderStretchedButton(graphics,screen.getMenuTexture(),getX(),getY(),width,height,
                19,196,19,22,11,10,9,9);
        graphics.setColor(1,1,1,1);
        int ink = screen.glowColor == -1 || screen.glowColor == 0xffffff ? 0x151e25 : screen.glowColor;
        graphics.drawCenteredString(Minecraft.getInstance().font,getMessage(),getX()+width/2,getY()+7,ink);
        if (isHoveredOrFocused()) graphics.hLine(getX()+8,getX()+width-9,getY()+18,0xff00a9df);
    }
}
