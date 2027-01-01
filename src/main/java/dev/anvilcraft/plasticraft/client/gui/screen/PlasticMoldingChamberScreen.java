package dev.anvilcraft.plasticraft.client.gui.screen;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberStructure;
import dev.anvilcraft.plasticraft.block.PlasticMoldingMachineState;
import dev.anvilcraft.plasticraft.block.entity.Plastic3DPrintingComponentBlockEntity;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.client.gui.MoldingOutliner;
import dev.anvilcraft.plasticraft.client.gui.MoldingWorkspaceLayout;
import dev.anvilcraft.plasticraft.client.gui.PlasticraftGuiSounds;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingAxis;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingCamera;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingEditorController;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGizmoBasis;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGizmoGeometry;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGuiTransform;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingHitTester;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingNumericProperty;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingSelection;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingTool;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingToolButtonState;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingViewPreset;
import dev.anvilcraft.plasticraft.client.molding.editor.ViewportRay;
import dev.anvilcraft.plasticraft.client.molding.editor.ViewportTransform;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorSceneMesh;
import dev.anvilcraft.plasticraft.client.molding.scene.MoldingSceneBuilder;
import dev.anvilcraft.plasticraft.client.molding.scene.MoldingScenePreview;
import dev.anvilcraft.plasticraft.client.molding.scene.PrintingViewportScene;
import dev.anvilcraft.plasticraft.client.molding.scene.ViewportFrame;
import dev.anvilcraft.plasticraft.client.renderer.AntialiasedGuiLineRenderer;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingOrientationCubeRenderer;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingViewportBackend;
import dev.anvilcraft.plasticraft.client.renderer.molding.MoldingViewportBackend1211;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.item.MoldedPlasticDemoItemStacks;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDisk;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintDiskAction;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintLibraryAction;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintSummary;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintCycle;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingMachineAction;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPowerBridge;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrinterMotion;
import dev.anvilcraft.plasticraft.molding.machine.MoldingResourceFilter;
import dev.anvilcraft.plasticraft.molding.machine.MoldingWaitReason;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductPreview;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductType;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.molding.type.MoldingTypeValidation;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintDiskPacket;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintLibraryPacket;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintListRequestPacket;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintRenamePacket;
import dev.anvilcraft.plasticraft.network.MoldingEditPacket;
import dev.anvilcraft.plasticraft.network.MoldingHeartbeatPacket;
import dev.anvilcraft.plasticraft.network.MoldingMachinePacket;
import dev.anvilcraft.plasticraft.network.MoldingTakeoverPacket;
import dev.dubhe.anvilcraft.client.support.RenderSupport;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.GlStateBackup;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2d;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.awt.Rectangle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** 349x226 成型舱界面的客户端宿主与离屏建模器入口。 */
public class PlasticMoldingChamberScreen extends AbstractContainerScreen<PlasticMoldingChamberMenu> {
    public static final int LOGICAL_WIDTH = 349;
    public static final int LOGICAL_HEIGHT = 226;
    public static final int VIEWPORT_X = 32;
    public static final int VIEWPORT_Y = 18;
    public static final int VIEWPORT_WIDTH = 230;
    public static final int VIEWPORT_HEIGHT = 115;
    private static final int TEXTURE_WIDTH = 512;
    private static final int TEXTURE_HEIGHT = 256;
    private static final int OVERLAY_WIDTH = 73;
    private static final int OVERLAY_HEIGHT = 131;
    private static final int OVERLAY_Y = 72;
    private static final int LAYOUT_PADDING = 4;
    private static final int FULL_LAYOUT_WIDTH = LOGICAL_WIDTH + (OVERLAY_WIDTH - 1) * 2;
    private static final Supplier<ItemStack> TRAY_ICON = Suppliers.memoize(() ->
        MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.TRAY_ID).orElseThrow()
    );
    private static final Supplier<ItemStack> SEAT_ICON = Suppliers.memoize(() ->
        MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.SEAT_ID).orElseThrow()
    );
    private static final Supplier<ItemStack> BOTTLE_CAP_ICON = Suppliers.memoize(() ->
        MoldedPlasticDemoItemStacks.product(PlasticMaterial.UNIVERSAL, MoldingProductTypes.BOTTLE_CAP_ID, DyeColor.RED).orElseThrow()
    );
    private static final int HEARTBEAT_INTERVAL = 40;
    private static final int TITLE_MESSAGE_TICKS = 100;
    private static final int TITLE_BAR_HEIGHT = 13;
    private static final int CONTEXT_WIDTH = 92;
    private static final int CONTEXT_ROW_HEIGHT = 11;
    private static final int ELEMENT_VISIBLE_ROWS = 2;
    private static final int ELEMENT_SCROLLBAR_X = 335;
    private static final int ELEMENT_SCROLLBAR_Y = 81;
    private static final int ELEMENT_SCROLLBAR_WIDTH = 6;
    private static final int ELEMENT_SCROLLBAR_HEIGHT = 49;
    private static final int ELEMENT_SCROLL_TRACK_X = 336;
    private static final int ELEMENT_SCROLL_TRACK_Y = 82;
    private static final int ELEMENT_SCROLL_TRACK_HEIGHT = 46;
    private static final int ELEMENT_SCROLL_HANDLE_WIDTH = 4;
    private static final int ELEMENT_SCROLL_HANDLE_HEIGHT = 12;
    private static final int ELEMENT_SCROLL_HANDLE_TEXTURE_WIDTH = 8;
    private static final int BLUEPRINT_VISIBLE_ROWS = 6;
    private static final int BLUEPRINT_SCROLLBAR_X = 413;
    private static final int BLUEPRINT_SCROLLBAR_Y = 89;
    private static final int BLUEPRINT_SCROLLBAR_WIDTH = 4;
    private static final int BLUEPRINT_SCROLL_TRACK_Y = 90;
    private static final int BLUEPRINT_SCROLL_TRACK_HEIGHT = 89;
    private static final int BLUEPRINT_SCROLL_HANDLE_WIDTH = 4;
    private static final int BLUEPRINT_SCROLL_HANDLE_HEIGHT = 12;
    private static final int BLUEPRINT_SCROLL_HANDLE_TEXTURE_WIDTH = 8;
    private static final GuiRect OPERATE_RECT = new GuiRect(6, 142, 75, 18);
    private static final int CLAY_STRIP = 5;
    private static final GuiRect FLUID_FRAME = new GuiRect(5, 163, 32, 35);
    private static final GuiRect FLUID_CONTENTS = new GuiRect(8, 166, 26, 29);
    private static final GuiRect[] RESOURCE_FRAMES = {
        new GuiRect(40, 178, 20, 20), new GuiRect(62, 178, 20, 20)
    };
    private static final int CLAY_LIMIT_INDEX = RESOURCE_FRAMES.length;
    private static final ResourceLocation CLAY_TEXTURE = ResourceLocation.withDefaultNamespace("block/clay");
    private static final GuiRect ENERGY_BAR_RECT = new GuiRect(8, 1, 18, 11);
    private static final int[] EMPTY_FE_STRIPE = {0xFF3D0000, 0xFF480000, 0xFF520000, 0xFF490000, 0xFF400000};
    private static final int[] FILLED_FE_STRIPE = {0xFF7D0000, 0xFF930000, 0xFFA90000, 0xFF960000, 0xFF830000};
    private static final int[] EMPTY_CREATIVE_STRIPE = {0xFF310044, 0xFF410059, 0xFF50006D, 0xFF450061, 0xFF3A0054};
    private static final int[] FILLED_CREATIVE_STRIPE = {0xFF7800A5, 0xFF9716D2, 0xFFB52CFF, 0xFF9E21DF, 0xFF8615BE};
    private static final GuiRect CATEGORY_LIST_RECT = new GuiRect(-68, 90, 52, 105);
    private static final int CATEGORY_ENTRY_HEIGHT = 15;
    private static final int CATEGORY_VISIBLE_ROWS = 7;
    private static final int CATEGORY_SCROLLBAR_X = -13;
    private static final int CATEGORY_SCROLLBAR_Y = 89;
    private static final int CATEGORY_SCROLLBAR_WIDTH = 6;
    private static final int CATEGORY_SCROLLBAR_HEIGHT = 110;
    private static final int CATEGORY_SCROLL_TRACK_X = -12;
    private static final int CATEGORY_SCROLL_TRACK_Y = 90;
    private static final int CATEGORY_SCROLL_TRACK_HEIGHT = 108;
    private static final int CATEGORY_SCROLL_HANDLE_WIDTH = 4;
    private static final int CATEGORY_SCROLL_HANDLE_HEIGHT = 12;
    private static final double CAMERA_DRAG_THRESHOLD_SQUARED = 4.0D;
    private static final int VIEWPORT_SUPERSAMPLING = 2;
    private static final int DIRECTION_COMPASS_Y = 18;
    private static final double DIRECTION_COMPASS_LINE_RADIUS = 6.5D;
    private static final double DIRECTION_COMPASS_LABEL_RADIUS = 12.5D;
    private static final double DIRECTION_COMPASS_LINE_WIDTH = 0.35D;
    private static final double DIRECTION_COMPASS_FEATHER = 0.25D;
    private static final MoldingTool[] TOOL_BUTTONS = {
        MoldingTool.MOVE,
        MoldingTool.SCALE,
        MoldingTool.ROTATE,
        MoldingTool.PIVOT,
        MoldingTool.MIRROR
    };
    private static final ReleaseControl[] EDITOR_RELEASE_CONTROLS = {
        ReleaseControl.UNDO,
        ReleaseControl.COPY,
        ReleaseControl.CUT,
        ReleaseControl.PASTE
    };
    private static final ChamberControl[] MAIN_CHAMBER_CONTROLS = {
        ChamberControl.OPERATE,
        ChamberControl.CATEGORY,
        ChamberControl.MODEL,
        ChamberControl.DISK_LOAD,
        ChamberControl.DISK_STORE
    };
    private static final String[] TOOL_NAMES = {"move", "scale", "rotate", "pivot", "mirror"};
    private static final ResourceLocation BACKGROUND = texture("textures/gui/background/plastic_molding_chamber.png");
    private static final ResourceLocation LEFT_OVERLAY = texture("textures/gui/background/plastic_molding_chamber_left.png");
    private static final ResourceLocation RIGHT_OVERLAY = texture("textures/gui/background/plastic_molding_chamber_right.png");
    private static final ResourceLocation BUTTON_32_23_2 = widget("button_32x23_2.png");
    private static final ResourceLocation CUBE_BUTTON = widget("cube.png");
    private static final ResourceLocation NEW_CUBE_BUTTON = widget("new_cube.png");
    private static final ResourceLocation MODEL_ENTRY_BUTTON = widget("model_entry.png");
    private static final ResourceLocation ELEMENT_SCROLL_HANDLE = widget("slider.png");
    private static final ResourceLocation UNDO_BUTTON = widget("undo.png");
    private static final ResourceLocation COPY_BUTTON = widget("copy.png");
    private static final ResourceLocation CUT_BUTTON = widget("cut.png");
    private static final ResourceLocation PASTE_BUTTON = widget("paste.png");
    private static final ResourceLocation BLUEPRINT_SCROLL_HANDLE = widget("slider.png");
    private static final ResourceLocation LOAD_BUTTON = widget("load.png");
    private static final ResourceLocation SAVE_BUTTON = widget("save.png");
    private static final ResourceLocation CATEGORY_BUTTON = widget("category.png");
    private static final ResourceLocation MODEL_BUTTON = widget("model.png");
    private static final ResourceLocation CATEGORY_ENTRY_BUTTON = widget("category_entry.png");
    private static final ResourceLocation PIN_TO_TOP_BUTTON = widget("pin_to_top.png");
    private static final ResourceLocation COPY_SMALL_BUTTON = widget("copy_small.png");
    private static final ResourceLocation FILE_BUTTON = widget("file.png");
    private static final ResourceLocation DELETE_BUTTON = widget("delete.png");
    private static final ResourceLocation MOVE_TOOL = widget("move.png");
    private static final ResourceLocation SCALE_TOOL = widget("resize.png");
    private static final ResourceLocation ROTATE_TOOL = widget("rotate.png");
    private static final ResourceLocation PIVOT_TOOL = widget("pivot_tool.png");
    private static final ResourceLocation MIRROR_TOOL = widget("flip.png");
    private static final ResourceLocation BRUSH_TOOL = widget("brush.png");
    private static final ResourceLocation BUCKET_TOOL = widget("bucket_gradient.png");
    private static final ResourceLocation ERASER_TOOL = widget("eraser.png");
    private static final ResourceLocation PICKER_TOOL = widget("color_picker.png");
    private static final ResourceLocation SELECTION_TOOL = widget("selection.png");
    private static final ResourceLocation ERASER_RADIUS = widget("eraser_radius.png");
    private static final ResourceLocation ERASER_SLIDER = widget("eraser_radius_slider.png");
    private static final ResourceLocation STORAGE_DIGITS = ResourceLocation.fromNamespaceAndPath("anvilcraft", "small");

    private MoldingViewportBackend viewportBackend = new MoldingViewportBackend1211();
    private final MoldingCamera camera = new MoldingCamera();
    private final MoldingEditorController editor;
    private final ImprintCanvas canvas;
    private final MoldingModeRoller modeRoller;
    private final MoldingOperateButton operateButton = new MoldingOperateButton();
    private final MoldingResourceEffects[] resourceEffects = {new MoldingResourceEffects(), new MoldingResourceEffects()};
    private final int[] seenResourceEffectPulse = {-1, -1};
    private final ImprintColorPanel colorPanel;
    private final ImprintToolButtons imprintTools;
    private final ImprintViewport imprintViewport = new ImprintViewport();
    private boolean imprintPanning;
    private boolean imprintPanMoved;
    private double imprintPanX;
    private double imprintPanY;
    private boolean eraserSliderDragging;
    private @Nullable PreviewAction pressedPreviewAction;
    private boolean seenImprinting;
    private boolean closeAfterSync;
    private final MoldingToolButtonState toolButtons = new MoldingToolButtonState(MoldingTool.MOVE);
    private final int[] requestedResourceLimit = new int[CLAY_LIMIT_INDEX + 1];
    private final int[] sentResourceLimit = new int[CLAY_LIMIT_INDEX + 1];
    private final long[] resourceLimitRevision = new long[CLAY_LIMIT_INDEX + 1];
    private int handledResourceButton = -1;
    private int filterMenuSlot;
    private long nextScrollSound;
    private @Nullable MoldingResourceFilterMenu resourceFilterMenu;
    private final List<NumericField> numericFields = new ArrayList<>();
    private EditableMoldingModel seenMenuModel;
    private long seenMenuRevision;
    private boolean seenWritable;
    private String seenWriterName;
    private boolean leftOverlayOpen;
    private boolean rightOverlayOpen;
    private boolean rightOverlayOpenedLast;
    private boolean expandedEditor;
    private MoldingWorkspaceLayout workspaceLayout = MoldingWorkspaceLayout.fit(400, 240);
    private final Set<UUID> collapsedGroups = new HashSet<>();
    private int outlinerScroll;
    private boolean outlinerScrollbarDragging;
    private double outlinerScrollbarGrab;
    @Nullable
    private EditBox outlinerSearch;
    private int contextMenuSelection;
    private int contextPointerX;
    private int contextPointerY;
    private boolean boxSelecting;
    private double boxStartX;
    private double boxStartY;
    private double boxEndX;
    private double boxEndY;
    private boolean boxAdditive;
    private String editorFeedback = "";
    private int editorFeedbackTicks;
    @Nullable
    private NumericField invalidNumeric;
    @Nullable
    private WorkspaceAction pressedWorkspaceAction;
    private boolean showGrid = true;
    private boolean showAxes = true;
    private MoldingGuiTransform layoutTransform = new MoldingGuiTransform(1.0D, 0.0D, 0.0D);
    private int screenMouseX;
    private int screenMouseY;
    private Rect2i panelBounds = new Rect2i(0, 0, LOGICAL_WIDTH, LOGICAL_HEIGHT);
    private List<Rect2i> sidePanelBounds = List.of();
    private int heartbeatCountdown = HEARTBEAT_INTERVAL;
    private int elementScrollRow;
    @Nullable
    private UUID elementSelectionAnchor;
    private int typeScrollRow;
    private int blueprintScrollRow;
    private long seenBlueprintListGeneration = -1L;
    private @Nullable MoldingBlueprintSummary blueprintSelection;
    private final MoldingScenePreview preview = new MoldingScenePreview();
    private @Nullable EditorSceneMesh cachedSource;
    private @Nullable EditableMoldingModel outlinerModel;
    private List<MoldingOutliner.Row> cachedRows = List.of();
    private Set<UUID> cachedCollapsed = Set.of();
    private String cachedSearch = "";
    private long dynamicSceneRevision;
    @Nullable
    private EditorSceneMesh cachedScene;
    @Nullable
    private BakedMoldingModel cachedBaked;
    @Nullable
    private EditableMoldingModel cachedSceneModel;
    @Nullable
    private EditableMoldingModel cachedTypeValidationModel;
    private Optional<MoldingTypeValidation> cachedTypeValidation = Optional.empty();
    @Nullable
    private EditableMoldingModel cachedWorkspaceBoundsModel;
    private boolean cachedExpandedPrinting;
    private MoldingFormingMode cachedWorkspaceFormingMode = MoldingFormingMode.CASTING;
    private boolean cachedModelFitsWorkspace = true;
    @Nullable
    private EditableMoldingModel cachedDowngradeModel;
    private MeltLayers gaugeLayers = MeltLayers.EMPTY;
    private MeltLayers gaugeLimits = MeltLayers.EMPTY;
    private boolean gaugeClay;
    private List<MeltBand> gaugeBands = List.of();
    private int cachedDowngradeMelt = -1;
    private boolean cachedDowngrade;
    private MoldingSelection cachedSelection = MoldingSelection.EMPTY;
    private MoldingTool cachedTool = MoldingTool.MOVE;
    private boolean cachedInvalid;
    private boolean cachedShowGrid = true;
    private boolean cachedShowAxes = true;
    private boolean cachedPrintingWorkspace;
    private double cachedGizmoWorldUnitsPerPixel = Double.NaN;
    private final Vector3d cachedGizmoCameraDirection = new Vector3d();
    @Nullable
    private UUID cachedHoveredElement;
    @Nullable
    private MoldingAxis cachedHoveredGizmoAxis;
    @Nullable
    private List<Component> hoveredControlTooltip;
    @Nullable
    private EditBox leftSearch;
    @Nullable
    private EditBox rightSearch;
    @Nullable
    private EditBox renameField;
    @Nullable
    private EditBox blueprintRenameField;
    private String renamingBlueprintFileId = "";
    private long renamingBlueprintToken;
    private boolean contextMenuOpen;
    private int contextMenuX;
    private int contextMenuY;
    private int cameraDragButton = -1;
    private boolean cameraDragged;
    private boolean elementScrollbarDragging;
    private boolean typeScrollbarDragging;
    private boolean blueprintScrollbarDragging;
    @Nullable
    private ReleaseControl pressedReleaseControl;
    private int releaseControlButton;
    @Nullable
    private ChamberControl pressedChamberControl;
    @Nullable
    private MoldingBlueprintSummary pressedBlueprint;
    private @Nullable Path pressedTextureFile;
    private @Nullable LockConfirmation lockConfirmation;
    @Nullable
    private DiskConfirmation diskConfirmation;
    private ItemStack cachedDisk = ItemStack.EMPTY;
    private Optional<MoldingBlueprint> cachedDiskModel = Optional.empty();
    private double elementScrollbarGrabOffset;
    private double typeScrollbarGrabOffset;
    private double blueprintScrollbarGrabOffset;
    private double cameraDragStartX;
    private double cameraDragStartY;
    private double lastDragX;
    private double lastDragY;
    @Nullable
    private MoldingAxis modelDragAxis;
    private double modelDragStartX;
    private double modelDragStartY;
    @Nullable
    private ViewportTransform modelDragTransform;
    @Nullable
    private Vector3d modelDragOrigin;
    @Nullable
    private Vector3d modelDragAxisDirection;
    private double modelDragDirection = 1.0D;
    private double modelDragWorldUnitsPerLocalUnit = 1.0D;
    private double modelDragLastAngle;
    private double modelDragAngle;
    private long seenTitleMessageGeneration;
    private final ImprintTextureBrowser textures;
    private int handledImprintButton = -1;
    private int titleMessageTicks;
    private boolean removed;

    public PlasticMoldingChamberScreen(
        PlasticMoldingChamberMenu menu,
        Inventory inventory,
        Component title
    ) {
        super(menu, inventory, title);
        this.imageWidth = LOGICAL_WIDTH;
        this.imageHeight = LOGICAL_HEIGHT;
        this.textures = new ImprintTextureBrowser(menu::showTitleMessage, this::prepareTextureCrop);
        this.canvas = new ImprintCanvas(menu);
        this.colorPanel = new ImprintColorPanel(this.canvas, menu,
            () -> sendMachineAction(MoldingMachineAction.ADD_PIGMENT, 0), this::setFocused);
        this.imprintTools = new ImprintToolButtons(this.canvas);
        this.seenImprinting = imprinting();
        this.seenMenuModel = menu.model();
        this.seenMenuRevision = menu.revision();
        this.seenWritable = menu.modelEditable();
        this.seenWriterName = menu.writerName();
        this.seenTitleMessageGeneration = menu.titleMessageGeneration();
        this.editor = new MoldingEditorController(
            menu.model(),
            menu.revision(),
            menu.modelEditable(),
            this::sendCommand
        );
        this.modeRoller = new MoldingModeRoller(menu, () -> !this.editor.pending() && this.canvas.readyForMachineAction(),
            mode -> sendMachinePacket(menu, MoldingMachineAction.SET_MODE, mode));
    }

    @Override
    public void added() {
        super.added();
        // 配方页返回时复用同一个界面，之前的 GPU 资源已经释放。
        if (this.removed) {
            this.viewportBackend = new MoldingViewportBackend1211();
            this.removed = false;
        }
    }

    @Override
    protected void init() {
        final String typeQuery = this.leftSearch == null ? "" : this.leftSearch.getValue();
        final String blueprintQuery = this.rightSearch == null ? "" : this.rightSearch.getValue();
        final String outlineQuery = this.outlinerSearch == null ? "" : this.outlinerSearch.getValue();
        final int previousTypeScroll = this.typeScrollRow;
        final int previousBlueprintScroll = this.blueprintScrollRow;
        final int previousOutlinerScroll = this.outlinerScroll;
        NumericField previousNumeric = focusedNumeric();
        final int previousNumericIndex = this.numericFields.indexOf(previousNumeric);
        final String numericDraft = previousNumeric == null ? "" : previousNumeric.box.getValue();
        cancelEditorGesture();
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;
        this.titleLabelY = 2;
        this.inventoryLabelY = -1000;
        createNumericFields();
        this.leftSearch = createOverlaySearchBox("screen.anvilcraftplasticraft.molding.search_type");
        this.leftSearch.setResponder(ignored -> this.typeScrollRow = 0);
        this.rightSearch = createOverlaySearchBox(imprinting()
            ? ImprintTextureBrowser.PREFIX + "search" : "screen.anvilcraftplasticraft.molding.search_json");
        this.rightSearch.setResponder(ignored -> {
            this.blueprintScrollRow = 0;
            if (!imprinting() && selectedBlueprint().isEmpty()) {
                this.blueprintSelection = null;
                this.diskConfirmation = null;
            }
        });
        this.leftSearch.setValue(typeQuery);
        this.rightSearch.setValue(blueprintQuery);
        this.outlinerSearch = createSearchBox(Component.translatable("screen.anvilcraftplasticraft.molding.workspace.search"));
        this.outlinerSearch.setResponder(ignored -> this.outlinerScroll = 0);
        this.outlinerSearch.setValue(outlineQuery);
        this.typeScrollRow = previousTypeScroll;
        this.blueprintScrollRow = previousBlueprintScroll;
        this.outlinerScroll = previousOutlinerScroll;
        this.renameField = new EditBox(
            this.font,
            CONTEXT_WIDTH,
            13,
            Component.translatable("screen.anvilcraftplasticraft.molding.rename")
        );
        this.renameField.setMaxLength(MoldingElement.MAX_NAME_LENGTH);
        this.renameField.setVisible(false);
        this.blueprintRenameField = new VerticallyOffsetEditBox(
            this.font,
            48,
            11,
            Component.translatable("screen.anvilcraftplasticraft.molding.rename")
        );
        this.blueprintRenameField.setMaxLength(MoldingElement.MAX_NAME_LENGTH);
        this.blueprintRenameField.setBordered(false);
        this.blueprintRenameField.setVisible(false);
        this.addRenderableWidget(this.leftSearch);
        this.addRenderableWidget(this.rightSearch);
        this.addRenderableWidget(this.renameField);
        this.addRenderableWidget(this.blueprintRenameField);
        this.addRenderableWidget(this.outlinerSearch);
        updateLayout();
        refreshNumericFields();
        if (previousNumericIndex >= 0 && this.editor.writable()) {
            NumericField restored = this.numericFields.get(previousNumericIndex);
            focusNumeric(restored);
            restored.box.setValue(numericDraft);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.screenMouseX = mouseX;
        this.screenMouseY = mouseY;
        this.requestedSelectionCursor = 0;
        this.renderTransparentBackground(graphics);
        synchronizeTitleMessage();
        final double logicalMouseX = this.resourceFilterMenu == null ? toLogicalX(mouseX) : -1000;
        final double logicalMouseY = this.resourceFilterMenu == null ? toLogicalY(mouseY) : -1000;
        this.hoveredControlTooltip = null;
        graphics.pose().pushPose();
        graphics.pose().translate(
            (float) this.layoutTransform.originX(),
            (float) this.layoutTransform.originY(),
            0.0F
        );
        graphics.pose().scale((float) this.layoutTransform.scale(), (float) this.layoutTransform.scale(), 1.0F);
        try {
            if (this.expandedEditor) {
                this.hoveredSlot = null;
                renderWorkspace(graphics, (int) logicalMouseX, (int) logicalMouseY, partialTick);
                for (NumericField field : this.numericFields) {
                    field.box.render(graphics, (int) logicalMouseX, (int) logicalMouseY, partialTick);
                }
                this.outlinerSearch.render(graphics, (int) logicalMouseX, (int) logicalMouseY, partialTick);
                if (this.renameField.isVisible()) this.renameField.render(graphics, (int) logicalMouseX, (int) logicalMouseY, partialTick);
            } else {
                super.render(graphics, (int) logicalMouseX, (int) logicalMouseY, partialTick);
            }
            if (!imprinting()) {
                renderViewportControls(graphics, (int) logicalMouseX, (int) logicalMouseY);
                renderSelectionBox(graphics);
                updateNumericFieldTooltip(logicalMouseX, logicalMouseY);
            }
            if (this.contextMenuOpen) {
                renderContextMenu(graphics, (int) logicalMouseX, (int) logicalMouseY);
                this.hoveredControlTooltip = null;
            }
            if (this.renameField.isVisible()) this.renameField.render(graphics, (int) logicalMouseX, (int) logicalMouseY, partialTick);
            if (imprinting() && !imprintReadOnly()) {
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 400);
                this.textures.renderPicker(graphics, this.leftPos, this.topPos, (int) logicalMouseX, (int) logicalMouseY);
                graphics.pose().popPose();
                if (this.textures.pickerOpen()) {
                    this.hoveredSlot = null;
                    this.hoveredControlTooltip = null;
                }
            }
            if (this.resourceFilterMenu != null) {
                this.hoveredSlot = null;
                this.hoveredControlTooltip = null;
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 400);
                this.resourceFilterMenu.render(graphics, this.font, this.leftPos, this.topPos,
                    toLogicalX(mouseX), toLogicalY(mouseY), this.menu.resourceFilter(this.filterMenuSlot));
                graphics.pose().popPose();
            }
        } finally {
            graphics.pose().popPose();
        }
        if (this.expandedEditor) {
            NeoForge.EVENT_BUS.post(new ContainerScreenEvent.Render.Foreground(this, graphics, mouseX, mouseY));
        }
        setSelectionCursor(this.requestedSelectionCursor);
        if (this.resourceFilterMenu != null || imprinting() && this.textures.pickerOpen()) {
            return;
        }
        if (!this.expandedEditor) super.renderTooltip(graphics, mouseX, mouseY);
        boolean emptyResourceSlotHovered = this.hoveredSlot instanceof PlasticMoldingChamberMenu.ResourceSlot
            && !this.hoveredSlot.hasItem();
        if (this.hoveredControlTooltip != null && (this.hoveredSlot == null || emptyResourceSlotHovered)) {
            graphics.renderTooltip(
                this.font,
                wrapTooltip(this.hoveredControlTooltip, graphics.guiWidth(), mouseX),
                mouseX,
                mouseY
            );
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBg(graphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(
            BACKGROUND,
            this.leftPos,
            this.topPos,
            0,
            0,
            LOGICAL_WIDTH,
            LOGICAL_HEIGHT,
            TEXTURE_WIDTH,
            TEXTURE_HEIGHT
        );
        if (this.leftOverlayOpen) {
            graphics.blit(
                LEFT_OVERLAY,
                this.leftPos - 72,
                this.topPos + OVERLAY_Y,
                0,
                0,
                OVERLAY_WIDTH,
                OVERLAY_HEIGHT,
                OVERLAY_WIDTH,
                OVERLAY_HEIGHT
            );
        }
        if (this.rightOverlayOpen && !imprintReadOnly()) {
            graphics.blit(
                RIGHT_OVERLAY,
                this.leftPos + 348,
                this.topPos + OVERLAY_Y,
                0,
                0,
                OVERLAY_WIDTH,
                OVERLAY_HEIGHT,
                OVERLAY_WIDTH,
                OVERLAY_HEIGHT
            );
        }
        if (imprinting()) {
            renderImprintWorkspace(graphics, mouseX, mouseY, partialTick);
            if (!imprintReadOnly()) {
                Slot disk = this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
                this.textures.renderPreview(graphics, this.leftPos + disk.x, this.topPos + disk.y, 16, 16);
            }
        } else {
            renderViewport(graphics, mouseX, mouseY, partialTick);
            renderToolButtons(graphics, mouseX, mouseY);
            renderElementList(graphics, mouseX, mouseY);
        }
        renderMainControls(graphics, mouseX, mouseY, partialTick);
        renderOverlays(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        Slot disk = this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        if (imprintReadOnly() && !disk.isActive()) {
            renderSlot(graphics, disk);
        }
        boolean showingMessage = this.titleMessageTicks > 0 && !this.menu.titleMessage().getString().isEmpty();
        Optional<MoldingTypeValidation> typeValidation = currentTypeValidation();
        boolean invalidType = typeValidation.filter(validation -> !validation.valid()).isPresent()
            && !typeOverrideActive();
        boolean oversized = !modelFitsCurrentWorkspace() && !creativeOverrideActive();
        Component label = showingMessage
            ? this.menu.titleMessage().copy().withStyle(ChatFormatting.BOLD)
            : oversized
                ? Component.translatable("screen.anvilcraftplasticraft.molding.model_too_large")
                    .withStyle(ChatFormatting.BOLD)
                : invalidType
                ? Component.translatable("screen.anvilcraftplasticraft.molding.type_invalid")
                    .withStyle(ChatFormatting.BOLD)
                : this.title;
        drawTitleLabel(graphics, label, showingMessage || invalidType || oversized ? 0xFFE34B4B : 0xFF404040);
        if (ENERGY_BAR_RECT.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.energy",
                this.menu.energyStored(), MoldingPowerBridge.capacity()));
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.rated_power", MoldingPowerBridge.RATED_POWER_KW));
            appendResourceWaitReason(lines);
            this.hoveredControlTooltip = List.copyOf(lines);
        } else if (new GuiRect(0, 0, LOGICAL_WIDTH, TITLE_BAR_HEIGHT).contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.hoveredControlTooltip = showingMessage
                ? List.of(label)
                : titleStatusTooltip(typeValidation);
        }
    }

    @Override
    public void renderSlot(GuiGraphics graphics, Slot slot) {
        if (this.expandedEditor || slot == this.menu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT)) {
            return;
        }
        boolean disk = slot == this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        if (disk && imprinting() && !imprintReadOnly() && this.textures.hasPreview()) {
            return;
        }
        super.renderSlot(graphics, slot);
        if (disk && imprintReadOnly()) {
            graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x88404040);
        }
        if (slot instanceof PlasticMoldingChamberMenu.ResourceSlot) {
            int index = slot.index - PlasticMoldingChamberBlockEntity.RESOURCE_SLOT;
            ItemStack icon = this.menu.resourceFilter(index).displayStack();
            if (!slot.hasItem() && !icon.isEmpty()) {
                RenderSupport.renderItemWithTransparency(icon, graphics.pose(), slot.x, slot.y, 0.52F);
            }
            renderSlotLimit(graphics, slot, displayedResourceLimit(index));
        }
    }

    @Override
    protected boolean isHovering(int left, int top, int width, int height, double mouseX, double mouseY) {
        if (imprinting() && (this.textures.hasPreview() || imprintReadOnly())) {
            Slot disk = this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
            if (left == disk.x && top == disk.y && width == 16 && height == 16) {
                return false;
            }
        }
        return super.isHovering(left, top, width, height, mouseX, mouseY);
    }

    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int button, ClickType input) {
        int clickedSlot = slot == null ? slotId : slot.index;
        if (!imprintReadOnly() || clickedSlot != PlasticMoldingChamberBlockEntity.DISK_SLOT) {
            super.slotClicked(slot, slotId, button, input);
        }
    }

    private void drawTitleLabel(GuiGraphics graphics, Component label, int color) {
        int textWidth = Math.max(1, this.font.width(label));
        float scale = Math.min(1.0F, (LOGICAL_WIDTH - 60f) / textWidth);
        float x = (LOGICAL_WIDTH - textWidth * scale) * 0.5F;
        float y = (TITLE_BAR_HEIGHT - this.font.lineHeight * scale) * 0.5F;
        drawScaledTitleLabel(graphics, label, color, scale, x, y);
    }

    private void drawScaledTitleLabel(
        GuiGraphics graphics,
        Component label,
        int color,
        float scale,
        float x,
        float y
    ) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(this.font, label, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private void renderSlotLimit(GuiGraphics graphics, Slot slot, int limit) {
        if (limit == PlasticMoldingChamberBlockEntity.DEFAULT_RESOURCE_LIMIT) {
            return;
        }
        String text = Integer.toString(limit);
        float scale = 0.6F;
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 300.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        int width = this.font.width(text);
        int x = (int) ((slot.x + 16.25F - width * scale) / scale);
        int y = (int) ((slot.y + 14.0F - this.font.lineHeight * 2.0F * scale + 1.0F) / scale);
        graphics.drawString(this.font, text, x, y, 0xFFFFA0A0, true);
        graphics.pose().popPose();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        observeResourcePulse();
        if (this.resourceFilterMenu != null && !this.resourceFilterMenu.available(this.menu)) {
            this.resourceFilterMenu = null;
        }
        if (this.lockConfirmation != null && (!this.menu.modelEditable() || !this.lockConfirmation.equals(currentLockTerms()))) {
            cancelLockConfirmation();
        }
        if (!this.minecraft.isWindowActive()) {
            this.modeRoller.cancelDrag();
            cancelLockConfirmation();
        }
        if (this.seenImprinting != imprinting()) {
            this.seenImprinting = imprinting();
            this.textures.clear();
            this.rightOverlayOpen = false;
            this.rightSearch.setValue("");
            this.rightSearch.setHint(Component.translatable(imprinting()
                ? ImprintTextureBrowser.PREFIX + "search" : "screen.anvilcraftplasticraft.molding.search_json")
                    .withStyle(ChatFormatting.WHITE));
            this.canvas.reset();
            this.imprintTools.cancel();
            this.imprintViewport.reset();
            this.imprintPanning = false;
            this.eraserSliderDragging = false;
            this.pressedPreviewAction = null;
            this.handledImprintButton = -1;
            this.expandedEditor = false;
            this.contextMenuOpen = false;
            this.resourceFilterMenu = null;
            this.titleMessageTicks = 0;
            this.seenTitleMessageGeneration = this.menu.titleMessageGeneration();
            closeRename();
            cancelEditorGesture();
            updateLayout();
            refreshNumericFields();
        }
        if (imprinting()) {
            this.canvas.synchronize();
            if (imprintReadOnly()) {
                cancelImprintEditing();
                if (!this.minecraft.isWindowActive()) {
                    this.imprintPanning = false;
                }
            } else if (!this.minecraft.isWindowActive()) {
                this.imprintTools.cancel();
                this.eraserSliderDragging = false;
                finishCropGesture();
                this.colorPanel.finishDrag();
                this.canvas.finish();
                this.imprintPanning = false;
                this.pressedPreviewAction = null;
                this.handledImprintButton = -1;
            }
            if (!imprintReadOnly()) {
                this.textures.tick();
            }
            if (this.rightOverlayOpen && (imprintReadOnly() || !allImprintPigments())) {
                this.rightOverlayOpen = false;
                clearFieldFocus(this.rightSearch);
                updateLayout();
            }
        }
        recoverRejectedDraft();
        this.modeRoller.synchronize();
        synchronizeResourceLimit();
        if (this.closeAfterSync && !hasRequestedResourceLimit() && !this.modeRoller.hasUnsentMode()
            && (!imprinting() || !this.canvas.busy() && !this.textures.loading())) {
            super.onClose();
            return;
        }
        synchronizeTitleMessage();
        if (this.titleMessageTicks > 0) this.titleMessageTicks--;
        if (this.editorFeedbackTicks > 0) this.editorFeedbackTicks--;
        synchronizeMenuSnapshot();
        synchronizeBlueprintList();
        if (--this.heartbeatCountdown <= 0) {
            this.heartbeatCountdown = HEARTBEAT_INTERVAL;
            if (this.menu.writable()) {
                PacketDistributor.sendToServer(new MoldingHeartbeatPacket(
                    this.menu.chamberPos(),
                    this.menu.sessionId(),
                    this.editor.authoritativeRevision()
                ));
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double logicalX = toLogicalX(mouseX);
        double logicalY = toLogicalY(mouseY);
        this.handledResourceButton = -1;
        if (button == 1 || button == 0 && !OPERATE_RECT.contains(this.leftPos, this.topPos, logicalX, logicalY)) {
            cancelLockConfirmation();
        }
        if (this.resourceFilterMenu != null) {
            double x = logicalX - this.leftPos;
            double y = logicalY - this.topPos;
            MoldingResourceFilter filter = this.resourceFilterMenu.filterAt(x, y);
            if (!this.resourceFilterMenu.contains(x, y) || !this.resourceFilterMenu.available(this.menu)) {
                this.resourceFilterMenu = null;
            } else if (button == 0 && filter != null) {
                MoldingResourceFilter next = filter == this.menu.resourceFilter(this.filterMenuSlot) ? MoldingResourceFilter.NONE : filter;
                sendMachineAction(this.filterMenuSlot == 0 ? MoldingMachineAction.SET_RESOURCE_FILTER
                    : MoldingMachineAction.SET_RESOURCE_FILTER_2, next.protocolId());
                PlasticraftGuiSounds.click();
                this.resourceFilterMenu = null;
            }
            this.handledResourceButton = button;
            return true;
        }
        if (imprinting() && !imprintReadOnly() && (imprintGestureActive() || imprintInputPending())) {
            return true;
        }
        if (!imprintReadOnly() && this.renameField != null && this.renameField.isVisible()
            && !this.renameField.isMouseOver(logicalX, logicalY) && !commitRename()) return true;
        if (imprinting() && !imprintReadOnly() && this.textures.clickPicker(logicalX - this.leftPos, logicalY - this.topPos, button)) {
            return true;
        }
        if (this.contextMenuOpen && handleContextClick(logicalX, logicalY, button)) return true;
        int resource = resourceIndexAt(logicalX, logicalY);
        if (button == 1 && !this.expandedEditor && this.menu.writable() && this.menu.getCarried().isEmpty()
            && resource >= 0 && resourceStack(resource).isEmpty()) {
            this.filterMenuSlot = resource;
            Slot slot = this.menu.getSlot(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT + resource);
            this.resourceFilterMenu = new MoldingResourceFilterMenu(this.menu, this.font, slot.x, slot.y);
            this.handledResourceButton = button;
            PlasticraftGuiSounds.click();
            return true;
        }
        if (button == 0 && !isDiskConfirmationControl(logicalX, logicalY)) this.diskConfirmation = null;
        if (imprintReadOnly()) {
            return clickReadOnlyImprint(logicalX, logicalY, button);
        }
        if (this.blueprintRenameField != null
            && this.blueprintRenameField.isVisible()
            && !this.blueprintRenameField.isMouseOver(logicalX, logicalY)) {
            commitBlueprintRename();
        }
        if (!isOverSearchField(logicalX, logicalY)) clearSearchFocus();
        NumericField focusedNumeric = focusedNumeric();
        if (button == 0 && focusedNumeric != null && !focusedNumeric.box.isMouseOver(logicalX, logicalY)) {
            if (!commitFocusedNumeric()) return true;
        }
        if (imprinting() && this.colorPanel.mouseClicked(logicalX, logicalY, button)) {
            this.imprintTools.cancel();
            return true;
        }
        if (imprinting() && handleTextureClick(logicalX, logicalY, button)) {
            return true;
        }
        if (isOverTextField(logicalX, logicalY)) {
            if (imprinting()) {
                this.canvas.commitFloating();
                this.imprintTools.cancel();
            }
            this.contextMenuOpen = false;
            return clickTextField(logicalX, logicalY, button);
        }
        if (imprinting()) {
            if (handleImprintClick(logicalX, logicalY, button)) {
                return true;
            }
        } else if (handleViewportControlClick(logicalX, logicalY, button)) {
            return true;
        }
        if (this.expandedEditor) {
            if (handleWorkspaceClick(logicalX, logicalY, button)) return true;
            if (isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), logicalX, logicalY)) {
                return handleViewportClick(logicalX, logicalY, button);
            }
            return true;
        }
        if (!imprinting() && handleElementScrollbarClick(logicalX, logicalY, button)) return true;
        if (handleFixedControlClick(logicalX, logicalY, button)) return true;
        if (isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), logicalX, logicalY)) {
            return handleViewportClick(logicalX, logicalY, button);
        }
        this.contextMenuOpen = false;
        return super.mouseClicked(logicalX, logicalY, button);
    }

    @Override
    public boolean mouseDragged(
        double mouseX,
        double mouseY,
        int button,
        double dragX,
        double dragY
    ) {
        if (this.resourceFilterMenu != null || this.handledResourceButton == button) {
            return true;
        }
        double logicalX = toLogicalX(mouseX);
        double logicalY = toLogicalY(mouseY);
        if (button == 0 && this.pressedChamberControl == ChamberControl.OPERATE
            && !OPERATE_RECT.contains(this.leftPos, this.topPos, logicalX, logicalY)) {
            cancelLockConfirmation();
            return true;
        }
        if (button == 0 && this.modeRoller.drag(logicalX - this.leftPos)) {
            return true;
        }
        if (imprintReadOnly()) {
            if (this.imprintPanning && button == 1) {
                updateImprintPan(logicalX, logicalY);
                return true;
            }
            if (button == 0 && this.typeScrollbarDragging) {
                updateTypeScrollFromPointer(logicalY);
                return true;
            }
            return super.mouseDragged(logicalX, logicalY, button,
                dragX / this.layoutTransform.scale(), dragY / this.layoutTransform.scale());
        }
        if (imprinting() && this.colorPanel.mouseDragged(logicalX, logicalY, button,
            dragX / this.layoutTransform.scale(), dragY / this.layoutTransform.scale())) {
            return true;
        }
        if (this.outlinerScrollbarDragging && button == 0) {
            updateOutlinerScroll(logicalY);
            return true;
        }
        if (imprinting() && this.textures.drag(logicalY - this.topPos)) {
            return true;
        }
        if (this.imprintPanning && button == 1) {
            updateImprintPan(logicalX, logicalY);
            return true;
        }
        if (this.eraserSliderDragging && button == 0) {
            setEraserSlider(logicalY);
            return true;
        }
        if (imprintGestureActive() && button == 0) {
            updateImprintStroke(logicalX, logicalY, false);
            return true;
        }
        if (this.boxSelecting && button == 0) {
            this.boxEndX = Math.clamp(logicalX, this.leftPos + viewportX(), this.leftPos + viewportX() + viewportWidth());
            this.boxEndY = Math.clamp(logicalY, this.topPos + viewportY(), this.topPos + viewportY() + viewportHeight());
            return true;
        }
        if (this.elementScrollbarDragging && button == 0) {
            updateElementScrollFromPointer(logicalY, elementEntryCount());
            return true;
        }
        if (this.typeScrollbarDragging && button == 0) {
            updateTypeScrollFromPointer(logicalY);
            return true;
        }
        if (this.blueprintScrollbarDragging && button == 0) {
            updateBlueprintScrollFromPointer(logicalY);
            return true;
        }
        if (this.modelDragAxis != null && button == 0) {
            updateModelDrag(logicalX, logicalY);
            return true;
        }
        if (this.cameraDragButton == button) {
            double fromStartX = logicalX - this.cameraDragStartX;
            double fromStartY = logicalY - this.cameraDragStartY;
            boolean startedThisFrame = !this.cameraDragged
                && fromStartX * fromStartX + fromStartY * fromStartY > CAMERA_DRAG_THRESHOLD_SQUARED;
            if (startedThisFrame) this.cameraDragged = true;
            if (this.cameraDragged) {
                double deltaX = startedThisFrame ? fromStartX : logicalX - this.lastDragX;
                double deltaY = startedThisFrame ? fromStartY : logicalY - this.lastDragY;
                if (button == 0) this.camera.orbit(-deltaX * 0.012D, deltaY * 0.012D);
                else this.camera.pan(deltaX, deltaY, viewportWidth(), viewportHeight());
            }
            this.lastDragX = logicalX;
            this.lastDragY = logicalY;
            return true;
        }
        return super.mouseDragged(
            logicalX,
            logicalY,
            button,
            dragX / this.layoutTransform.scale(),
            dragY / this.layoutTransform.scale()
        );
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.setDragging(false);
        if (this.handledResourceButton == button || this.resourceFilterMenu != null) {
            this.handledResourceButton = -1;
            return true;
        }
        double logicalX = toLogicalX(mouseX);
        double logicalY = toLogicalY(mouseY);
        if (button == 0 && this.modeRoller.release(logicalX - this.leftPos)) {
            return true;
        }
        if (imprintReadOnly()) {
            if (this.imprintPanning && button == 1) {
                updateImprintPan(logicalX, logicalY);
                this.imprintPanning = false;
                if (!this.imprintPanMoved && !this.menu.writable()) {
                    openContextMenu(logicalX, logicalY);
                }
                return true;
            }
            if (button == 0 && this.typeScrollbarDragging) {
                this.typeScrollbarDragging = false;
                return true;
            }
            if (button == 0 && releaseChamberControl(logicalX, logicalY)) {
                return true;
            }
            return super.mouseReleased(logicalX, logicalY, button);
        }
        if (imprinting() && this.colorPanel.mouseReleased(logicalX, logicalY, button)) {
            return true;
        }
        if (button == this.handledImprintButton) {
            this.handledImprintButton = -1;
            return true;
        }
        if (this.textures.release()) {
            return true;
        }
        if (this.outlinerScrollbarDragging && button == 0) {
            this.outlinerScrollbarDragging = false;
            return true;
        }
        if (this.pressedPreviewAction != null && button == 0) {
            PreviewAction pressed = this.pressedPreviewAction;
            this.pressedPreviewAction = null;
            if (pressed == previewAction() && previewActionRect().contains(this.leftPos, this.topPos, logicalX, logicalY)) {
                switch (pressed) {
                    case IMPORT -> this.textures.applyCrop(this);
                    case CLEAR -> this.textures.clear();
                    case PLACE_SELECTION -> this.canvas.commitFloating();
                    default -> throw new IllegalStateException("未知预览操作 " + pressed);
                }
            }
            return true;
        }
        if (this.imprintPanning && button == 1) {
            updateImprintPan(logicalX, logicalY);
            this.imprintPanning = false;
            if (!this.imprintPanMoved && !this.textures.oversized()) {
                if (this.menu.modelEditable()) {
                    this.canvas.deselect();
                } else {
                    openContextMenu(logicalX, logicalY);
                }
            }
            return true;
        }
        if (this.eraserSliderDragging && button == 0) {
            setEraserSlider(logicalY);
            this.eraserSliderDragging = false;
            return true;
        }
        if (imprinting() && button == 0 && this.imprintTools.release(imprintToolAt(logicalX, logicalY))) {
            return true;
        }
        if (imprintGestureActive() && button == 0) {
            updateImprintStroke(logicalX, logicalY, false);
            if (this.textures.cropSelection() != null) {
                finishCropGesture();
            } else {
                this.canvas.finish();
            }
            return true;
        }
        if (this.boxSelecting && button == 0) {
            finishBoxSelection();
            return true;
        }
        if (this.pressedWorkspaceAction != null && button == 0) {
            WorkspaceAction action = this.pressedWorkspaceAction;
            this.pressedWorkspaceAction = null;
            if (workspaceButtonRect(action).contains(0, 0, logicalX, logicalY) && workspaceActionEnabled(action)) {
                executeWorkspaceAction(action);
            }
            return true;
        }
        if (this.elementScrollbarDragging && button == 0) {
            this.elementScrollbarDragging = false;
            return true;
        }
        if (this.typeScrollbarDragging && button == 0) {
            this.typeScrollbarDragging = false;
            return true;
        }
        if (this.blueprintScrollbarDragging && button == 0) {
            this.blueprintScrollbarDragging = false;
            return true;
        }
        if (this.modelDragAxis != null && button == 0) {
            var beforeRelease = this.editor.model();
            if (!this.editor.finishDrag() && !beforeRelease.equals(this.editor.model())) {
                feedback("transform_rejected");
            }
            this.modelDragAxis = null;
            this.modelDragTransform = null;
            this.modelDragOrigin = null;
            this.modelDragAxisDirection = null;
            this.modelDragDirection = 1.0D;
            this.modelDragWorldUnitsPerLocalUnit = 1.0D;
            refreshNumericFields();
            return true;
        }
        if (button == 0 && releaseChamberControl(logicalX, logicalY)) return true;
        if (button == this.releaseControlButton && releasePressedControl(logicalX, logicalY)) {
            return true;
        }
        if (button == 0 && releaseToolButton(logicalX, logicalY)) return true;
        if (this.cameraDragButton == button) {
            boolean dragged = this.cameraDragged;
            this.cameraDragButton = -1;
            this.cameraDragged = false;
            if (!dragged && button == 0) selectViewportAt(logicalX, logicalY);
            else if (!dragged && button == 1) {
                selectViewportForContext(logicalX, logicalY);
                openContextMenu(logicalX, logicalY);
            }
            return true;
        }
        return this.expandedEditor || super.mouseReleased(logicalX, logicalY, button);
    }

    @Override
    public boolean mouseScrolled(
        double mouseX,
        double mouseY,
        double scrollX,
        double scrollY
    ) {
        final double logicalX = toLogicalX(mouseX);
        final double logicalY = toLogicalY(mouseY);
        if (this.resourceFilterMenu != null || this.contextMenuOpen || this.modelDragAxis != null || this.boxSelecting) {
            return true;
        }
        if (imprinting() && !imprintReadOnly() && imprintInputPending()) {
            return true;
        }
        if (imprinting() && !imprintReadOnly() && this.textures.scroll(scrollY)) {
            return true;
        }
        if (imprinting() && !imprintReadOnly() && this.colorPanel.mouseScrolled(logicalX, logicalY, scrollY)) {
            return true;
        }
        if (!this.expandedEditor && MoldingModeRoller.contains(logicalX - this.leftPos, logicalY - this.topPos)) {
            this.modeRoller.scroll(scrollY);
            return true;
        }
        for (NumericField field : this.numericFields) {
            if (!field.box.isMouseOver(logicalX, logicalY) || !field.box.active || scrollY == 0) {
                continue;
            }
            double step = numericStep(field.property == MoldingNumericProperty.ROTATION);
            if (stepNumericField(field, Math.signum(scrollY) * step, field.box.isFocused())) {
                playScrollTick();
            }
            return true;
        }
        if (isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), logicalX, logicalY)) {
            if (imprinting()) {
                if (Screen.hasControlDown() && !imprintGestureActive() && !this.eraserSliderDragging) {
                    imprintView().zoomAt(logicalX - this.leftPos - viewportX(), logicalY - this.topPos - viewportY(), scrollY);
                }
            } else if (this.camera.zoom(-scrollY)) {
                playScrollTick();
            }
            return true;
        }
        int rowStep = (int) Math.signum(scrollY);
        if (this.expandedEditor) {
            if (logicalX >= this.workspaceLayout.sidebarX() && logicalY >= this.workspaceLayout.outlinerY()) {
                this.outlinerScroll = scrollToRow(this.outlinerScroll, this.outlinerScroll - (int) Math.signum(scrollY),
                    Math.max(0, outlinerRows().size() - this.workspaceLayout.outlinerRows()));
            }
            return true;
        }
        if (!imprinting() && isInsideMain(268, 82, 73, 48, logicalX, logicalY)) {
            int max = elementMaxScroll(elementEntryCount());
            this.elementScrollRow = scrollToRow(this.elementScrollRow, this.elementScrollRow - (int) Math.signum(scrollY), max);
            return true;
        }
        if (this.rightOverlayOpen && !imprintReadOnly() && isInsideMain(357, 90, 61, 90, logicalX, logicalY)) {
            int max = blueprintMaxScroll(rightEntryCount());
            this.blueprintScrollRow = scrollToRow(this.blueprintScrollRow, this.blueprintScrollRow - rowStep, max);
            return true;
        }
        if (this.leftOverlayOpen && CATEGORY_LIST_RECT.contains(this.leftPos, this.topPos, logicalX, logicalY)) {
            List<MoldingProductType> types = filteredProductTypes();
            this.typeScrollRow = scrollToRow(this.typeScrollRow, this.typeScrollRow - (int) Math.signum(scrollY),
                typeMaxScroll(types.size())
            );
            return true;
        }
        int index = resourceIndexAt(logicalX, logicalY);
        if (index >= 0 && scrollY != 0 && this.menu.writable()) {
            int limit = displayedResourceLimit(index);
            int step = Screen.hasShiftDown() ? 5 : 1;
            int next = Math.clamp(limit + (int) Math.signum(scrollY) * step,
                PlasticMoldingChamberBlockEntity.RESOURCE_LIMIT_MIN, PlasticMoldingChamberBlockEntity.RESOURCE_LIMIT_MAX);
            if (next != limit) {
                this.requestedResourceLimit[index] = next;
                synchronizeResourceLimit();
                playScrollTick();
            }
            return true;
        }
        if (!imprintReadOnly() && FLUID_FRAME.contains(this.leftPos, this.topPos, logicalX, logicalY)
            && scrollY != 0.0D
            && this.menu.writable()) {
            int step = Screen.hasShiftDown() ? 5 : 1;
            int limit = displayedResourceLimit(CLAY_LIMIT_INDEX);
            int next = Math.clamp(
                limit + (int) Math.signum(scrollY) * step,
                PlasticMoldingChamberBlockEntity.CLAY_LIMIT_MIN,
                PlasticMoldingChamberBlockEntity.CLAY_LIMIT_MAX
            );
            if (next != limit) {
                this.requestedResourceLimit[CLAY_LIMIT_INDEX] = next;
                synchronizeResourceLimit();
                playScrollTick();
            }
            return true;
        }
        return super.mouseScrolled(logicalX, logicalY, scrollX, scrollY);
    }

    private void synchronizeResourceLimit() {
        for (int index = 0; index < this.requestedResourceLimit.length; index++) {
            synchronizeResourceLimit(index);
            if (this.sentResourceLimit[index] != 0) {
                break;
            }
        }
    }

    private void synchronizeResourceLimit(int index) {
        if (this.requestedResourceLimit[index] == 0) {
            return;
        }
        if (!this.menu.writable()) {
            this.requestedResourceLimit[index] = 0;
            this.sentResourceLimit[index] = 0;
            return;
        }
        int actual = actualResourceLimit(index);
        if (!this.canvas.readyForMachineAction()
            || this.sentResourceLimit[index] != 0 && actual != this.sentResourceLimit[index]
            && this.resourceLimitRevision[index] == this.menu.revision()) {
            return;
        }
        this.sentResourceLimit[index] = 0;
        if (actual == this.requestedResourceLimit[index]) {
            this.requestedResourceLimit[index] = 0;
            return;
        }
        // 等上一档得到确认，再发送滚轮累积的目标值，避免连续滚动丢失步数。
        this.sentResourceLimit[index] = this.requestedResourceLimit[index];
        this.resourceLimitRevision[index] = this.menu.revision();
        MoldingMachineAction action = index == CLAY_LIMIT_INDEX ? MoldingMachineAction.SET_CLAY_LIMIT
            : index == 0 ? MoldingMachineAction.SET_RESOURCE_LIMIT : MoldingMachineAction.SET_RESOURCE_LIMIT_2;
        sendMachineAction(action, this.sentResourceLimit[index]);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.resourceFilterMenu != null) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                this.resourceFilterMenu = null;
            }
            return true;
        }
        if (imprintReadOnly()) {
            this.colorPanel.cancelEditing();
            clearFieldFocus(this.rightSearch);
            if (this.hoveredSlot == this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT)) {
                this.hoveredSlot = null;
            }
        } else if (keyCode == InputConstants.KEY_ESCAPE && this.textures.closePicker()) {
            return true;
        }
        if (imprinting() && !imprintReadOnly() && this.colorPanel.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE && (this.modelDragAxis != null || this.boxSelecting || this.cameraDragButton != -1)) {
            cancelEditorGesture();
            refreshNumericFields();
            return true;
        }
        if (this.blueprintRenameField != null
            && this.blueprintRenameField.isVisible()
            && this.blueprintRenameField.isFocused()) {
            if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                commitBlueprintRename();
                return true;
            }
            if (keyCode == InputConstants.KEY_ESCAPE) {
                closeBlueprintRename();
                return true;
            }
            this.blueprintRenameField.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (this.renameField != null && this.renameField.isVisible() && this.renameField.isFocused()) {
            if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                commitRename();
                return true;
            }
            if (keyCode == InputConstants.KEY_ESCAPE) {
                closeRename();
                return true;
            }
            this.renameField.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (focusedSearch() != null) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                clearFieldFocus(focusedSearch());
                this.setFocused(null);
                return true;
            }
            focusedSearch().keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (focusedNumeric() != null) {
            if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                commitFocusedNumeric();
                return true;
            }
            if (keyCode == InputConstants.KEY_ESCAPE) {
                clearFieldFocus(focusedNumeric().box);
                this.setFocused(null);
                this.invalidNumeric = null;
                refreshNumericFields();
                return true;
            }
            if (keyCode == InputConstants.KEY_TAB) {
                int index = this.numericFields.indexOf(focusedNumeric());
                if (commitFocusedNumeric()) {
                    focusNumeric(this.numericFields.get(
                        Math.floorMod(index + (Screen.hasShiftDown() ? -1 : 1), this.numericFields.size())));
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_UP || keyCode == InputConstants.KEY_DOWN) {
                NumericField field = focusedNumeric();
                double amount = numericStep(field.property == MoldingNumericProperty.ROTATION)
                    * (keyCode == InputConstants.KEY_UP ? 1 : -1);
                stepNumericField(field, amount, true);
                return true;
            }
            focusedNumeric().box.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (imprinting() && !this.contextMenuOpen) {
            return (!imprintReadOnly() && handleImprintKey(keyCode, scanCode)) || super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (this.contextMenuOpen) {
            if (keyCode == InputConstants.KEY_ESCAPE) this.contextMenuOpen = false;
            else if (keyCode == InputConstants.KEY_UP || keyCode == InputConstants.KEY_DOWN) {
                this.contextMenuSelection = Math.floorMod(this.contextMenuSelection
                    + (keyCode == InputConstants.KEY_UP ? -1 : 1), contextActions().size());
            } else if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
                ContextAction action = contextActions().get(this.contextMenuSelection);
                if (action.enabled.getAsBoolean()) {
                    PlasticraftGuiSounds.click();
                    executeContextAction(action.kind);
                }
                if (action.kind != ContextActionKind.RENAME) this.contextMenuOpen = false;
            }
            return true;
        }
        if (keyCode == InputConstants.KEY_ESCAPE && this.expandedEditor) {
            toggleWorkspace();
            return true;
        }
        if (keyCode == InputConstants.KEY_TAB && this.editor.hasTransformableSelection()) {
            focusNumeric(this.numericFields.get(Screen.hasShiftDown() ? this.numericFields.size() - 1 : 0));
            return true;
        }
        if (Screen.hasControlDown()) {
            if (keyCode == InputConstants.KEY_SPACE) {
                toggleWorkspace();
                return true;
            }
            if (keyCode == InputConstants.KEY_A) {
                if (Screen.hasShiftDown()) this.editor.invertSelection();
                else this.editor.selectAll();
                refreshNumericFields();
                ensurePrimaryVisible();
                return true;
            }
            if (keyCode == InputConstants.KEY_D) {
                this.editor.duplicateSelection();
                refreshNumericFields();
                ensurePrimaryVisible();
                return true;
            }
            if (Screen.hasAltDown()) {
                if (keyCode == InputConstants.KEY_X) {
                    this.editor.align(MoldingAxis.X);
                    return true;
                }
                if (keyCode == InputConstants.KEY_Y) {
                    this.editor.align(MoldingAxis.Y);
                    return true;
                }
                if (keyCode == InputConstants.KEY_Z) {
                    this.editor.align(MoldingAxis.Z);
                    return true;
                }
            }
            if (keyCode == InputConstants.KEY_C) {
                if (releaseControlEnabled(ReleaseControl.COPY)) executeReleaseControl(ReleaseControl.COPY);
                return true;
            }
            if (keyCode == InputConstants.KEY_X) {
                if (releaseControlEnabled(ReleaseControl.CUT)) executeReleaseControl(ReleaseControl.CUT);
                return true;
            }
            if (keyCode == InputConstants.KEY_V) {
                if (releaseControlEnabled(ReleaseControl.PASTE)) executeReleaseControl(ReleaseControl.PASTE);
                return true;
            }
            if (keyCode == InputConstants.KEY_Z) {
                if (Screen.hasShiftDown()) {
                    this.editor.redo();
                } else if (releaseControlEnabled(ReleaseControl.UNDO)) {
                    executeReleaseControl(ReleaseControl.UNDO);
                }
                return true;
            }
            if (keyCode == InputConstants.KEY_Y) {
                this.editor.redo();
                return true;
            }
            if (keyCode == InputConstants.KEY_G) {
                if (this.editor.groupSelection()) syncElementSelectionAnchor();
                return true;
            }
        }
        if (handleCameraKey(keyCode)) return true;
        switch (keyCode) {
            case InputConstants.KEY_HOME -> {
                focusModel();
                return true;
            }
            case InputConstants.KEY_N -> {
                createCubeAtViewportOrigin();
                return true;
            }
            case InputConstants.KEY_DELETE -> {
                this.editor.deleteSelection();
                return true;
            }
            case InputConstants.KEY_H -> {
                this.editor.toggleHidden();
                return true;
            }
            case InputConstants.KEY_L -> {
                this.editor.toggleLocked();
                return true;
            }
            case InputConstants.KEY_F -> {
                focusSelection();
                return true;
            }
            case InputConstants.KEY_G -> {
                this.showGrid = !this.showGrid;
                return true;
            }
            case InputConstants.KEY_I -> {
                this.showAxes = !this.showAxes;
                return true;
            }
            case InputConstants.KEY_V -> {
                selectTool(MoldingTool.MOVE);
                return true;
            }
            case InputConstants.KEY_S -> {
                selectTool(MoldingTool.SCALE);
                return true;
            }
            case InputConstants.KEY_R -> {
                selectTool(MoldingTool.ROTATE);
                return true;
            }
            case InputConstants.KEY_P -> {
                selectTool(MoldingTool.PIVOT);
                return true;
            }
            case InputConstants.KEY_M -> {
                selectTool(MoldingTool.MIRROR);
                return true;
            }
            case InputConstants.KEY_F2 -> {
                openRename();
                return true;
            }
            default -> {
            }
        }
        return this.expandedEditor || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (imprintReadOnly()) {
            this.colorPanel.cancelEditing();
            clearFieldFocus(this.rightSearch);
            return super.charTyped(character, modifiers);
        }
        return this.resourceFilterMenu != null || (imprinting() && this.colorPanel.charTyped(character, modifiers))
            || super.charTyped(character, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (imprinting() && !imprintReadOnly() && this.imprintTools.keyUp(keyCode, Util.getMillis())) {
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    protected boolean hasClickedOutside(
        double mouseX,
        double mouseY,
        int guiLeft,
        int guiTop,
        int mouseButton
    ) {
        int minX = this.leftOverlayOpen ? this.leftPos - 72 : this.leftPos;
        int maxX = this.rightOverlayOpen ? this.leftPos + 421 : this.leftPos + LOGICAL_WIDTH;
        return mouseX < minX
            || mouseY < this.topPos
            || mouseX >= maxX
            || mouseY >= this.topPos + LOGICAL_HEIGHT;
    }

    private boolean recoverRejectedDraft() {
        ImprintPattern draft = this.canvas.takeRejectedDraft();
        if (draft == null) {
            return false;
        }
        this.closeAfterSync = false;
        cancelLockConfirmation();
        if (!this.textures.export(draft, "message.anvilcraftplasticraft.molding.imprint_rejected_copy")) {
            this.canvas.copyDraft(draft);
            this.menu.showTitleMessage(Component.translatable("message.anvilcraftplasticraft.molding.imprint_rejected_clipboard"));
        }
        return true;
    }

    @Override
    public void onClose() {
        if (this.seenImprinting && !imprinting()) {
            this.canvas.reset();
        }
        if (imprinting()) {
            this.imprintTools.cancel();
            if (!imprintReadOnly()) {
                this.canvas.finish();
                this.canvas.commitFloating();
            }
            this.canvas.synchronize();
        }
        if (recoverRejectedDraft()) {
            return;
        }
        if (imprinting() && !imprintReadOnly() && (this.canvas.busy() || this.textures.loading())) {
            this.closeAfterSync = true;
            return;
        }
        this.modeRoller.synchronize();
        if (this.modeRoller.hasUnsentMode() || hasRequestedResourceLimit()) {
            this.closeAfterSync = true;
            return;
        }
        super.onClose();
    }

    @Override
    public void removed() {
        if (this.removed) {
            return;
        }
        this.removed = true;
        this.preview.clear();
        this.cachedSource = null;
        this.cachedScene = null;
        this.viewportBackend.close();
        this.textures.clear();
        this.canvas.close();
        this.colorPanel.close();
        releaseSelectionCursors();
        super.removed();
    }

    private void renderViewport(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        double guiScale = this.minecraft.getWindow().getGuiScale();
        int targetWidth = this.layoutTransform.framebufferPixels(viewportWidth(), guiScale);
        int targetHeight = this.layoutTransform.framebufferPixels(viewportHeight(), guiScale);
        int supersampling = this.expandedEditor ? 1 : VIEWPORT_SUPERSAMPLING;
        targetWidth *= supersampling;
        targetHeight *= supersampling;
        Direction front = chamberFront();
        ViewportTransform transform = this.camera.transform(viewportWidth(), viewportHeight());
        updateScene(transform, mouseX, mouseY);
        Vec3 controllerOrigin = PlasticMoldingChamberStructure.worldAlignedControllerOrigin(front);
        this.viewportBackend.ensureTarget(targetWidth, targetHeight);
        this.viewportBackend.render(new ViewportFrame(
            this.cachedScene,
            transform,
            0xFF202326,
            this.editor.invalidPreview(),
            controllerPreviewState(),
            new Vector3d(controllerOrigin.x, controllerOrigin.y, controllerOrigin.z),
            controllerPreviewLight(),
            printingViewportScene(controllerOrigin, partialTick)
        ));
        this.viewportBackend.compose(
            graphics,
            this.leftPos + viewportX(),
            this.topPos + viewportY(),
            viewportWidth(),
            viewportHeight()
        );
        renderDirectionLabels(graphics, transform);
    }

    private void renderDirectionLabels(GuiGraphics graphics, ViewportTransform transform) {
        Vector2d offsetX = directionCompassOffset(transform, new Vector3d(1.0D, 0.0D, 0.0D));
        Vector2d offsetY = directionCompassOffset(transform, new Vector3d(0.0D, 1.0D, 0.0D));
        Vector2d offsetZ = directionCompassOffset(transform, new Vector3d(0.0D, 0.0D, 1.0D));
        drawDirectionAxis(graphics, offsetX, 0xFFF06B6B);
        drawDirectionAxis(graphics, offsetY, 0xFF70E281);
        drawDirectionAxis(graphics, offsetZ, 0xFF6F9EFF);
        drawDirectionPairLabels(graphics, offsetX, "E", "W", 0xFFF06B6B);
        drawDirectionPairLabels(graphics, offsetY, "U", "D", 0xFF70E281);
        drawDirectionPairLabels(graphics, offsetZ, "S", "N", 0xFF6F9EFF);
    }

    private static Vector2d directionCompassOffset(ViewportTransform transform, Vector3d worldDirection) {
        Vector3d viewDirection = transform.directionInView(worldDirection);
        Vector2d offset = new Vector2d(viewDirection.x, viewDirection.y);
        if (offset.lengthSquared() < 1.0E-4D) {
            offset.set(0.0D, Math.copySign(1.0D, viewDirection.z));
        } else {
            offset.normalize();
        }
        return offset;
    }

    private void drawDirectionAxis(GuiGraphics graphics, Vector2d offset, int color) {
        drawCompassLine(
            graphics,
            -offset.x * DIRECTION_COMPASS_LINE_RADIUS,
            -offset.y * DIRECTION_COMPASS_LINE_RADIUS,
            offset.x * DIRECTION_COMPASS_LINE_RADIUS,
            offset.y * DIRECTION_COMPASS_LINE_RADIUS,
            color
        );
    }

    private void drawDirectionPairLabels(
        GuiGraphics graphics,
        Vector2d offset,
        String positiveLabel,
        String negativeLabel,
        int color
    ) {
        drawDirectionLabel(
            graphics,
            (viewportWidth() - 18) + offset.x * DIRECTION_COMPASS_LABEL_RADIUS,
            DIRECTION_COMPASS_Y + offset.y * DIRECTION_COMPASS_LABEL_RADIUS,
            positiveLabel,
            color
        );
        drawDirectionLabel(
            graphics,
            (viewportWidth() - 18) - offset.x * DIRECTION_COMPASS_LABEL_RADIUS,
            DIRECTION_COMPASS_Y - offset.y * DIRECTION_COMPASS_LABEL_RADIUS,
            negativeLabel,
            color
        );
    }

    private void drawCompassLine(
        GuiGraphics graphics,
        double fromX,
        double fromY,
        double toX,
        double toY,
        int color
    ) {
        double startX = this.leftPos + viewportX() + (viewportWidth() - 18) + fromX;
        double startY = this.topPos + viewportY() + DIRECTION_COMPASS_Y + fromY;
        double endX = this.leftPos + viewportX() + (viewportWidth() - 18) + toX;
        double endY = this.topPos + viewportY() + DIRECTION_COMPASS_Y + toY;
        drawAntialiasedGuiLine(graphics, startX, startY, endX, endY, color);
    }

    private @Nullable BlockState controllerPreviewState() {
        if (this.minecraft.level == null) return null;
        BlockState state = this.minecraft.level.getBlockState(this.menu.chamberPos());
        if (!(state.getBlock() instanceof PlasticMoldingChamberBlock)) return null;
        return state;
    }

    private Direction chamberFront() {
        BlockState state = this.minecraft.level == null
            ? null
            : this.minecraft.level.getBlockState(this.menu.chamberPos());
        return state != null && state.hasProperty(PlasticMoldingChamberBlock.FACING)
            ? state.getValue(PlasticMoldingChamberBlock.FACING)
            : Direction.NORTH;
    }

    private ViewportTransform viewportTransform() {
        return this.camera.transform(viewportWidth(), viewportHeight());
    }

    private int controllerPreviewLight() {
        if (this.minecraft.level == null) return LightTexture.pack(10, 10);
        return LevelRenderer.getLightColor(this.minecraft.level, this.menu.chamberPos());
    }

    private @Nullable PrintingViewportScene printingViewportScene(Vec3 controllerOrigin, float partialTick) {
        if (displayedFormingMode() != MoldingFormingMode.PRINTING || !this.menu.printingComponentPresent()) return null;
        BlockState chamberState = controllerPreviewState();
        if (chamberState == null) return null;
        BlockState componentState = this.minecraft.level == null
            ? PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState()
            : this.minecraft.level.getBlockState(this.menu.chamberPos().above());
        if (!componentState.is(PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get())) {
            componentState = PlasticraftBlocks.PLASTIC_3D_PRINTING_COMPONENT.get().defaultBlockState();
        }
        PlasticMoldingChamberBlockEntity chamber = clientChamber();
        MeltLayers componentLayers = MeltLayers.EMPTY;
        int componentCapacity = Plastic3DPrintingComponentBlockEntity.CAPACITY;
        if (this.minecraft.level != null
            && this.minecraft.level.getBlockEntity(this.menu.chamberPos().above())
                instanceof Plastic3DPrintingComponentBlockEntity component) {
            componentLayers = component.layers();
            componentCapacity = component.capacity();
        }
        return new PrintingViewportScene(
            chamberState,
            componentState,
            new Vector3d(controllerOrigin.x, controllerOrigin.y, controllerOrigin.z),
            chamber == null || this.minecraft.level == null
                ? MoldingPrinterMotion.DEFAULT_POSITION
                : chamber.printingMotion().position(this.minecraft.level.getGameTime() + partialTick),
            chamber == null ? 0.0F : chamber.printingDoorProgress(partialTick),
            controllerPreviewLight(),
            componentLayers,
            componentCapacity
        );
    }

    private void drawDirectionLabel(GuiGraphics graphics, double localX, double localY, String label, int color) {
        int x = this.leftPos + viewportX()
            + Math.clamp((int) Math.round(localX - this.font.width(label) * 0.5D), 2, viewportWidth() - 8);
        int y = this.topPos + viewportY()
            + Math.clamp((int) Math.round(localY - this.font.lineHeight * 0.5D), 2, viewportHeight() - 10);
        graphics.drawString(this.font, label, x, y, color, true);
    }

    private void drawAntialiasedGuiLine(
        GuiGraphics graphics,
        double startX,
        double startY,
        double endX,
        double endY,
        int color
    ) {
        AntialiasedGuiLineRenderer.render(
            graphics,
            startX,
            startY,
            endX,
            endY,
            color,
            DIRECTION_COMPASS_LINE_WIDTH,
            DIRECTION_COMPASS_FEATHER
        );
    }

    private List<Component> titleStatusTooltip(Optional<MoldingTypeValidation> typeValidation) {
        Component writer = this.menu.writerName().isEmpty()
            ? Component.translatable("screen.anvilcraftplasticraft.molding.no_writer")
            : Component.translatable("screen.anvilcraftplasticraft.molding.writer", this.menu.writerName());
        List<Component> lines = new ArrayList<>();
        lines.add(writer);
        lines.add(Component.translatable(
            "screen.anvilcraftplasticraft.molding.state",
            Component.translatable(
                "screen.anvilcraftplasticraft.molding.state." + this.menu.machineState().getSerializedName()
            )
        ));
        lines.add(Component.translatable(
            "screen.anvilcraftplasticraft.molding.forming",
            Component.translatable(
                "screen.anvilcraftplasticraft.molding.forming."
                    + displayedFormingMode().getSerializedName()
            )
        ));
        if (displayedFormingMode() == MoldingFormingMode.CASTING) {
            lines.add(Component.translatable(
                "screen.anvilcraftplasticraft.molding.clay_status",
                this.menu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getItem().getCount(),
                this.menu.moldedClayBalls(),
                this.menu.requiredClayBalls()
            ));
        } else if (this.menu.printingTotal() > 0) {
            lines.add(Component.translatable(
                "screen.anvilcraftplasticraft.molding.printing_progress",
                this.menu.printingProgress(),
                this.menu.printingTotal()
            ));
        }
        if (this.menu.waitReason() != MoldingWaitReason.NONE
            && this.menu.waitReason() != MoldingWaitReason.PROCESS_READY) {
            lines.add(waitReasonText(this.menu.waitReason()).copy().withStyle(ChatFormatting.YELLOW));
        }
        if (!imprinting() && !this.editor.isDragging() && this.cachedBaked != null) {
            lines.add(Component.translatable(
                "screen.anvilcraftplasticraft.molding.analysis",
                this.cachedBaked.analysis().volume(),
                this.cachedBaked.analysis().minimumMeltMillibuckets(),
                displayedFormingMode() == MoldingFormingMode.PRINTING
                    ? 0
                    : this.cachedBaked.analysis().clayBallRequirement()
            ));
        }
        if (this.willCurrentResultDowngrade()) {
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.partial_downgrade")
                .withStyle(ChatFormatting.RED));
        }
        if (missingPrintingComponent()) {
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.high_precision_requires_component")
                .withStyle(ChatFormatting.RED));
        }
        if (!modelFitsCurrentWorkspace() && !creativeOverrideActive()) {
            lines.add(Component.translatable(workspaceLimitMessageKey())
                .withStyle(ChatFormatting.RED));
        }
        typeValidation.filter(validation -> !validation.valid() && !typeOverrideActive())
            .ifPresent(validation -> lines.addAll(typeValidationTooltip(validation)));
        if (creativeOverrideActive()) {
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.creative_override_active")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (typeOverrideActive()) {
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.type_override_active")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (this.editor.invalidPreview()) {
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.out_of_bounds")
                .withStyle(ChatFormatting.RED));
        }
        return List.copyOf(lines);
    }

    boolean imprinting() {
        return this.menu.imprinting();
    }

    private boolean imprintReadOnly() {
        return imprinting() && !this.menu.modelEditable();
    }

    boolean allImprintPigments() {
        return this.menu.effectivePigmentMask() == ImprintPalette.ALL_PIGMENTS;
    }

    boolean oversizedImprintPreview() {
        return this.textures.blocksPrint();
    }

    public boolean acceptsImprintTextureDrop() {
        return imprinting() && !imprintReadOnly() && !imprintInputPending();
    }

    public Rect2i imprintTextureDropArea() {
        return slotBounds(this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT));
    }

    public List<Rect2i> sidePanelBounds() {
        return this.sidePanelBounds;
    }

    public int getLeftPos() {
        return this.panelBounds.getX();
    }

    public int getTopPos() {
        return this.panelBounds.getY();
    }

    public int getImageWidth() {
        return this.panelBounds.getWidth();
    }

    public int getImageHeight() {
        return this.panelBounds.getHeight();
    }

    public void previewImprintItem(ItemStack item) {
        if (acceptsImprintTextureDrop() && !item.isEmpty()) {
            this.canvas.commitFloating();
            this.textures.chooseItem(item);
            this.hoveredSlot = null;
        }
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (acceptsImprintTextureDrop() && allImprintPigments()) {
            paths.stream().filter(ImprintTextureBrowser::imageFile).findFirst().ifPresent(this::loadImprintTexture);
        } else {
            super.onFilesDrop(paths);
        }
    }

    private void loadImprintTexture(Path path) {
        this.canvas.commitFloating();
        this.textures.load(path, () -> this.textures.apply(this));
    }

    private void prepareTextureCrop() {
        this.imprintViewport.reset();
        this.imprintPanning = false;
        this.pressedPreviewAction = null;
        this.imprintTools.cancel();
        this.canvas.finish();
        if (this.canvas.tool() != ImprintCanvas.Tool.SELECTION) {
            this.canvas.chooseTool(ImprintCanvas.Tool.SELECTION);
        }
    }

    private void cancelImprintEditing() {
        this.colorPanel.cancelEditing();
        this.imprintTools.cancel();
        this.eraserSliderDragging = false;
        this.pressedPreviewAction = null;
        this.pressedReleaseControl = null;
        this.handledImprintButton = -1;
        this.blueprintScrollbarDragging = false;
        this.diskConfirmation = null;
        if (this.textures.hasPreview() || this.textures.loading() || this.textures.pickerOpen()) {
            this.textures.clear();
        }
    }

    private int rightEntryCount() {
        return imprinting() ? textureFiles().size() : filteredBlueprints().size();
    }

    private List<Path> textureFiles() {
        return this.textures.files(this.rightSearch == null ? "" : this.rightSearch.getValue());
    }

    private void renderTextureFiles(GuiGraphics graphics, int mouseX, int mouseY) {
        List<Path> files = textureFiles();
        clampBlueprintScroll(files.size());
        for (int row = 0; row < Math.min(BLUEPRINT_VISIBLE_ROWS, files.size() - this.blueprintScrollRow); row++) {
            Path file = files.get(this.blueprintScrollRow + row);
            GuiRect entry = blueprintEntryRect(row);
            drawThreeFrameAtlas(graphics, entry, MODEL_ENTRY_BUTTON, file.equals(this.textures.selectedFile()), true, mouseX, mouseY);
            String name = file.getFileName().toString();
            graphics.drawString(this.font, marqueeLabel(name, 48), this.leftPos + entry.x + 2, this.topPos + entry.y + 4,
                this.textures.pinned(file) ? 0xFFFFD56A : 0xFFF0F0F0, false);
            if (entry.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                this.hoveredControlTooltip = List.of(Component.literal(name));
            }
        }
        renderBlueprintScrollbar(graphics, files.size(), mouseX, mouseY);
        renderLibraryActions(graphics, mouseX, mouseY);
    }

    private @Nullable Path selectedTextureFile() {
        Path file = this.textures.selectedFile();
        return this.rightOverlayOpen && !this.textures.loading() && file != null && textureFiles().contains(file) ? file : null;
    }

    private boolean handleTextureClick(double x, double y, int button) {
        Slot disk = this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        if (this.textures.hasPreview() && isInsideMain(disk.x - 1, disk.y - 1, 18, 18, x, y)) {
            this.handledImprintButton = button;
            if (button == 1) {
                this.textures.togglePicker();
                return true;
            }
            this.textures.clear();
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (!this.rightOverlayOpen) {
            return false;
        }
        if (pressLibraryAction(x, y, null)) {
            return true;
        }
        List<Path> files = textureFiles();
        for (int row = 0; row < Math.min(BLUEPRINT_VISIBLE_ROWS, files.size() - this.blueprintScrollRow); row++) {
            if (blueprintEntryRect(row).contains(this.leftPos, this.topPos, x, y)) {
                loadImprintTexture(files.get(this.blueprintScrollRow + row));
                return true;
            }
        }
        return false;
    }

    boolean importImprint(int width, int height, int[] argb) {
        if (!imprinting() || !allImprintPigments() || !this.menu.modelEditable()
            || width < 1 || width > ImprintCanvas.SIZE || height < 1 || height > ImprintCanvas.SIZE
            || argb.length != width * height) {
            return false;
        }
        this.canvas.finish();
        this.canvas.importImage(new ImprintPattern(width, height, argb));
        return true;
    }

    private ResourceLocation selectedProductType() {
        if (imprinting()) {
            return this.canvas.wallpaper() ? MoldingProductTypes.WALLPAPER_ID : MoldingProductTypes.STICKER_ID;
        }
        return this.editor.model().requestedType();
    }

    private ImprintViewport imprintView() {
        boolean preview = !imprintReadOnly() && this.textures.oversized();
        this.imprintViewport.layout(viewportWidth(), viewportHeight(), preview ? this.textures.width() : ImprintCanvas.SIZE,
            preview ? this.textures.height() : ImprintCanvas.SIZE, preview);
        return this.imprintViewport;
    }

    private GuiRect canvasRect() {
        var frame = imprintView().frame();
        return new GuiRect(viewportX() + frame.x(), viewportY() + frame.y(), frame.width(), frame.height());
    }

    private void updateImprintPan(double mouseX, double mouseY) {
        double dx = mouseX - this.imprintPanX;
        double dy = mouseY - this.imprintPanY;
        if (this.imprintPanMoved || dx * dx + dy * dy >= CAMERA_DRAG_THRESHOLD_SQUARED) {
            this.imprintPanMoved = true;
            imprintView().pan(dx, dy);
            this.imprintPanX = mouseX;
            this.imprintPanY = mouseY;
        }
    }

    private void renderImprintWorkspace(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos + viewportX();
        int y = this.topPos + viewportY();
        graphics.fill(x, y, x + viewportWidth(), y + viewportHeight(), 0xFF212429);
        GuiRect page = canvasRect();
        MoldingGuiGraphics.enableScissor(graphics, x, y, x + viewportWidth(), y + viewportHeight());
        Rect2i clip = new Rect2i(x, y, viewportWidth(), viewportHeight());
        int imageX = this.leftPos + page.x;
        int imageY = this.topPos + page.y;
        ImprintSelection crop = this.textures.cropSelection();
        ImprintSelection selection = crop == null ? this.canvas.selection() : crop;
        selection.updateModifiers(Screen.hasShiftDown(), Screen.hasControlDown());
        if (!imprintReadOnly() && this.textures.oversized()) {
            this.textures.drawSource(graphics, imageX, imageY, page.width, page.height);
            if (crop != null && crop.active()) {
                crop.render(graphics, imageX, imageY, page.width, page.height, clip);
                renderCropDimensions(graphics, imageX, imageY, page, crop.bounds(), clip);
            }
        } else {
            int scale = page.width / ImprintCanvas.SIZE;
            this.canvas.render(graphics, imageX, imageY, scale);
            if (imprintReadOnly()) {
                renderImprintScan(graphics, page, imageX, imageY);
            } else {
                this.canvas.selection().render(graphics, imageX, imageY, page.width, page.height, clip);
            }
        }
        graphics.disableScissor();
        renderSelectionCursor(graphics, selection, page);
        renderPreviewAction(graphics, mouseX, mouseY);
        this.colorPanel.render(graphics, mouseX, mouseY, partialTick);
        List<Component> paletteTooltip = this.colorPanel.tooltip(mouseX, mouseY);
        if (!paletteTooltip.isEmpty()) {
            this.hoveredControlTooltip = paletteTooltip;
        }
        for (ImprintCanvas.Tool tool : ImprintCanvas.Tool.values()) {
            GuiRect rect = toolRect(tool.ordinal());
            ResourceLocation atlas = switch (tool) {
                case BRUSH -> BRUSH_TOOL;
                case FILL -> BUCKET_TOOL;
                case ERASER -> ERASER_TOOL;
                case PICKER -> PICKER_TOOL;
                case SELECTION -> SELECTION_TOOL;
            };
            int frames = switch (tool) {
                case BRUSH, PICKER -> 5;
                case FILL -> 9;
                case ERASER -> 6;
                case SELECTION -> 15;
            };
            boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
            drawAtlas(graphics, rect, atlas, frames, this.imprintTools.frame(tool, hovered));
            if (!this.menu.modelEditable() || this.textures.oversized() && tool != ImprintCanvas.Tool.SELECTION) {
                drawDisabledOverlay(graphics, rect);
            }
            String name = tool.name().toLowerCase(Locale.ROOT);
            if (tool == ImprintCanvas.Tool.FILL && this.canvas.gradient()) {
                name = "gradient";
            } else if (tool == ImprintCanvas.Tool.SELECTION && this.canvas.selectionMode() != ImprintCanvas.SelectionMode.RECTANGLE) {
                name = this.canvas.selectionMode().name().toLowerCase(Locale.ROOT);
            }
            tooltip(rect, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.imprint." + name);
        }
        if (this.canvas.tool() == ImprintCanvas.Tool.ERASER) {
            renderEraserSlider(graphics, mouseX, mouseY);
            if (imprintReadOnly()) {
                drawDisabledOverlay(graphics, eraserSliderRect());
            }
        }
    }

    private ImprintRectangleDrag.@Nullable Handle selectionHandle(ImprintSelection selection, GuiRect page, double mouseX, double mouseY) {
        var tool = this.canvas.tool();
        if ((!this.textures.oversized() && this.canvas.hasFloating())
            || (tool == ImprintCanvas.Tool.SELECTION && this.canvas.selectionMode() != ImprintCanvas.SelectionMode.RECTANGLE)) {
            return null;
        }
        var handle = selection.hit(mouseX - this.leftPos - page.x, mouseY - this.topPos - page.y, page.width, page.height);
        if (handle != null && handle.moves() && tool != null && tool != ImprintCanvas.Tool.SELECTION) {
            return null;
        }
        return handle;
    }

    private final Map<Integer, Long> selectionCursors = new HashMap<>();
    private int selectionCursor;
    private int requestedSelectionCursor;

    private void setSelectionCursor(int shape) {
        if (this.selectionCursor == shape) {
            return;
        }
        this.selectionCursor = shape;
        long cursor = shape == 0 ? 0 : this.selectionCursors.computeIfAbsent(shape, GLFW::glfwCreateStandardCursor);
        GLFW.glfwSetCursor(this.minecraft.getWindow().getWindow(), cursor);
    }

    private void releaseSelectionCursors() {
        setSelectionCursor(0);
        this.selectionCursors.values().forEach(GLFW::glfwDestroyCursor);
        this.selectionCursors.clear();
    }

    private void renderSelectionCursor(GuiGraphics graphics, ImprintSelection selection, GuiRect page) {
        if (!this.menu.modelEditable() || !this.menu.getCarried().isEmpty() || this.imprintPanning || imprintInputPending()
            || this.textures.loading() || this.textures.pickerOpen() || this.contextMenuOpen || this.resourceFilterMenu != null) {
            return;
        }
        // 命中检测和按键事件共用亚像素坐标，最小倍率下单像素选框内部仍能显示移动指针。
        var window = this.minecraft.getWindow();
        double mouseX = toLogicalX(this.minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        double mouseY = toLogicalY(this.minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        var handle = selection.activeHandle();
        if (handle == null && this.canvas.movingSelection()) {
            this.requestedSelectionCursor = GLFW.GLFW_CROSSHAIR_CURSOR;
            return;
        }
        if (handle == null && !selection.drawing() && !this.canvas.drawing()
            && isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), mouseX, mouseY)
            && (previewAction() == null || !previewActionRect().contains(this.leftPos, this.topPos, mouseX, mouseY))) {
            handle = selectionHandle(selection, page, mouseX, mouseY);
            if (handle == null && !this.textures.oversized() && page.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                int scale = page.width / ImprintCanvas.SIZE;
                int column = (int) ((mouseX - this.leftPos - page.x) / scale);
                int row = (int) ((mouseY - this.topPos - page.y) / scale);
                if (this.canvas.canDragSelectionAt(column, row)) {
                    this.requestedSelectionCursor = GLFW.GLFW_CROSSHAIR_CURSOR;
                }
            }
        }
        if (handle != null) {
            if (handle.moves() || handle.sideX() != 0 && handle.sideY() != 0) {
                this.requestedSelectionCursor = GLFW.GLFW_CROSSHAIR_CURSOR;
            } else {
                this.requestedSelectionCursor = handle.sideX() != 0 ? GLFW.GLFW_HRESIZE_CURSOR : GLFW.GLFW_VRESIZE_CURSOR;
            }
        }
    }

    private void renderImprintScan(GuiGraphics graphics, GuiRect page, int imageX, int imageY) {
        if (this.menu.machineState() != PlasticMoldingMachineState.PROCESSING
            || this.menu.cycleFormingMode() != MoldingFormingMode.IMPRINTING || this.minecraft.level == null) {
            return;
        }
        PlasticMoldingChamberBlockEntity chamber = clientChamber();
        ImprintCycle cycle = chamber == null ? null : chamber.imprintCycle();
        if (cycle == null) {
            return;
        }
        // 界面回调给出帧间时长，光束需要与世界渲染使用同一刻内插值。
        float partialTick = this.minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        float tick = cycle.scaledTick(this.minecraft.level.getGameTime(), partialTick);
        if (!ImprintCycle.scanning(tick)) {
            return;
        }
        float top = imageY + page.height * ImprintCycle.beamTop(tick);
        float bottom = imageY + page.height * ImprintCycle.beamBottom(tick);
        int core = (int) Math.floor((top + bottom) / 2);
        int right = imageX + page.width;
        MoldingGuiGraphics.enableScissor(graphics, imageX, imageY, right, imageY + page.height);
        graphics.fillGradient(imageX, (int) Math.floor(top), right, core, 0x0067E6FF, 0x7067E6FF);
        graphics.fillGradient(imageX, core + 1, right, (int) Math.ceil(bottom), 0x7067E6FF, 0x0067E6FF);
        graphics.fill(imageX, core, right, core + 1, 0xBBD0FFFF);
        graphics.disableScissor();
    }

    private GuiRect previewActionRect() {
        return new GuiRect(VIEWPORT_X + VIEWPORT_WIDTH - 16, VIEWPORT_Y + VIEWPORT_HEIGHT - 14, 14, 12);
    }

    private enum PreviewAction {
        CLEAR, IMPORT, PLACE_SELECTION
    }

    private @Nullable PreviewAction previewAction() {
        if (imprintReadOnly()) {
            return null;
        }
        if (!this.textures.hasPreview() && !this.textures.loading()) {
            return this.menu.modelEditable() && this.canvas.hasFloating() ? PreviewAction.PLACE_SELECTION : null;
        }
        return this.menu.modelEditable() && allImprintPigments() && this.textures.canCrop() ? PreviewAction.IMPORT : PreviewAction.CLEAR;
    }

    private void renderPreviewAction(GuiGraphics graphics, int mouseX, int mouseY) {
        PreviewAction action = previewAction();
        if (action == null) {
            return;
        }
        GuiRect button = previewActionRect();
        int x = this.leftPos + button.x;
        int y = this.topPos + button.y;
        boolean hovered = button.contains(this.leftPos, this.topPos, mouseX, mouseY);
        boolean confirm = action != PreviewAction.CLEAR;
        int color = confirm ? (hovered ? 0xFF398A48 : 0xFF296637) : (hovered ? 0xFF485565 : 0xFF303944);
        graphics.fill(x, y, x + button.width, y + button.height, color);
        graphics.renderOutline(x, y, button.width, button.height, confirm ? 0xFF80CE88 : 0xFF84919D);
        graphics.drawCenteredString(this.font, confirm ? "✔" : "×", x + 7,
            y + (this.pressedPreviewAction == action && hovered ? 3 : 2), -1);
        tooltip(button, mouseX, mouseY, switch (action) {
            case IMPORT -> ImprintTextureBrowser.PREFIX + "import_selection";
            case CLEAR -> ImprintTextureBrowser.PREFIX + "clear";
            case PLACE_SELECTION -> "screen.anvilcraftplasticraft.molding.imprint.place_selection";
        });
    }

    private void renderCropDimensions(GuiGraphics graphics, int x, int y, GuiRect page, Rectangle area, Rect2i clip) {
        int left = x + (int) Math.floor((double) area.x * page.width / this.textures.width());
        int right = x + (int) Math.ceil((double) (area.x + area.width) * page.width / this.textures.width());
        int top = y + (int) Math.floor((double) area.y * page.height / this.textures.height());
        int bottom = y + (int) Math.ceil((double) (area.y + area.height) * page.height / this.textures.height());
        int minX = Math.max(clip.getX(), left);
        int maxX = Math.min(clip.getX() + clip.getWidth(), right);
        int minY = Math.max(clip.getY(), top);
        int maxY = Math.min(clip.getY() + clip.getHeight(), bottom);
        if (minX > maxX || minY > maxY) {
            return;
        }
        Rectangle above = drawCropDimension(graphics, area.width, (minX + maxX) / 2, top - 9, clip, null);
        drawCropDimension(graphics, area.height, right + 2, (minY + maxY) / 2 - 4, clip, above);
    }

    private Rectangle drawCropDimension(GuiGraphics graphics, int size, int x, int y, Rect2i clip, @Nullable Rectangle above) {
        Component number = Component.literal(Integer.toString(size)).withStyle(style -> style.withFont(STORAGE_DIGITS));
        int width = this.font.width(number) + 1;
        int labelX = Math.clamp(above == null ? x - width / 2 : x, clip.getX() + 1, clip.getX() + clip.getWidth() - width - 1);
        GuiRect action = previewActionRect();
        int maxY = clip.getY() + clip.getHeight() - 9;
        if (labelX + width > this.leftPos + action.x && labelX < this.leftPos + action.x + action.width) {
            maxY = this.topPos + action.y - 9;
        }
        Rectangle label = new Rectangle(labelX, Math.clamp(y, clip.getY(), maxY), width, 9);
        if (above != null && label.intersects(above)) {
            int below = above.y + above.height;
            label.y = below <= maxY ? below : above.y - label.height;
        }
        graphics.drawString(this.font, number, label.x, label.y, size <= ImprintCanvas.SIZE ? 0xFFFFFFFF : 0xFFFFA0A0, true);
        return label;
    }

    private ImprintCanvas.@Nullable Tool imprintToolAt(double mouseX, double mouseY) {
        for (ImprintCanvas.Tool tool : ImprintCanvas.Tool.values()) {
            if (toolRect(tool.ordinal()).contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                return tool;
            }
        }
        return null;
    }

    private GuiRect eraserSliderRect() {
        GuiRect button = toolRect(ImprintCanvas.Tool.ERASER.ordinal());
        return new GuiRect(button.x + button.width + 1, button.y + button.height / 2 - 32, 14, 64);
    }

    private void setEraserSlider(double mouseY) {
        double value = Math.clamp((this.topPos + eraserSliderRect().y + 57 - mouseY) / 51, 0, 1);
        int range = ImprintCanvas.MAX_ERASER_RADIUS - ImprintCanvas.MIN_ERASER_RADIUS;
        int radius = ImprintCanvas.MIN_ERASER_RADIUS + (int) Math.round(value * range);
        if (radius != this.canvas.eraserRadius()) {
            this.canvas.setEraserRadius(radius);
            PlasticraftGuiSounds.tick(0.95f + 0.4f * (radius - ImprintCanvas.MIN_ERASER_RADIUS) / range, 0.25f);
        }
    }

    private void renderEraserSlider(GuiGraphics graphics, int mouseX, int mouseY) {
        GuiRect rect = eraserSliderRect();
        int x = this.leftPos + rect.x;
        int y = this.topPos + rect.y;
        boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
        graphics.blit(ERASER_RADIUS, x, y, 0, 0, 14, 64, 14, 64);
        double fraction = (double) (this.canvas.eraserRadius() - ImprintCanvas.MIN_ERASER_RADIUS)
            / (ImprintCanvas.MAX_ERASER_RADIUS - ImprintCanvas.MIN_ERASER_RADIUS);
        graphics.blit(ERASER_SLIDER, x + 2, y + 55 - (int) Math.round(fraction * 51),
            hovered || this.eraserSliderDragging ? 10 : 0, 0, 10, 5, 20, 5);
        if (hovered || this.eraserSliderDragging) {
            this.hoveredControlTooltip = List.of(Component.translatable("screen.anvilcraftplasticraft.molding.imprint.radius",
                this.canvas.eraserRadius()));
        }
    }

    private boolean handleImprintClick(double mouseX, double mouseY, int button) {
        boolean editable = this.menu.modelEditable();
        boolean overViewport = isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), mouseX, mouseY);
        if (!overViewport && (button == 0 || button == 1)) {
            if (handleReleaseControlClick(mouseX, mouseY, button) || handleChamberControlClick(mouseX, mouseY, button)) {
                return true;
            }
            this.canvas.commitFloating();
        }
        if (this.canvas.tool() == ImprintCanvas.Tool.ERASER && eraserSliderRect().contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            if (button == 0 && editable) {
                this.eraserSliderDragging = true;
                setEraserSlider(mouseY);
            }
            return true;
        }
        PreviewAction action = previewAction();
        if (action != null && previewActionRect().contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            if (button == 0) {
                this.pressedPreviewAction = action;
            }
            return true;
        }
        ImprintCanvas.Tool tool = imprintToolAt(mouseX, mouseY);
        if (tool != null) {
            if (button == 1 && tool == ImprintCanvas.Tool.SELECTION) {
                this.handledImprintButton = button;
                ImprintSelection crop = this.textures.cropSelection();
                if (crop == null) {
                    this.canvas.finish();
                    this.canvas.deselect();
                } else {
                    crop.clear();
                }
                PlasticraftGuiSounds.click();
            } else if (button == 0 && editable && !imprintGestureActive()
                && (!this.textures.blocksPrint() || tool == ImprintCanvas.Tool.SELECTION)) {
                this.imprintTools.press(tool);
                PlasticraftGuiSounds.click();
            }
            return true;
        }
        if (overViewport) {
            if (button == 1 && !imprintGestureActive()) {
                this.imprintPanning = true;
                this.imprintPanMoved = false;
                this.imprintPanX = mouseX;
                this.imprintPanY = mouseY;
                return true;
            }
            if (this.textures.loading() || this.imprintPanning) {
                return true;
            }
            if (button == 0 && editable && this.menu.getCarried().isEmpty()) {
                updateImprintStroke(mouseX, mouseY, true);
            }
            return true;
        }
        return false;
    }

    private boolean clickReadOnlyImprint(double mouseX, double mouseY, int button) {
        if (isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), mouseX, mouseY)) {
            if (button == 1) {
                this.imprintPanning = true;
                this.imprintPanMoved = false;
                this.imprintPanX = mouseX;
                this.imprintPanY = mouseY;
            }
            return true;
        }
        if (this.colorPanel.contains(mouseX, mouseY) || imprintToolAt(mouseX, mouseY) != null
            || handleReleaseControlClick(mouseX, mouseY, button) || handleChamberControlClick(mouseX, mouseY, button)) {
            return true;
        }
        Slot disk = this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        if (isInsideMain(disk.x - 1, disk.y - 1, 18, 18, mouseX, mouseY)) {
            return true;
        }
        if (this.leftSearch.isVisible() && this.leftSearch.isMouseOver(mouseX, mouseY)) {
            return clickTextField(mouseX, mouseY, button);
        }
        clearSearchFocus();
        if (handleFixedControlClick(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean imprintGestureActive() {
        ImprintSelection crop = this.textures.cropSelection();
        return this.canvas.drawing() || this.canvas.movingSelection() || crop != null && crop.drawing();
    }

    private boolean imprintInputPending() {
        return this.closeAfterSync || this.canvas.awaitingAction();
    }

    private void clearPreviewForFloatingSelection() {
        if (this.canvas.hasFloating() && this.textures.hasPreview() && !this.textures.oversized()) {
            this.textures.clear();
        }
    }

    private void finishCropGesture() {
        ImprintSelection crop = this.textures.cropSelection();
        if (crop != null && crop.drawing()) {
            crop.finish();
        }
    }

    private void updateImprintStroke(double mouseX, double mouseY, boolean start) {
        ImprintSelection crop = this.textures.cropSelection();
        boolean preview = this.textures.oversized();
        ImprintViewport.Frame frame = imprintView().frame();
        double localX = mouseX - this.leftPos - viewportX();
        double localY = mouseY - this.topPos - viewportY();
        int columns = preview ? this.textures.width() : ImprintCanvas.SIZE;
        int rows = preview ? this.textures.height() : ImprintCanvas.SIZE;
        int x = frame.columnAt(localX, columns);
        int y = frame.rowAt(localY, rows);
        ImprintSelection selection = crop == null ? this.canvas.selection() : crop;
        boolean shift = Screen.hasShiftDown();
        boolean control = Screen.hasControlDown();
        if (start) {
            var handle = selectionHandle(selection, canvasRect(), mouseX, mouseY);
            if (handle != null && (!handle.moves() || crop != null)) {
                selection.beginAdjustment(handle, x, y);
                return;
            }
            if (x < 0 || y < 0 || x >= columns || y >= rows) {
                this.canvas.commitFloating();
                return;
            }
        } else if (selection.activeHandle() != null) {
            selection.drag(x, y, shift, control);
            return;
        } else if (this.canvas.movingSelection()) {
            this.canvas.drag(x, y, shift, control);
            return;
        }
        localX = Math.clamp(localX, 0, Math.nextDown((double) viewportWidth()));
        localY = Math.clamp(localY, 0, Math.nextDown((double) viewportHeight()));
        x = Math.clamp(frame.columnAt(localX, columns), 0, columns - 1);
        y = Math.clamp(frame.rowAt(localY, rows), 0, rows - 1);
        if (preview) {
            if (crop != null && this.canvas.tool() == ImprintCanvas.Tool.SELECTION) {
                if (start) {
                    crop.begin(this.canvas.selectionMode(), this.textures::pixel, x, y);
                } else {
                    crop.drag(x, y, shift, control);
                }
            }
        } else if (start) {
            this.canvas.begin(x, y);
            clearPreviewForFloatingSelection();
        } else {
            this.canvas.drag(x, y, shift, control);
        }
    }

    private boolean handleImprintKey(int key, int scanCode) {
        boolean control = Screen.hasControlDown();
        if (imprintInputPending()) {
            return true;
        }
        if (!control && key == InputConstants.KEY_X && !this.textures.pickerOpen()) {
            this.canvas.swapColors();
            return true;
        }
        if (!this.menu.modelEditable() || this.textures.loading()) {
            return false;
        }
        if (this.canvas.hasFloating()) {
            if (key == InputConstants.KEY_ESCAPE) {
                this.canvas.cancelFloating();
                return true;
            }
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                this.canvas.commitFloating();
                return true;
            }
        }
        if (!control && this.canvas.tool() == null
            && this.minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(key, scanCode))) {
            return false;
        }
        ImprintSelection crop = this.textures.cropSelection();
        if (crop != null) {
            if (!control && key == InputConstants.KEY_M) {
                if (!crop.drawing()) {
                    this.imprintTools.keyDown(key, Util.getMillis());
                }
                return true;
            }
            if (control && key == InputConstants.KEY_A && !crop.drawing()) {
                crop.all();
                return true;
            }
            return !control && (key == InputConstants.KEY_E || key == InputConstants.KEY_B
                || key == InputConstants.KEY_LALT || key == InputConstants.KEY_RALT);
        }
        if (this.canvas.movingSelection()) {
            return true;
        }
        if (!control && this.imprintTools.keyDown(key, Util.getMillis())) {
            return true;
        }
        if (this.canvas.drawing()) {
            return false;
        }
        if (key == InputConstants.KEY_DELETE) {
            this.canvas.eraseSelection();
            return true;
        }
        if (!control) {
            return false;
        }
        switch (key) {
            case InputConstants.KEY_A -> this.canvas.selectAll();
            case InputConstants.KEY_X -> executeReleaseControl(ReleaseControl.CUT);
            case InputConstants.KEY_C -> executeReleaseControl(ReleaseControl.COPY);
            case InputConstants.KEY_V -> executeReleaseControl(ReleaseControl.PASTE);
            case InputConstants.KEY_Z -> this.canvas.undo(Screen.hasShiftDown());
            case InputConstants.KEY_Y -> this.canvas.undo(true);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void renderToolButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int index = 0; index < TOOL_BUTTONS.length; index++) {
            MoldingTool tool = TOOL_BUTTONS[index];
            GuiRect rect = toolRect(index);
            boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
            drawAtlas(
                graphics,
                rect,
                toolTexture(tool),
                toolFrames(tool),
                this.toolButtons.frame(tool, hovered)
            );
            if (!this.editor.writable()) drawDisabledOverlay(graphics, rect);
            tooltip(rect, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.tool." + TOOL_NAMES[index]);
        }
    }

    private void renderElementList(GuiGraphics graphics, int mouseX, int mouseY) {
        List<SceneObject> objects = sceneObjects();
        int entryCount = objects.size() + 1;
        clampElementScrollRow(entryCount);
        int first = this.elementScrollRow * 2;
        for (int index = 0; index < 4; index++) {
            int objectIndex = first + index;
            GuiRect rect = new GuiRect(268 + index % 2 * 32, 82 + index / 2 * 23, 32, 23);
            if (objectIndex >= entryCount) continue;
            if (objectIndex == objects.size()) {
                renderCreateCubeButton(graphics, rect, mouseX, mouseY);
                continue;
            }
            SceneObject object = objects.get(objectIndex);
            boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
            boolean selected = this.editor.selection().contains(object.id());
            int frame = object.element() ? selected ? 2 : hovered ? 1 : 0 : selected ? 1 : 0;
            drawAtlas(
                graphics,
                rect,
                object.element() ? CUBE_BUTTON : BUTTON_32_23_2,
                object.element() ? 3 : 2,
                frame
            );
            String name = this.font.plainSubstrByWidth(object.name(), 28);
            graphics.drawCenteredString(
                this.font,
                name,
                this.leftPos + rect.x + rect.width / 2,
                this.topPos + rect.y + (object.element() ? 7 : 3),
                object.element() ? 0xFFFFFFFF : 0xFFE8E8E8
            );
            if (!object.element()) {
                graphics.drawCenteredString(
                    this.font,
                    object.kind(),
                    this.leftPos + rect.x + rect.width / 2,
                    this.topPos + rect.y + 13,
                    0xFFB6B6B6
                );
            }
            if (hovered) {
                this.hoveredControlTooltip = object.element()
                    ? List.of(
                        Component.literal(object.name()),
                        Component.translatable(
                            object.visible()
                                ? "screen.anvilcraftplasticraft.molding.element.visible"
                                : "screen.anvilcraftplasticraft.molding.element.hidden"
                        ),
                        Component.translatable(
                            object.locked()
                                ? "screen.anvilcraftplasticraft.molding.element.locked"
                                : "screen.anvilcraftplasticraft.molding.element.unlocked"
                        )
                    )
                    : List.of(Component.translatable(
                        "screen.anvilcraftplasticraft.molding.element.tooltip",
                        object.name(),
                        Component.translatable(object.typeKey())
                    ));
            }
        }
        int handleX = elementScrollbarHandleX();
        int handleY = elementScrollbarHandleY(entryCount);
        boolean handleHovered = new GuiRect(
            handleX,
            handleY,
            ELEMENT_SCROLL_HANDLE_WIDTH,
            ELEMENT_SCROLL_HANDLE_HEIGHT
        ).contains(this.leftPos, this.topPos, mouseX, mouseY);
        graphics.blit(
            ELEMENT_SCROLL_HANDLE,
            this.leftPos + handleX,
            this.topPos + handleY,
            handleHovered ? ELEMENT_SCROLL_HANDLE_WIDTH : 0,
            0,
            ELEMENT_SCROLL_HANDLE_WIDTH,
            ELEMENT_SCROLL_HANDLE_HEIGHT,
            ELEMENT_SCROLL_HANDLE_TEXTURE_WIDTH,
            ELEMENT_SCROLL_HANDLE_HEIGHT
        );
    }

    private void renderCreateCubeButton(GuiGraphics graphics, GuiRect rect, int mouseX, int mouseY) {
        renderReleaseControl(
            graphics,
            ReleaseControl.NEW_CUBE,
            rect,
            NEW_CUBE_BUTTON,
            mouseX,
            mouseY
        );
        tooltip(rect, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.context.new_cube");
    }

    private void renderReleaseControl(
        GuiGraphics graphics,
        ReleaseControl control,
        GuiRect rect,
        ResourceLocation texture,
        int mouseX,
        int mouseY
    ) {
        boolean enabled = releaseControlEnabled(control);
        boolean pressed = enabled
            && this.pressedReleaseControl == control
            && rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
        drawThreeFrameAtlas(graphics, rect, texture, pressed, enabled, mouseX, mouseY);
    }

    private void renderMainControls(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        GuiRect type = new GuiRect(9, 114, 16, 16);
        renderCategoryControl(graphics, type, mouseX, mouseY);
        if (type.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.type"));
            MoldingProductTypes.get(selectedProductType())
                .ifPresent(productType -> lines.add(Component.translatable(productType.translationKey())));
            if (missingPrintingComponent()) {
                lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.high_precision_requires_component")
                    .withStyle(ChatFormatting.RED));
            }
            currentTypeValidation().filter(validation -> !validation.valid() && !typeOverrideActive())
                .ifPresent(validation -> lines.addAll(typeValidationTooltip(validation)));
            this.hoveredControlTooltip = List.copyOf(lines);
        }

        GuiRect undo = new GuiRect(269, 136, 16, 16);
        GuiRect copy = new GuiRect(287, 136, 16, 16);
        GuiRect cut = new GuiRect(305, 136, 16, 16);
        final GuiRect paste = new GuiRect(323, 136, 16, 16);
        renderReleaseControl(graphics, ReleaseControl.UNDO, undo, UNDO_BUTTON, mouseX, mouseY);
        renderReleaseControl(graphics, ReleaseControl.COPY, copy, COPY_BUTTON, mouseX, mouseY);
        renderReleaseControl(graphics, ReleaseControl.CUT, cut, CUT_BUTTON, mouseX, mouseY);
        renderReleaseControl(graphics, ReleaseControl.PASTE, paste, PASTE_BUTTON, mouseX, mouseY);
        tooltip(undo, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.undo");
        tooltip(copy, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.copy");
        tooltip(cut, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.cut");
        tooltip(paste, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.paste");

        PlasticMoldingChamberBlockEntity chamber = clientChamber();
        FluidStack staging = chamber == null ? FluidStack.EMPTY : chamber.stagingFluid();
        observeResourcePulse();
        boolean creative = creativeOverrideActive();
        for (int index = 0; index < RESOURCE_FRAMES.length; index++) {
            MoldingResourceEffects effects = this.resourceEffects[index];
            effects.update(resourceStack(index), staging);
            GuiRect frame = RESOURCE_FRAMES[index];
            effects.drawChannel(graphics, this.leftPos + frame.x, this.topPos + frame.y, this.leftPos + FLUID_FRAME.x + FLUID_FRAME.width);
        }
        drawBattery(graphics, creative);
        renderLockControl(graphics, mouseX, mouseY, partialTick);
        this.modeRoller.render(graphics, this.leftPos, this.topPos, this.layoutTransform);
        if (MoldingModeRoller.contains(mouseX - this.leftPos, mouseY - this.topPos)) {
            this.hoveredControlTooltip = List.of(
                Component.translatable("screen.anvilcraftplasticraft.molding.mode." + this.modeRoller.mode().getSerializedName()),
                Component.translatable("screen.anvilcraftplasticraft.molding.mode_roller_hint")
            );
        }
        renderStagingTank(graphics, chamber, mouseX, mouseY);
        int resource = resourceIndexAt(mouseX, mouseY);
        if (resource >= 0 && this.resourceFilterMenu == null && resourceStack(resource).isEmpty()) {
            tooltip(RESOURCE_FRAMES[resource], mouseX, mouseY, "screen.anvilcraftplasticraft.molding.resource_slot.menu_hint");
        }
        renderDiskControls(graphics, mouseX, mouseY);

        GuiRect model = new GuiRect(324, 171, 16, 16);
        renderModelControl(graphics, model, mouseX, mouseY);
    }

    private void renderLockControl(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        GuiRect rect = OPERATE_RECT;
        boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
        boolean enabled = chamberControlEnabled(ChamberControl.OPERATE, null);
        boolean pressed = enabled && isChamberControlPressed(ChamberControl.OPERATE, rect, mouseX, mouseY);
        boolean editable = this.menu.machineState() == PlasticMoldingMachineState.EDITABLE;
        boolean oversized = editable && !modelFitsCurrentWorkspace() && !creativeOverrideActive();
        int stateFrame = !editable ? 2 : oversized ? 0 : this.lockConfirmation != null ? 1 : 0;
        int interactionFrame = pressed ? 2 : hovered && enabled ? 1 : 0;
        this.operateButton.render(graphics, this.leftPos + rect.x, this.topPos + rect.y, stateFrame * 3 + interactionFrame);
        if (!enabled) {
            drawDisabledOverlay(graphics, rect);
        }
        boolean alloy = (this.menu.typeOverrideCommitted() && !this.menu.creativeOverrideLocked())
            || PlasticMoldingChamberBlockEntity.isMultiphaseTranscendium(resourceStack(0))
            || PlasticMoldingChamberBlockEntity.isMultiphaseTranscendium(resourceStack(1));
        MoldingResourceEffects.drawOperate(graphics, this.leftPos + rect.x, this.topPos + rect.y,
            creativeOverrideActive(), alloy, processingSpeedMultiplier());
        for (int index = 0; index < this.resourceEffects.length; index++) {
            this.resourceEffects[index].drawButtonPulse(graphics, this.leftPos + rect.x + (index == 0 ? 10 : 59),
                this.topPos + rect.y + rect.height - 1);
        }
        if (hovered) {
            List<Component> lines = new ArrayList<>();
            Optional<MoldingTypeValidation> typeValidation = currentTypeValidation()
                .filter(validation -> !validation.valid() && !typeOverrideActive());
            if (this.menu.printingDischargeOpen()) {
                lines.add(Component.translatable(
                    "message.anvilcraftplasticraft.molding.printing_output_pending"
                ).withStyle(ChatFormatting.YELLOW));
            } else if (editable && missingPrintingComponent()) {
                lines.add(Component.translatable(
                    "screen.anvilcraftplasticraft.molding.high_precision_requires_component"
                ).withStyle(ChatFormatting.RED));
            } else if (oversized) {
                lines.add(Component.translatable(workspaceLimitMessageKey())
                    .withStyle(ChatFormatting.RED));
            } else if (editable && typeValidation.isPresent()) {
                lines.addAll(typeValidationTooltip(typeValidation.orElseThrow()));
            } else {
                String tooltipKey = !editable
                    ? "screen.anvilcraftplasticraft.molding.unlock"
                    : this.lockConfirmation != null
                        ? "screen.anvilcraftplasticraft.molding.lock_confirm"
                        : "screen.anvilcraftplasticraft.molding.lock";
                lines.add(Component.translatable(tooltipKey));
            }
            if (editable && this.lockConfirmation != null && typeValidation.isEmpty()
                && modelFitsCurrentWorkspace()
                && this.menu.formingMode() == MoldingFormingMode.CASTING) {
                lines.add(Component.translatable(
                    "screen.anvilcraftplasticraft.molding.clay_lock_status",
                    this.menu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getItem().getCount(),
                    currentClayRequirement()
                ));
            }
            this.hoveredControlTooltip = List.copyOf(lines);
        }
    }

    private void observeResourcePulse() {
        for (int index = 0; index < this.resourceEffects.length; index++) {
            if (this.seenResourceEffectPulse[index] < 0) {
                this.seenResourceEffectPulse[index] = this.menu.initialResourceEffectPulse(index);
            }
            int pulse = this.menu.resourceEffectPulse(index);
            if (this.seenResourceEffectPulse[index] >= 0 && pulse >= 0 && pulse != this.seenResourceEffectPulse[index]) {
                this.resourceEffects[index].startPulse(MoldingResourceFilter.fromProtocolId(this.menu.resourceEffectKind(index)));
                this.seenResourceEffectPulse[index] = pulse;
            }
        }
    }

    private void drawBattery(GuiGraphics graphics, boolean creative) {
        int x = this.leftPos + 9;
        int y = this.topPos + 3;
        graphics.fill(x, y, x + 14, y + 7, 0xFF000000);
        graphics.fill(x + 14, y + 2, x + 16, y + 5, 0xFF000000);

        int width = 12;
        int energy = this.menu.energyStored();
        int filledWidth = creative ? width : energy <= 0 ? 0
            : Math.clamp(Math.round((float) energy / MoldingPowerBridge.capacity() * width), 1, width);
        int left = x + 1;
        int top = y + 1;
        graphics.fill(left, top, left + width, top + 5, creative ? 0xFF20002E : 0xFF300000);
        if (filledWidth > 0) {
            graphics.fill(left, top, left + filledWidth, top + 5, creative ? 0xFF5B007D : 0xFF660000);
        }
        int[] empty = creative ? EMPTY_CREATIVE_STRIPE : EMPTY_FE_STRIPE;
        int[] filled = creative ? FILLED_CREATIVE_STRIPE : FILLED_FE_STRIPE;
        for (int column = 1; column < width; column += 2) {
            int[] stripe = column < filledWidth ? filled : empty;
            for (int row = 0; row < stripe.length; row++) {
                graphics.fill(left + column, top + row, left + column + 1, top + row + 1, stripe[row]);
            }
        }

        MoldingResourceFilter first = this.resourceEffects[0].activePulse();
        MoldingResourceFilter second = this.resourceEffects[1].activePulse();
        boolean high = first == MoldingResourceFilter.SUPER_CAPACITOR || second == MoldingResourceFilter.SUPER_CAPACITOR;
        if (high || first == MoldingResourceFilter.CAPACITOR || second == MoldingResourceFilter.CAPACITOR || this.menu.gridCharging()) {
            long now = Util.getMillis();
            int color = high ? 0x5CEEFF : 0xFFD84D;
            int glint = FastColor.ARGB32.color(120 + (int) (60 * (1 + Math.sin(now / 110d))), color);
            int sweep = left + (int) (now / (high ? 30 : 45) % width);
            graphics.fill(sweep, y - 1, sweep + 1, y, glint);
            graphics.fill(sweep, top + 1, sweep + 1, top + 4, FastColor.ARGB32.color(195, color));
        }
    }

    private List<MeltBand> meltBands(@Nullable PlasticMoldingChamberBlockEntity chamber) {
        MeltLayers layers = chamber == null ? MeltLayers.EMPTY : chamber.stagingLayers();
        MeltLayers limits = chamber == null ? MeltLayers.EMPTY : chamber.meltLimits();
        boolean clay = !this.menu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getItem().isEmpty();
        if (layers == this.gaugeLayers && limits == this.gaugeLimits && clay == this.gaugeClay) {
            return this.gaugeBands;
        }
        this.gaugeLayers = layers;
        this.gaugeLimits = limits;
        this.gaugeClay = clay;
        List<MeltBand> bands = new ArrayList<>();
        int left = FLUID_CONTENTS.x;
        int bottom = FLUID_CONTENTS.y + FLUID_CONTENTS.height - (clay ? CLAY_STRIP : 0);
        for (int i = 0; i < limits.size(); i++) {
            if (layers.amount(limits.color(i)) == 0) {
                int slot = bands.size();
                GuiRect marker = new GuiRect(left + 1 + (slot % 8) * 3, FLUID_CONTENTS.y + (slot / 8) * 4, 3, 4);
                bands.add(new MeltBand(marker, limits.get(i), 0, limits.amountAt(i)));
            }
        }
        int height = bottom - FLUID_CONTENTS.y - Math.ceilDiv(bands.size(), 8) * 4;
        int capacity = PlasticMoldingChamberBlockEntity.STAGING_TANK_CAPACITY;
        int filled = Math.max(layers.size(), Math.ceilDiv(layers.amount() * height, capacity));
        int used = 0;
        int amount = 0;
        for (int i = 0; i < layers.size(); i++) {
            amount += layers.amountAt(i);
            // 累计取整并给其余颜色各留一个像素，使极少的余料也能单独选中。
            int top = Math.clamp(Math.round((float) amount * filled / layers.amount()), used + 1, filled - layers.size() + i + 1);
            GuiRect band = new GuiRect(left, bottom - top, FLUID_CONTENTS.width, top - used);
            bands.add(new MeltBand(band, layers.get(i), layers.amountAt(i), limits.amount(layers.color(i))));
            used = top;
        }
        this.gaugeBands = List.copyOf(bands);
        return this.gaugeBands;
    }

    private @Nullable MeltBand hoveredMelt(double mouseX, double mouseY) {
        for (MeltBand band : meltBands(clientChamber())) {
            if (band.area().contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                return band;
            }
        }
        return null;
    }

    private record MeltBand(GuiRect area, FluidStack fluid, int amount, int limit) {
        private DyeColor color() {
            return PlasticMeltColor.get(this.fluid);
        }
    }

    private void renderStagingTank(GuiGraphics graphics, @Nullable PlasticMoldingChamberBlockEntity chamber,
                                   int mouseX, int mouseY) {
        int capacity = PlasticMoldingChamberBlockEntity.STAGING_TANK_CAPACITY;
        int clayCount = this.menu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT).getItem().getCount();
        int fluidAmount = this.menu.stagingFluidAmount();
        int bottom = this.topPos + FLUID_CONTENTS.y + FLUID_CONTENTS.height;
        if (clayCount > 0) {
            TextureAtlasSprite clay = this.minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.withDefaultNamespace("block/clay"));
            renderTankLayer(graphics, bottom, CLAY_STRIP, clay, -1);
        }
        MeltBand selected = null;
        for (MeltBand band : meltBands(chamber)) {
            GuiRect area = band.area();
            int x = this.leftPos + area.x;
            int y = this.topPos + area.y;
            if (band.amount() == 0) {
                graphics.fill(x, y, x + area.width - 1, y + area.height - 1, PlasticMeltColor.tint(band.color()) | 0xFF000000);
            } else {
                TextureAtlasSprite melt = this.minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(IClientFluidTypeExtensions.of(band.fluid().getFluid()).getStillTexture(band.fluid()));
                int tint = IClientFluidTypeExtensions.of(band.fluid().getFluid()).getTintColor(band.fluid());
                renderTankLayer(graphics, y + area.height, area.height, melt, (tint >>> 24) == 0 ? tint | 0xFF000000 : tint);
                if (band.limit() > 0) {
                    graphics.fill(x + area.width - 2, y, x + area.width, y + area.height, 0xFFFFCB4A);
                }
            }
            if (area.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                selected = band;
                graphics.fill(x, y, x + area.width, y + area.height, 0x66FFFFFF);
                graphics.renderOutline(x, y, area.width, area.height, 0xD0FFFFFF);
            }
        }
        boolean hovered = FLUID_FRAME.contains(this.leftPos, this.topPos, mouseX, mouseY);
        if (hovered) {
            List<Component> lines = new ArrayList<>();
            if (selected != null) {
                var material = PlasticMaterial.fromMelt(selected.fluid()).orElseThrow();
                lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.melt_layer",
                    Component.translatable("color.minecraft." + selected.color().getName()),
                    Component.translatable("material.anvilcraftplasticraft." + material.key()), selected.amount()));
                boolean canLock = this.menu.writable() && !imprintReadOnly() && this.menu.getCarried().isEmpty();
                if (selected.limit() > 0) {
                    String key = canLock
                        ? "screen.anvilcraftplasticraft.molding.melt_locked"
                        : "screen.anvilcraftplasticraft.molding.melt_limit";
                    lines.add(Component.translatable(key, selected.limit()).withStyle(ChatFormatting.GOLD));
                } else if (canLock) {
                    lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.melt_lock").withStyle(ChatFormatting.GRAY));
                }
            }
            lines.add(Component.translatable(
                "screen.anvilcraftplasticraft.molding.fluid_staging",
                fluidAmount,
                capacity
            ));
            boolean details = Screen.hasShiftDown();
            int clayLimit = displayedResourceLimit(CLAY_LIMIT_INDEX);
            if (details || clayCount > 0 || clayLimit != PlasticMoldingChamberBlockEntity.DEFAULT_CLAY_LIMIT
                || this.menu.getCarried().is(Items.CLAY_BALL)) {
                lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.clay_balls", clayCount, clayLimit));
            }
            boolean printing = displayedFormingMode() == MoldingFormingMode.PRINTING;
            if (!printing && this.menu.requiredClayBalls() > 0) {
                lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.molded_clay",
                    this.menu.moldedClayBalls(), this.menu.requiredClayBalls()));
            }
            if (details || this.menu.batchFluidAmount() > 0) {
                lines.add(Component.translatable(
                    printing
                        ? "screen.anvilcraftplasticraft.molding.fluid_printing_component"
                        : "screen.anvilcraftplasticraft.molding.fluid_batch",
                    this.menu.batchFluidAmount(),
                    this.menu.batchFluidCapacity()
                ));
            }
            if (details) {
                lines.add(Component.translatable(
                    printing
                        ? "screen.anvilcraftplasticraft.molding.printing_transfer_rate"
                        : "screen.anvilcraftplasticraft.molding.pump_rate",
                    pumpRate(printing)
                ));
                if (printing) {
                    lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.printing_consumption_rate",
                        PlasticMoldingChamberBlockEntity.PRINTING_CONSUMPTION_RATE * processingSpeedMultiplier()));
                }
            }
            if (this.willCurrentResultDowngrade()) {
                lines.add(Component.translatable("screen.anvilcraftplasticraft.molding.partial_downgrade")
                    .withStyle(ChatFormatting.RED));
            }
            appendResourceWaitReason(lines);
            this.hoveredControlTooltip = List.copyOf(lines);
        }
    }

    private Rect2i panelBounds() {
        if (this.expandedEditor) {
            return this.layoutTransform.screenBounds(0, 0, this.workspaceLayout.width(), this.workspaceLayout.height());
        }
        return this.layoutTransform.screenBounds(this.leftPos, this.topPos, LOGICAL_WIDTH, LOGICAL_HEIGHT);
    }

    public int screenMouseX() {
        return this.screenMouseX;
    }

    public int screenMouseY() {
        return this.screenMouseY;
    }

    @Override
    public int getGuiLeft() {
        return panelBounds().getX();
    }

    @Override
    public int getGuiTop() {
        return panelBounds().getY();
    }

    @Override
    public int getXSize() {
        return panelBounds().getWidth();
    }

    @Override
    public int getYSize() {
        return panelBounds().getHeight();
    }

    public Rect2i slotBounds(Slot slot) {
        return this.layoutTransform.screenBounds(this.leftPos + slot.x, this.topPos + slot.y, 16, 16);
    }

    private int resourceIndexAt(double x, double y) {
        for (int index = 0; index < RESOURCE_FRAMES.length; index++) {
            if (RESOURCE_FRAMES[index].contains(this.leftPos, this.topPos, x, y)) {
                return index;
            }
        }
        return -1;
    }

    private boolean hasRequestedResourceLimit() {
        for (int requested : this.requestedResourceLimit) {
            if (requested != 0) {
                return true;
            }
        }
        return false;
    }

    private int displayedResourceLimit(int index) {
        return this.requestedResourceLimit[index] == 0 ? actualResourceLimit(index) : this.requestedResourceLimit[index];
    }

    private int actualResourceLimit(int index) {
        return index == CLAY_LIMIT_INDEX ? this.menu.clayLimit() : this.menu.resourceLimit(index);
    }

    private void appendResourceWaitReason(List<Component> lines) {
        MoldingWaitReason reason = this.menu.waitReason();
        if (reason == MoldingWaitReason.NONE || reason == MoldingWaitReason.PROCESS_READY) return;
        lines.add(waitReasonText(reason).copy().withStyle(ChatFormatting.YELLOW));
    }

    private boolean willCurrentResultDowngrade() {
        if (this.editor.isDragging() || imprinting() || displayedFormingMode() == MoldingFormingMode.PRINTING
            || this.menu.batchFluidAmount() < PlasticMoldingChamberBlockEntity.MINIMUM_PROCESS_MELT
            || MoldingProductTypes.NORMAL_ID.equals(this.editor.model().requestedType())
            || typeOverrideActive()) {
            return false;
        }
        EditableMoldingModel model = this.editor.model();
        int melt = this.menu.batchFluidAmount();
        if (this.cachedDowngradeModel == model && this.cachedDowngradeMelt == melt) {
            return this.cachedDowngrade;
        }
        BakedMoldingModel baked = this.cachedSceneModel == model ? this.cachedBaked : null;
        if (baked == null) {
            try {
                baked = MoldingModelBaker.bake(model);
            } catch (RuntimeException ignored) {
                return false;
            }
        }
        boolean downgraded;
        try {
            downgraded = MoldingProductPreview.evaluate(
                model,
                baked,
                melt
            ).downgraded();
        } catch (RuntimeException ignored) {
            downgraded = false;
        }
        this.cachedDowngradeModel = model;
        this.cachedDowngradeMelt = melt;
        this.cachedDowngrade = downgraded;
        return downgraded;
    }

    private void renderTankLayer(GuiGraphics graphics, int bottom, int fluidHeight, TextureAtlasSprite sprite, int tint) {
        final float red = (tint >> 16 & 0xFF) / 255.0F;
        final float green = (tint >> 8 & 0xFF) / 255.0F;
        final float blue = (tint & 0xFF) / 255.0F;
        float alpha = (tint >>> 24) / 255.0F;
        if (alpha == 0.0F) alpha = 1.0F;
        int left = this.leftPos + FLUID_CONTENTS.x;
        final int right = left + FLUID_CONTENTS.width;
        final int top = bottom - fluidHeight;
        int spriteWidth = sprite.contents().width();
        int spriteHeight = sprite.contents().height();
        int atlasWidth = Math.max(1, Math.round(spriteWidth / (sprite.getU1() - sprite.getU0())));
        int atlasHeight = Math.max(1, Math.round(spriteHeight / (sprite.getV1() - sprite.getV0())));
        // 图集为精灵留有扩边，实际流体帧从 UV 原点开始。
        float spriteX = sprite.getU0() * atlasWidth;
        float spriteY = sprite.getV0() * atlasHeight;

        // 手工裁切边缘纹理块，避免先换算到屏幕整数坐标后再裁剪造成像素偏移
        GlStateBackup previousState = new GlStateBackup();
        RenderSystem.backupGlState(previousState);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(red, green, blue, alpha);
        try {
            for (int tileY = bottom - 16; tileY > top - 16; tileY -= 16) {
                int drawTop = Math.max(tileY, top);
                int drawBottom = Math.min(tileY + 16, bottom);
                int sourceTop = Math.round((drawTop - tileY) * spriteHeight / 16.0F);
                int sourceBottom = Math.round((drawBottom - tileY) * spriteHeight / 16.0F);
                for (int tileX = left; tileX < right; tileX += 16) {
                    int drawRight = Math.min(tileX + 16, right);
                    int sourceRight = Math.round((drawRight - tileX) * spriteWidth / 16.0F);
                    graphics.blit(
                        sprite.atlasLocation(),
                        tileX,
                        drawTop,
                        drawRight - tileX,
                        drawBottom - drawTop,
                        sprite.getX(),
                        sprite.getY() + sourceTop,
                        sourceRight,
                        sourceBottom - sourceTop,
                        atlasWidth,
                        atlasHeight
                    );
                }
            }
        } finally {
            graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.restoreGlState(previousState);
        }
    }

    private static int interpolateColor(int from, int to, int numerator, int denominator) {
        int clampedNumerator = Math.clamp(numerator, 0, denominator);
        int alpha = interpolateChannel(from >>> 24, to >>> 24, clampedNumerator, denominator);
        int red = interpolateChannel(from >> 16 & 0xFF, to >> 16 & 0xFF, clampedNumerator, denominator);
        int green = interpolateChannel(from >> 8 & 0xFF, to >> 8 & 0xFF, clampedNumerator, denominator);
        int blue = interpolateChannel(from & 0xFF, to & 0xFF, clampedNumerator, denominator);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int interpolateChannel(int from, int to, int numerator, int denominator) {
        return (from * (denominator - numerator) + to * numerator + denominator / 2) / denominator;
    }

    private @Nullable PlasticMoldingChamberBlockEntity clientChamber() {
        if (this.minecraft.level == null) return null;
        return this.minecraft.level.getBlockEntity(this.menu.chamberPos())
            instanceof PlasticMoldingChamberBlockEntity chamber ? chamber : null;
    }

    private int processingSpeedMultiplier() {
        return PlasticMoldingChamberBlockEntity.processingSpeedMultiplier(resourceStack(0), resourceStack(1));
    }

    private int pumpRate(boolean printing) {
        int rate = printing ? PlasticMoldingChamberBlockEntity.PRINTING_PUMP_RATE : PlasticMoldingChamberBlockEntity.MOLDING_PUMP_RATE;
        return rate * processingSpeedMultiplier();
    }

    private Component waitReasonText(MoldingWaitReason reason) {
        if (reason == MoldingWaitReason.PUMPING) {
            boolean printing = displayedFormingMode() == MoldingFormingMode.PRINTING;
            return Component.translatable(
                printing
                    ? "screen.anvilcraftplasticraft.molding.wait.pumping_printing_component"
                    : "screen.anvilcraftplasticraft.molding.wait.pumping",
                pumpRate(printing)
            );
        }
        return Component.translatable(
            "screen.anvilcraftplasticraft.molding.wait." + reason.name().toLowerCase(Locale.ROOT)
        );
    }

    private void renderOverlays(GuiGraphics graphics, int mouseX, int mouseY) {
        if (this.leftOverlayOpen) {
            List<MoldingProductType> types = filteredProductTypes();
            clampTypeScroll(types.size());
            for (int row = 0; row < CATEGORY_VISIBLE_ROWS; row++) {
                int index = this.typeScrollRow + row;
                if (index >= types.size()) break;
                MoldingProductType type = types.get(index);
                GuiRect entry = categoryEntryRect(row);
                boolean selected = type.id().equals(selectedProductType());
                drawThreeFrameAtlas(
                    graphics,
                    entry,
                    CATEGORY_ENTRY_BUTTON,
                    selected,
                    this.editor.writable() && !imprintReadOnly() && imprinting() == MoldingProductTypes.isImprint(type.id()),
                    mouseX,
                    mouseY
                );
                renderItemIcon(
                    graphics,
                    typeIcon(type.id()),
                    entry.x + 2,
                    entry.y + 2,
                    10
                );
                String label = marqueeLabel(
                    Component.translatable(type.translationKey()).getString(),
                    35
                );
                graphics.drawString(
                    this.font,
                    label,
                    this.leftPos + entry.x + 15,
                    this.topPos + entry.y + 3,
                    selected ? 0xFFFFFFFF : 0xFFF0F0F0,
                    false
                );
                tooltip(entry, mouseX, mouseY, type.translationKey());
            }
            renderTypeScrollbar(graphics, types.size(), mouseX, mouseY);
        }
        if (this.rightOverlayOpen && !imprintReadOnly()) {
            if (imprinting()) {
                renderTextureFiles(graphics, mouseX, mouseY);
            } else {
                renderBlueprintOverlay(graphics, mouseX, mouseY);
            }
        }
    }

    private static GuiRect categoryEntryRect(int row) {
        if (row < 0 || row >= CATEGORY_VISIBLE_ROWS) {
            throw new IllegalArgumentException("Category row is outside the list");
        }
        return new GuiRect(
            CATEGORY_LIST_RECT.x,
            CATEGORY_LIST_RECT.y + row * CATEGORY_ENTRY_HEIGHT,
            CATEGORY_LIST_RECT.width,
            CATEGORY_ENTRY_HEIGHT
        );
    }

    private List<MoldingProductType> filteredProductTypes() {
        String query = this.leftSearch == null ? "" : this.leftSearch.getValue().trim().toLowerCase(Locale.ROOT);
        return MoldingProductTypes.values().stream()
            .filter(MoldingProductType::selectable)
            .filter(type -> query.isEmpty()
                || Component.translatable(type.translationKey()).getString().toLowerCase(Locale.ROOT).contains(query)
                || type.id().toString().toLowerCase(Locale.ROOT).contains(query))
            .sorted(Comparator.comparing(type -> imprinting() && !MoldingProductTypes.isImprint(type.id())))
            .toList();
    }

    private void renderTypeScrollbar(GuiGraphics graphics, int itemCount, int mouseX, int mouseY) {
        int handleY = typeScrollbarHandleY(itemCount);
        GuiRect handle = new GuiRect(
            CATEGORY_SCROLL_TRACK_X,
            handleY,
            CATEGORY_SCROLL_HANDLE_WIDTH,
            CATEGORY_SCROLL_HANDLE_HEIGHT
        );
        boolean hovered = typeMaxScroll(itemCount) > 0
            && handle.contains(this.leftPos, this.topPos, mouseX, mouseY);
        graphics.blit(
            BLUEPRINT_SCROLL_HANDLE,
            this.leftPos + handle.x,
            this.topPos + handle.y,
            hovered ? CATEGORY_SCROLL_HANDLE_WIDTH : 0,
            0,
            CATEGORY_SCROLL_HANDLE_WIDTH,
            CATEGORY_SCROLL_HANDLE_HEIGHT,
            BLUEPRINT_SCROLL_HANDLE_TEXTURE_WIDTH,
            CATEGORY_SCROLL_HANDLE_HEIGHT
        );
    }

    private void renderDiskControls(GuiGraphics graphics, int mouseX, int mouseY) {
        GuiRect load = new GuiRect(265, 162, 16, 16);
        GuiRect store = new GuiRect(265, 180, 16, 16);
        if (imprinting()) {
            drawThreeFrameAtlas(graphics, load, LOAD_BUTTON, isChamberControlPressed(ChamberControl.DISK_LOAD, load, mouseX, mouseY),
                chamberControlEnabled(ChamberControl.DISK_LOAD, null), mouseX, mouseY);
            drawThreeFrameAtlas(graphics, store, SAVE_BUTTON, isChamberControlPressed(ChamberControl.DISK_STORE, store, mouseX, mouseY),
                chamberControlEnabled(ChamberControl.DISK_STORE, null), mouseX, mouseY);
            tooltip(load, mouseX, mouseY, ImprintTextureBrowser.PREFIX + (this.textures.hasPreview() ? "apply" : "load_disk"));
            tooltip(store, mouseX, mouseY, ImprintTextureBrowser.PREFIX + (diskStack().isEmpty() ? "export_png" : "export_disk"));
            return;
        }
        ItemStack disk = diskStack();
        boolean hasDisk = MoldingBlueprintDisk.isStructureDisk(disk);
        boolean hasBlueprint = diskModel(disk).isPresent();
        drawThreeFrameAtlas(
            graphics,
            load,
            LOAD_BUTTON,
            isChamberControlPressed(ChamberControl.DISK_LOAD, load, mouseX, mouseY),
            hasBlueprint,
            mouseX,
            mouseY
        );
        drawThreeFrameAtlas(
            graphics,
            store,
            SAVE_BUTTON,
            isChamberControlPressed(ChamberControl.DISK_STORE, store, mouseX, mouseY),
            hasDisk,
            mouseX,
            mouseY
        );
        if (load.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.hoveredControlTooltip = List.of(Component.translatable(
                !hasDisk
                    ? "screen.anvilcraftplasticraft.molding.disk.missing"
                    : hasBlueprint
                        ? "screen.anvilcraftplasticraft.molding.disk.load"
                        : "screen.anvilcraftplasticraft.molding.disk.invalid"
            ));
        } else if (store.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.hoveredControlTooltip = List.of(Component.translatable(
                !hasDisk
                    ? "screen.anvilcraftplasticraft.molding.disk.missing"
                    : "screen.anvilcraftplasticraft.molding.disk.store"
            ));
        }
    }

    private void renderModelControl(GuiGraphics graphics, GuiRect rect, int mouseX, int mouseY) {
        GuiRect contents = renderPanelControl(
            graphics,
            ChamberControl.MODEL,
            rect,
            MODEL_BUTTON,
            this.rightOverlayOpen,
            mouseX,
            mouseY
        );
        if (imprinting()) {
            if (chamberControlEnabled(ChamberControl.MODEL, null)) {
                ImprintTextureBrowser.rainbow(graphics, this.leftPos + contents.x, this.topPos + contents.y,
                    contents.width, contents.height);
            } else {
                graphics.fill(this.leftPos + rect.x, this.topPos + rect.y, this.leftPos + rect.x + rect.width,
                    this.topPos + rect.y + rect.height, 0x88404040);
            }
            tooltip(rect, mouseX, mouseY, ImprintTextureBrowser.PREFIX + (allImprintPigments() ? "search" : "locked"));
            return;
        }
        MoldingOrientationCubeRenderer.render(
            graphics,
            viewportTransform(),
            this.leftPos + contents.x,
            this.topPos + contents.y,
            contents.width,
            contents.height
        );
        tooltip(rect, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.json");
    }

    private GuiRect renderPanelControl(
        GuiGraphics graphics,
        ChamberControl control,
        GuiRect rect,
        ResourceLocation texture,
        boolean open,
        int mouseX,
        int mouseY
    ) {
        boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
        boolean pressed = isChamberControlPressed(control, rect, mouseX, mouseY);
        int frame;
        if (pressed) {
            frame = 2;
        } else if (open && !hovered) {
            frame = 3;
        } else {
            frame = hovered ? 1 : 0;
        }
        drawAtlas(graphics, rect, texture, 4, frame);
        return new GuiRect(rect.x + 2, rect.y + 2 + (pressed ? 1 : 0), 12, 10);
    }

    private void renderCategoryControl(GuiGraphics graphics, GuiRect rect, int mouseX, int mouseY) {
        GuiRect contents = renderPanelControl(
            graphics,
            ChamberControl.CATEGORY,
            rect,
            CATEGORY_BUTTON,
            this.leftOverlayOpen,
            mouseX,
            mouseY
        );
        GuiRect icon = new GuiRect(contents.x + 1, contents.y, 10, 10);
        renderClippedItemIcon(graphics, typeIcon(selectedProductType()), icon, 10);
    }

    private void renderClippedItemIcon(
        GuiGraphics graphics,
        ItemStack icon,
        GuiRect clip,
        int size
    ) {
        graphics.flush();
        enableLogicalScissor(clip);
        try {
            renderItemIcon(graphics, icon, clip.x, clip.y, size);
            graphics.flush();
        } finally {
            RenderSystem.disableScissor();
        }
    }

    private void renderItemIcon(
        GuiGraphics graphics,
        ItemStack icon,
        int x,
        int y,
        int size
    ) {
        float scale = size / 16.0F;
        graphics.pose().pushPose();
        graphics.pose().translate(this.leftPos + x, this.topPos + y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.renderFakeItem(icon, 0, 0);
        graphics.pose().popPose();
    }

    private void enableLogicalScissor(GuiRect rect) {
        double guiScale = this.minecraft.getWindow().getGuiScale();
        int left = (int) Math.round(this.layoutTransform.toScreenX(this.leftPos + rect.x) * guiScale);
        int top = (int) Math.round(this.layoutTransform.toScreenY(this.topPos + rect.y) * guiScale);
        int right = (int) Math.round(
            this.layoutTransform.toScreenX(this.leftPos + rect.x + rect.width) * guiScale
        );
        int bottom = (int) Math.round(
            this.layoutTransform.toScreenY(this.topPos + rect.y + rect.height) * guiScale
        );
        RenderSystem.enableScissor(
            left,
            this.minecraft.getWindow().getHeight() - bottom,
            Math.max(1, right - left),
            Math.max(1, bottom - top)
        );
    }

    private static ItemStack typeIcon(ResourceLocation type) {
        if (MoldingProductTypes.WALLPAPER_ID.equals(type)) {
            return PlasticraftItems.PLASTIC_WALLPAPER.asStack();
        }
        if (MoldingProductTypes.STICKER_ID.equals(type)) {
            return PlasticraftItems.PLASTIC_STICKER.asStack();
        }
        if (MoldingProductTypes.CRATE_ID.equals(type)) return ModBlocks.CRATE.asStack();
        if (MoldingProductTypes.TANK_ID.equals(type)) return ModBlocks.FLUID_TANK.asStack();
        if (MoldingProductTypes.isChute(type)) {
            return ModBlocks.CHUTE.asStack();
        }
        if (MoldingProductTypes.ANVIL_ID.equals(type)) return Items.ANVIL.getDefaultInstance();
        // 锅类型图标用原版炼药锅物品，不用默认蓝图模型
        if (MoldingProductTypes.isCauldron(type)) return Items.CAULDRON.getDefaultInstance();
        if (MoldingProductTypes.BOTTLE_CAP_ID.equals(type)) {
            return BOTTLE_CAP_ICON.get();
        }
        if (MoldingProductTypes.TRAY_ID.equals(type)) {
            return TRAY_ICON.get();
        }
        if (MoldingProductTypes.SEAT_ID.equals(type)) {
            return SEAT_ICON.get();
        }
        return PlasticraftBlocks.UNIVERSAL_PLASTIC.asStack();
    }

    private void renderBlueprintOverlay(GuiGraphics graphics, int mouseX, int mouseY) {
        List<MoldingBlueprintSummary> filtered = filteredBlueprints();
        clampBlueprintScroll(filtered.size());
        if (this.blueprintRenameField.isVisible()) {
            positionBlueprintRenameField();
        }
        int visibleRows = Math.min(
            BLUEPRINT_VISIBLE_ROWS,
            Math.max(0, filtered.size() - this.blueprintScrollRow)
        );
        for (int row = 0; row < visibleRows; row++) {
            GuiRect entry = blueprintEntryRect(row);
            int index = this.blueprintScrollRow + row;
            MoldingBlueprintSummary summary = filtered.get(index);
            boolean selected = isSelectedBlueprint(summary);
            boolean renaming = summary.fileId().equals(this.renamingBlueprintFileId)
                && this.blueprintRenameField != null
                && this.blueprintRenameField.isVisible();
            drawThreeFrameAtlas(graphics, entry, MODEL_ENTRY_BUTTON, selected, true, mouseX, mouseY);
            if (!renaming) {
                String label = marqueeLabel(summary.displayName(), 48);
                graphics.drawString(
                    this.font,
                    label,
                    this.leftPos + entry.x + 2,
                    this.topPos + entry.y + 4,
                    summary.pinned() ? 0xFFFFD56A : 0xFFF0F0F0,
                    false
                );
            }
            if (!renaming && entry.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                this.hoveredControlTooltip = List.of(
                    Component.literal(summary.displayName()),
                    Component.translatable(
                        "screen.anvilcraftplasticraft.molding.blueprint.owner",
                        summary.ownerName()
                    ),
                    Component.translatable(
                        "screen.anvilcraftplasticraft.molding.blueprint.hash",
                        summary.modelHash().substring(0, 12)
                    )
                );
            }
        }
        renderBlueprintScrollbar(graphics, filtered.size(), mouseX, mouseY);
        renderLibraryActions(graphics, mouseX, mouseY);
    }

    private void renderBlueprintScrollbar(GuiGraphics graphics, int itemCount, int mouseX, int mouseY) {
        int handleY = blueprintScrollbarHandleY(itemCount);
        int handleX = BLUEPRINT_SCROLLBAR_X;
        GuiRect handle = new GuiRect(
            handleX,
            handleY,
            BLUEPRINT_SCROLL_HANDLE_WIDTH,
            BLUEPRINT_SCROLL_HANDLE_HEIGHT
        );
        boolean hovered = blueprintMaxScroll(itemCount) > 0
            && handle.contains(this.leftPos, this.topPos, mouseX, mouseY);
        graphics.blit(
            BLUEPRINT_SCROLL_HANDLE,
            this.leftPos + handleX,
            this.topPos + handleY,
            hovered ? BLUEPRINT_SCROLL_HANDLE_WIDTH : 0,
            0,
            BLUEPRINT_SCROLL_HANDLE_WIDTH,
            BLUEPRINT_SCROLL_HANDLE_HEIGHT,
            BLUEPRINT_SCROLL_HANDLE_TEXTURE_WIDTH,
            BLUEPRINT_SCROLL_HANDLE_HEIGHT
        );
    }

    private void renderLibraryActions(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean enabled = imprinting() ? selectedTextureFile() != null : selectedBlueprint().isPresent();
        GuiRect pin = new GuiRect(358, 184, 13, 13);
        GuiRect copy = new GuiRect(373, 184, 13, 13);
        GuiRect open = new GuiRect(388, 184, 13, 13);
        final GuiRect delete = new GuiRect(403, 184, 13, 13);
        drawThreeFrameAtlas(
            graphics,
            pin,
            PIN_TO_TOP_BUTTON,
            isChamberControlPressed(ChamberControl.BLUEPRINT_PIN, pin, mouseX, mouseY),
            enabled,
            mouseX,
            mouseY
        );
        drawThreeFrameAtlas(
            graphics,
            copy,
            COPY_SMALL_BUTTON,
            isChamberControlPressed(ChamberControl.BLUEPRINT_COPY, copy, mouseX, mouseY),
            enabled,
            mouseX,
            mouseY
        );
        drawShiftThreeFrameAtlas(
            graphics,
            open,
            FILE_BUTTON,
            isChamberControlPressed(ChamberControl.BLUEPRINT_FILE, open, mouseX, mouseY),
            true,
            mouseX,
            mouseY
        );
        drawShiftThreeFrameAtlas(
            graphics,
            delete,
            DELETE_BUTTON,
            isChamberControlPressed(ChamberControl.BLUEPRINT_DELETE, delete, mouseX, mouseY),
            enabled,
            mouseX,
            mouseY
        );
        if (imprinting()) {
            tooltip(pin, mouseX, mouseY, ImprintTextureBrowser.PREFIX + "pin");
            tooltip(copy, mouseX, mouseY, ImprintTextureBrowser.PREFIX + "copy");
            tooltip(open, mouseX, mouseY, ImprintTextureBrowser.PREFIX + "folder");
            tooltip(delete, mouseX, mouseY, ImprintTextureBrowser.PREFIX + (Screen.hasShiftDown() ? "delete" : "delete_confirm"));
            return;
        }
        tooltip(pin, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.blueprint.pin");
        tooltip(copy, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.blueprint.copy");
        tooltip(
            open,
            mouseX,
            mouseY,
            Screen.hasShiftDown()
                ? "screen.anvilcraftplasticraft.molding.blueprint.open"
                : "screen.anvilcraftplasticraft.molding.blueprint.refresh"
        );
        tooltip(
            delete,
            mouseX,
            mouseY,
            Screen.hasShiftDown()
                ? "screen.anvilcraftplasticraft.molding.blueprint.delete"
                : "screen.anvilcraftplasticraft.molding.blueprint.delete_confirm"
        );
    }

    private void renderContextMenu(GuiGraphics graphics, int mouseX, int mouseY) {
        List<ContextAction> actions = contextActions();
        int height = actions.size() * CONTEXT_ROW_HEIGHT + 2;
        int x = this.leftPos + this.contextMenuX;
        int y = this.topPos + this.contextMenuY;
        graphics.fill(x, y, x + CONTEXT_WIDTH, y + height, 0xEE17191C);
        graphics.renderOutline(x, y, CONTEXT_WIDTH, height, 0xFF8F7AA8);
        for (int index = 0; index < actions.size(); index++) {
            GuiRect rect = new GuiRect(
                this.contextMenuX + 1,
                this.contextMenuY + 1 + index * CONTEXT_ROW_HEIGHT,
                CONTEXT_WIDTH - 2,
                CONTEXT_ROW_HEIGHT
            );
            if ((mouseX != this.contextPointerX || mouseY != this.contextPointerY)
                && rect.contains(this.leftPos, this.topPos, mouseX, mouseY)) this.contextMenuSelection = index;
            if (index == this.contextMenuSelection) {
                graphics.fill(
                    this.leftPos + rect.x,
                    this.topPos + rect.y,
                    this.leftPos + rect.x + rect.width,
                    this.topPos + rect.y + rect.height,
                    0xFF4C315F
                );
            }
            graphics.drawString(
                this.font,
                Component.translatable(actions.get(index).translationKey),
                this.leftPos + rect.x + 3,
                this.topPos + rect.y + 2,
                actions.get(index).enabled.getAsBoolean() ? 0xFFE8E8E8 : 0xFF777777,
                false
            );
        }
        this.contextPointerX = mouseX;
        this.contextPointerY = mouseY;
    }

    private void updateScene(
        ViewportTransform transform,
        double mouseX,
        double mouseY
    ) {
        EditableMoldingModel model = this.editor.model();
        boolean dragging = this.editor.isDragging();
        EditorSceneMesh source = this.preview.update(this.editor.authoritativeRevision(), model, dragging);
        ViewportHover hover = dragging ? ViewportHover.NONE : viewportHover(transform, mouseX, mouseY);
        if (!dragging && this.cachedSceneModel != model) {
            try {
                this.cachedBaked = MoldingModelBaker.bake(model);
            } catch (IllegalArgumentException failure) {
                AnvilcraftPlasticraft.LOGGER.debug("Cannot analyze molding preview {}", model.name(), failure);
                this.cachedBaked = null;
            }
            this.cachedSceneModel = model;
        }
        Vector3d gizmoOrigin = this.editor.gizmoOrigin();
        MoldingGizmoBasis gizmoBasis = this.editor.gizmoBasis();
        double gizmoWorldUnitsPerPixel = transform.worldUnitsPerPixel(gizmoOrigin);
        Vector3d gizmoCameraDirection = transform.directionToCamera(gizmoOrigin);
        boolean hasSelection = !this.editor.selection().isEmpty();
        boolean printingWorkspace = displayedFormingMode() == MoldingFormingMode.PRINTING && !hasSpaceOvercompressor();
        boolean sceneViewChanged = Math.abs(gizmoWorldUnitsPerPixel - this.cachedGizmoWorldUnitsPerPixel) > 1.0E-9D
            || gizmoCameraDirection.distanceSquared(this.cachedGizmoCameraDirection) > 1.0E-12D;
        boolean hoverChanged = !Objects.equals(this.cachedHoveredElement, hover.elementId());
        boolean rebuildViewDependent = this.cachedScene == null || this.cachedSource != source
            || !this.cachedSelection.equals(this.editor.selection())
            || this.cachedInvalid != this.editor.invalidPreview()
            || this.cachedShowGrid != this.showGrid
            || this.cachedShowAxes != this.showAxes
            || this.cachedPrintingWorkspace != printingWorkspace
            || sceneViewChanged;
        boolean rebuildGizmo = hasSelection
            && (this.cachedTool != this.editor.tool() || this.cachedHoveredGizmoAxis != hover.gizmoAxis());
        if (!rebuildViewDependent && !rebuildGizmo && !hoverChanged) {
            return;
        }
        if (rebuildViewDependent) {
            this.cachedScene = MoldingSceneBuilder.replaceViewDependent(
                source == this.cachedSource && this.cachedScene != null ? this.cachedScene : source,
                ++this.dynamicSceneRevision,
                this.editor.model(),
                this.editor.selection(),
                this.editor.tool(),
                gizmoOrigin,
                gizmoWorldUnitsPerPixel,
                gizmoCameraDirection,
                this.editor.invalidPreview(),
                this.showGrid,
                this.showAxes,
                hover.elementId(),
                hover.gizmoAxis(),
                transform,
                printingWorkspace
            );
        } else {
            if (hoverChanged) {
                this.cachedScene = this.cachedScene.withHover(++this.dynamicSceneRevision, hover.elementId());
            }
            if (rebuildGizmo) {
                this.cachedScene = MoldingSceneBuilder.replaceGizmo(
                    this.cachedScene,
                    ++this.dynamicSceneRevision,
                    gizmoOrigin,
                    this.editor.tool(),
                    gizmoBasis,
                    gizmoWorldUnitsPerPixel,
                    gizmoCameraDirection,
                    hover.gizmoAxis(),
                    transform
                );
            }
        }
        this.cachedSource = source;
        this.cachedSelection = this.editor.selection();
        this.cachedTool = this.editor.tool();
        this.cachedInvalid = this.editor.invalidPreview();
        this.cachedShowGrid = this.showGrid;
        this.cachedShowAxes = this.showAxes;
        this.cachedPrintingWorkspace = printingWorkspace;
        this.cachedGizmoWorldUnitsPerPixel = gizmoWorldUnitsPerPixel;
        this.cachedGizmoCameraDirection.set(gizmoCameraDirection);
        this.cachedHoveredElement = hover.elementId();
        this.cachedHoveredGizmoAxis = hover.gizmoAxis();
    }

    private ViewportHover viewportHover(ViewportTransform transform, double mouseX, double mouseY) {
        if (!isInsideMain(viewportX(), viewportY(), viewportWidth(), viewportHeight(), mouseX, mouseY)) {
            return ViewportHover.NONE;
        }
        ViewportRay ray = transform.ray(
            mouseX - this.leftPos - viewportX(),
            mouseY - this.topPos - viewportY()
        );
        if (!this.editor.selection().isEmpty()) {
            Vector3d gizmoOrigin = this.editor.gizmoOrigin();
            MoldingGizmoBasis gizmoBasis = this.editor.gizmoBasis();
            Optional<MoldingHitTester.GizmoHit> gizmo = MoldingHitTester.hitGizmo(
                ray,
                gizmoOrigin,
                this.editor.tool(),
                gizmoBasis,
                transform.worldUnitsPerPixel(gizmoOrigin),
                transform.directionToCamera(gizmoOrigin)
            );
            if (gizmo.isPresent()) return new ViewportHover(null, gizmo.get().axis());
        }
        return this.editor.hitElement(ray)
            .map(hit -> new ViewportHover(hit.id(), null))
            .orElse(ViewportHover.NONE);
    }

    private boolean handleViewportClick(double mouseX, double mouseY, int button) {
        this.contextMenuOpen = false;
        if (button == 1 || button == 2) {
            startCameraDrag(mouseX, mouseY, button);
            return true;
        }
        if (button != 0) return false;
        ViewportTransform transform = viewportTransform();
        ViewportRay ray = transform.ray(
            mouseX - this.leftPos - viewportX(),
            mouseY - this.topPos - viewportY()
        );
        if (!this.editor.selection().isEmpty()) {
            Vector3d gizmoOrigin = this.editor.gizmoOrigin();
            MoldingGizmoBasis gizmoBasis = this.editor.gizmoBasis();
            Optional<MoldingHitTester.GizmoHit> gizmo = MoldingHitTester.hitGizmo(
                ray,
                gizmoOrigin,
                this.editor.tool(),
                gizmoBasis,
                transform.worldUnitsPerPixel(gizmoOrigin),
                transform.directionToCamera(gizmoOrigin)
            );
            if (gizmo.isPresent()) {
                if (this.editor.tool() == MoldingTool.MIRROR) {
                    this.toolButtons.selectMirrorAxis(gizmo.get().axis());
                    if (!this.editor.mirror(gizmo.get().axis())) feedback("transform_rejected");
                    return true;
                } else if (this.editor.beginDrag(gizmo.get().axis(), gizmo.get().direction())) {
                    this.modelDragAxis = gizmo.get().axis();
                    this.modelDragDirection = gizmo.get().direction();
                    this.modelDragStartX = mouseX - this.leftPos - viewportX();
                    this.modelDragStartY = mouseY - this.topPos - viewportY();
                    this.modelDragTransform = transform;
                    this.modelDragOrigin = gizmoOrigin;
                    this.modelDragAxisDirection = gizmoBasis.direction(gizmo.get().axis());
                    this.modelDragWorldUnitsPerLocalUnit = gizmoBasis.worldUnitsPerLocalUnit(gizmo.get().axis());
                    this.modelDragLastAngle = 0.0D;
                    this.modelDragAngle = 0.0D;
                    return true;
                }
                feedback("transform_rejected");
                return true;
            }
        }
        if (Screen.hasShiftDown()) {
            this.boxSelecting = true;
            this.boxStartX = this.boxEndX = mouseX;
            this.boxStartY = this.boxEndY = mouseY;
            this.boxAdditive = true;
            return true;
        }
        startCameraDrag(mouseX, mouseY, button);
        return true;
    }

    private void startCameraDrag(double mouseX, double mouseY, int button) {
        this.cameraDragButton = button;
        this.cameraDragged = false;
        this.cameraDragStartX = mouseX;
        this.cameraDragStartY = mouseY;
        this.lastDragX = mouseX;
        this.lastDragY = mouseY;
    }

    private void selectViewportAt(double mouseX, double mouseY) {
        ViewportTransform transform = viewportTransform();
        ViewportRay ray = transform.ray(
            mouseX - this.leftPos - viewportX(),
            mouseY - this.topPos - viewportY()
        );
        Optional<MoldingHitTester.ElementHit> hit = this.editor.hitElement(ray);
        if (hit.isPresent()) {
            UUID id = hit.get().id();
            this.editor.selectViewport(id, Screen.hasControlDown(), Screen.hasShiftDown());
            this.elementSelectionAnchor = id;
            ensurePrimaryVisible();
        } else if (!Screen.hasShiftDown() && !Screen.hasControlDown()) {
            this.editor.clearSelection();
            this.elementSelectionAnchor = null;
        }
        refreshNumericFields();
    }

    private void selectViewportForContext(double mouseX, double mouseY) {
        ViewportTransform transform = viewportTransform();
        ViewportRay ray = transform.ray(
            mouseX - this.leftPos - viewportX(),
            mouseY - this.topPos - viewportY()
        );
        this.editor.hitElement(ray).ifPresent(hit -> {
            this.elementSelectionAnchor = hit.id();
            if (this.editor.selection().contains(hit.id())) return;
            this.editor.select(hit.id(), false);
            ensurePrimaryVisible();
            refreshNumericFields();
        });
    }

    private void updateModelDrag(double mouseX, double mouseY) {
        if (this.modelDragAxis == null
            || this.modelDragTransform == null
            || this.modelDragOrigin == null
            || this.modelDragAxisDirection == null) {
            return;
        }
        double currentX = mouseX - this.leftPos - viewportX();
        double currentY = mouseY - this.topPos - viewportY();
        double deltaX = currentX - this.modelDragStartX;
        double deltaY = currentY - this.modelDragStartY;
        double amount;
        if (this.editor.tool() == MoldingTool.ROTATE) {
            double angle = rotationDragAngle(currentX, currentY);
            double difference = Math.IEEEremainder(angle - this.modelDragLastAngle, 360.0D);
            this.modelDragAngle += difference;
            this.modelDragLastAngle = angle;
            amount = this.modelDragAngle;
        } else {
            Vector3d center = this.modelDragOrigin;
            double referenceLength = MoldingGizmoGeometry.axisLength(
                this.modelDragTransform.worldUnitsPerPixel(center)
            );
            Optional<Vector2d> start = this.modelDragTransform.project(center);
            Optional<Vector2d> end = this.modelDragTransform.project(
                new Vector3d(this.modelDragAxisDirection)
                    .mul(referenceLength * this.modelDragDirection)
                    .add(center)
            );
            if (start.isEmpty() || end.isEmpty()) return;
            Vector2d screenAxis = new Vector2d(end.get()).sub(start.get());
            double length = screenAxis.length();
            if (length < 1.0E-5D) return;
            screenAxis.div(length);
            amount = (deltaX * screenAxis.x + deltaY * screenAxis.y)
                * referenceLength
                / length
                / this.modelDragWorldUnitsPerLocalUnit;
        }
        double step = Screen.hasAltDown() ? 0.0D : numericStep(this.editor.tool() == MoldingTool.ROTATE);
        var previous = this.editor.model();
        if (!this.editor.updateDrag(amount, step)) {
            feedback("transform_rejected");
        }
        if (previous != this.editor.model()) {
            refreshNumericFields();
        }
    }

    private boolean handleFixedControlClick(double mouseX, double mouseY, int button) {
        if (handleTypeScrollbarClick(mouseX, mouseY, button)) return true;
        if (!imprintReadOnly() && (handleBlueprintScrollbarClick(mouseX, mouseY, button)
            || handleBlueprintOverlayClick(mouseX, mouseY, button))) {
            return true;
        }
        if (handleTypeOverlayClick(mouseX, mouseY, button)) return true;
        if (!imprinting() && handleElementListClick(mouseX, mouseY, button)) return true;
        if (!imprinting() && (handleReleaseControlClick(mouseX, mouseY, button) || handleChamberControlClick(mouseX, mouseY, button))) {
            return true;
        }
        if ((button == 0 || button == 1) && FLUID_FRAME.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.handledResourceButton = button;
            if (this.menu.writable() && !imprintReadOnly()) {
                ItemStack carried = this.menu.getCarried();
                MeltBand band = hoveredMelt(mouseX, mouseY);
                if (carried.isEmpty() && band != null) {
                    sendMachineAction(MoldingMachineAction.TOGGLE_MELT_LIMIT, band.color().getId());
                } else if (PlasticMoldingChamberBlockEntity.isFluidContainer(carried)) {
                    sendMachineAction(MoldingMachineAction.INTERACT_STAGING_FLUID, 0);
                } else if (carried.isEmpty() || carried.is(Items.CLAY_BALL)) {
                    Slot claySlot = this.menu.getSlot(PlasticMoldingChamberBlockEntity.CLAY_SLOT);
                    this.slotClicked(claySlot, claySlot.index, button,
                        Screen.hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP);
                }
            }
            return true;
        }
        if (button != 0) return false;
        if (MoldingModeRoller.contains(mouseX - this.leftPos, mouseY - this.topPos)) {
            this.modeRoller.press(mouseX - this.leftPos);
            return true;
        }
        if (imprintReadOnly()) {
            return false;
        }
        for (int index = 0; index < TOOL_BUTTONS.length; index++) {
            GuiRect rect = toolRect(index);
            if (!rect.contains(this.leftPos, this.topPos, mouseX, mouseY)) continue;
            if (!this.editor.writable()) return true;
            boolean pressed = this.toolButtons.press(TOOL_BUTTONS[index]);
            if (pressed) {
                PlasticraftGuiSounds.click();
            }
            return pressed;
        }
        return false;
    }

    private boolean handleTypeOverlayClick(double mouseX, double mouseY, int button) {
        if (!this.leftOverlayOpen || button != 0) return false;
        List<MoldingProductType> types = filteredProductTypes();
        for (int row = 0; row < CATEGORY_VISIBLE_ROWS; row++) {
            GuiRect entry = categoryEntryRect(row);
            if (!entry.contains(this.leftPos, this.topPos, mouseX, mouseY)) continue;
            int index = this.typeScrollRow + row;
            if (index >= types.size() || !this.editor.writable() || imprintReadOnly()) return true;
            ResourceLocation type = types.get(index).id();
            if (imprinting() != MoldingProductTypes.isImprint(type)) {
                return true;
            }
            PlasticraftGuiSounds.click();
            if (imprinting()) {
                this.canvas.chooseProduct(type.equals(MoldingProductTypes.WALLPAPER_ID));
            } else {
                this.editor.setRequestedType(type);
            }
            return true;
        }
        return false;
    }

    private boolean handleBlueprintOverlayClick(double mouseX, double mouseY, int button) {
        if (imprinting()) {
            return false;
        }
        if (!this.rightOverlayOpen || button != 0 && button != 1) return false;
        List<MoldingBlueprintSummary> filtered = filteredBlueprints();
        for (int row = 0; row < BLUEPRINT_VISIBLE_ROWS; row++) {
            GuiRect entry = blueprintEntryRect(row);
            if (!entry.contains(this.leftPos, this.topPos, mouseX, mouseY)) continue;
            int index = this.blueprintScrollRow + row;
            if (index >= filtered.size()) return true;
            MoldingBlueprintSummary summary = filtered.get(index);
            if (button == 1) {
                openBlueprintRename(summary);
                return true;
            }
            this.blueprintSelection = summary;
            writeSelectedBlueprintToDisk(summary);
            return true;
        }
        if (button != 0) return false;

        return pressLibraryAction(mouseX, mouseY, selectedBlueprint().orElse(null));
    }

    private boolean pressLibraryAction(double mouseX, double mouseY, @Nullable MoldingBlueprintSummary summary) {
        GuiRect pin = new GuiRect(358, 184, 13, 13);
        GuiRect copy = new GuiRect(373, 184, 13, 13);
        GuiRect open = new GuiRect(388, 184, 13, 13);
        if (open.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            pressChamberControl(ChamberControl.BLUEPRINT_FILE, summary);
            return true;
        }
        if (pin.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            pressChamberControl(ChamberControl.BLUEPRINT_PIN, summary);
            return true;
        }
        if (copy.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            pressChamberControl(ChamberControl.BLUEPRINT_COPY, summary);
            return true;
        }
        GuiRect delete = new GuiRect(403, 184, 13, 13);
        if (delete.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            pressChamberControl(ChamberControl.BLUEPRINT_DELETE, summary);
            return true;
        }
        return false;
    }

    private void loadDiskModel() {
        if (imprintReadOnly()) {
            return;
        }
        ItemStack disk = diskStack();
        if (imprinting() && this.textures.hasPreview()) {
            this.textures.apply(this);
            return;
        }
        var action = imprinting() ? MoldingBlueprintDiskAction.LOAD_IMPRINT : MoldingBlueprintDiskAction.LOAD;
        if (imprinting() ? !MoldingBlueprintDisk.hasImprint(disk) : diskModel(disk).isEmpty()) {
            return;
        }
        String token = MoldingBlueprintDisk.stateToken(disk);
        if (!imprinting() && (this.menu.machineState() != PlasticMoldingMachineState.EDITABLE
            || this.menu.batchFluidAmount() != 0
            || this.menu.moldedClayBalls() != 0)) {
            sendDiskAction(action, "", 0L, token, false);
            return;
        }
        boolean hasDraft = imprinting() ? this.canvas.hasInk() : this.menu.model().hasDraft();
        if (hasDraft && !confirmationMatches(action, "", token)) {
            this.diskConfirmation = new DiskConfirmation(
                action,
                "",
                token,
                this.menu.revision()
            );
            displayBlueprintMessage(imprinting() ? "imprint_confirm_load" : "confirm_model_overwrite");
            return;
        }
        sendDiskAction(action, "", 0L, token, hasDraft);
    }

    private void storeDiskModel(boolean shiftDown) {
        if (imprintReadOnly()) {
            return;
        }
        ItemStack disk = diskStack();
        if (imprinting() && (disk.isEmpty() || shiftDown)) {
            this.textures.export(this.menu.imprintPattern(), ImprintTextureBrowser.PREFIX + "exported");
            return;
        }
        if (!MoldingBlueprintDisk.isStructureDisk(disk)) return;
        var action = imprinting() ? MoldingBlueprintDiskAction.STORE_IMPRINT : MoldingBlueprintDiskAction.STORE;
        String token = MoldingBlueprintDisk.stateToken(disk);
        boolean occupied = !token.isEmpty();
        if (occupied && !confirmationMatches(action, "", token)) {
            this.diskConfirmation = new DiskConfirmation(
                action,
                "",
                token,
                this.menu.revision()
            );
            displayBlueprintMessage("confirm_disk_overwrite");
            return;
        }
        sendDiskAction(action, "", 0L, token, occupied);
    }

    private void writeSelectedBlueprintToDisk(MoldingBlueprintSummary summary) {
        ItemStack disk = diskStack();
        if (!MoldingBlueprintDisk.isStructureDisk(disk)) {
            displayBlueprintMessage("missing_disk");
            return;
        }
        String token = MoldingBlueprintDisk.stateToken(disk);
        MoldingBlueprint existing = diskModel(disk).orElse(null);
        boolean different = !token.isEmpty()
            && (existing == null
                || !existing.contentHash().equals(summary.contentHash())
                || !existing.name().equals(summary.name()));
        String fileKey = summary.fileId() + "#" + summary.fileToken();
        if (different && !confirmationMatches(MoldingBlueprintDiskAction.WRITE_SHARED, fileKey, token)) {
            this.diskConfirmation = new DiskConfirmation(
                MoldingBlueprintDiskAction.WRITE_SHARED,
                fileKey,
                token,
                this.menu.revision()
            );
            displayOverwriteMessage(
                existing == null
                    ? Component.translatable("screen.anvilcraftplasticraft.molding.disk.other_data").getString()
                    : existing.name(),
                existing == null ? "?" : existing.contentHash().substring(0, 8),
                summary.displayName(),
                summary.contentHash()
            );
            return;
        }
        sendDiskAction(
            MoldingBlueprintDiskAction.WRITE_SHARED,
            summary.fileId(),
            summary.fileToken(),
            token,
            different
        );
    }

    private void sendDiskAction(
        MoldingBlueprintDiskAction action,
        String fileId,
        long fileRevision,
        String token,
        boolean confirmed
    ) {
        this.diskConfirmation = null;
        PacketDistributor.sendToServer(new MoldingBlueprintDiskPacket(
            this.menu.chamberPos(),
            this.menu.sessionId(),
            this.menu.revision(),
            action,
            fileId,
            fileRevision,
            token,
            confirmed
        ));
    }

    private void sendLibraryAction(
        MoldingBlueprintLibraryAction action,
        MoldingBlueprintSummary summary
    ) {
        PacketDistributor.sendToServer(new MoldingBlueprintLibraryPacket(
            this.menu.chamberPos(),
            this.menu.sessionId(),
            this.menu.revision(),
            action,
            summary.fileId(),
            summary.fileToken()
        ));
    }

    private void sendOpenFolder(@Nullable MoldingBlueprintSummary summary) {
        PacketDistributor.sendToServer(new MoldingBlueprintLibraryPacket(
            this.menu.chamberPos(),
            this.menu.sessionId(),
            this.menu.revision(),
            MoldingBlueprintLibraryAction.OPEN,
            summary == null ? "" : summary.fileId(),
            summary == null ? 0L : summary.fileToken()
        ));
    }

    private void sendRefreshFolder() {
        PacketDistributor.sendToServer(new MoldingBlueprintLibraryPacket(
            this.menu.chamberPos(),
            this.menu.sessionId(),
            this.menu.revision(),
            MoldingBlueprintLibraryAction.REFRESH,
            "",
            0L
        ));
    }

    private boolean handleChamberControlClick(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        for (ChamberControl control : MAIN_CHAMBER_CONTROLS) {
            GuiRect rect = chamberControlRect(control);
            if (!rect.contains(this.leftPos, this.topPos, mouseX, mouseY)) continue;
            pressChamberControl(control, null);
            return true;
        }
        return false;
    }

    private void pressChamberControl(ChamberControl control, @Nullable MoldingBlueprintSummary summary) {
        this.pressedChamberControl = null;
        this.pressedBlueprint = null;
        this.pressedTextureFile = null;
        if (!chamberControlEnabled(control, summary)) {
            return;
        }
        PlasticraftGuiSounds.click();
        this.pressedChamberControl = control;
        this.pressedBlueprint = summary;
        if (imprinting() && (control == ChamberControl.BLUEPRINT_PIN || control == ChamberControl.BLUEPRINT_COPY
            || control == ChamberControl.BLUEPRINT_DELETE)) {
            this.pressedTextureFile = selectedTextureFile();
        }
    }

    private boolean releaseChamberControl(double mouseX, double mouseY) {
        ChamberControl control = this.pressedChamberControl;
        if (control == null) return false;
        @Nullable final MoldingBlueprintSummary summary = this.pressedBlueprint;
        final Path texture = this.pressedTextureFile;
        this.pressedChamberControl = null;
        this.pressedBlueprint = null;
        this.pressedTextureFile = null;
        GuiRect rect = chamberControlRect(control);
        if (rect.contains(this.leftPos, this.topPos, mouseX, mouseY)
            && chamberControlEnabled(control, summary) && (texture == null || texture.equals(selectedTextureFile()))) {
            executeChamberControl(control, summary);
        }
        return true;
    }

    private boolean isChamberControlPressed(ChamberControl control, GuiRect rect, int mouseX, int mouseY) {
        return this.pressedChamberControl == control
            && rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
    }

    private boolean chamberControlEnabled(ChamberControl control, @Nullable MoldingBlueprintSummary summary) {
        if (control == ChamberControl.OPERATE) {
            if (this.menu.cycleFormingMode() == MoldingFormingMode.IMPRINTING
                && this.menu.machineState() != PlasticMoldingMachineState.EDITABLE) {
                return this.menu.writable() && this.menu.machineState() == PlasticMoldingMachineState.WAITING_NEXT_CYCLE;
            }
            if (imprinting()) {
                return this.menu.modelEditable() && !this.canvas.busy() && this.canvas.hasInk() && !oversizedImprintPreview();
            }
        }
        if (imprintReadOnly()) {
            return control == ChamberControl.CATEGORY;
        }
        return switch (control) {
            case CATEGORY, BLUEPRINT_FILE -> true;
            case MODEL -> !imprinting() || allImprintPigments();
            case OPERATE -> this.menu.writable()
                && !this.editor.pending()
                && !this.editor.invalidPreview()
                && !this.menu.printingDischargeOpen()
                && (this.menu.machineState() != PlasticMoldingMachineState.EDITABLE
                || lockConstraintsSatisfied());
            case DISK_LOAD -> imprinting() ? this.menu.modelEditable() && !this.canvas.busy()
                && (this.textures.hasPreview() ? allImprintPigments() && !this.textures.blocksPrint()
                    : MoldingBlueprintDisk.hasImprint(diskStack()))
                : diskModel(diskStack()).isPresent();
            case DISK_STORE -> imprinting() ? this.menu.modelEditable() && !this.canvas.busy() && this.canvas.hasInk()
                && !this.textures.blocksPrint() : MoldingBlueprintDisk.isStructureDisk(diskStack());
            case BLUEPRINT_PIN, BLUEPRINT_COPY, BLUEPRINT_DELETE -> imprinting() ? selectedTextureFile() != null
                : summary != null && selectedBlueprint().filter(summary::equals).isPresent();
        };
    }

    private static GuiRect chamberControlRect(ChamberControl control) {
        return switch (control) {
            case OPERATE -> OPERATE_RECT;
            case CATEGORY -> new GuiRect(9, 114, 16, 16);
            case MODEL -> new GuiRect(324, 171, 16, 16);
            case DISK_LOAD -> new GuiRect(265, 162, 16, 16);
            case DISK_STORE -> new GuiRect(265, 180, 16, 16);
            case BLUEPRINT_PIN -> new GuiRect(358, 184, 13, 13);
            case BLUEPRINT_COPY -> new GuiRect(373, 184, 13, 13);
            case BLUEPRINT_FILE -> new GuiRect(388, 184, 13, 13);
            case BLUEPRINT_DELETE -> new GuiRect(403, 184, 13, 13);
        };
    }

    private LockConfirmation currentLockTerms() {
        return new LockConfirmation(this.menu.revision(), this.menu.formingMode(), creativeOverrideActive(), typeOverrideActive());
    }

    private void cancelLockConfirmation() {
        this.lockConfirmation = null;
        if (this.pressedChamberControl == ChamberControl.OPERATE) {
            this.pressedChamberControl = null;
        }
    }

    private void executeChamberControl(ChamberControl control, @Nullable MoldingBlueprintSummary summary) {
        if (imprinting() && !imprintReadOnly()) {
            this.canvas.commitFloating();
        }
        switch (control) {
            case OPERATE -> {
                LockConfirmation terms = currentLockTerms();
                if (this.menu.machineState() == PlasticMoldingMachineState.EDITABLE && !terms.equals(this.lockConfirmation)) {
                    this.lockConfirmation = terms;
                } else {
                    this.lockConfirmation = null;
                    sendMachineAction(MoldingMachineAction.TOGGLE_LOCK, 0);
                }
            }
            case CATEGORY -> {
                this.leftOverlayOpen = !this.leftOverlayOpen;
                if (this.leftOverlayOpen) {
                    this.rightOverlayOpenedLast = false;
                    if (this.rightOverlayOpen && !canDisplayBothOverlays()) this.rightOverlayOpen = false;
                    ensureSelectedTypeVisible();
                }
                updateLayout();
            }
            case MODEL -> {
                this.rightOverlayOpen = !this.rightOverlayOpen;
                if (this.rightOverlayOpen) {
                    this.rightOverlayOpenedLast = true;
                    if (this.leftOverlayOpen && !canDisplayBothOverlays()) this.leftOverlayOpen = false;
                    if (imprinting()) {
                        this.textures.refresh(false);
                    } else {
                        PacketDistributor.sendToServer(new MoldingBlueprintListRequestPacket(
                            this.menu.chamberPos(),
                            this.menu.sessionId()
                        ));
                    }
                }
                updateLayout();
            }
            case DISK_LOAD -> this.canvas.afterSync(this::loadDiskModel);
            case DISK_STORE -> {
                boolean shiftDown = Screen.hasShiftDown();
                this.canvas.afterSync(() -> storeDiskModel(shiftDown));
            }
            case BLUEPRINT_PIN -> {
                if (imprinting()) {
                    applyTextureAction(ImprintTextureBrowser.FileAction.PIN);
                } else if (summary != null) {
                    sendLibraryAction(MoldingBlueprintLibraryAction.PIN, summary);
                }
            }
            case BLUEPRINT_COPY -> {
                if (imprinting()) {
                    applyTextureAction(ImprintTextureBrowser.FileAction.COPY);
                } else if (summary != null) {
                    sendLibraryAction(MoldingBlueprintLibraryAction.COPY, summary);
                }
            }
            case BLUEPRINT_FILE -> {
                if (imprinting()) {
                    this.textures.refresh(Screen.hasShiftDown());
                } else if (Screen.hasShiftDown()) {
                    sendOpenFolder(summary);
                } else {
                    sendRefreshFolder();
                }
            }
            case BLUEPRINT_DELETE -> {
                if (imprinting()) {
                    if (Screen.hasShiftDown()) {
                        applyTextureAction(ImprintTextureBrowser.FileAction.DELETE);
                    } else {
                        this.menu.showTitleMessage(Component.translatable(ImprintTextureBrowser.PREFIX + "delete_confirm"));
                    }
                    return;
                }
                if (summary == null) return;
                if (Screen.hasShiftDown()) {
                    sendLibraryAction(MoldingBlueprintLibraryAction.DELETE, summary);
                } else {
                    displayBlueprintMessage("confirm_blueprint_delete");
                }
            }
            default -> throw new IllegalStateException("未知舱体操作 " + control);
        }
    }

    private void applyTextureAction(ImprintTextureBrowser.FileAction action) {
        Path file = selectedTextureFile();
        if (file == null) {
            return;
        }
        this.textures.fileAction(file, action);
        List<Path> files = textureFiles();
        clampBlueprintScroll(files.size());
        Path selected = this.textures.selectedFile();
        int index = selected == null ? -1 : files.indexOf(selected);
        if (index >= 0) {
            this.blueprintScrollRow = Math.clamp(this.blueprintScrollRow, Math.max(0, index - BLUEPRINT_VISIBLE_ROWS + 1), index);
        }
    }

    private boolean releaseToolButton(double mouseX, double mouseY) {
        for (int index = 0; index < TOOL_BUTTONS.length; index++) {
            MoldingTool tool = TOOL_BUTTONS[index];
            GuiRect rect = toolRect(index);
            MoldingToolButtonState.ReleaseAction action = this.toolButtons.release(
                tool,
                rect.contains(this.leftPos, this.topPos, mouseX, mouseY)
            );
            if (action == MoldingToolButtonState.ReleaseAction.NONE) continue;
            if (action == MoldingToolButtonState.ReleaseAction.CENTER_PIVOT) {
                this.editor.centerPivot();
            } else {
                this.editor.setTool(this.toolButtons.selectedTool());
            }
            refreshNumericFields();
            return true;
        }
        return false;
    }

    private void selectTool(MoldingTool tool) {
        this.toolButtons.select(tool);
        this.editor.setTool(tool);
    }

    private static ResourceLocation toolTexture(MoldingTool tool) {
        return switch (tool) {
            case MOVE -> MOVE_TOOL;
            case SCALE -> SCALE_TOOL;
            case ROTATE -> ROTATE_TOOL;
            case PIVOT -> PIVOT_TOOL;
            case MIRROR -> MIRROR_TOOL;
            case NONE -> throw new IllegalArgumentException("No tool does not have a button texture");
        };
    }

    private static int toolFrames(MoldingTool tool) {
        return switch (tool) {
            case MOVE, SCALE, ROTATE -> 5;
            case PIVOT -> 6;
            case MIRROR -> 12;
            case NONE -> throw new IllegalArgumentException("No tool does not have button frames");
        };
    }

    private boolean handleElementListClick(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return false;
        List<SceneObject> objects = sceneObjects();
        clampElementScrollRow(objects.size() + 1);
        int first = this.elementScrollRow * 2;
        for (int index = 0; index < 4; index++) {
            GuiRect rect = new GuiRect(268 + index % 2 * 32, 82 + index / 2 * 23, 32, 23);
            if (!rect.contains(this.leftPos, this.topPos, mouseX, mouseY)) continue;
            int objectIndex = first + index;
            if (objectIndex > objects.size()) return false;
            this.contextMenuOpen = false;
            if (objectIndex == objects.size()) {
                if (button == 0) {
                    pressReleaseControl(ReleaseControl.NEW_CUBE, button);
                }
                return true;
            }
            SceneObject object = objects.get(objectIndex);
            if (button == 1) {
                if (!this.editor.selection().contains(object.id())) this.editor.select(object.id(), false);
                this.elementSelectionAnchor = object.id();
                ensurePrimaryVisible();
                refreshNumericFields();
                openContextMenu(mouseX, mouseY);
                return true;
            }
            selectElementListObject(objects, object);
            refreshNumericFields();
            return true;
        }
        return false;
    }

    private void selectElementListObject(List<SceneObject> objects, SceneObject object) {
        if (!Screen.hasShiftDown()) {
            this.editor.select(object.id(), Screen.hasControlDown());
            this.elementSelectionAnchor = object.id();
            return;
        }
        List<UUID> orderedIds = objects.stream().map(SceneObject::id).toList();
        UUID anchor = this.elementSelectionAnchor;
        if (anchor == null || !orderedIds.contains(anchor)) {
            anchor = this.editor.selection().primary().filter(orderedIds::contains).orElse(object.id());
            this.elementSelectionAnchor = anchor;
        }
        this.editor.selectRange(orderedIds, anchor, object.id(), Screen.hasControlDown());
    }

    private boolean handleReleaseControlClick(double mouseX, double mouseY, int button) {
        if (button != 0 && !(button == 1 && imprinting())) {
            return false;
        }
        for (ReleaseControl control : EDITOR_RELEASE_CONTROLS) {
            GuiRect rect = releaseControlRect(control);
            if (rect == null || !rect.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
                continue;
            }
            if (button == 0 || control != ReleaseControl.UNDO) {
                pressReleaseControl(control, button);
            }
            return true;
        }
        return false;
    }

    private void pressReleaseControl(ReleaseControl control, int button) {
        if (releaseControlEnabled(control)) {
            PlasticraftGuiSounds.click();
            this.pressedReleaseControl = control;
            this.releaseControlButton = button;
        }
    }

    private boolean releasePressedControl(double mouseX, double mouseY) {
        if (this.pressedReleaseControl == null) return false;
        ReleaseControl control = this.pressedReleaseControl;
        this.pressedReleaseControl = null;
        GuiRect rect = releaseControlRect(control);
        if (rect != null
            && rect.contains(this.leftPos, this.topPos, mouseX, mouseY)
            && releaseControlEnabled(control)) {
            executeReleaseControl(control);
        }
        return true;
    }

    private boolean releaseControlEnabled(ReleaseControl control) {
        if (imprinting()) {
            return !imprintGestureActive() && !this.textures.blocksPrint() && this.menu.modelEditable() && switch (control) {
                case UNDO -> this.canvas.canUndo() || this.canvas.hasFloating();
                case COPY, CUT -> this.canvas.hasSelection();
                case PASTE -> this.canvas.canPaste();
                case NEW_CUBE -> false;
            };
        }
        boolean canEdit = this.editor.writable() && !this.editor.pending();
        return switch (control) {
            case NEW_CUBE -> canEdit;
            case UNDO -> canEdit && this.menu.canUndo();
            case COPY -> this.editor.hasSelectedElements();
            case CUT -> canEdit && this.editor.hasSelectedElements();
            case PASTE -> canEdit && this.editor.hasClipboardElements();
        };
    }

    @Nullable
    private GuiRect releaseControlRect(ReleaseControl control) {
        return switch (control) {
            case NEW_CUBE -> visibleCreateCubeButtonRect();
            case UNDO -> new GuiRect(269, 136, 16, 16);
            case COPY -> new GuiRect(287, 136, 16, 16);
            case CUT -> new GuiRect(305, 136, 16, 16);
            case PASTE -> new GuiRect(323, 136, 16, 16);
        };
    }

    private void executeReleaseControl(ReleaseControl control) {
        if (imprinting()) {
            switch (control) {
                case UNDO -> this.canvas.undo(false);
                case COPY -> this.canvas.copy();
                case CUT -> this.canvas.cut();
                case PASTE -> {
                    this.canvas.paste();
                    clearPreviewForFloatingSelection();
                }
                case NEW_CUBE -> {
                    return;
                }
                default -> throw new IllegalStateException("未知工作区操作 " + control);
            }
            return;
        }
        switch (control) {
            case NEW_CUBE -> createCubeAtViewportOrigin();
            case UNDO -> this.editor.undo();
            case COPY -> this.editor.copySelection();
            case CUT -> {
                if (this.editor.cutSelection()) {
                    syncElementSelectionAnchor();
                    refreshNumericFields();
                }
            }
            case PASTE -> {
                if (this.editor.paste()) {
                    syncElementSelectionAnchor();
                    ensurePrimaryVisible();
                    refreshNumericFields();
                } else if (!this.editor.clipboardFits()) {
                    this.editorFeedback = "message.anvilcraftplasticraft.molding.paste_limit";
                    this.editorFeedbackTicks = 80;
                }
            }
            default -> throw new IllegalStateException("未知工作区操作 " + control);
        }
    }

    @Nullable
    private GuiRect visibleCreateCubeButtonRect() {
        List<SceneObject> objects = sceneObjects();
        clampElementScrollRow(objects.size() + 1);
        int visibleIndex = objects.size() - this.elementScrollRow * 2;
        if (visibleIndex < 0 || visibleIndex >= 4) return null;
        return new GuiRect(
            268 + visibleIndex % 2 * 32,
            82 + visibleIndex / 2 * 23,
            32,
            23
        );
    }

    private boolean handleElementScrollbarClick(double mouseX, double mouseY, int button) {
        GuiRect scrollbar = new GuiRect(
            ELEMENT_SCROLLBAR_X,
            ELEMENT_SCROLLBAR_Y,
            ELEMENT_SCROLLBAR_WIDTH,
            ELEMENT_SCROLLBAR_HEIGHT
        );
        if (button != 0 || !scrollbar.contains(this.leftPos, this.topPos, mouseX, mouseY)) return false;
        int objectCount = elementEntryCount();
        clampElementScrollRow(objectCount);
        int maxScroll = elementMaxScroll(objectCount);
        if (maxScroll == 0) return true;
        int handleY = elementScrollbarHandleY(objectCount);
        double localY = mouseY - this.topPos;
        GuiRect handle = new GuiRect(
            elementScrollbarHandleX(),
            handleY,
            ELEMENT_SCROLL_HANDLE_WIDTH,
            ELEMENT_SCROLL_HANDLE_HEIGHT
        );
        if (handle.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.elementScrollbarGrabOffset = localY - handleY;
        } else {
            this.elementScrollbarGrabOffset = ELEMENT_SCROLL_HANDLE_HEIGHT * 0.5D;
            updateElementScrollFromPointer(mouseY, objectCount);
        }
        this.elementScrollbarDragging = true;
        return true;
    }

    private boolean handleBlueprintScrollbarClick(double mouseX, double mouseY, int button) {
        if (!this.rightOverlayOpen || button != 0) return false;
        GuiRect scrollbar = new GuiRect(
            BLUEPRINT_SCROLLBAR_X,
            BLUEPRINT_SCROLLBAR_Y,
            BLUEPRINT_SCROLLBAR_WIDTH,
            93
        );
        if (!scrollbar.contains(this.leftPos, this.topPos, mouseX, mouseY)) return false;
        int count = rightEntryCount();
        clampBlueprintScroll(count);
        if (blueprintMaxScroll(count) == 0) return true;
        int handleY = blueprintScrollbarHandleY(count);
        double localY = mouseY - this.topPos;
        GuiRect handle = new GuiRect(
            BLUEPRINT_SCROLLBAR_X,
            handleY,
            BLUEPRINT_SCROLLBAR_WIDTH,
            BLUEPRINT_SCROLL_HANDLE_HEIGHT
        );
        if (handle.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.blueprintScrollbarGrabOffset = localY - handleY;
        } else {
            this.blueprintScrollbarGrabOffset = BLUEPRINT_SCROLL_HANDLE_HEIGHT * 0.5D;
            updateBlueprintScrollFromPointer(mouseY);
        }
        this.blueprintScrollbarDragging = true;
        return true;
    }

    private boolean handleTypeScrollbarClick(double mouseX, double mouseY, int button) {
        if (!this.leftOverlayOpen || button != 0) return false;
        GuiRect scrollbar = new GuiRect(
            CATEGORY_SCROLLBAR_X,
            CATEGORY_SCROLLBAR_Y,
            CATEGORY_SCROLLBAR_WIDTH,
            CATEGORY_SCROLLBAR_HEIGHT
        );
        if (!scrollbar.contains(this.leftPos, this.topPos, mouseX, mouseY)) return false;
        List<MoldingProductType> types = filteredProductTypes();
        clampTypeScroll(types.size());
        if (typeMaxScroll(types.size()) == 0) return true;
        int handleY = typeScrollbarHandleY(types.size());
        double localY = mouseY - this.topPos;
        GuiRect handle = new GuiRect(
            CATEGORY_SCROLL_TRACK_X,
            handleY,
            CATEGORY_SCROLL_HANDLE_WIDTH,
            CATEGORY_SCROLL_HANDLE_HEIGHT
        );
        if (handle.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.typeScrollbarGrabOffset = localY - handleY;
        } else {
            this.typeScrollbarGrabOffset = CATEGORY_SCROLL_HANDLE_HEIGHT * 0.5D;
            updateTypeScrollFromPointer(mouseY);
        }
        this.typeScrollbarDragging = true;
        return true;
    }

    private void updateTypeScrollFromPointer(double mouseY) {
        int itemCount = filteredProductTypes().size();
        int maximum = typeMaxScroll(itemCount);
        if (maximum == 0) {
            this.typeScrollRow = 0;
            return;
        }
        int travel = CATEGORY_SCROLL_TRACK_HEIGHT - CATEGORY_SCROLL_HANDLE_HEIGHT;
        double offset = mouseY - this.topPos - this.typeScrollbarGrabOffset - CATEGORY_SCROLL_TRACK_Y;
        this.typeScrollRow = scrollToRow(this.typeScrollRow, (int) Math.round(offset * maximum / travel), maximum);
    }

    private void updateBlueprintScrollFromPointer(double mouseY) {
        int itemCount = rightEntryCount();
        int maximum = blueprintMaxScroll(itemCount);
        if (maximum == 0) {
            this.blueprintScrollRow = 0;
            return;
        }
        int travel = BLUEPRINT_SCROLL_TRACK_HEIGHT - BLUEPRINT_SCROLL_HANDLE_HEIGHT;
        double offset = mouseY - this.topPos - this.blueprintScrollbarGrabOffset - BLUEPRINT_SCROLL_TRACK_Y;
        this.blueprintScrollRow = scrollToRow(this.blueprintScrollRow, (int) Math.round(offset * maximum / travel), maximum);
    }

    private void updateElementScrollFromPointer(double mouseY, int objectCount) {
        int maxScroll = elementMaxScroll(objectCount);
        if (maxScroll == 0) {
            this.elementScrollRow = 0;
            return;
        }
        int travel = ELEMENT_SCROLL_TRACK_HEIGHT - ELEMENT_SCROLL_HANDLE_HEIGHT;
        double offset = mouseY - this.topPos - this.elementScrollbarGrabOffset - ELEMENT_SCROLL_TRACK_Y;
        this.elementScrollRow = scrollToRow(this.elementScrollRow, (int) Math.round(offset * maxScroll / travel), maxScroll);
    }

    private int scrollToRow(int current, int requested, int maximum) {
        int row = Math.clamp(requested, 0, maximum);
        if (row != current) {
            playScrollTick();
        }
        return row;
    }

    private void playScrollTick() {
        long now = Util.getMillis();
        if (now >= this.nextScrollSound) {
            PlasticraftGuiSounds.tick(1.15f, 0.25f);
            this.nextScrollSound = now + 50;
        }
    }

    private void clampElementScrollRow(int objectCount) {
        this.elementScrollRow = Math.clamp(this.elementScrollRow, 0, elementMaxScroll(objectCount));
    }

    private int elementScrollbarHandleY(int objectCount) {
        int maxScroll = elementMaxScroll(objectCount);
        if (maxScroll == 0) return ELEMENT_SCROLL_TRACK_Y;
        int travel = ELEMENT_SCROLL_TRACK_HEIGHT - ELEMENT_SCROLL_HANDLE_HEIGHT;
        return ELEMENT_SCROLL_TRACK_Y + travel * this.elementScrollRow / maxScroll;
    }

    private static int elementScrollbarHandleX() {
        return ELEMENT_SCROLL_TRACK_X;
    }

    private static int elementMaxScroll(int objectCount) {
        return Math.max(0, elementRowCount(objectCount) - ELEMENT_VISIBLE_ROWS);
    }

    private static int elementRowCount(int objectCount) {
        return Math.max(1, (objectCount + 1) / 2);
    }

    private void clampBlueprintScroll(int itemCount) {
        this.blueprintScrollRow = Math.clamp(this.blueprintScrollRow, 0, blueprintMaxScroll(itemCount));
    }

    private void clampTypeScroll(int itemCount) {
        this.typeScrollRow = Math.clamp(this.typeScrollRow, 0, typeMaxScroll(itemCount));
    }

    private int typeScrollbarHandleY(int itemCount) {
        int maximum = typeMaxScroll(itemCount);
        if (maximum == 0) return CATEGORY_SCROLL_TRACK_Y;
        int travel = CATEGORY_SCROLL_TRACK_HEIGHT - CATEGORY_SCROLL_HANDLE_HEIGHT;
        return CATEGORY_SCROLL_TRACK_Y + travel * this.typeScrollRow / maximum;
    }

    private static int typeMaxScroll(int itemCount) {
        return Math.max(0, itemCount - CATEGORY_VISIBLE_ROWS);
    }

    private int blueprintScrollbarHandleY(int itemCount) {
        int maximum = blueprintMaxScroll(itemCount);
        if (maximum == 0) return BLUEPRINT_SCROLL_TRACK_Y;
        int travel = BLUEPRINT_SCROLL_TRACK_HEIGHT - BLUEPRINT_SCROLL_HANDLE_HEIGHT;
        return BLUEPRINT_SCROLL_TRACK_Y + travel * this.blueprintScrollRow / maximum;
    }

    private static int blueprintMaxScroll(int itemCount) {
        return Math.max(0, itemCount - BLUEPRINT_VISIBLE_ROWS);
    }

    private boolean handleContextClick(double mouseX, double mouseY, int button) {
        if (!this.contextMenuOpen) return false;
        List<ContextAction> actions = contextActions();
        int localX = (int) mouseX - this.leftPos;
        int localY = (int) mouseY - this.topPos;
        if (localX < this.contextMenuX || localX >= this.contextMenuX + CONTEXT_WIDTH
            || localY < this.contextMenuY + 1
            || localY >= this.contextMenuY + 1 + actions.size() * CONTEXT_ROW_HEIGHT) {
            this.contextMenuOpen = false;
            return true;
        }
        if (button != 0) return true;
        int row = (localY - this.contextMenuY - 1) / CONTEXT_ROW_HEIGHT;
        ContextAction action = actions.get(row);
        if (action.enabled.getAsBoolean()) {
            PlasticraftGuiSounds.click();
            executeContextAction(action.kind);
        }
        if (action.kind != ContextActionKind.RENAME) this.contextMenuOpen = false;
        return true;
    }

    private void executeContextAction(ContextActionKind action) {
        switch (action) {
            case TAKEOVER -> PacketDistributor.sendToServer(new MoldingTakeoverPacket(
                this.menu.chamberPos(), this.menu.sessionId(), this.editor.authoritativeRevision()
            ));
            case CREATE_CUBE -> createCubeAtViewportOrigin();
            case RENAME -> openRename();
            case DELETE -> {
                if (this.editor.deleteSelection()) syncElementSelectionAnchor();
            }
            case DELETE_ALL -> {
                if (this.editor.deleteAllElements()) syncElementSelectionAnchor();
            }
            case HIDE -> this.editor.toggleHidden();
            case LOCK -> this.editor.toggleLocked();
            case GROUP -> {
                if (this.editor.groupSelection()) syncElementSelectionAnchor();
            }
            case CENTER_PIVOT -> this.editor.centerPivot();
            case FOCUS -> focusSelection();
            case RESET_CAMERA -> this.camera.reset();
            default -> throw new IllegalStateException("未知上下文菜单操作 " + action);
        }
    }

    private List<ContextAction> contextActions() {
        List<ContextAction> actions = new ArrayList<>();
        if (!this.editor.writable() || imprintReadOnly()) {
            actions.add(new ContextAction(
                ContextActionKind.TAKEOVER,
                "screen.anvilcraftplasticraft.molding.takeover",
                () -> true
            ));
        } else {
            actions.add(context(ContextActionKind.CREATE_CUBE, "new_cube", () -> !this.editor.pending()));
            actions.add(context(ContextActionKind.RENAME, "rename", () -> !this.editor.selection().isEmpty()));
            actions.add(context(ContextActionKind.DELETE, "delete", () -> !this.editor.selection().isEmpty()));
            actions.add(context(
                ContextActionKind.DELETE_ALL,
                "delete_all",
                () -> !this.editor.model().elements().isEmpty()
            ));
            actions.add(context(ContextActionKind.HIDE, "hide", () -> !this.editor.selection().isEmpty()));
            actions.add(context(ContextActionKind.LOCK, "lock", () -> !this.editor.selection().isEmpty()));
            actions.add(context(ContextActionKind.GROUP, "group", () -> !this.editor.selection().isEmpty()));
            actions.add(context(ContextActionKind.CENTER_PIVOT, "center_pivot", () -> !this.editor.selection().isEmpty()));
        }
        actions.add(context(ContextActionKind.FOCUS, "focus", () -> !this.editor.selection().isEmpty()));
        actions.add(context(ContextActionKind.RESET_CAMERA, "reset_camera", () -> true));
        return actions;
    }

    private ContextAction context(ContextActionKind kind, String name, BooleanSupplier enabled) {
        return new ContextAction(kind, "screen.anvilcraftplasticraft.molding.context." + name, enabled);
    }

    private void openContextMenu(double mouseX, double mouseY) {
        int localX = (int) Math.floor(mouseX - this.leftPos);
        int localY = (int) Math.floor(mouseY - this.topPos);
        int height = contextActions().size() * CONTEXT_ROW_HEIGHT + 2;
        int availableWidth = this.expandedEditor ? this.workspaceLayout.width() : LOGICAL_WIDTH;
        int availableHeight = this.expandedEditor ? this.workspaceLayout.height() : LOGICAL_HEIGHT;
        this.contextMenuX = Math.clamp(localX, 2, Math.max(2, availableWidth - CONTEXT_WIDTH - 2));
        this.contextMenuY = Math.clamp(localY, 2, Math.max(2, availableHeight - height - 2));
        this.contextMenuSelection = 0;
        this.contextPointerX = (int) mouseX;
        this.contextPointerY = (int) mouseY;
        this.contextMenuOpen = true;
    }

    private boolean handleCameraKey(int keyCode) {
        if (!this.expandedEditor && this.hoveredSlot != null
            && keyCode >= InputConstants.KEY_0 && keyCode <= InputConstants.KEY_9) return false;
        MoldingViewPreset preset = switch (keyCode) {
            case InputConstants.KEY_NUMPAD1, InputConstants.KEY_1 -> Screen.hasControlDown()
                ? MoldingViewPreset.BACK : MoldingViewPreset.FRONT;
            case InputConstants.KEY_NUMPAD3, InputConstants.KEY_3 -> Screen.hasControlDown()
                ? MoldingViewPreset.LEFT : MoldingViewPreset.RIGHT;
            case InputConstants.KEY_NUMPAD7, InputConstants.KEY_7 -> Screen.hasControlDown()
                ? MoldingViewPreset.BOTTOM : MoldingViewPreset.TOP;
            case InputConstants.KEY_NUMPAD5, InputConstants.KEY_5 -> MoldingViewPreset.PERSPECTIVE;
            default -> null;
        };
        if (preset == null) return false;
        this.camera.setPreset(preset);
        return true;
    }

    private void focusSelection() {
        if (!this.editor.selection().isEmpty()) {
            this.camera.focus(this.editor.selectionCenter(), this.editor.selectionExtent(), viewportWidth(), viewportHeight());
        } else {
            focusModel();
        }
    }

    private boolean createCubeAtViewportOrigin() {
        if (!this.editor.createCube()) return false;
        syncElementSelectionAnchor();
        ensurePrimaryVisible();
        refreshNumericFields();
        return true;
    }

    private void syncElementSelectionAnchor() {
        this.elementSelectionAnchor = this.editor.selection().primary().orElse(null);
    }

    private void createNumericFields() {
        this.numericFields.clear();
        MoldingNumericProperty[] properties = MoldingNumericProperty.values();
        MoldingAxis[] axes = MoldingAxis.values();
        for (int propertyIndex = 0; propertyIndex < properties.length; propertyIndex++) {
            for (int axisIndex = 0; axisIndex < axes.length; axisIndex++) {
                EditBox box = new CenteredEditBox(
                    this.font,
                    24,
                    13,
                    Component.translatable("screen.anvilcraftplasticraft.molding.numeric")
                );
                box.setMaxLength(64);
                box.setBordered(false);
                box.setFilter(PlasticMoldingChamberScreen::isNumericText);
                NumericField field = new NumericField(properties[propertyIndex], axes[axisIndex], box);
                this.numericFields.add(field);
                this.addRenderableWidget(box);
            }
        }
    }

    private void updateNumericFieldTooltip(double mouseX, double mouseY) {
        for (NumericField field : this.numericFields) {
            if (!field.box.visible || !field.box.isMouseOver(mouseX, mouseY)) continue;
            Component property = Component.translatable(
                "screen.anvilcraftplasticraft.molding.numeric."
                    + field.property.name().toLowerCase(Locale.ROOT)
            );
            this.hoveredControlTooltip = List.of(Component.translatable(
                "screen.anvilcraftplasticraft.molding.numeric.tooltip",
                property,
                field.axis.name().toLowerCase(Locale.ROOT)
            ));
            return;
        }
    }

    private EditBox createOverlaySearchBox(String hintKey) {
        EditBox box = createSearchBox(Component.translatable(hintKey).withStyle(ChatFormatting.WHITE));
        box.setTextColor(0xFFFFFFFF);
        return box;
    }

    private EditBox createSearchBox(Component hint) {
        EditBox box = new VerticallyOffsetEditBox(this.font, 60, 11, hint);
        box.setMaxLength(32);
        box.setBordered(false);
        box.setHint(hint);
        return box;
    }

    private void updateLayout() {
        int availableWidth = MoldingGuiTransform.availableWidth(this.width, net.neoforged.fml.ModList.get().isLoaded("jei"));
        if (this.expandedEditor) {
            this.workspaceLayout = MoldingWorkspaceLayout.fit(availableWidth, this.height);
            this.layoutTransform = MoldingGuiTransform.fit(availableWidth, this.height,
                this.workspaceLayout.width(), this.workspaceLayout.height(), LAYOUT_PADDING,
                this.minecraft.getWindow().getGuiScale());
            this.leftPos = 0;
            this.topPos = 0;
            this.colorPanel.updateLayout(this.leftPos, this.topPos, false);
            this.panelBounds = this.layoutTransform.screenBounds(0, 0, this.workspaceLayout.width(), this.workspaceLayout.height());
            this.sidePanelBounds = List.of();
            for (int index = 0; index < this.numericFields.size(); index++) {
                NumericField field = this.numericFields.get(index);
                field.box.setX(this.workspaceLayout.fieldX(index % 3) + 10);
                field.box.setY(this.workspaceLayout.fieldY(index / 3));
                field.box.setWidth(this.workspaceLayout.fieldWidth() - 10);
            }
            this.leftSearch.setVisible(false);
            this.rightSearch.setVisible(false);
            this.blueprintRenameField.setVisible(false);
            this.outlinerSearch.setX(this.workspaceLayout.sidebarX() + 6);
            this.outlinerSearch.setY(142);
            this.outlinerSearch.setWidth(this.workspaceLayout.sidebarWidth() - 12);
            this.outlinerSearch.setVisible(!imprinting());
            if (this.renameField.isVisible()) positionRenameField();
            return;
        }
        if (this.outlinerSearch != null) {
            this.outlinerSearch.setVisible(false);
            clearFieldFocus(this.outlinerSearch);
        }
        if (this.leftOverlayOpen && this.rightOverlayOpen && !canDisplayBothOverlays()) {
            if (this.rightOverlayOpenedLast) this.leftOverlayOpen = false;
            else this.rightOverlayOpen = false;
        }
        int visibleMinX = this.leftOverlayOpen ? -(OVERLAY_WIDTH - 1) : 0;
        int visibleMaxX = this.rightOverlayOpen ? LOGICAL_WIDTH + OVERLAY_WIDTH - 1 : LOGICAL_WIDTH;
        int visibleWidth = visibleMaxX - visibleMinX;
        this.layoutTransform = MoldingGuiTransform.fit(
            availableWidth,
            this.height,
            visibleWidth,
            LOGICAL_HEIGHT,
            LAYOUT_PADDING,
            this.minecraft.getWindow().getGuiScale()
        );
        this.leftPos = -visibleMinX;
        this.topPos = 0;
        this.colorPanel.updateLayout(this.leftPos, this.topPos, imprinting());
        this.panelBounds = this.layoutTransform.screenBounds(this.leftPos, this.topPos, LOGICAL_WIDTH, LOGICAL_HEIGHT);
        List<Rect2i> sidePanels = new ArrayList<>(2);
        if (this.leftOverlayOpen) {
            sidePanels.add(this.layoutTransform.screenBounds(this.leftPos - 72, OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT));
        }
        if (this.rightOverlayOpen) {
            sidePanels.add(this.layoutTransform.screenBounds(this.leftPos + 348, OVERLAY_Y, OVERLAY_WIDTH, OVERLAY_HEIGHT));
        }
        this.sidePanelBounds = List.copyOf(sidePanels);
        for (int index = 0; index < this.numericFields.size(); index++) {
            NumericField field = this.numericFields.get(index);
            int property = index / 3;
            int axis = index % 3;
            field.box.setX(this.leftPos + 270 + axis * 24);
            field.box.setY(this.topPos + 23 + property * 14);
            field.box.setWidth(24);
        }
        if (this.leftSearch != null) {
            this.leftSearch.setX(this.leftPos - 68);
            this.leftSearch.setY(this.topPos + 76);
            this.leftSearch.setVisible(this.leftOverlayOpen);
            if (!this.leftOverlayOpen) {
                clearFieldFocus(this.leftSearch);
            }
        }
        if (this.rightSearch != null) {
            this.rightSearch.setX(this.leftPos + 357);
            this.rightSearch.setY(this.topPos + 76);
            this.rightSearch.setVisible(this.rightOverlayOpen);
            if (!this.rightOverlayOpen) {
                clearFieldFocus(this.rightSearch);
            }
        }
        if (this.renameField != null && this.renameField.isVisible()) positionRenameField();
        if (this.blueprintRenameField != null) {
            this.blueprintRenameField.setVisible(this.rightOverlayOpen && !this.renamingBlueprintFileId.isEmpty());
            if (this.blueprintRenameField.isVisible()) {
                positionBlueprintRenameField();
            } else if (!this.rightOverlayOpen) {
                closeBlueprintRename();
            }
        }
    }

    private static GuiRect blueprintEntryRect(int row) {
        return new GuiRect(357, 90 + row * 15, 52, 15);
    }

    private boolean canDisplayBothOverlays() {
        double guiScale = this.minecraft.getWindow().getGuiScale();
        int availableWidth = Math.max(1,
            MoldingGuiTransform.availableWidth(this.width, net.neoforged.fml.ModList.get().isLoaded("jei")) - LAYOUT_PADDING * 2);
        int availableHeight = Math.max(1, this.height - LAYOUT_PADDING * 2);
        return availableWidth * guiScale >= FULL_LAYOUT_WIDTH
            && availableHeight * guiScale >= LOGICAL_HEIGHT;
    }

    private void refreshNumericFields() {
        boolean visible = !imprinting();
        boolean active = visible && this.editor.writable() && this.editor.hasTransformableSelection();
        for (NumericField field : this.numericFields) {
            field.box.setVisible(visible);
            field.box.active = active;
            if (field.box.isFocused() && field.box.active) continue;
            if (!field.box.active) {
                clearFieldFocus(field.box);
            }
            Optional<Double> value = this.editor.numericValue(field.property, field.axis);
            field.box.setValue(value.map(PlasticMoldingChamberScreen::formatNumber).orElse(""));
            field.box.setHint(Component.literal(this.editor.selection().isEmpty() ? "" : "—"));
            field.box.setTextColor(this.invalidNumeric == field ? 0xFFFF6969 : 0xFFE0E0E0);
        }
    }

    private boolean commitFocusedNumeric() {
        NumericField focused = focusedNumeric();
        if (focused == null) return true;
        String text = focused.box.getValue().strip();
        String current = this.editor.numericValue(focused.property, focused.axis)
            .map(PlasticMoldingChamberScreen::formatNumber).orElse("");
        if (!text.equals(current) && !this.editor.setNumeric(focused.property, focused.axis, text)) {
            this.invalidNumeric = focused;
            focused.box.setTextColor(0xFFFF6969);
            feedback(this.editor.pending() ? "pending" : "numeric_invalid");
            return false;
        }
        clearFieldFocus(focused.box);
        this.setFocused(null);
        this.invalidNumeric = null;
        refreshNumericFields();
        return true;
    }

    private void openRename() {
        if (!this.editor.writable() || this.editor.pending()) {
            feedback(this.editor.pending() ? "pending" : "read_only");
            return;
        }
        Optional<String> primaryName = this.editor.primaryName();
        if (primaryName.isEmpty() || this.renameField == null) return;
        this.contextMenuOpen = false;
        this.renameField.setValue(primaryName.get());
        this.renameField.setVisible(true);
        positionRenameField();
        this.renameField.setFocused(true);
        this.setFocused(this.renameField);
        this.renameField.moveCursorToEnd(false);
    }

    private void positionRenameField() {
        int width = this.expandedEditor ? this.workspaceLayout.width() : LOGICAL_WIDTH;
        int height = this.expandedEditor ? this.workspaceLayout.height() : LOGICAL_HEIGHT;
        this.renameField.setX(this.leftPos + Math.clamp(this.contextMenuX, 2, width - CONTEXT_WIDTH - 2));
        this.renameField.setY(this.topPos + Math.clamp(this.contextMenuY, 2, height - 15));
    }

    private boolean commitRename() {
        if (this.renameField == null) return true;
        String name = this.renameField.getValue().strip();
        if (!this.editor.primaryName().filter(name::equals).isPresent() && !this.editor.renamePrimary(name)) {
            feedback(this.editor.pending() ? "pending" : "rename_invalid");
            return false;
        }
        closeRename();
        return true;
    }

    private void closeRename() {
        if (this.renameField == null) return;
        clearFieldFocus(this.renameField);
        if (this.getFocused() == this.renameField) this.setFocused(null);
        this.renameField.setVisible(false);
        this.contextMenuOpen = false;
    }

    private void openBlueprintRename(MoldingBlueprintSummary summary) {
        if (this.blueprintRenameField == null) return;
        closeRename();
        this.renamingBlueprintFileId = summary.fileId();
        this.renamingBlueprintToken = summary.fileToken();
        this.blueprintRenameField.setValue(summary.displayName());
        this.blueprintRenameField.setVisible(true);
        positionBlueprintRenameField();
        this.blueprintRenameField.setFocused(true);
        this.setFocused(this.blueprintRenameField);
        this.blueprintRenameField.moveCursorToEnd(false);
    }

    private void positionBlueprintRenameField() {
        if (this.blueprintRenameField == null || this.renamingBlueprintFileId.isEmpty()) return;
        List<MoldingBlueprintSummary> filtered = filteredBlueprints();
        for (int row = 0; row < BLUEPRINT_VISIBLE_ROWS; row++) {
            int index = this.blueprintScrollRow + row;
            if (index >= filtered.size()) break;
            MoldingBlueprintSummary rowModel = filtered.get(index);
            if (!rowModel.fileId().equals(this.renamingBlueprintFileId) || rowModel.fileToken() != this.renamingBlueprintToken) {
                continue;
            }
            GuiRect entry = blueprintEntryRect(row);
            this.blueprintRenameField.setX(this.leftPos + entry.x + 2);
            this.blueprintRenameField.setY(this.topPos + entry.y + 2);
            return;
        }
        closeBlueprintRename();
    }

    private void commitBlueprintRename() {
        positionBlueprintRenameField();
        if (this.blueprintRenameField == null || !this.blueprintRenameField.isVisible()) return;
        String fileId = this.renamingBlueprintFileId;
        long fileToken = this.renamingBlueprintToken;
        String requested = this.blueprintRenameField.getValue().strip();
        closeBlueprintRename();
        if (fileId.isEmpty() || requested.isEmpty()) return;
        Optional<MoldingBlueprintSummary> current = this.menu.blueprints().stream()
            .filter(summary -> summary.fileId().equals(fileId))
            .findFirst();
        if (current.isEmpty()) return;
        MoldingBlueprintSummary summary = current.get();
        if (requested.equals(summary.displayName()) && requested.equals(summary.name())) return;
        PacketDistributor.sendToServer(new MoldingBlueprintRenamePacket(
            this.menu.chamberPos(),
            this.menu.sessionId(),
            this.menu.revision(),
            fileId,
            fileToken,
            requested
        ));
    }

    private void closeBlueprintRename() {
        this.renamingBlueprintFileId = "";
        this.renamingBlueprintToken = 0L;
        if (this.blueprintRenameField == null) return;
        clearFieldFocus(this.blueprintRenameField);
        if (this.getFocused() == this.blueprintRenameField) this.setFocused(null);
        this.blueprintRenameField.setVisible(false);
    }

    private void synchronizeMenuSnapshot() {
        boolean editable = this.menu.modelEditable();
        if (this.seenMenuModel == this.menu.model()
            && this.seenMenuRevision == this.menu.revision()
            && this.seenWritable == editable
            && this.seenWriterName.equals(this.menu.writerName())) {
            return;
        }
        if (!this.editor.pending() && this.seenMenuRevision == this.menu.revision()
            && this.seenWritable == editable && this.seenWriterName.equals(this.menu.writerName())
            && this.seenMenuModel.equals(this.menu.model())) {
            this.seenMenuModel = this.menu.model();
            return;
        }
        this.seenMenuModel = this.menu.model();
        this.seenMenuRevision = this.menu.revision();
        this.seenWritable = editable;
        this.seenWriterName = this.menu.writerName();
        this.editor.syncAuthoritative(this.menu.model(), this.menu.revision(), editable);
        cancelEditorGesture();
        if (!editable) {
            cancelLockConfirmation();
            closeRename();
        }
        refreshNumericFields();
        ensurePrimaryVisible();
        if (this.leftOverlayOpen) ensureSelectedTypeVisible();
    }

    private void synchronizeTitleMessage() {
        long generation = this.menu.titleMessageGeneration();
        if (generation == this.seenTitleMessageGeneration) return;
        this.seenTitleMessageGeneration = generation;
        this.titleMessageTicks = TITLE_MESSAGE_TICKS;
    }

    private void synchronizeBlueprintList() {
        if (this.seenBlueprintListGeneration == this.menu.blueprintListGeneration()) return;
        this.seenBlueprintListGeneration = this.menu.blueprintListGeneration();
        String requestedSelection = this.menu.selectedBlueprintFileId();
        List<MoldingBlueprintSummary> filtered = filteredBlueprints();
        this.blueprintSelection = filtered.stream()
            .filter(summary -> requestedSelection.isEmpty() ? isSelectedBlueprint(summary) : summary.fileId().equals(requestedSelection))
            .findFirst().orElse(null);
        if (!this.renamingBlueprintFileId.isEmpty()
            && this.menu.blueprints().stream()
                .noneMatch(summary -> summary.fileId().equals(this.renamingBlueprintFileId))) {
            closeBlueprintRename();
        }
        this.diskConfirmation = null;
        clampBlueprintScroll(filtered.size());
        if (!requestedSelection.isEmpty()) ensureSelectedBlueprintVisible(filtered);
    }

    private List<MoldingBlueprintSummary> filteredBlueprints() {
        String query = this.rightSearch == null ? "" : this.rightSearch.getValue().strip().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return this.menu.blueprints();
        return this.menu.blueprints().stream()
            .filter(summary -> summary.fileId().toLowerCase(Locale.ROOT).contains(query)
                || summary.displayName().toLowerCase(Locale.ROOT).contains(query)
                || summary.name().toLowerCase(Locale.ROOT).contains(query)
                || summary.ownerName().toLowerCase(Locale.ROOT).contains(query))
            .toList();
    }

    private boolean isSelectedBlueprint(MoldingBlueprintSummary summary) {
        return this.blueprintSelection != null && summary.fileToken() == this.blueprintSelection.fileToken()
            && summary.fileId().equals(this.blueprintSelection.fileId());
    }

    private Optional<MoldingBlueprintSummary> selectedBlueprint() {
        return this.blueprintSelection == null ? Optional.empty()
            : filteredBlueprints().stream().filter(this::isSelectedBlueprint).findFirst();
    }

    private void ensureSelectedBlueprintVisible(List<MoldingBlueprintSummary> filtered) {
        for (int index = 0; index < filtered.size(); index++) {
            if (!isSelectedBlueprint(filtered.get(index))) {
                continue;
            }
            if (index < this.blueprintScrollRow) this.blueprintScrollRow = index;
            else if (index >= this.blueprintScrollRow + BLUEPRINT_VISIBLE_ROWS) {
                this.blueprintScrollRow = index - BLUEPRINT_VISIBLE_ROWS + 1;
            }
            return;
        }
    }

    private void ensureSelectedTypeVisible() {
        List<MoldingProductType> filtered = filteredProductTypes();
        ResourceLocation selectedType = selectedProductType();
        boolean selectedVisible = filtered.stream().anyMatch(type -> type.id().equals(selectedType));
        if (!selectedVisible && this.leftSearch != null && !this.leftSearch.getValue().isEmpty()) {
            this.leftSearch.setValue("");
            filtered = filteredProductTypes();
        }
        clampTypeScroll(filtered.size());
        for (int index = 0; index < filtered.size(); index++) {
            if (!filtered.get(index).id().equals(selectedType)) continue;
            if (index < this.typeScrollRow) this.typeScrollRow = index;
            else if (index >= this.typeScrollRow + CATEGORY_VISIBLE_ROWS) {
                this.typeScrollRow = index - CATEGORY_VISIBLE_ROWS + 1;
            }
            return;
        }
    }

    private void ensurePrimaryVisible() {
        Optional<UUID> primary = this.editor.selection().primary();
        if (primary.isEmpty()) return;
        if (this.expandedEditor) {
            Map<UUID, MoldingGroup> groups = this.editor.model().groupMap();
            Optional<UUID> parent = this.editor.model().elements().stream()
                .filter(element -> element.id().equals(primary.get())).findFirst().flatMap(MoldingElement::groupId);
            if (parent.isEmpty() && groups.containsKey(primary.get())) parent = groups.get(primary.get()).parentId();
            while (parent.isPresent()) {
                this.collapsedGroups.remove(parent.get());
                MoldingGroup group = groups.get(parent.get());
                parent = group == null ? Optional.empty() : group.parentId();
            }
            List<MoldingOutliner.Row> rows = outlinerRows();
            if (rows.stream().noneMatch(row -> row.id().equals(primary.get())) && this.outlinerSearch != null) {
                this.outlinerSearch.setValue("");
                rows = outlinerRows();
            }
            int visible = this.workspaceLayout.outlinerRows();
            for (int index = 0; index < rows.size(); index++) {
                if (!rows.get(index).id().equals(primary.get())) continue;
                if (index < this.outlinerScroll) {
                    this.outlinerScroll = index;
                } else if (index >= this.outlinerScroll + visible) {
                    this.outlinerScroll = index - visible + 1;
                }
                return;
            }
            return;
        }
        List<SceneObject> objects = sceneObjects();
        for (int index = 0; index < objects.size(); index++) {
            if (!objects.get(index).id().equals(primary.get())) continue;
            int row = index / 2;
            if (row < this.elementScrollRow) {
                this.elementScrollRow = row;
            } else if (row >= this.elementScrollRow + 2) {
                this.elementScrollRow = row - 1;
            }
            return;
        }
    }

    private List<SceneObject> sceneObjects() {
        List<SceneObject> objects = new ArrayList<>();
        List<MoldingElement> elements = this.editor.model().elements();
        Map<UUID, MoldingGroup> groups = this.editor.model().groupMap();
        for (MoldingGroup group : this.editor.model().groups()) {
            objects.add(new SceneObject(
                group.id(),
                group.name(),
                "G",
                "screen.anvilcraftplasticraft.molding.element.group",
                false,
                group.visible(),
                group.locked()
            ));
        }
        for (MoldingElement element : elements) {
            objects.add(sceneObject(element, groups));
        }
        return objects;
    }

    private int elementEntryCount() {
        return sceneObjects().size() + 1;
    }

    private static SceneObject sceneObject(MoldingElement element, Map<UUID, MoldingGroup> groups) {
        boolean visible = element.visible();
        boolean locked = element.locked();
        MoldingGroup group = element.groupId().map(groups::get).orElse(null);
        while (group != null) {
            visible &= group.visible();
            locked |= group.locked();
            group = group.parentId().map(groups::get).orElse(null);
        }
        return new SceneObject(
            element.id(),
            element.name(),
            "C",
            "screen.anvilcraftplasticraft.molding.element.cube",
            true,
            visible,
            locked
        );
    }

    private void sendCommand(long baseRevision, MoldingCommand command) {
        PacketDistributor.sendToServer(new MoldingEditPacket(
            this.menu.chamberPos(),
            this.menu.sessionId(),
            baseRevision,
            command
        ));
    }

    private void sendMachineAction(MoldingMachineAction action, int value) {
        this.canvas.afterSync(() -> sendMachinePacket(this.menu, action, value));
    }

    private static void sendMachinePacket(PlasticMoldingChamberMenu menu, MoldingMachineAction action, int value) {
        PacketDistributor.sendToServer(new MoldingMachinePacket(
            menu.chamberPos(),
            menu.sessionId(),
            menu.revision(),
            action,
            value
        ));
    }

    private int currentClayRequirement() {
        if (this.editor.isDragging() || this.menu.formingMode() != MoldingFormingMode.CASTING) {
            return 0;
        }
        try {
            BakedMoldingModel baked = MoldingModelBaker.bake(this.editor.model());
            return baked.analysis().empty() ? 0 : baked.analysis().clayBallRequirement();
        } catch (RuntimeException exception) {
            return 0;
        }
    }

    private Optional<MoldingTypeValidation> currentTypeValidation() {
        if (this.editor.isDragging() || imprinting()) {
            return Optional.empty();
        }
        EditableMoldingModel model = this.editor.model();
        if (this.cachedTypeValidationModel == model) return this.cachedTypeValidation;
        BakedMoldingModel baked = this.cachedSceneModel == model ? this.cachedBaked : null;
        if (baked == null) {
            try {
                baked = MoldingModelBaker.bake(model);
            } catch (RuntimeException exception) {
                this.cachedTypeValidationModel = model;
                this.cachedTypeValidation = Optional.empty();
                return Optional.empty();
            }
        }
        this.cachedTypeValidationModel = model;
        if (baked.budgetExceeded()) {
            this.cachedTypeValidation = Optional.of(MoldingTypeValidation.invalid("model_too_complex"));
            return this.cachedTypeValidation;
        }
        this.cachedTypeValidation = Optional.of(MoldingProductTypes.validate(
            model.requestedType(),
            model,
            baked
        ));
        return this.cachedTypeValidation;
    }

    private boolean modelFitsCurrentWorkspace() {
        if (imprinting()) {
            return true;
        }
        EditableMoldingModel model = this.editor.model();
        MoldingFormingMode formingMode = displayedFormingMode();
        boolean expanded = hasSpaceOvercompressor();
        if (this.cachedWorkspaceBoundsModel == model && this.cachedWorkspaceFormingMode == formingMode
            && this.cachedExpandedPrinting == expanded) {
            return this.cachedModelFitsWorkspace;
        }
        this.cachedWorkspaceBoundsModel = model;
        this.cachedWorkspaceFormingMode = formingMode;
        this.cachedExpandedPrinting = expanded;
        this.cachedModelFitsWorkspace = MoldingModelBounds.all(model)
            .map(bounds -> formingMode == MoldingFormingMode.PRINTING
                ? bounds.fitsPrintingWorkspace(expanded)
                : bounds.fitsWorkspaceSize())
            .orElse(true);
        return this.cachedModelFitsWorkspace;
    }

    private boolean hasSpaceOvercompressor() {
        return MoldingResourceFilter.SPACE_OVERCOMPRESSOR.matches(resourceStack(0))
            || MoldingResourceFilter.SPACE_OVERCOMPRESSOR.matches(resourceStack(1));
    }

    private String workspaceLimitMessageKey() {
        return displayedFormingMode() == MoldingFormingMode.PRINTING && !hasSpaceOvercompressor()
            ? "message.anvilcraftplasticraft.molding.printing_model_too_large"
            : "message.anvilcraftplasticraft.molding.model_too_large";
    }

    private ItemStack resourceStack(int index) {
        return this.menu.getSlot(PlasticMoldingChamberBlockEntity.RESOURCE_SLOT + index).getItem();
    }

    private boolean creativeOverrideActive() {
        return this.menu.creativeOverrideLocked()
            || PlasticMoldingChamberBlockEntity.isCreativeGenerator(resourceStack(0))
            || PlasticMoldingChamberBlockEntity.isCreativeGenerator(resourceStack(1));
    }

    private boolean typeOverrideActive() {
        return this.menu.typeOverrideCommitted()
            || creativeOverrideActive()
            || PlasticMoldingChamberBlockEntity.isMultiphaseTranscendium(resourceStack(0))
            || PlasticMoldingChamberBlockEntity.isMultiphaseTranscendium(resourceStack(1));
    }

    private boolean lockConstraintsSatisfied() {
        if (missingPrintingComponent() || !modelFitsCurrentWorkspace() && !creativeOverrideActive()) {
            return false;
        }
        return currentTypeValidation()
            .map(validation -> validation.valid() || !validation.reason().equals("model_too_complex") && typeOverrideActive())
            .orElse(false);
    }

    private boolean missingPrintingComponent() {
        return !imprinting() && MoldingProductTypes.requiresPrinting(this.editor.model().requestedType())
            && !this.menu.printingComponentPresent();
    }

    private MoldingFormingMode displayedFormingMode() {
        return this.menu.machineState() == PlasticMoldingMachineState.EDITABLE
            ? this.menu.formingMode()
            : this.menu.cycleFormingMode();
    }

    private static List<Component> typeValidationTooltip(MoldingTypeValidation validation) {
        return List.of(
            Component.translatable("screen.anvilcraftplasticraft.molding.type_invalid")
                .withStyle(ChatFormatting.RED),
            Component.translatable("message.anvilcraftplasticraft.molding."
                + (validation.reason().equals("model_too_complex") ? validation.reason() : "type_" + validation.reason()))
                .withStyle(ChatFormatting.RED)
        );
    }

    private ItemStack diskStack() {
        return this.menu.getSlot(PlasticMoldingChamberBlockEntity.DISK_SLOT).getItem();
    }

    private Optional<MoldingBlueprint> diskModel(ItemStack disk) {
        if (!ItemStack.isSameItemSameComponents(this.cachedDisk, disk)) {
            this.cachedDisk = disk.copy();
            this.cachedDiskModel = MoldingBlueprintDisk.read(disk);
        }
        return this.cachedDiskModel;
    }

    private boolean confirmationMatches(
        MoldingBlueprintDiskAction action,
        String fileId,
        String diskToken
    ) {
        return this.diskConfirmation != null
            && this.diskConfirmation.action == action
            && this.diskConfirmation.fileId.equals(fileId)
            && this.diskConfirmation.diskToken.equals(diskToken)
            && this.diskConfirmation.modelRevision == this.menu.revision();
    }

    private void displayOverwriteMessage(
        String oldName,
        String oldHash,
        String newName,
        String newHash
    ) {
        this.menu.showTitleMessage(Component.translatable(
            "message.anvilcraftplasticraft.molding.confirm_blueprint_overwrite",
            oldName,
            oldHash,
            newName,
            newHash.substring(0, Math.min(8, newHash.length()))
        ));
    }

    private void displayBlueprintMessage(String reason) {
        this.menu.showTitleMessage(Component.translatable("message.anvilcraftplasticraft.molding." + reason));
    }

    private boolean isDiskConfirmationControl(double mouseX, double mouseY) {
        if (new GuiRect(265, 162, 16, 34).contains(this.leftPos, this.topPos, mouseX, mouseY)) return true;
        return this.rightOverlayOpen
            && new GuiRect(357, 90, 52, 90).contains(this.leftPos, this.topPos, mouseX, mouseY);
    }

    private String marqueeLabel(String value, int width) {
        if (this.font.width(value) <= width) return value;
        String cycle = value + "   ";
        int start = (int) (Util.getMillis() / 300L % cycle.length());
        String rotated = cycle.substring(start) + cycle.substring(0, start) + cycle;
        return this.font.plainSubstrByWidth(rotated, width);
    }

    private void drawThreeFrameAtlas(
        GuiGraphics graphics,
        GuiRect rect,
        ResourceLocation atlas,
        boolean pressed,
        boolean enabled,
        int mouseX,
        int mouseY
    ) {
        int frame = pressed
            ? 2
            : enabled && rect.contains(this.leftPos, this.topPos, mouseX, mouseY) ? 1 : 0;
        drawAtlas(graphics, rect, atlas, 3, frame);
        if (!enabled) drawDisabledOverlay(graphics, rect);
    }

    private void drawShiftThreeFrameAtlas(
        GuiGraphics graphics,
        GuiRect rect,
        ResourceLocation atlas,
        boolean pressed,
        boolean enabled,
        int mouseX,
        int mouseY
    ) {
        int frame = pressed
            ? 2
            : enabled && rect.contains(this.leftPos, this.topPos, mouseX, mouseY) ? 1 : 0;
        if (Screen.hasShiftDown()) frame += 3;
        drawAtlas(graphics, rect, atlas, 6, frame);
        if (!enabled) drawDisabledOverlay(graphics, rect);
    }

    private void drawDisabledOverlay(GuiGraphics graphics, GuiRect rect) {
        graphics.fill(
            this.leftPos + rect.x,
            this.topPos + rect.y,
            this.leftPos + rect.x + rect.width,
            this.topPos + rect.y + rect.height,
            0x78000000
        );
    }

    private void drawAtlas(
        GuiGraphics graphics,
        GuiRect rect,
        ResourceLocation atlas,
        int frames,
        int frame
    ) {
        graphics.blit(
            atlas,
            this.leftPos + rect.x,
            this.topPos + rect.y,
            0.0F,
            (float) (Math.clamp(frame, 0, frames - 1) * rect.height),
            rect.width,
            rect.height,
            rect.width,
            rect.height * frames
        );
    }

    private void tooltip(GuiRect rect, int mouseX, int mouseY, String key) {
        if (rect.contains(this.leftPos, this.topPos, mouseX, mouseY)) {
            this.hoveredControlTooltip = List.of(Component.translatable(key));
        }
    }

    private List<FormattedCharSequence> wrapTooltip(List<Component> lines, int screenWidth, int mouseX) {
        int screenLimit = Math.max(1, screenWidth - 16);
        int leftSpace = Math.max(1, mouseX - 20);
        int rightSpace = Math.max(1, screenWidth - mouseX - 20);
        int lineWidth = Math.min(screenLimit, Math.max(40, Math.max(leftSpace, rightSpace)));
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (Component line : lines) wrapped.addAll(this.font.split(line, lineWidth));
        return List.copyOf(wrapped);
    }

    private boolean isInsideMain(
        int x,
        int y,
        int width,
        int height,
        double mouseX,
        double mouseY
    ) {
        return mouseX >= this.leftPos + x
            && mouseX < this.leftPos + x + width
            && mouseY >= this.topPos + y
            && mouseY < this.topPos + y + height;
    }

    private boolean isOverTextField(double mouseX, double mouseY) {
        for (NumericField field : this.numericFields) {
            if (field.box.visible && field.box.isMouseOver(mouseX, mouseY)) return true;
        }
        return this.leftSearch != null && this.leftSearch.isVisible() && this.leftSearch.isMouseOver(mouseX, mouseY)
            || this.rightSearch != null && this.rightSearch.isVisible() && this.rightSearch.isMouseOver(mouseX, mouseY)
            || this.renameField != null && this.renameField.isVisible() && this.renameField.isMouseOver(mouseX, mouseY)
            || this.blueprintRenameField != null
                && this.blueprintRenameField.isVisible()
                && this.blueprintRenameField.isMouseOver(mouseX, mouseY)
            || this.outlinerSearch != null && this.outlinerSearch.isVisible() && this.outlinerSearch.isMouseOver(mouseX, mouseY);
    }

    private boolean isOverSearchField(double mouseX, double mouseY) {
        return this.leftSearch != null && this.leftSearch.isVisible() && this.leftSearch.isMouseOver(mouseX, mouseY)
            || this.rightSearch != null && this.rightSearch.isVisible() && this.rightSearch.isMouseOver(mouseX, mouseY)
            || this.outlinerSearch != null && this.outlinerSearch.isVisible() && this.outlinerSearch.isMouseOver(mouseX, mouseY);
    }

    private void clearSearchFocus() {
        if (focusedSearch() != null) {
            this.setFocused(null);
        }
    }

    private void clearFieldFocus(EditBox box) {
        if (this.getFocused() == box) {
            this.setFocused(null);
        }
    }

    private @Nullable NumericField focusedNumeric() {
        return this.numericFields.stream().filter(field -> field.box.isFocused()).findFirst().orElse(null);
    }

    private @Nullable EditBox focusedSearch() {
        if (this.leftSearch != null && this.leftSearch.isFocused()) return this.leftSearch;
        if (this.rightSearch != null && this.rightSearch.isFocused()) return this.rightSearch;
        if (this.outlinerSearch != null && this.outlinerSearch.isFocused()) return this.outlinerSearch;
        return null;
    }

    private double toLogicalX(double mouseX) {
        return this.layoutTransform.toLogicalX(mouseX);
    }

    private double toLogicalY(double mouseY) {
        return this.layoutTransform.toLogicalY(mouseY);
    }

    private static boolean isNumericText(String text) {
        return text.length() <= 64 && text.matches("[0-9eE+*/=.()\\s-]*");
    }

    private static String formatNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-8D) return Long.toString(Math.round(value));
        return String.format(Locale.ROOT, "%.3f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static ResourceLocation texture(String path) {
        return AnvilcraftPlasticraft.of(path);
    }

    private static ResourceLocation widget(String name) {
        return texture("textures/gui/button/plastic_molding_chamber/" + name);
    }

    private int viewportX() {
        return this.expandedEditor ? this.workspaceLayout.viewportX() : VIEWPORT_X;
    }

    private int viewportY() {
        return this.expandedEditor ? this.workspaceLayout.viewportY() : VIEWPORT_Y;
    }

    private int viewportWidth() {
        return this.expandedEditor ? this.workspaceLayout.viewportWidth() : VIEWPORT_WIDTH;
    }

    private int viewportHeight() {
        return this.expandedEditor ? this.workspaceLayout.viewportHeight() : VIEWPORT_HEIGHT;
    }

    private GuiRect toolRect(int index) {
        return this.expandedEditor ? new GuiRect(7, 30 + index * 22, 16, 16)
            : new GuiRect(9, 19 + index * 18, 16, 16);
    }

    private void toggleWorkspace() {
        if (!this.menu.getCarried().isEmpty()) {
            feedback("put_down_item");
            return;
        }
        if (!commitFocusedNumeric()) return;
        cancelEditorGesture();
        closeRename();
        closeBlueprintRename();
        clearSearchFocus();
        this.expandedEditor = !this.expandedEditor;
        this.resourceFilterMenu = null;
        this.contextMenuOpen = false;
        this.pressedWorkspaceAction = null;
        updateLayout();
        refreshNumericFields();
        ensurePrimaryVisible();
    }

    private void renderWorkspace(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int width = this.workspaceLayout.width();
        int height = this.workspaceLayout.height();
        int sidebar = this.workspaceLayout.sidebarX();
        graphics.fill(0, 0, width, height, 0xF51C1E22);
        graphics.fill(0, 0, width, 23, 0xFF30343A);
        graphics.fill(sidebar, 26, width - 4, height - 22, 0xFF292C31);
        NeoForge.EVENT_BUS.post(new ContainerScreenEvent.Render.Background(this, graphics, this.screenMouseX, this.screenMouseY));
        renderViewport(graphics, mouseX, mouseY, partialTick);
        renderToolButtons(graphics, mouseX, mouseY);
        for (WorkspaceAction action : WorkspaceAction.values()) {
            GuiRect rect = workspaceButtonRect(action);
            boolean enabled = workspaceActionEnabled(action);
            boolean hovered = rect.contains(0, 0, mouseX, mouseY);
            drawWorkspaceButton(graphics, rect, workspaceActionKey(action), enabled, hovered,
                this.pressedWorkspaceAction == action);
            if (hovered) {
                this.hoveredControlTooltip = List.of(Component.translatable(
                    "screen.anvilcraftplasticraft.molding.workspace." + action.name().toLowerCase(Locale.ROOT) + ".tooltip"));
            }
        }
        int[] colors = {0xFFF06B6B, 0xFF70E281, 0xFF6F9EFF};
        MoldingNumericProperty[] properties = MoldingNumericProperty.values();
        for (int property = 0; property < properties.length; property++) {
            int fieldY = this.workspaceLayout.fieldY(property);
            graphics.drawString(this.font, Component.translatable("screen.anvilcraftplasticraft.molding.numeric."
                + properties[property].name().toLowerCase(Locale.ROOT))
                .append(properties[property] == MoldingNumericProperty.ROTATION ? " (°)" : " (px)"),
                sidebar + 6, fieldY - 10, 0xFFD9DEE5, false);
            for (int axis = 0; axis < 3; axis++) {
                NumericField field = this.numericFields.get(property * 3 + axis);
                int x = this.workspaceLayout.fieldX(axis);
                graphics.fill(x, fieldY - 1, x + this.workspaceLayout.fieldWidth(), fieldY + 14,
                    field.box.isFocused() ? 0xFF414650 : 0xFF202328);
                graphics.fill(x, fieldY + 13, x + this.workspaceLayout.fieldWidth(), fieldY + 14,
                    this.invalidNumeric == field ? 0xFFFF6969 : colors[axis]);
                graphics.drawString(this.font, MoldingAxis.values()[axis].name(), x + 2, fieldY + 3, colors[axis], false);
            }
        }
        graphics.drawString(this.font, Component.translatable("screen.anvilcraftplasticraft.molding.workspace.outliner"),
            sidebar + 6, 130, 0xFFD9DEE5, false);
        renderOutliner(graphics, mouseX, mouseY);
        String status = this.editorFeedbackTicks > 0
            ? Component.translatable(this.editorFeedback).getString()
            : this.editor.pending() ? Component.translatable("screen.anvilcraftplasticraft.molding.workspace.pending").getString()
            : !this.editor.writable() ? Component.translatable("screen.anvilcraftplasticraft.molding.workspace.read_only").getString()
            : Component.translatable("screen.anvilcraftplasticraft.molding.workspace.status",
                this.editor.selection().ids().size()).getString();
        graphics.drawString(this.font, this.font.plainSubstrByWidth(status, width - 12), 6, height - 15,
            this.editorFeedbackTicks > 0 ? 0xFFFFA36B : 0xFFAEB7C3, false);
        if (mouseY >= height - 20) {
            this.hoveredControlTooltip = List.of(
                Component.translatable("screen.anvilcraftplasticraft.molding.workspace.navigation"),
                Component.translatable("screen.anvilcraftplasticraft.molding.workspace.precision"));
        }
    }

    private void drawWorkspaceButton(GuiGraphics graphics, GuiRect rect, String key,
                                     boolean enabled, boolean hovered, boolean pressed) {
        graphics.fill(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height,
            pressed && hovered ? 0xFF526984 : hovered && enabled ? 0xFF444D5A : 0xFF353B43);
        String label = key.endsWith(".undo") ? "<" : key.endsWith(".redo") ? ">" : Component.translatable(key).getString();
        graphics.drawCenteredString(this.font, this.font.plainSubstrByWidth(label, rect.width - 4),
            rect.x + rect.width / 2, rect.y + (rect.height - 8) / 2, enabled ? 0xFFEAF0F7 : 0xFF79818C);
    }

    private GuiRect workspaceButtonRect(WorkspaceAction action) {
        if (action == WorkspaceAction.DONE) return new GuiRect(this.workspaceLayout.width() - 68, 4, 64, 16);
        int[] widths = {48, 56, 44, 20, 20, 48};
        int x = 4;
        for (int index = 0; index < action.ordinal(); index++) x += widths[index] + 3;
        return new GuiRect(x, 4, widths[action.ordinal()], 16);
    }

    private static String workspaceActionKey(WorkspaceAction action) {
        return "screen.anvilcraftplasticraft.molding.workspace." + action.name().toLowerCase(Locale.ROOT);
    }

    private boolean clickTextField(double mouseX, double mouseY, int button) {
        for (NumericField field : this.numericFields) {
            if (!field.box.visible || !field.box.isMouseOver(mouseX, mouseY)) continue;
            if (field.box.active && button == 0) {
                boolean wasFocused = field.box.isFocused();
                focusNumeric(field);
                if (wasFocused) field.box.mouseClicked(mouseX, mouseY, button);
                this.setDragging(true);
            }
            return true;
        }
        EditBox[] boxes = {this.leftSearch, this.rightSearch, this.outlinerSearch, this.renameField, this.blueprintRenameField};
        for (EditBox box : boxes) {
            if (box == null || !box.isVisible() || !box.isMouseOver(mouseX, mouseY)) continue;
            this.setFocused(box);
            box.setFocused(true);
            box.mouseClicked(mouseX, mouseY, button);
            this.setDragging(button == 0);
            return true;
        }
        return false;
    }

    private void focusNumeric(NumericField field) {
        clearSearchFocus();
        this.numericFields.forEach(candidate -> candidate.box.setFocused(false));
        this.setFocused(field.box);
        field.box.setFocused(true);
        field.box.moveCursorToEnd(false);
        field.box.setHighlightPos(0);
    }

    private boolean stepNumericField(NumericField field, double amount, boolean retainFocus) {
        NumericField focused = focusedNumeric();
        if (focused != null && focused != field && !commitFocusedNumeric()) {
            return false;
        }
        if (this.editor.pending()) {
            feedback("pending");
            return false;
        }
        String draft = field.box.isFocused() ? field.box.getValue().strip() : "";
        final EditableMoldingModel previous = this.editor.model();
        if (!this.editor.adjustNumeric(field.property, field.axis, draft, amount)) {
            feedback(this.editor.pending() ? "pending" : "numeric_invalid");
            if (!this.editor.pending()) {
                this.invalidNumeric = field;
                field.box.setTextColor(0xFFFF6969);
            }
            return false;
        }
        field.box.setFocused(false);
        this.invalidNumeric = null;
        refreshNumericFields();
        if (retainFocus) {
            focusNumeric(field);
        }
        return this.editor.model() != previous;
    }

    private static double numericStep(boolean rotation) {
        if (Screen.hasShiftDown()) return rotation ? 1.0D : 0.1D;
        if (Screen.hasControlDown()) return rotation ? 45.0D : 10.0D;
        return rotation ? 15.0D : 1.0D;
    }

    private void cancelEditorGesture() {
        this.modeRoller.cancelDrag();
        this.editor.cancelDrag();
        this.modelDragAxis = null;
        this.modelDragTransform = null;
        this.modelDragOrigin = null;
        this.modelDragAxisDirection = null;
        this.cameraDragButton = -1;
        this.cameraDragged = false;
        this.boxSelecting = false;
        this.outlinerScrollbarDragging = false;
        this.elementScrollbarDragging = false;
        this.typeScrollbarDragging = false;
        this.blueprintScrollbarDragging = false;
        this.pressedWorkspaceAction = null;
        this.pressedReleaseControl = null;
        this.pressedChamberControl = null;
        this.toolButtons.select(this.editor.tool());
        this.setDragging(false);
    }

    private void focusModel() {
        var groups = this.editor.model().groupMap();
        List<MoldingOutliner.Row> rows = MoldingOutliner.rows(this.editor.model(), Set.of(), "");
        Set<UUID> visible = new HashSet<>();
        rows.stream().filter(row -> !row.group() && row.visible()).forEach(row -> visible.add(row.id()));
        List<MoldingVec3> vertices = this.editor.model().elements().stream()
            .filter(element -> visible.contains(element.id()))
            .flatMap(element -> MoldingModelBaker.transformedVertices(groups, element).stream()).toList();
        if (vertices.isEmpty()) {
            this.camera.reset();
            return;
        }
        Vector3d minimum = new Vector3d(Double.POSITIVE_INFINITY);
        Vector3d maximum = new Vector3d(Double.NEGATIVE_INFINITY);
        for (MoldingVec3 vertex : vertices) {
            minimum.min(new Vector3d(vertex.x(), vertex.y(), vertex.z()));
            maximum.max(new Vector3d(vertex.x(), vertex.y(), vertex.z()));
        }
        Vector3d center = new Vector3d(minimum).add(maximum).mul(0.5D);
        this.camera.focus(center, minimum.distance(maximum) * 0.5D, viewportWidth(), viewportHeight());
    }

    private void renderSelectionBox(GuiGraphics graphics) {
        if (!this.boxSelecting) return;
        int x = (int) Math.min(this.boxStartX, this.boxEndX);
        int y = (int) Math.min(this.boxStartY, this.boxEndY);
        int width = (int) Math.abs(this.boxEndX - this.boxStartX);
        int height = (int) Math.abs(this.boxEndY - this.boxStartY);
        graphics.fill(x, y, x + width, y + height, 0x305A91DC);
        graphics.renderOutline(x, y, Math.max(1, width), Math.max(1, height), 0xFF8CB7ED);
    }

    private void finishBoxSelection() {
        this.boxSelecting = false;
        double minX = Math.min(this.boxStartX, this.boxEndX) - this.leftPos - viewportX();
        double maxX = Math.max(this.boxStartX, this.boxEndX) - this.leftPos - viewportX();
        double minY = Math.min(this.boxStartY, this.boxEndY) - this.topPos - viewportY();
        double maxY = Math.max(this.boxStartY, this.boxEndY) - this.topPos - viewportY();
        if (Math.hypot(maxX - minX, maxY - minY) <= 2.0D) {
            selectViewportAt(this.boxEndX, this.boxEndY);
            return;
        }
        var groups = this.editor.model().groupMap();
        Set<UUID> selectable = new HashSet<>();
        MoldingOutliner.rows(this.editor.model(), Set.of(), "").stream()
            .filter(row -> !row.group() && row.visible() && !row.locked()).forEach(row -> selectable.add(row.id()));
        ViewportTransform transform = viewportTransform();
        List<UUID> selected = new ArrayList<>();
        for (MoldingElement element : this.editor.model().elements()) {
            if (!selectable.contains(element.id())) continue;
            List<Vector2d> points = MoldingModelBaker.transformedVertices(groups, element).stream()
                .map(vertex -> transform.project(new Vector3d(vertex.x(), vertex.y(), vertex.z())))
                .flatMap(Optional::stream).toList();
            if (points.isEmpty()) continue;
            double left = points.stream().mapToDouble(point -> point.x).min().orElseThrow();
            double right = points.stream().mapToDouble(point -> point.x).max().orElseThrow();
            double top = points.stream().mapToDouble(point -> point.y).min().orElseThrow();
            double bottom = points.stream().mapToDouble(point -> point.y).max().orElseThrow();
            if (right >= minX && left <= maxX && bottom >= minY && top <= maxY) selected.add(element.id());
        }
        this.editor.setSelection(selected, this.boxAdditive);
        syncElementSelectionAnchor();
        refreshNumericFields();
        ensurePrimaryVisible();
    }

    private double rotationDragAngle(double x, double y) {
        Vector3d normal = new Vector3d(this.modelDragAxisDirection).normalize();
        Vector3d start = rotationPlaneVector(this.modelDragTransform.ray(this.modelDragStartX, this.modelDragStartY), normal);
        Vector3d current = rotationPlaneVector(this.modelDragTransform.ray(x, y), normal);
        if (start != null && current != null) {
            return Math.toDegrees(Math.atan2(normal.dot(new Vector3d(start).cross(current)), start.dot(current)));
        }
        Optional<Vector2d> projected = this.modelDragTransform.project(this.modelDragOrigin);
        if (projected.isEmpty()) return this.modelDragLastAngle;
        Vector2d center = projected.get();
        double from = Math.atan2(this.modelDragStartY - center.y, this.modelDragStartX - center.x);
        double to = Math.atan2(y - center.y, x - center.x);
        double facing = normal.dot(this.modelDragTransform.directionToCamera(this.modelDragOrigin));
        return Math.toDegrees(to - from) * -Math.copySign(1.0D, facing);
    }

    private @Nullable Vector3d rotationPlaneVector(ViewportRay ray, Vector3d normal) {
        double denominator = ray.direction().dot(normal);
        if (Math.abs(denominator) < 1.0E-4D) return null;
        double distance = new Vector3d(this.modelDragOrigin).sub(ray.origin()).dot(normal) / denominator;
        if (distance < 0.0D) return null;
        Vector3d radius = ray.pointAt(distance).sub(this.modelDragOrigin);
        return radius.lengthSquared() < 1.0E-8D ? null : radius.normalize();
    }

    private boolean workspaceActionEnabled(WorkspaceAction action) {
        boolean editable = this.editor.writable() && !this.editor.pending();
        return switch (action) {
            case NEW_CUBE -> editable;
            case DUPLICATE, GROUP -> editable && this.editor.hasTransformableSelection();
            case UNDO -> editable && this.menu.canUndo();
            case REDO -> editable && this.menu.canRedo();
            case FOCUS, DONE -> true;
        };
    }

    private void executeWorkspaceAction(WorkspaceAction action) {
        switch (action) {
            case NEW_CUBE -> createCubeAtViewportOrigin();
            case DUPLICATE -> this.editor.duplicateSelection();
            case GROUP -> this.editor.groupSelection();
            case UNDO -> this.editor.undo();
            case REDO -> this.editor.redo();
            case FOCUS -> focusSelection();
            case DONE -> toggleWorkspace();
            default -> throw new IllegalStateException("未知工作区操作 " + action);
        }
        refreshNumericFields();
        syncElementSelectionAnchor();
        ensurePrimaryVisible();
    }

    private List<MoldingOutliner.Row> outlinerRows() {
        String search = this.outlinerSearch == null ? "" : this.outlinerSearch.getValue();
        // 拖动只改变变换，列表继续使用按下时的名称、层级和显隐状态。
        if (this.outlinerModel == null || (!this.editor.isDragging() && this.outlinerModel != this.editor.model())
            || !search.equals(this.cachedSearch) || !this.cachedCollapsed.equals(this.collapsedGroups)) {
            this.outlinerModel = this.editor.model();
            this.cachedCollapsed = Set.copyOf(this.collapsedGroups);
            this.cachedSearch = search;
            this.cachedRows = MoldingOutliner.rows(this.outlinerModel, this.cachedCollapsed, search);
        }
        return this.cachedRows;
    }

    private void renderOutliner(GuiGraphics graphics, int mouseX, int mouseY) {
        List<MoldingOutliner.Row> rows = outlinerRows();
        int visible = this.workspaceLayout.outlinerRows();
        this.outlinerScroll = Math.clamp(this.outlinerScroll, 0, Math.max(0, rows.size() - visible));
        int x = this.workspaceLayout.sidebarX() + 4;
        int width = this.workspaceLayout.sidebarWidth() - 8;
        for (int index = 0; index < visible && index + this.outlinerScroll < rows.size(); index++) {
            MoldingOutliner.Row row = rows.get(index + this.outlinerScroll);
            int y = this.workspaceLayout.outlinerY() + index * 16;
            boolean hovered = new GuiRect(x, y, width, 16).contains(0, 0, mouseX, mouseY);
            if (hovered || this.editor.selection().contains(row.id())) {
                graphics.fill(x, y, x + width, y + 15,
                    this.editor.selection().contains(row.id()) ? 0xFF435A78 : 0xFF353E49);
            }
            int indent = Math.min(row.depth() * 8, Math.max(8, width / 3));
            if (row.group()) {
                graphics.drawString(this.font, this.collapsedGroups.contains(row.id()) ? ">" : "v",
                    x + indent + 2, y + 4, 0xFFABB8C9, false);
            }
            String name = this.font.plainSubstrByWidth(row.name(), Math.max(8, width - indent - 45));
            graphics.drawString(this.font, name, x + indent + 12, y + 4,
                row.locked() ? 0xFF9097A2 : row.visible() ? 0xFFE4E9F1 : 0xFF777F8B, false);
            drawOutlinerEye(graphics, x + width - 29, y + 3, row.visible());
            drawOutlinerLock(graphics, x + width - 14, y + 3, row.locked());
            if (hovered) {
                String action = mouseX >= x + width - 16 ? "lock" : mouseX >= x + width - 31 ? "visibility" : "selection";
                this.hoveredControlTooltip = List.of(Component.literal(row.name()), Component.translatable(
                    "screen.anvilcraftplasticraft.molding.workspace.outliner_" + action));
            }
        }
        if (rows.isEmpty()) {
            String empty = Component.translatable("screen.anvilcraftplasticraft.molding.workspace.empty").getString();
            graphics.drawString(this.font, this.font.plainSubstrByWidth(empty, width),
                x + 3, this.workspaceLayout.outlinerY() + 5, 0xFF8995A4, false);
        }
        if (rows.size() > visible) {
            int track = visible * 16;
            int thumb = Math.max(8, track * visible / rows.size());
            int top = this.workspaceLayout.outlinerY() + (track - thumb) * this.outlinerScroll / (rows.size() - visible);
            graphics.fill(x + width - 1, this.workspaceLayout.outlinerY(), x + width + 1,
                this.workspaceLayout.outlinerY() + track, 0xFF181B20);
            graphics.fill(x + width - 1, top, x + width + 1, top + thumb, 0xFF8193AB);
        }
    }

    private static void drawOutlinerEye(GuiGraphics graphics, int x, int y, boolean visible) {
        int color = visible ? 0xFFCAD5E3 : 0xFF687380;
        graphics.renderOutline(x, y + 2, 10, 6, color);
        graphics.fill(x + 4, y + 3, x + 6, y + 7, color);
        if (!visible) {
            for (int i = 0; i < 10; i++) {
                graphics.fill(x + i, y + i, x + i + 1, y + i + 1, color);
            }
        }
    }

    private static void drawOutlinerLock(GuiGraphics graphics, int x, int y, boolean locked) {
        int color = locked ? 0xFFE7B771 : 0xFF687380;
        graphics.renderOutline(x + 2, y, 6, 6, color);
        graphics.fill(x, y + 4, x + 10, y + 10, color);
        if (!locked) graphics.fill(x + 6, y + 1, x + 8, y + 4, 0xFF292C31);
    }

    private boolean handleWorkspaceClick(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (WorkspaceAction action : WorkspaceAction.values()) {
                if (workspaceButtonRect(action).contains(0, 0, mouseX, mouseY)) {
                    if (workspaceActionEnabled(action)) {
                        PlasticraftGuiSounds.click();
                        this.pressedWorkspaceAction = action;
                    }
                    return true;
                }
            }
            for (int i = 0; i < TOOL_BUTTONS.length; i++) {
                if (toolRect(i).contains(0, 0, mouseX, mouseY)) {
                    if (this.editor.writable() && this.toolButtons.press(TOOL_BUTTONS[i])) {
                        PlasticraftGuiSounds.click();
                    }
                    return true;
                }
            }
        }
        int x = this.workspaceLayout.sidebarX() + 4;
        int width = this.workspaceLayout.sidebarWidth() - 8;
        if (!new GuiRect(x, this.workspaceLayout.outlinerY(), width,
            this.workspaceLayout.outlinerRows() * 16).contains(0, 0, mouseX, mouseY)) {
            return false;
        }
        List<MoldingOutliner.Row> rows = outlinerRows();
        int visible = this.workspaceLayout.outlinerRows();
        if (button == 0 && rows.size() > visible && mouseX >= x + width - 4) {
            int track = visible * 16;
            int thumb = Math.max(8, track * visible / rows.size());
            double top = this.workspaceLayout.outlinerY() + (track - thumb) * this.outlinerScroll / (double) (rows.size() - visible);
            this.outlinerScrollbarGrab = mouseY >= top && mouseY < top + thumb ? mouseY - top : thumb * 0.5D;
            this.outlinerScrollbarDragging = true;
            updateOutlinerScroll(mouseY);
            return true;
        }
        int index = this.outlinerScroll + ((int) mouseY - this.workspaceLayout.outlinerY()) / 16;
        if (index >= rows.size()) return true;
        MoldingOutliner.Row row = rows.get(index);
        int indent = Math.min(row.depth() * 8, Math.max(8, width / 3));
        if (button == 0 && mouseX >= x + width - 16) {
            if (this.editor.toggleLocked(row.id())) {
                PlasticraftGuiSounds.click();
            } else {
                feedback("transform_rejected");
            }
        } else if (button == 0 && mouseX >= x + width - 31) {
            if (this.editor.toggleHidden(row.id())) {
                PlasticraftGuiSounds.click();
            } else {
                feedback("transform_rejected");
            }
        } else if (button == 0 && row.group() && mouseX < x + indent + 12) {
            PlasticraftGuiSounds.click();
            if (!this.collapsedGroups.remove(row.id())) this.collapsedGroups.add(row.id());
        } else if (button == 0 || button == 1) {
            if (button == 1) {
                if (!this.editor.selection().contains(row.id())) this.editor.select(row.id(), false);
                openContextMenu(mouseX, mouseY);
            } else if (Screen.hasShiftDown()) {
                this.editor.selectRange(rows.stream().map(MoldingOutliner.Row::id).toList(),
                    this.elementSelectionAnchor == null ? row.id() : this.elementSelectionAnchor,
                    row.id(), Screen.hasControlDown());
            } else {
                this.editor.select(row.id(), Screen.hasControlDown());
                this.elementSelectionAnchor = row.id();
            }
        }
        refreshNumericFields();
        return true;
    }

    private void updateOutlinerScroll(double mouseY) {
        int count = outlinerRows().size();
        int visible = this.workspaceLayout.outlinerRows();
        int maximum = Math.max(0, count - visible);
        int track = visible * 16;
        int thumb = Math.max(8, track * visible / Math.max(1, count));
        double ratio = (mouseY - this.workspaceLayout.outlinerY() - this.outlinerScrollbarGrab) / Math.max(1, track - thumb);
        this.outlinerScroll = scrollToRow(this.outlinerScroll, (int) Math.round(Math.clamp(ratio, 0.0D, 1.0D) * maximum), maximum);
    }

    private void renderViewportControls(GuiGraphics graphics, int mouseX, int mouseY) {
        String[] labels = {"3D", "F", "R", "T", "F", this.expandedEditor ? "-" : "+"};
        String[] names = {"perspective", "front", "right", "top", "focus", "expand"};
        for (int i = 0; i < labels.length; i++) {
            GuiRect rect = viewportControlRect(i);
            boolean hovered = rect.contains(this.leftPos, this.topPos, mouseX, mouseY);
            graphics.fill(this.leftPos + rect.x, this.topPos + rect.y, this.leftPos + rect.x + rect.width,
                this.topPos + rect.y + rect.height, hovered ? 0xE0566578 : 0xB02B323C);
            graphics.drawCenteredString(this.font, labels[i], this.leftPos + rect.x + rect.width / 2,
                this.topPos + rect.y + 2, 0xFFDEE7F3);
            tooltip(rect, mouseX, mouseY, "screen.anvilcraftplasticraft.molding.workspace." + names[i] + ".tooltip");
        }
        if (!this.expandedEditor && this.editorFeedbackTicks > 0) {
            List<FormattedCharSequence> lines = this.font.split(Component.translatable(this.editorFeedback), viewportWidth() - 12);
            int count = Math.min(2, lines.size());
            int x = this.leftPos + viewportX() + 3;
            int y = this.topPos + viewportY() + 3;
            graphics.fill(x, y, x + viewportWidth() - 6, y + count * 10 + 4, 0xE5252528);
            for (int i = 0; i < count; i++) graphics.drawString(this.font, lines.get(i), x + 3, y + 2 + i * 10, 0xFFFFA36B, false);
        }
    }

    private GuiRect viewportControlRect(int index) {
        int x = index < 4 ? viewportX() + 3 + index * 20 : viewportX() + viewportWidth() - (6 - index) * 17;
        return new GuiRect(x, viewportY() + viewportHeight() - 15, index < 4 ? 18 : 14, 12);
    }

    private boolean handleViewportControlClick(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return false;
        for (int i = 0; i < 6; i++) {
            if (!viewportControlRect(i).contains(this.leftPos, this.topPos, mouseX, mouseY)) continue;
            PlasticraftGuiSounds.click();
            boolean reverse = button == 1 || Screen.hasControlDown();
            switch (i) {
                case 0 -> this.camera.setPreset(MoldingViewPreset.PERSPECTIVE);
                case 1 -> this.camera.setPreset(reverse ? MoldingViewPreset.BACK : MoldingViewPreset.FRONT);
                case 2 -> this.camera.setPreset(reverse ? MoldingViewPreset.LEFT : MoldingViewPreset.RIGHT);
                case 3 -> this.camera.setPreset(reverse ? MoldingViewPreset.BOTTOM : MoldingViewPreset.TOP);
                case 4 -> focusSelection();
                case 5 -> toggleWorkspace();
                default -> throw new IllegalStateException();
            }
            return true;
        }
        return false;
    }

    private void feedback(String reason) {
        this.editorFeedback = "screen.anvilcraftplasticraft.molding.workspace." + reason;
        this.editorFeedbackTicks = 80;
    }

    private enum WorkspaceAction {
        NEW_CUBE, DUPLICATE, GROUP, UNDO, REDO, FOCUS, DONE
    }

    private static final class CenteredEditBox extends EditBox {
        private final Font font;

        private CenteredEditBox(Font font, int width, int height, Component message) {
            super(font, width, height, message);
            this.font = font;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int originalX = getX();
            setX(originalX + textOffset());
            try {
                super.renderWidget(graphics, mouseX, mouseY, partialTick);
            } finally {
                setX(originalX);
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            int originalX = getX();
            int offset = textOffset();
            setX(originalX + offset);
            try {
                super.onClick(Math.max(mouseX, originalX + offset), mouseY);
            } finally {
                setX(originalX);
            }
        }

        private int textOffset() {
            if (this.isFocused()) return 0;
            return Math.max(0, (getWidth() - this.font.width(getValue())) / 2 - 2);
        }
    }

    private static final class VerticallyOffsetEditBox extends EditBox {
        private VerticallyOffsetEditBox(Font font, int width, int height, Component message) {
            super(font, width, height, message);
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int originalY = getY();
            setY(originalY + 1);
            try {
                super.renderWidget(graphics, mouseX, mouseY, partialTick);
            } finally {
                setY(originalY);
            }
        }
    }

    private record NumericField(MoldingNumericProperty property, MoldingAxis axis, EditBox box) {
    }

    private record LockConfirmation(long revision, MoldingFormingMode formingMode, boolean creative, boolean typeOverride) {
    }

    private record DiskConfirmation(
        MoldingBlueprintDiskAction action,
        String fileId,
        String diskToken,
        long modelRevision
    ) {
    }

    private record ViewportHover(@Nullable UUID elementId, @Nullable MoldingAxis gizmoAxis) {
        private static final ViewportHover NONE = new ViewportHover(null, null);
    }

    private record SceneObject(
        UUID id,
        String name,
        String kind,
        String typeKey,
        boolean element,
        boolean visible,
        boolean locked
    ) {
    }

    private record GuiRect(int x, int y, int width, int height) {
        private boolean contains(int left, int top, double mouseX, double mouseY) {
            return mouseX >= left + this.x
                && mouseX < left + this.x + this.width
                && mouseY >= top + this.y
                && mouseY < top + this.y + this.height;
        }
    }

    private record ContextAction(
        ContextActionKind kind,
        String translationKey,
        BooleanSupplier enabled
    ) {
    }

    private enum ReleaseControl {
        NEW_CUBE,
        UNDO,
        COPY,
        CUT,
        PASTE
    }

    private enum ChamberControl {
        OPERATE,
        CATEGORY,
        MODEL,
        DISK_LOAD,
        DISK_STORE,
        BLUEPRINT_PIN,
        BLUEPRINT_COPY,
        BLUEPRINT_FILE,
        BLUEPRINT_DELETE
    }

    private enum ContextActionKind {
        TAKEOVER,
        CREATE_CUBE,
        RENAME,
        DELETE,
        DELETE_ALL,
        HIDE,
        LOCK,
        GROUP,
        CENTER_PIVOT,
        FOCUS,
        RESET_CAMERA
    }
}
