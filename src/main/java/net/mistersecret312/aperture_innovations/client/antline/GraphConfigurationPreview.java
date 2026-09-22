package net.mistersecret312.aperture_innovations.client.antline;

import java.util.HashMap;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.mistersecret312.aperture_innovations.antline.AntlineGraphConfiguration;
import net.mistersecret312.aperture_innovations.client.screen.renderers.PreviewRenderer;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;

public final class GraphConfigurationPreview implements PreviewRenderer
{
    private final AntlineGraphConfiguration configuration;
    private final boolean node;
    public GraphConfigurationPreview(AntlineGraphConfiguration configuration, AntlineNode node, AntlineEdge edge) { this.configuration = configuration; this.node = node != null; }
    public void applyFakeState(HashMap<String,Object> values) { configuration.apply(AntlineGraphConfiguration.encode(values),Minecraft.getInstance().level.registryAccess()); }
    public void render(GuiGraphics graphics, PoseStack pose, int mouseX, int mouseY, float partialTick) {
        var font = Minecraft.getInstance().font;
        if (node) {
            AntlineNode n = configuration.node();
            graphics.drawCenteredString(font,n.kind().name(),0,-50,0x48b9df);
            graphics.fill(-7,-7,7,7,0xff48b9df);
            for (AntlineNode.Port p : n.ports()) {
                int x = p.index()%2 == 0 ? -55 : 20, y = p.index()<2 ? -24 : 20;
                graphics.drawString(font,p.index()+": "+p.role().name(),x,y,0xffffff);
            }
        } else {
            AntlineStyle s = configuration.edge().style();
            for (int i = -3; i <= 3; i++) graphics.fill(i*18-4,-4,i*18+4,4,0xff000000 | (i<0 ? s.idleColor() : s.activeColor()) & 0xffffff);
            graphics.drawCenteredString(font,"Idle / Active",0,25,0xffffff);
        }
    }
}
