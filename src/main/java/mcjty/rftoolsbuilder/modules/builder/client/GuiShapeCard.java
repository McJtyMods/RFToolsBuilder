package mcjty.rftoolsbuilder.modules.builder.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import mcjty.lib.base.StyleConfig;
import mcjty.lib.client.GuiTools;
import mcjty.lib.client.RenderHelper;
import mcjty.lib.gui.BaseScreen;
import mcjty.lib.gui.IKeyReceiver;
import mcjty.lib.gui.Window;
import mcjty.lib.gui.WindowManager;
import mcjty.lib.gui.layout.HorizontalAlignment;
import mcjty.lib.gui.layout.VerticalLayout;
import mcjty.lib.gui.widgets.*;
import mcjty.lib.varia.ComponentFactory;
import mcjty.rftoolsbuilder.modules.builder.BuilderConfiguration;
import mcjty.rftoolsbuilder.modules.builder.items.ShapeCardItem;
import mcjty.rftoolsbuilder.modules.builder.items.ShapeCardType;
import mcjty.rftoolsbuilder.modules.builder.network.PacketCloseContainerAndOpenCardGui;
import mcjty.rftoolsbuilder.modules.builder.network.PacketOpenBuilderGui;
import mcjty.rftoolsbuilder.modules.builder.network.PacketUpdateCardInInventory;
import mcjty.rftoolsbuilder.modules.builder.network.PacketUpdateCardInPlayer;
import mcjty.rftoolsbuilder.modules.scanner.ScannerConfiguration;
import mcjty.rftoolsbuilder.setup.RFToolsBuilderMessages;
import mcjty.rftoolsbuilder.shapes.IShapeParentGui;
import mcjty.rftoolsbuilder.shapes.Shape;
import mcjty.rftoolsbuilder.shapes.ShapeID;
import mcjty.rftoolsbuilder.shapes.ShapeRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.opengl.GL11;

import static mcjty.lib.gui.layout.AbstractLayout.DEFAULT_SPACING;
import static mcjty.lib.gui.widgets.Widgets.*;

public class GuiShapeCard extends BaseScreen implements IShapeParentGui, IKeyReceiver {

    /**
     * The X size of the window in pixels.
     */
    protected int xSize = 360;
    /**
     * The Y size of the window in pixels.
     */
    protected int ySize = 160;

    private int guiLeft;
    private int guiTop;

    private boolean isQuarryCard;

    private ChoiceLabel shapeLabel;
    private ChoiceLabel solidLabel;
    private TextField dimX;
    private TextField dimY;
    private TextField dimZ;
    private TextField offsetX;
    private TextField offsetY;
    private TextField offsetZ;
    private Window window = null;
    private Label blocksLabel;

    private Panel voidPanel;
    private ToggleButton stone;
    private ToggleButton cobble;
    private ToggleButton dirt;
    private ToggleButton gravel;
    private ToggleButton sand;
    private ToggleButton netherrack;
    private ToggleButton endstone;
    private ToggleButton tagMatching;

    private record BlockCard(BlockPos pos, int slot, ItemStack stack, boolean compositionOutput) {
    }

    private static BlockCard pendingBlockCard;
    private final BlockCard blockCard;

    private ShapeID shapeID = null;
    private ShapeRenderer shapeRenderer = null;


    private GuiShapeCard(BlockCard blockCard) {
        super(Component.literal("Shapecard"));
        this.blockCard = blockCard;
    }

    @Override
    public void removed() {
        super.removed();
        if (blockCard != null) {
            RFToolsBuilderMessages.sendToServer(PacketOpenBuilderGui.create(blockCard.pos()));
        }
    }

    private ShapeRenderer getShapeRenderer() {
        if (shapeID == null) {
            shapeID = getShapeID();
        } else if (!shapeID.equals(getShapeID())) {
            shapeID = getShapeID();
            shapeRenderer = null;
        }
        if (shapeRenderer == null) {
            shapeRenderer = new ShapeRenderer(shapeID);
            shapeRenderer.initView(getPreviewLeft(), guiTop);
        }
        return shapeRenderer;
    }

    private ShapeID getShapeID() {
        ItemStack stackToEdit = getStackToEdit();
        return new ShapeID(Level.OVERWORLD, null, ShapeCardItem.getScanId(stackToEdit), false, ShapeCardItem.isSolid(stackToEdit));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private ItemStack getStackToEdit() {
        return blockCard == null ? minecraft.player.getItemInHand(InteractionHand.MAIN_HAND) : blockCard.stack();
    }

    @Override
    public int getPreviewLeft() {
        return guiLeft + 104;
    }

    @Override
    public int getPreviewTop() {
        return guiTop - 5 + (isQuarryCard ? 0 : 10);
    }

    @Override
    public void init() {
        super.init();

        this.guiLeft = (this.width - this.xSize) / 2;
        this.guiTop = (this.height - this.ySize) / 2;

        ItemStack heldItem = getStackToEdit();
        if (heldItem.isEmpty()) {
            // Cannot happen!
            return;
        }

        ShapeCardType type = ShapeCardItem.getType(heldItem);
        isQuarryCard = type.isQuarry();
        if (isQuarryCard) {
            ySize = 160 + 28;
        }

        getShapeRenderer().initView(getPreviewLeft(), guiTop);

        String[] shapeChoices = Stream.of(
                Shape.SHAPE_BOX, Shape.SHAPE_TOPDOME, Shape.SHAPE_BOTTOMDOME, Shape.SHAPE_SPHERE,
                Shape.SHAPE_CYLINDER, Shape.SHAPE_CAPPEDCYLINDER, Shape.SHAPE_PRISM, Shape.SHAPE_TORUS,
                Shape.SHAPE_CONE, Shape.SHAPE_HEART, Shape.SHAPE_ARCH, Shape.SHAPE_GABLE_ROOF,
                Shape.SHAPE_HEXAGONAL_PRISM, Shape.SHAPE_WEDGE, Shape.SHAPE_COMPOSITION, Shape.SHAPE_SCAN
        ).filter(shape -> ShapeCardItem.canSelectShape(heldItem, shape))
                .map(Shape::getDescription)
                .toArray(String[]::new);
        shapeLabel = new ChoiceLabel().desiredWidth(100).desiredHeight(16).choices(shapeChoices)
                .event((newChoice) -> updateSettings());

        boolean compositionOutput = blockCard != null && blockCard.compositionOutput();
        if (compositionOutput) {
            shapeLabel.enabled(false);
        }

        solidLabel = new ChoiceLabel().desiredWidth(50).desiredHeight(16).choices(
                "Hollow",
                "Solid"
        ).event((newChoice) -> updateSettings());

        Panel shapePanel = horizontal().children(shapeLabel, solidLabel);

        Shape shape = compositionOutput ? Shape.SHAPE_COMPOSITION : ShapeCardItem.getShape(heldItem);
        if (!compositionOutput && !ShapeCardItem.canSelectShape(heldItem, shape)) {
            shapeLabel.choiceTooltip(shape.getDescription(), shape.isScan()
                    ? "Use a Scanner to link this card to a scan"
                    : "Use a Composer to link this card to a composition");
        }
        shapeLabel.choice(shape.getDescription());
        boolean solid = ShapeCardItem.isSolid(heldItem);
        solidLabel.choice(solid ? "Solid" : "Hollow");

        blocksLabel = label("# ").horizontalAlignment(HorizontalAlignment.ALIGN_LEFT);
        blocksLabel.desiredWidth(100).desiredHeight(16);

        Panel modePanel = vertical().desiredWidth(170).children(shapePanel, blocksLabel);

        BlockPos dim = ShapeCardItem.getDimension(heldItem);
        BlockPos offset = ShapeCardItem.getOffset(heldItem);

        dimX = new TextField().event((newText) -> {
            if (isTorus()) {
                dimZ.text(newText);
            }
            updateSettings();
        }).text(String.valueOf(dim.getX()));
        dimY = new TextField().event((newText) -> updateSettings()).text(String.valueOf(dim.getY()));
        dimZ = new TextField().event((newText) -> updateSettings()).text(String.valueOf(dim.getZ()));
        Panel dimPanel = horizontal(0, DEFAULT_SPACING).desiredHeight(18)
                .children(
                        label("Dim:").horizontalAlignment(HorizontalAlignment.ALIGN_RIGHT).desiredWidth(40),
                        dimX, dimY, dimZ);
        offsetX = new TextField().event((newText) -> updateSettings()).text(String.valueOf(offset.getX()));
        offsetY = new TextField().event((newText) -> updateSettings()).text(String.valueOf(offset.getY()));
        offsetZ = new TextField().event((newText) -> updateSettings()).text(String.valueOf(offset.getZ()));
        Panel offsetPanel = horizontal(0, DEFAULT_SPACING).desiredHeight(18).children(
                label("Offset:").horizontalAlignment(HorizontalAlignment.ALIGN_RIGHT).desiredWidth(40),
                offsetX, offsetY, offsetZ);

        Panel settingsPanel = new Panel().layout(new VerticalLayout().setSpacing(1).setVerticalMargin(1).setHorizontalMargin(0))
                .children(dimPanel, offsetPanel);

        int k = (this.width - this.xSize) / 2;
        int l = (this.height - this.ySize) / 2;

        Panel modeSettingsPanel = new Panel().layout(new VerticalLayout().setHorizontalMargin(0))
                .children(modePanel, settingsPanel);
        modeSettingsPanel.hint(0, 0, 180, 160);
        Panel toplevel;
        if (isQuarryCard) {
            setupVoidPanel(heldItem);
            toplevel = Widgets.positional().filledRectThickness(2).children(modeSettingsPanel, voidPanel);

        } else {
            toplevel = Widgets.positional().filledRectThickness(2).children(modeSettingsPanel);
        }

        toplevel.bounds(k, l, xSize, ySize);

        window = new Window(this, toplevel);
    }

    private void setupVoidPanel(ItemStack heldItem) {
        voidPanel = horizontal()
                .desiredHeight(26)
                .filledRectThickness(-2)
                .filledBackground(StyleConfig.colorListBackground);
        voidPanel.hint(5, 155, 350, 26);
        Label label = label("Void:");
        stone = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void stone").event(this::updateVoidSettings);
        cobble = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void cobble").event(this::updateVoidSettings);
        dirt = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void dirt").event(this::updateVoidSettings);
        gravel = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void gravel").event(this::updateVoidSettings);
        sand = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void sand").event(this::updateVoidSettings);
        netherrack = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void netherrack").event(this::updateVoidSettings);
        endstone = new ToggleButton().desiredWidth(20).desiredHeight(20).tooltips("Void end stone").event(this::updateVoidSettings);
        tagMatching = new ToggleButton().desiredWidth(60).desiredHeight(15).tooltips("Enable tag matching")
                .text("Tags")
                .checkMarker(true)
                .event(this::updateVoidSettings);

        stone.pressed(ShapeCardItem.isVoiding(heldItem, "stone"));
        cobble.pressed(ShapeCardItem.isVoiding(heldItem, "cobble"));
        dirt.pressed(ShapeCardItem.isVoiding(heldItem, "dirt"));
        gravel.pressed(ShapeCardItem.isVoiding(heldItem, "gravel"));
        sand.pressed(ShapeCardItem.isVoiding(heldItem, "sand"));
        netherrack.pressed(ShapeCardItem.isVoiding(heldItem, "netherrack"));
        endstone.pressed(ShapeCardItem.isVoiding(heldItem, "endstone"));
        tagMatching.pressed(ShapeCardItem.isTagMatching(heldItem));

        voidPanel.children(label, stone, cobble, dirt, gravel, sand, netherrack, endstone, tagMatching);
    }

    private boolean isTorus() {
        Shape shape = getCurrentShape();
        return Shape.SHAPE_TORUS.equals(shape);
    }

    private Shape getCurrentShape() {
        return Shape.getShape(shapeLabel.getCurrentChoice());
    }

    private boolean isSolid() {
        return "Solid".equals(solidLabel.getCurrentChoice());
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void updateSettings() {
        int dx = parseInt(dimX.getText());
        int dy = parseInt(dimY.getText());
        int dz = parseInt(dimZ.getText());
        int max = Math.max(ScannerConfiguration.maxScannerDimension.get(), BuilderConfiguration.maxBuilderDimension.get());
        if (dx < 0) {
            dx = 0;
        } else if (dx > max) {
            dx = max;
        }
        dimX.text(Integer.toString(dx));
        if (dz < 0) {
            dz = 0;
        } else if (dz > max) {
            dz = max;
        }
        dimZ.text(Integer.toString(dz));
        if (dy < 0) {
            dy = 0;
        }
        dimY.text(Integer.toString(dy));

        if (isTorus()) {
            dimZ.text(dimX.getText());
        }
        ItemStack stack = getStackToEdit();
        if (!stack.isEmpty()) {
            ShapeCardItem.setShape(stack, getCurrentShape(), isSolid());
            ShapeCardItem.setDimension(stack, dx, dy, dz);
            ShapeCardItem.setOffset(stack, parseInt(offsetX.getText()), parseInt(offsetY.getText()), parseInt(offsetZ.getText()));
            if (blockCard != null) {
                RFToolsBuilderMessages.sendToServer(PacketUpdateCardInInventory.create(blockCard.pos(), blockCard.slot(), stack.copy()));
            } else {
                RFToolsBuilderMessages.sendToServer(PacketUpdateCardInPlayer.create(stack));
            }
        }
    }

    private void updateVoidSettings() {
        ItemStack stack = getStackToEdit();
        if (!stack.isEmpty()) {
            ShapeCardItem.clearVoiding(stack);
            if (stone.isPressed()) {
                ShapeCardItem.addVoiding(stack, "stone");
            }
            if (cobble.isPressed()) {
                ShapeCardItem.addVoiding(stack, "cobble");
            }
            if (dirt.isPressed()) {
                ShapeCardItem.addVoiding(stack, "dirt");
            }
            if (gravel.isPressed()) {
                ShapeCardItem.addVoiding(stack, "gravel");
            }
            if (sand.isPressed()) {
                ShapeCardItem.addVoiding(stack, "sand");
            }
            if (netherrack.isPressed()) {
                ShapeCardItem.addVoiding(stack, "netherrack");
            }
            if (endstone.isPressed()) {
                ShapeCardItem.addVoiding(stack, "endstone");
            }
            ShapeCardItem.setTagMatching(stack, tagMatching.isPressed());
            if (blockCard != null) {
                RFToolsBuilderMessages.sendToServer(PacketUpdateCardInInventory.create(blockCard.pos(), blockCard.slot(), stack.copy()));
            } else {
                RFToolsBuilderMessages.sendToServer(PacketUpdateCardInPlayer.create(stack));
            }
        }
    }

    private final boolean[] buttons = new boolean[10];    // @todo ugly hack to get mouse buttons?

    @Override
    public void mouseMoved(double xx, double yy) {
        // If not initialized yet we do nothing
        if (window == null) {
            return;
        }
        window.mouseDragged(xx, yy, InputConstants.MOUSE_BUTTON_LEFT); // @todo 1.14 is this right? What button?

        int x = GuiTools.getRelativeX(this);
        int y = GuiTools.getRelativeY(this);
        x -= guiLeft;
        y -= guiTop;

        getShapeRenderer().handleShapeDragging(x, y, buttons);
    }


    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y(); int button = event.button();
        // If not initialized yet we do nothing
        if (window == null) {
            return false;
        }
        int index = ShapeRenderer.mouseButtonIndex(button);
        if (index >= 0 && index < buttons.length) {
            buttons[index] = true;
        }
        boolean rc = super.mouseClicked(event, doubleClick);
        window.mouseClicked(x, y, button);
        return rc;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x(), mouseY = event.y(); int button = event.button();
        // If not initialized yet we do nothing
        if (window == null) {
            return false;
        }
        int index = ShapeRenderer.mouseButtonIndex(button);
        if (index >= 0 && index < buttons.length) {
            buttons[index] = false;
        }
        boolean rc = super.mouseReleased(event);
        window.mouseReleased(mouseX, mouseY, button);
        return rc;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key(), scanCode = event.scancode(), modifiers = event.modifiers();
        // If not initialized yet we do nothing
        if (window == null) {
            return false;
        }
        boolean rc = false;
        if (!window.keyTyped(keyCode, scanCode)) {
            rc = super.keyPressed(event);
        }
        return rc;
    }

    @Override
    public Window getWindow() {
        return window;
    }

    @Override
    public void keyTypedFromEvent(int keyCode, int scanCode) {
        if (window != null) {
            if (window.keyTyped(keyCode, scanCode)) {
                super.keyPressed(new KeyEvent(keyCode, scanCode, 0)); // @todo 1.14: modifiers?
            }
        }
    }

    @Override
    public void charTypedFromEvent(char codePoint) {
        if (window != null) {
            if (window.charTyped(codePoint)) {
                super.charTyped(new CharacterEvent(codePoint)); // @todo 1.14: modifiers?
            }
        }
    }

    @Override
    public boolean mouseClickedFromEvent(double x, double y, int button) {
        WindowManager manager = getWindow().getWindowManager();
        manager.mouseClicked(x, y, button);
        return true;
    }

    @Override
    public boolean mouseReleasedFromEvent(double x, double y, int button) {
        WindowManager manager = getWindow().getWindowManager();
        manager.mouseReleased(x, y, button);
        return true;
    }

    @Override
    public boolean mouseScrolledFromEvent(double x, double y, double dx, double dy) {
        WindowManager manager = getWindow().getWindowManager();
        manager.mouseScrolled(x, y, dx, dy);
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double wheelX, double wheelY) {
        // If not initialized yet we do nothing
        if (window == null) {
            return false;
        }
        getShapeRenderer().handleMouseWheel(wheelX, wheelY);
        return super.mouseScrolled(x, y, wheelX, wheelY);
    }

    private static int updateCounter = 20;

    @Override
    protected void renderInternal(GuiGraphicsExtractor graphics, int pMouseX, int pMouseY, float pPartialTick) {
        // If not initialized yet we do nothing
        if (window == null) {
            return;
        }

        dimZ.enabled(!isTorus());

        updateCounter--;
        if (updateCounter <= 0) {
            updateCounter = 10;
            int count = getShapeRenderer().getCount();
            if (count >= ShapeCardItem.MAXIMUM_COUNT) {
                blocksLabel.text("#Blocks: ++" + count);
            } else {
                blocksLabel.text("#Blocks: " + count);
            }
        }

        window.draw(graphics);

        if (isQuarryCard) {
            // @@@ Hacky code!
            int x = (int) (window.getToplevel().getBounds().getX() + voidPanel.getBounds().getX()) + 1;
            int y = (int) (window.getToplevel().getBounds().getY() + voidPanel.getBounds().getY() + stone.getBounds().getY()) + 1;

            renderVoidBlock(graphics, x, y, stone, Blocks.STONE);
            renderVoidBlock(graphics, x, y, cobble, Blocks.COBBLESTONE);
            renderVoidBlock(graphics, x, y, dirt, Blocks.DIRT);
            renderVoidBlock(graphics, x, y, gravel, Blocks.GRAVEL);
            renderVoidBlock(graphics, x, y, sand, Blocks.SAND);
            renderVoidBlock(graphics, x, y, netherrack, Blocks.NETHERRACK);
            renderVoidBlock(graphics, x, y, endstone, Blocks.END_STONE);
        }

        ItemStack stack = getStackToEdit();
        if (!stack.isEmpty()) {
            getShapeRenderer().renderShape(graphics, this, stack, guiLeft, guiTop, true, true, false, false);
        }

        List<String> tooltips = window.getTooltips();
        if (tooltips != null) {
            int guiLeft = (this.width - this.xSize) / 2;
            int guiTop = (this.height - this.ySize) / 2;
            int x = GuiTools.getRelativeX(this);
            int y = GuiTools.getRelativeY(this);
            // @todo check on 1.16
            List<FormattedText> properties = tooltips.stream().map(ComponentFactory::literal).collect(Collectors.toList());
            List<FormattedCharSequence> processors = Language.getInstance().getVisualOrder(properties);
            graphics.setTooltipForNextFrame(Minecraft.getInstance().font, processors, x - guiLeft, y - guiTop);
        }
    }

    private void renderVoidBlock(GuiGraphicsExtractor graphics, int x, int y, ToggleButton button, Block block) {
        x += (int) button.getBounds().getX();
        RenderHelper.renderObject(graphics, x, y, new ItemStack(block), button.isPressed());
        if (button.isPressed()) {
            RenderHelper.drawFlatBox(graphics, x, y, x+17, y+17, 0x55ff0000, 0x55ff0000);
        }
    }

    public static void requestOpenFromBlock(BlockPos pos, int slot, ItemStack stack, boolean compositionOutput) {
        // The menu has the synchronized stack. Keep a working copy when the menu closes.
        pendingBlockCard = new BlockCard(pos, slot, stack.copy(), compositionOutput);
        RFToolsBuilderMessages.sendToServer(PacketCloseContainerAndOpenCardGui.create(pos));
    }

    public static void open(boolean fromTE) {
        BlockCard card = fromTE ? pendingBlockCard : null;
        if (fromTE && card == null) {
            return;
        }
        pendingBlockCard = null;
        Minecraft.getInstance().setScreen(new GuiShapeCard(card));
    }
}
