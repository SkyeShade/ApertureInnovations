package net.mistersecret312.aperture_innovations.client.antline;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.mistersecret312.aperture_innovations.client.screen.*;
import net.mistersecret312.aperture_innovations.client.screen.renderers.PreviewRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.mistersecret312.aperture_innovations.antline.*;
import net.mistersecret312.aperture_innovations.client.renderer.antline.AntlineComponentVisuals;
import net.mistersecret312.aperture_innovations.client.resourcepack.ClientMultiToolVariant;
import net.mistersecret312.aperture_innovations.data.antline.graph.*;
import net.mistersecret312.aperture_innovations.multitool.*;

/** A shared detached editor: widgets produce configuration data, never mutate the live world. */
public final class AntlineEditorScreen extends MultiToolScreen {
    private final IHaveConfiguration configuration;
    private final AntlineNode original;
    private final AntlineSurfaceComponent surface;
    private final AntlineSurfaceComponent originalSurface;
    private final Consumer<CompoundTag> apply;
    private final Map<UUID,Integer> assignments = new LinkedHashMap<>();
    private final Set<String> invalid = new HashSet<>();
    private final List<AntlineEdge> connections;
    private final Map<String,Object> values = new LinkedHashMap<>();
    private final List<PortArea> ports = new ArrayList<>();
    private UUID selectedConnection;
    private int selectedPort = -1, page, connectionPage;
    private int left, top, previewWidth, split, rows;
    private boolean activePreview;
    private Button applyButton;
    private record PortArea(AntlineNode.Port port, int x, int y, int width) {
        boolean contains(double mx, double my) { return mx >= x && mx < x+width && my >= y && my < y+22; }
    }
    public AntlineEditorScreen(IHaveConfiguration configuration, AntlineNode node, AntlineEdge edge,
                               AntlineSurfaceComponent surface, ClientMultiToolVariant variant, Consumer<CompoundTag> apply) {
        this(configuration,node,edge,surface,variant,-1,-1,apply);
    }
    public AntlineEditorScreen(IHaveConfiguration configuration, AntlineNode node, AntlineEdge edge,
                               AntlineSurfaceComponent surface, ClientMultiToolVariant variant, int hullColor, int glowColor,
                               Consumer<CompoundTag> apply) {
        super(Component.literal(surface != null ? surface.kind == AntlineSurfaceComponent.Kind.TIMER ? "Antline timer" : "Antline checkmark" : node == null ? "Antline path" : "Antline component"), configuration, new Preview(), variant, hullColor, glowColor);
        this.configuration = configuration; this.original = node; this.surface = surface; this.apply = apply;
        this.originalSurface = surface==null ? null : AntlineSurfaceComponent.load(surface.save());
        ((Preview)renderer).screen = this;
        connections = node == null ? List.of() : ClientAntlineGraphCache.EDGES.values().stream().filter(e -> e.from().equals(node.id()) || e.to().equals(node.id())).sorted(Comparator.comparingInt(e -> e.from().equals(node.id()) ? e.fromPort() : e.toPort())).toList();
    }
    private AntlineNode node() { return configuration instanceof AntlineGraphConfiguration graph && original != null ? graph.node() : original; }
    private static final class Preview implements PreviewRenderer {
        private AntlineEditorScreen screen;
        public void applyFakeState(HashMap<String,Object> values) {}
        public void render(GuiGraphics graphics,PoseStack pose,int mouseX,int mouseY,float partial) {
            if (screen == null) return;
            pose.pushPose();
            pose.translate(-Math.max(screen.width/2,290),-screen.height/2-25,0);
            screen.drawPreview(graphics,mouseX,mouseY);
            pose.popPose();
        }
    }
    private MultiToolButton button(int x,int y,int width,String label,Button.OnPress action) {
        return addRenderableWidget(new MultiToolButton(this,x,y,width,Component.literal(label),action));
    }
    @Override protected void init() {
        clearWidgets(); ports.clear();
        int center = Math.max(width/2,290);
        previewWidth = 221;
        left = center-110; top = height/2-98; split = center+111;
        rows = 3;
        var properties = editorProperties();
        properties.forEach(p -> values.putIfAbsent(p.getName(),p.get()));
        page = Math.min(page,Math.max(0,(properties.size()-1)/rows));
        int settingsX = center-275;
        categoryBoxX=settingsX-8; categoryBoxY=top; categoryWidth=156; categoryHeight=196;
        addRenderableWidget(new CategoryButton(settingsX,top+9,140,12,Component.literal("Configuration"),
                b -> {},font,this));
        for (int i=page*rows; i<Math.min(properties.size(),(page+1)*rows); i++) {
            addProperty(properties.get(i),settingsX,top+43+(i%rows)*42,140);
        }
        if (properties.size()>rows) button(settingsX,top+170,140,"Settings "+(page+1)+" / "+((properties.size()+rows-1)/rows),
                b -> { page=(page+1)%((properties.size()+rows-1)/rows); init(); });
        button(settingsX,top+204,68,"Cancel",b -> onClose());
        applyButton=button(settingsX+72,top+204,68,"Apply",b -> applyChanges());
        button(left+7,top+204,206,activePreview ? "Preview: active" : "Preview: idle",b -> { activePreview=!activePreview; init(); });
        layoutPorts();
    }
    private void applyChanges() {
        if (!invalid.isEmpty()) return;
        CompoundTag result = AntlineGraphConfiguration.encode(values);
        ListTag rewired = new ListTag();
        assignments.forEach((id,port) -> {
            CompoundTag entry = new CompoundTag(); entry.putUUID("edge",id); entry.putInt("port",port); rewired.add(entry);
        });
        result.put("connections",rewired);
        apply.accept(result); onClose();
    }
    @Override public void onClose() { minecraft.setScreen(null); }
    private void addProperty(ConfigurationProperty<?> property, int x, int y, int width) {
        Object value = values.get(property.getName());
        if (value instanceof Boolean bool) {
            button(x,y,width,bool ? "On" : "Off",b -> { set(property,!((Boolean)values.get(property.getName()))); init(); });
        } else if (property.getInteraction() instanceof InteractionType.ListChoice choice) {
            String current = value.toString();
            String name = current.substring(current.indexOf(':')+1).replace('_',' ');
            String label = switch (name) { case "timer" -> "Countdown"; case "follow" -> "Follow input"; case "toggle" -> "Toggle on trigger"; case "none" -> "None"; case "input" -> "Redstone Input"; case "output" -> "Redstone Output"; default -> name.toUpperCase(Locale.ROOT); };
            button(x,y,width,label,b -> {
                int next = (choice.allowedValues.indexOf(current)+1)%choice.allowedValues.size();
                set(property,ResourceLocation.parse(choice.allowedValues.get(next))); init();
            });
        } else {
            EditBox input = new EditBox(font,x,y,width,18,Component.translatable(property.getTranslatable()));
            input.setMaxLength(64);
            input.setValue(value instanceof Color color ? String.format("#%06X",color.packagedInt() & 0xffffff) : value.toString());
            input.moveCursorToStart(false);
            input.setResponder(text -> {
                try {
                    Object parsed = value instanceof Color ? Color.fromInt(Integer.parseInt(text.replace("#",""),16))
                            : value instanceof Integer ? Integer.parseInt(text) : ResourceLocation.parse(text);
                    set(property,parsed); invalid.remove(property.getName()); input.setTextColor(0xffffff);
                } catch (RuntimeException exception) { invalid.add(property.getName()); input.setTextColor(0xff7777); }
            });
            addRenderableWidget(input);
        }
    }
    private List<ConfigurationProperty<?>> editorProperties() {
        return configuration.getConfigurationProperties(minecraft.level.registryAccess()).stream()
                .filter(p -> !p.getName().equals("threshold") || node()!=null && node().kind()==AntlineNode.Kind.THRESHOLD)
                .filter(p -> surface==null || surface.mode==AntlineSurfaceComponent.Mode.TIMER || !Set.of("duration_ticks","retrigger","analog").contains(p.getName())).toList();
    }
    private void set(ConfigurationProperty<?> property, Object value) { property.setUnsafe(value); values.put(property.getName(),property.get()); }
    private void layoutPorts() {
        AntlineNode node = node(); if (node == null) return;
        int input = 0;
        Set<Integer> passiveGroups = new HashSet<>();
        for (var port : node.ports()) {
            if (node.endpoint()!=null && !AntlineEndpointResolver.supports(minecraft.level,node.endpoint(),port)) continue;
            if (port.role() == AntlineNode.Role.PASSIVE && !passiveGroups.add(port.group())) continue;
            boolean output = port.role() == AntlineNode.Role.OUTPUT;
            int portWidth=Math.min(78,(previewWidth-54)/2);
            ports.add(new PortArea(port,output ? split-portWidth-12 : left+12,top+48+(output ? 24 : input++*27),portWidth));
        }
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        for (var area : ports) if (area.contains(x,y)) {
            selectedPort = area.port().index();
            if (selectedConnection != null && canAssign(area.port())) assignments.put(selectedConnection,selectedPort);
            return true;
        }
        int count = 3;
        for (int i=0; i<count && connectionPage*count+i<connections.size(); i++) if (x>=left+12 && x<split-12 && y>=top+149+i*13 && y<top+162+i*13) {
            var connection = connections.get(connectionPage*count+i); selectedConnection=connection.id();
            selectedPort=assignedPort(connection); return true;
        }
        return super.mouseClicked(x,y,button);
    }
    private boolean canAssign(AntlineNode.Port port) {
        if (selectedConnection==null) return true;
        var connection=connections.stream().filter(e -> e.id().equals(selectedConnection)).findFirst().orElse(null);
        if (connection==null) return false;
        boolean from=connection.from().equals(original.id());
        var other=ClientAntlineGraphCache.NODES.get(from ? connection.to() : connection.from());
        if (other==null) return false;
        try {
            AntlineConnections.validate(node(),port.index(),other,from ? connection.toPort() : connection.fromPort());
            return true;
        } catch (IllegalArgumentException incompatible) { return false; }
    }
    private AntlineEdge hoveredConnection(double x,double y) {
        if(x<left+12 || x>=split-12 || y<top+149) return null;
        int row=(int)(y-top-149)/13, index=connectionPage*3+row;
        return row<3 && index<connections.size() ? connections.get(index) : null;
    }
    private int assignedPort(AntlineEdge connection) { return assignments.getOrDefault(connection.id(),connection.from().equals(original.id()) ? connection.fromPort() : connection.toPort()); }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (x<split && !connections.isEmpty()) {
            int count=3;
            connectionPage=Math.clamp(connectionPage-(int)Math.signum(vertical),0,(connections.size()-1)/count); return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partial) {
        applyButton.active=invalid.isEmpty();
        super.render(graphics,mouseX,mouseY,partial);
        var properties=editorProperties();
        int settingsX=Math.max(width/2,290)-275;
        for (int i=page*rows;i<Math.min(properties.size(),(page+1)*rows);i++) {
            var property=properties.get(i);
            var label=Component.translatable(property.getTranslatable());
            String shortLabel=switch(property.getName()) { case "duration_ticks" -> "Duration (ticks)"; case "default_colors" -> "Original asset colors"; default -> label.getString(); };
            int y=top+31+(i%rows)*42;
            graphics.drawString(font,font.plainSubstrByWidth(shortLabel,140),settingsX,y,0xd3e4ed,false);
            if(mouseX>=settingsX && mouseX<settingsX+140 && mouseY>=y && mouseY<y+10)
                graphics.renderTooltip(font,label,mouseX,mouseY);
        }
        for(var area:ports) if(area.contains(mouseX,mouseY)) {
            String role=AntlinePortNames.label(node(),area.port());
            boolean manual=connections.stream().anyMatch(e -> assignedPort(e)==area.port().index() && (assignments.containsKey(e.id()) || !(e.from().equals(original.id()) ? e.fromAutomatic() : e.toAutomatic())));
            graphics.renderTooltip(font,Component.literal(role+" · "+(!canAssign(area.port()) ? "Incompatible connection" : manual ? "Manually assigned" : "Automatic selection available")),mouseX,mouseY);
        }
    }
    private void drawPreview(GuiGraphics graphics,int mx,int my) {
        int cx=left+previewWidth/2, cy=top+82;
        if(node()!=null) drawNodePreview(graphics,mx,my,cx,cy,node());
        else if(surface!=null) drawSurfacePreview(graphics,mx,my,cx,cy);
        else drawPathPreview(graphics,cx,cy);
    }
    private void drawNodePreview(GuiGraphics graphics,int mx,int my,int cx,int cy,AntlineNode node) {
        var hoveredWire=hoveredConnection(mx,my);
        var hoveredPort=ports.stream().filter(p -> p.contains(mx,my)).findFirst().orElse(null);
        graphics.drawCenteredString(font,node.kind().name().replace('_',' '),cx,top+27,0x79cfe8);
        for (var area:ports) {
            boolean hover=area.contains(mx,my) || hoveredWire!=null && assignedPort(hoveredWire)==area.port().index(), selected=selectedPort==area.port().index();
            int center=area.x()+area.width()/2, y=area.y()+11;
            graphics.setColor(1,1,1,hover||selected ? 1 : .55f);
            for(int x=Math.min(center,cx);x<Math.max(center,cx);x+=12) texture(graphics,AntlineMeshBuilder.Texture.RELAY.location(activePreview,false),x-4,y-4,8);
            graphics.setColor(1,1,1,1);
            graphics.fill(area.x(),area.y(),area.x()+area.width(),area.y()+22,hover ? 0xff486b80 : 0xff254357);
            graphics.renderOutline(area.x(),area.y(),area.width(),22,selected ? 0xffffb62b : hover ? 0xffb0edff : 0xff427184);
            long connected=connections.stream().filter(e -> area.port().role()==AntlineNode.Role.PASSIVE
                    ? node.port(assignedPort(e)).group()==area.port().group() : assignedPort(e)==area.port().index()).count();
            String label=AntlinePortNames.label(node,area.port());
            centered(graphics,label,center,area.y()+3,area.width()-4,0xffffff);
            centered(graphics,connected==0 ? "free" : connected+" connected",center,area.y()+13,area.width()-4,connected==0 ? 0x90a8b4 : 0xffb62b);
        }
        texture(graphics,AntlineMeshBuilder.Texture.CONNECTION.location(activePreview,false),cx-12,cy-12,24);
        centered(graphics,node.redstoneRole().label(),cx,top+126,200,0xbdced8);
        graphics.drawString(font,"Select wire, then port (scroll)",left+12,top+138,0x79cfe8,false);
        int count=3;
        for(int i=0;i<count && connectionPage*count+i<connections.size();i++) {
            var e=connections.get(connectionPage*count+i); int y=top+149+i*13;
            boolean selected=e.id().equals(selectedConnection), hover=e==hoveredWire || hoveredPort!=null && assignedPort(e)==hoveredPort.port().index();
            if(selected||hover) graphics.fill(left+10,y-2,split-10,y+11,selected ? 0xff52694a : 0xff486b80);
            var other=ClientAntlineGraphCache.NODES.get(e.from().equals(original.id()) ? e.to() : e.from());
            String label=AntlinePortNames.label(node,node.port(assignedPort(e)))+" · "+(other==null ? "Connection" : other.kind().name()+" "+other.point().support().toShortString());
            graphics.drawString(font,font.plainSubstrByWidth(label,previewWidth-36),left+14,y+2,selected||hover ? 0xffffff : 0xd3e4ed,false);
        }
    }
    private void drawSurfacePreview(GuiGraphics graphics,int mx,int my,int cx,int cy) {
        int cellSize=24, gridX=cx-48, gridY=top+34;
        var footprint=surface.footprint;
        var origin=footprint.origin();
        var normal=net.minecraft.world.phys.Vec3.atLowerCornerOf(origin.face().getNormal());
        var up=net.minecraft.world.phys.Vec3.atLowerCornerOf(origin.vAxis().getNormal());
        boolean reverseU=up.cross(normal).dot(net.minecraft.world.phys.Vec3.atLowerCornerOf(origin.uAxis().getNormal()))<0;
        // View the shared u/v grid from outside the face, with v pointing up.
        var screenRight=reverseU ? origin.uAxis().getOpposite() : origin.uAxis();
        for(int row=0;row<4;row++) for(int column=0;column<4;column++) {
            int x=gridX+(reverseU ? 3-column : column)*cellSize, y=gridY+(3-row)*cellSize;
            graphics.renderOutline(x,y,cellSize,cellSize,0xff344d60);
            texture(graphics,AntlineMeshBuilder.Texture.RELAY.location(false,false),x+9,y+9,6);
        }
        int x=gridX+(reverseU ? 4-footprint.column()-footprint.cells() : footprint.column())*cellSize;
        int y=gridY+(4-footprint.row()-footprint.cells())*cellSize;
        int size=footprint.cells()*cellSize;
        boolean timer=surface.kind==AntlineSurfaceComponent.Kind.TIMER;
        if(!surface.defaultColors) {
            int color=activePreview ? surface.activeColor : surface.idleColor;
            graphics.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,1);
        }
        texture(graphics,timer ? AntlineComponentVisuals.timerBackground(activePreview,surface.defaultColors)
                : AntlineComponentVisuals.checkmarkBackground(activePreview,surface.defaultColors),x,y,size);
        graphics.setColor(1,1,1,1);
        graphics.pose().pushPose();
        graphics.pose().translate(x+size/2f,y+size/2f,0);
        int rotation=surface.up==origin.vAxis() ? 0 : surface.up==origin.vAxis().getOpposite() ? 180
                : surface.up==screenRight ? 90 : -90;
        graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(rotation));
        texture(graphics,timer && surface.mode==AntlineSurfaceComponent.Mode.TIMER
                ? AntlineComponentVisuals.timer(activePreview ? .75f : 1) : AntlineComponentVisuals.checkmark(activePreview),-size/2,-size/2,size);
        graphics.pose().popPose();
        for(var attachment:surface.attachments()) {
            int column=(attachment.u()-2)/4;
            int px=gridX+(reverseU ? 3-column : column)*cellSize+12, py=gridY+(3-(attachment.v()-2)/4)*cellSize+12;
            var nodes=ClientAntlineGraphCache.NODES.values().stream()
                    .filter(n -> n.endpoint()!=null && n.endpoint().port().equals(surface.port)
                            && originalSurface.movedAttachment(n.point(),surface).equals(attachment)
                            && n.endpoint().position().equals(origin.support().relative(origin.face()))).toList();
            var wires=ClientAntlineGraphCache.EDGES.values().stream()
                    .filter(e -> nodes.stream().anyMatch(n -> e.from().equals(n.id()) || e.to().equals(n.id()))).toList();
            boolean hover=Math.abs(mx-px)<9 && Math.abs(my-py)<9;
            graphics.renderOutline(px-6,py-6,12,12,hover ? 0xffffffff : wires.isEmpty() ? 0xff90a8b4 : 0xffffb62b);
            if(hover) {
                boolean automatic=wires.stream().allMatch(e -> nodes.stream().allMatch(n ->
                        (!e.from().equals(n.id()) || e.fromAutomatic()) && (!e.to().equals(n.id()) || e.toAutomatic())));
                graphics.renderTooltip(font,Component.literal("Trigger / Output · cell "+column+", "+((attachment.v()-2)/4)
                        +(wires.isEmpty() ? " · Unconnected" : " · "+wires.size()+" connected · "+(automatic ? "Automatic" : "Manual assignment"))),mx,my);
            }
        }
        centered(graphics,"Footprint "+footprint.column()+", "+footprint.row()+" · "+footprint.cells()+" × "+footprint.cells(),cx,top+138,previewWidth-24,0xd3e4ed);
        centered(graphics,"All cells share Trigger / Output",cx,top+153,previewWidth-24,0xffb62b);
        centered(graphics,surface.redstoneRole.label(),cx,top+169,previewWidth-24,0x90a8b4);
    }
    private void drawPathPreview(GuiGraphics graphics,int cx,int cy) {
        AntlineStyle style=((AntlineGraphConfiguration)configuration).edge().style();
        for(int i=-3;i<=3;i++) {
            int color=activePreview ? style.activeColor() : style.idleColor();
            graphics.setColor(1,1,1,style.alpha()/255f);
            if(!style.defaultColors()) graphics.setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f,style.alpha()/255f);
            texture(graphics,AntlineMeshBuilder.Texture.RELAY.location(activePreview,!style.defaultColors()),cx+i*25-8,cy-8,16);
            graphics.setColor(1,1,1,1);
        }
        graphics.drawCenteredString(font,activePreview ? "Active · full strength" : "Idle",cx,top+129,0xd3e4ed);
        graphics.drawCenteredString(font,"Redstone only at configured points",cx,top+168,0x90a8b4);
    }
    private static void texture(GuiGraphics graphics,ResourceLocation texture,int x,int y,int size) { graphics.blit(texture,x,y,0,0,size,size,size,size); }
    private void centered(GuiGraphics graphics,String text,int x,int y,int width,int color) {
        float scale=Math.min(1,(float)width/Math.max(1,font.width(text)));
        graphics.pose().pushPose(); graphics.pose().translate(x,y,0); graphics.pose().scale(scale,scale,1);
        graphics.drawCenteredString(font,text,0,0,color); graphics.pose().popPose();
    }
    @Override public boolean isPauseScreen() { return false; }
}
