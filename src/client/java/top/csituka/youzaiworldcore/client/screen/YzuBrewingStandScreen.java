package top.csituka.youzaiworldcore.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import top.csituka.youzaiworldcore.client.animation.RecipeBookReveal;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.render.YzuiWorkstationStyle;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiCloseButton;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.util.StringUtil;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.NonNull;

import top.csituka.youzaiworldcore.client.screen.brewing.BrewingGuideRecipe;
import top.csituka.youzaiworldcore.client.screen.brewing.BrewingGuideRecipes;
import top.csituka.youzaiworldcore.mixin.client.SlotPositionAccessor;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * YZUI 酿造台屏幕。
 * <p>
 * 主面板重新排列燃料、原料、三瓶药水和玩家背包槽位，并提供独立的烈焰粉储量条与酿造进度条。
 * 左侧酿造指南提供搜索、翻页、配方材料链和药水效果说明。所有槽位编号及服务端校验保持原样。
 */
@SuppressWarnings({ "null", "unused" })
public class YzuBrewingStandScreen extends AbstractContainerScreen<BrewingStandMenu> {

    private static final String MODULE = "YzuBrewingStandScreen";

    // ===== 面板尺寸与颜色 =====

    private static final int MAIN_WIDTH = 176;
    private static final int MAIN_HEIGHT = 190;
    private static final int GUIDE_WIDTH = 136;
    private static final int GUIDE_GAP = 6;
    private static final int PANEL_RADIUS = 6;

    private static int mainBg() { return YzuiTheme.surface(); }
    private static int guideBg() { return YzuiTheme.surface(); }
    private static int dividerColor() { return YzuiTheme.outlineVariant(); }
    private static int titleColor() { return YzuiTheme.primary(); }
    private static int labelColor() { return YzuiTheme.text(); }
    private static int mutedColor() { return YzuiTheme.textMuted(); }

    // ===== 槽位布局 =====

    private static final int SLOT_SIZE = 16;
    private static int potionSlotColor() { return YzuiTheme.slot(); }

    private static final int[] BOTTLE_X = { 49, 80, 111 };
    private static final int[] BOTTLE_Y = { 71, 75, 71 };
    private static final int INGREDIENT_X = 80;
    private static final int INGREDIENT_Y = 31;
    private static final int FUEL_SLOT_X = 18;
    private static final int FUEL_SLOT_Y = 41;
    private static final int INVENTORY_X = 7;
    private static final int INVENTORY_Y = 108;
    private static final int HOTBAR_Y = 166;

    // ===== 状态指示 =====

    private static final int FUEL_BAR_X = 8;
    private static final int FUEL_BAR_Y = 64;
    private static final int FUEL_BAR_W = 34;
    private static final int FUEL_BAR_H = 5;
    private static int fuelBarBg() { return YzuiTheme.surface(); }
    private static int fuelBarFill() { return YzuiTheme.warning(); }

    private static final int BREW_BAR_X = 53;
    private static final int BREW_BAR_Y = 55;
    private static final int BREW_BAR_W = 70;
    private static final int BREW_BAR_H = 6;
    private static int brewBarBg() { return YzuiTheme.surface(); }
    private static int brewBarFill() { return YzuiTheme.primary(); }
    private static int flowLineColor() { return YzuiTheme.outlineVariant(); }
    private static final float BREW_TIME_TICKS = 400.0F;

    // ===== 标题按钮 =====

    private static final int BUTTON_SIZE = YzuiWorkstationStyle.CLOSE_SIZE;
    private static final int BUTTON_RADIUS = 4;
    private static final int BUTTON_TOP = YzuiWorkstationStyle.CLOSE_INSET;
    private static final int GUIDE_TOGGLE_X = MAIN_WIDTH - BUTTON_TOP - 2 * BUTTON_SIZE - 5;
    private static int buttonBg() { return YzuiTheme.surface(); }
    private static int buttonBgHover() { return YzuiTheme.surfaceHigh(); }
    private YzuiCloseButton closeButton;
    private static final ItemStack TITLE_ICON = new ItemStack(Items.BREWING_STAND);
    private static final ItemStack GUIDE_ICON = new ItemStack(Items.KNOWLEDGE_BOOK);

    // ===== 酿造指南 =====

    private static final int SEARCH_X = 6;
    private static final int SEARCH_Y = 23;
    private static final int SEARCH_W = GUIDE_WIDTH - 12;
    private static final int SEARCH_H = 16;
    private static final int LIST_X = 5;
    private static final int LIST_Y = 45;
    private static final int ROW_W = GUIDE_WIDTH - 10;
    private static final int ROW_H = 24;
    private static final int ROWS_PER_PAGE = 5;
    private static final int LIST_HEIGHT = ROWS_PER_PAGE * ROW_H;
    private static final int PAGE_Y = 169;
    private static final int PAGE_BUTTON_W = 16;
    private static final int PAGE_BUTTON_H = 14;
    private static int rowBg() { return YzuiTheme.surfaceLow(); }
    private static int rowHoverBg() { return YzuiTheme.surfaceHigh(); }

    private final List<BrewingGuideRecipe> filteredRecipes = new ArrayList<>();

    private EditBox guideSearchBox;
    private final Object previousPress = new Object();
    private final Object nextPress = new Object();
    private boolean guideOpen = true;
    private final RecipeBookReveal guideReveal = new RecipeBookReveal();
    private final YzuiPageMotion<Integer> guidePages = new YzuiPageMotion<>();
    private boolean guideInitialized;
    private int guidePage;

    public YzuBrewingStandScreen(BrewingStandMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, MAIN_WIDTH, MAIN_HEIGHT);
        DebugLogger.CLIENT.debug(MODULE, "创建 YZUI 酿造台屏幕: title={} menuType={}", title.getString(), menu.getType());
    }

    // ===== 初始化与布局 =====

    @Override
    protected void init() {
        super.init();
        guideReveal.finish();

        if (!this.guideInitialized) {
            this.guideOpen = canFitGuide();
            this.guideInitialized = true;
        } else if (this.guideOpen && !canFitGuide()) {
            this.guideOpen = false;
        }

        positionMainPanel();
        closeButton = addRenderableWidget(YzuiWorkstationStyle.panelCloseButton(
                leftPos, topPos, imageWidth, this::onClose));
        positionSlots();
        initGuideSearchBox();
        rebuildFilteredRecipes();

        DebugLogger.CLIENT.debug(MODULE, "初始化酿造台布局: left={} top={} guideOpen={}", this.leftPos, this.topPos, this.guideOpen);
    }

    private boolean canFitGuide() {
        return this.width >= MAIN_WIDTH + GUIDE_WIDTH + GUIDE_GAP + 2;
    }

    private void positionMainPanel() {
        this.topPos = (this.height - this.imageHeight) / 2;
        if (this.guideOpen) {
            int totalWidth = MAIN_WIDTH + GUIDE_WIDTH + GUIDE_GAP;
            int groupLeft = Math.max(1, (this.width - totalWidth) / 2);
            this.leftPos = guideReveal.interpolate((width - imageWidth) / 2, groupLeft + GUIDE_WIDTH + GUIDE_GAP);
        } else {
            this.leftPos = (this.width - this.imageWidth) / 2;
        }
    }

    private void positionSlots() {
        for (int i = 0; i < 3; i++) {
            setSlotPosition(i, BOTTLE_X[i], BOTTLE_Y[i]);
        }
        setSlotPosition(3, INGREDIENT_X, INGREDIENT_Y);
        setSlotPosition(4, FUEL_SLOT_X, FUEL_SLOT_Y);

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                setSlotPosition(5 + row * 9 + column,
                        INVENTORY_X + column * 18,
                        INVENTORY_Y + row * 18);
            }
        }
        for (int column = 0; column < 9; column++) {
            setSlotPosition(32 + column, INVENTORY_X + column * 18, HOTBAR_Y);
        }
    }

    private void setSlotPosition(int index, int x, int y) {
        if (index < 0 || index >= this.menu.slots.size()) {
            DebugLogger.CLIENT.warn(MODULE, "槽位索引越界，无法调整位置: index={} size={}", index, this.menu.slots.size());
            return;
        }
        SlotPositionAccessor accessor = (SlotPositionAccessor) this.menu.slots.get(index);
        accessor.youzaiworldcore$setX(x);
        accessor.youzaiworldcore$setY(y);
    }

    private void initGuideSearchBox() {
        String previousQuery = this.guideSearchBox == null ? "" : this.guideSearchBox.getValue();
        int guideX = guideLeft();
        this.guideSearchBox = new YzuiSearchBox(this.font,
                guideX + SEARCH_X, this.topPos + SEARCH_Y,
                SEARCH_W, SEARCH_H,
                Component.translatable("screen.youzaiworldcore.brewing.search"));
        this.guideSearchBox.setMaxLength(40);
        this.guideSearchBox.setBordered(false);
        this.guideSearchBox.setTextColor(YzuiTheme.textMuted());
        this.guideSearchBox.setHint(Component.translatable("screen.youzaiworldcore.brewing.search"));
        this.guideSearchBox.setResponder(query -> {
            this.guidePage = 0;
            rebuildFilteredRecipes();
        });
        this.guideSearchBox.setValue(previousQuery);
        this.guideSearchBox.setVisible(this.guideOpen);
        this.guideSearchBox.active = this.guideOpen;
        // 仍交给屏幕分发输入，绘制与指南共用裁剪范围。
        this.addWidget(this.guideSearchBox);
    }

    // ===== 渲染 =====

    @Override
    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (guideReveal.active()) {
            guideReveal.sample(System.nanoTime());
            positionGuide();
        }
        drawMainPanel(graphics);
        drawTitle(graphics);
        drawHeaderButtons(graphics, mouseX, mouseY);
        drawBrewingWorkspace(graphics, mouseX, mouseY);
        drawInventoryArea(graphics);
        if (this.guideOpen) {
            boolean clip = guideReveal.active();
            if (clip) guideReveal.clip(graphics, guideLeft(), topPos, GUIDE_WIDTH, imageHeight);
            try {
                int guideMouseX = guideReveal.blocks(mouseX, guideLeft(), GUIDE_WIDTH) ? -10000 : mouseX;
                drawGuide(graphics, guideMouseX, mouseY);
                guideSearchBox.extractRenderState(graphics, guideMouseX, mouseY, partialTick);
            } finally {
                if (clip) graphics.disableScissor();
            }
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractBackground(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // 背景由共用屏幕入口在内容变换之前绘制，避免重复模糊与叠加遮罩。
    }

    @Override
    protected void extractLabels(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // 标题与背包标签由本屏幕统一绘制。
    }

    @Override
    protected void extractSlots(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        drawSlotBackgrounds(graphics, mouseX, mouseY);
        super.extractSlots(graphics, mouseX, mouseY);
    }

    private void drawMainPanel(GuiGraphicsExtractor graphics) {
        YzuiTheme.card(graphics, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
    }

    private void drawTitle(GuiGraphicsExtractor graphics) {
        int iconX = this.leftPos + 8;
        int iconY = this.topPos + YzuiTheme.CARD_RADIUS - 6;
        RoundedRect.fill(graphics, iconX, iconY, 12, 12, 3, potionSlotColor());

        graphics.pose().pushMatrix();
        graphics.pose().translate(iconX, iconY);
        graphics.pose().scale(0.75F, 0.75F);
        graphics.item(TITLE_ICON, 0, 0, 0);
        graphics.pose().popMatrix();

        int titleX = iconX + 16;
        int titleMaxWidth = this.leftPos + GUIDE_TOGGLE_X - titleX - 3;
        String titleText = ellipsize(this.title, titleMaxWidth);
        graphics.text(this.font, titleText, titleX, iconY + 1, titleColor(), false);
    }

    private void drawHeaderButtons(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int guideX = this.leftPos + GUIDE_TOGGLE_X;
        int buttonY = this.topPos + BUTTON_TOP;
        boolean guideHovered = isInside(mouseX, mouseY, guideX, buttonY, BUTTON_SIZE, BUTTON_SIZE);
        if (YzuiTheme.light()) {
            YzuiTheme.button(graphics, guideX, buttonY, BUTTON_SIZE, BUTTON_SIZE, guideHovered ? 1f : 0f,
                    false, true, 1f, YzuiTheme.ButtonStyle.TONAL);
        } else {
            RoundedRect.fill(graphics, guideX, buttonY, BUTTON_SIZE, BUTTON_SIZE, BUTTON_RADIUS,
                    guideHovered ? buttonBgHover() : buttonBg());
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(guideX + 1, buttonY + 1);
        graphics.pose().scale(0.75F, 0.75F);
        graphics.item(GUIDE_ICON, 0, 0, 0);
        graphics.pose().popMatrix();
        if (guideHovered) {
            graphics.setTooltipForNextFrame(
                    Component.translatable("screen.youzaiworldcore.brewing.toggle_guide"), mouseX, mouseY);
        }
    }

    private void drawBrewingWorkspace(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        graphics.fill(x + 45, y + 25, x + 46, y + 89, dividerColor());
        graphics.text(this.font, ellipsize(Component.translatable("screen.youzaiworldcore.brewing.fuel"), 35),
                x + 7, y + 27, mutedColor(), false);

        int fuelWidth = Mth.clamp((FUEL_BAR_W * this.menu.getFuel() + 19) / 20, 0, FUEL_BAR_W);
        RoundedRect.fill(graphics, x + FUEL_BAR_X, y + FUEL_BAR_Y,
                FUEL_BAR_W, FUEL_BAR_H, 2, fuelBarBg());
        if (fuelWidth > 0) {
            RoundedRect.fill(graphics, x + FUEL_BAR_X, y + FUEL_BAR_Y,
                    fuelWidth, FUEL_BAR_H, 2, fuelBarFill());
        }

        int ticks = this.menu.getBrewingTicks();
        int brewWidth = ticks <= 0 ? 0
                : Mth.clamp((int) (BREW_BAR_W * (1.0F - ticks / BREW_TIME_TICKS)), 0, BREW_BAR_W);
        RoundedRect.fill(graphics, x + BREW_BAR_X, y + BREW_BAR_Y,
                BREW_BAR_W, BREW_BAR_H, 3, brewBarBg());
        if (brewWidth > 0) {
            RoundedRect.fill(graphics, x + BREW_BAR_X, y + BREW_BAR_Y,
                    brewWidth, BREW_BAR_H, 3, brewBarFill());
        }

        // 原料槽到三瓶药水槽的流向线。
        graphics.fill(x + 87, y + 47, x + 89, y + BREW_BAR_Y, flowLineColor());
        graphics.fill(x + 87, y + BREW_BAR_Y + BREW_BAR_H,
                x + 89, y + 67, flowLineColor());
        graphics.fill(x + 57, y + 66, x + 120, y + 68, flowLineColor());
        for (int index = 0; index < BOTTLE_X.length; index++) {
            int centerX = x + BOTTLE_X[index] + 8;
            graphics.fill(centerX - 1, y + 67,
                    centerX + 1, y + BOTTLE_Y[index], flowLineColor());
        }

        int brewPercent = ticks <= 0
                ? 0
                : Mth.clamp((int) (100.0F * (1.0F - ticks / BREW_TIME_TICKS)), 0, 100);

        if (isInside(mouseX, mouseY, x + FUEL_BAR_X, y + FUEL_BAR_Y, FUEL_BAR_W, FUEL_BAR_H)) {
            graphics.setTooltipForNextFrame(
                    Component.translatable("screen.youzaiworldcore.brewing.fuel_level", this.menu.getFuel()),
                    mouseX, mouseY);
        } else if (isInside(mouseX, mouseY, x + BREW_BAR_X, y + BREW_BAR_Y, BREW_BAR_W, BREW_BAR_H)) {
            graphics.setTooltipForNextFrame(
                    Component.translatable("screen.youzaiworldcore.brewing.brew_progress", brewPercent),
                    mouseX, mouseY);
        }
    }

    private void drawInventoryArea(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, this.playerInventoryTitle,
                this.leftPos + 7, this.topPos + 94, labelColor(), false);
    }

    private void drawSlotBackgrounds(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        for (int index = 0; index < this.menu.slots.size(); index++) {
            Slot slot = this.menu.slots.get(index);
            if (!slot.isActive()) {
                continue;
            }

            boolean hovered = isInside(mouseX, mouseY,
                    this.leftPos + slot.x, this.topPos + slot.y, SLOT_SIZE, SLOT_SIZE);
            YzuiTheme.drawSlot(graphics, slot.x, slot.y, SLOT_SIZE, SLOT_SIZE, 0, hovered,
                    index == 3 ? YzuiTheme.SlotStyle.ACCENT : YzuiTheme.SlotStyle.NORMAL);
        }
    }

    // ===== 酿造指南 =====

    private void drawGuide(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = guideLeft();
        int y = this.topPos;
        YzuiTheme.card(graphics, x, y, GUIDE_WIDTH, this.imageHeight);

        graphics.text(this.font,
                ellipsize(Component.translatable("screen.youzaiworldcore.brewing.guide"), GUIDE_WIDTH - 14),
                x + 7, y + 7, titleColor(), false);

        Integer leaving = guidePages.sample(System.nanoTime());
        if (this.filteredRecipes.isEmpty()) {
            String noRecipes = ellipsize(
                    Component.translatable("screen.youzaiworldcore.brewing.no_results"), GUIDE_WIDTH - 12);
            drawCenteredTextWithoutShadow(
                    graphics, noRecipes, x + GUIDE_WIDTH / 2, y + 96, mutedColor());
        } else if (leaving == null) {
            drawGuidePage(graphics, guidePage, false, mouseX, mouseY);
        } else {
            int left = x + LIST_X;
            int top = y + LIST_Y;
            graphics.enableScissor(left, top, left + ROW_W, top + LIST_HEIGHT);
            try {
                YzuiPageWindow.drawList(graphics, Math.min(16, ROW_W / 5), LIST_HEIGHT, 0, 0, () -> {
                    drawGuidePage(graphics, leaving, true, -1, -1);
                    drawGuidePage(graphics, guidePage, false, -1, -1);
                });
            } finally {
                graphics.disableScissor();
            }
        }

        drawPageControls(graphics, mouseX, mouseY);
    }

    private void drawGuidePage(GuiGraphicsExtractor graphics, int page, boolean departing, int mouseX, int mouseY) {
        int start = page * ROWS_PER_PAGE;
        int end = Math.min(start + ROWS_PER_PAGE, filteredRecipes.size());
        for (int index = start; index < end; index++) {
            int row = index - start;
            BrewingGuideRecipe recipe = filteredRecipes.get(index);
            if (guidePages.active()) {
                guidePages.draw(graphics, departing, row * ROW_H,
                        () -> drawGuideRow(graphics, recipe, row, mouseX, mouseY));
            } else {
                drawGuideRow(graphics, recipe, row, mouseX, mouseY);
            }
        }
    }

    private void drawGuideRow(GuiGraphicsExtractor graphics, BrewingGuideRecipe recipe,
            int row, int mouseX, int mouseY) {
        int x = guideLeft() + LIST_X;
        int y = this.topPos + LIST_Y + row * ROW_H;
        boolean hovered = isInside(mouseX, mouseY, x, y, ROW_W, ROW_H - 1);
        RoundedRect.fill(graphics, x, y, ROW_W, ROW_H - 1, 3, hovered ? rowHoverBg() : rowBg());

        ItemStack input = recipe.inputStack();
        ItemStack ingredient = recipe.ingredientStack();
        ItemStack output = recipe.outputStack();
        graphics.item(input, x + 2, y + 3, 0);
        MdiIcon.PLUS.renderCentered(graphics, x + 17, y + 3, 11, 16, mutedColor());
        graphics.item(ingredient, x + 27, y + 3, 0);
        MdiIcon.CHEVRON_RIGHT.renderCentered(graphics, x + 43, y + 3, 10, 16, mutedColor());
        graphics.item(output, x + 52, y + 3, 0);

        int textX = x + 72;
        int textWidth = ROW_W - 75;
        graphics.text(this.font, ellipsize(recipe.outputName(), textWidth),
                textX, y + 3, titleColor(), false);
        graphics.text(this.font, ellipsize(effectSummary(recipe), textWidth),
                textX, y + 13, mutedColor(), false);

        if (hovered) {
            graphics.setComponentTooltipForNextFrame(this.font, recipeTooltip(recipe), mouseX, mouseY);
        }
    }

    private void drawPageControls(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = guideLeft();
        int y = this.topPos + PAGE_Y;
        int totalPages = pageCount();
        int currentPage = totalPages == 0 ? 0 : this.guidePage + 1;
        boolean canGoPrevious = this.guidePage > 0;
        boolean canGoNext = this.guidePage + 1 < totalPages;

        boolean previousHovered = canGoPrevious
                && isInside(mouseX, mouseY, x + 5, y, PAGE_BUTTON_W, PAGE_BUTTON_H);
        boolean nextHovered = canGoNext && isInside(mouseX, mouseY,
                x + GUIDE_WIDTH - 5 - PAGE_BUTTON_W, y, PAGE_BUTTON_W, PAGE_BUTTON_H);
        int nextX = x + GUIDE_WIDTH - 5 - PAGE_BUTTON_W;
        if (YzuiTheme.light()) {
            YzuiTheme.button(graphics, x + 5, y, PAGE_BUTTON_W, PAGE_BUTTON_H, previousHovered ? 1f : 0f,
                    false, canGoPrevious, 1f, YzuiTheme.ButtonStyle.TONAL);
            YzuiTheme.button(graphics, nextX, y, PAGE_BUTTON_W, PAGE_BUTTON_H, nextHovered ? 1f : 0f,
                    false, canGoNext, 1f, YzuiTheme.ButtonStyle.TONAL);
        } else {
            RoundedRect.fill(graphics, x + 5, y, PAGE_BUTTON_W, PAGE_BUTTON_H, 4,
                    previousHovered ? rowHoverBg() : rowBg());
            RoundedRect.fill(graphics, nextX, y, PAGE_BUTTON_W, PAGE_BUTTON_H, 4, nextHovered ? rowHoverBg() : rowBg());
        }
        YzuiRipple.draw(graphics, previousPress, x + 5, y, PAGE_BUTTON_W, PAGE_BUTTON_H, 4, 4, titleColor(), 1f);
        YzuiRipple.draw(graphics, nextPress, nextX, y, PAGE_BUTTON_W, PAGE_BUTTON_H, 4, 4, titleColor(), 1f);
        MdiIcon.CHEVRON_LEFT.renderCentered(graphics, x + 5, y, PAGE_BUTTON_W, PAGE_BUTTON_H,
                canGoPrevious ? titleColor() : mutedColor());
        MdiIcon.CHEVRON_RIGHT.renderCentered(graphics, nextX, y,
                PAGE_BUTTON_W, PAGE_BUTTON_H, canGoNext ? titleColor() : mutedColor());
        graphics.centeredText(this.font,
                Component.translatable("screen.youzaiworldcore.brewing.page", currentPage, totalPages),
                x + GUIDE_WIDTH / 2, y + 3, mutedColor());
    }

    private void rebuildFilteredRecipes() {
        guidePages.finish();
        String query = this.guideSearchBox == null
                ? ""
                : this.guideSearchBox.getValue().trim().toLowerCase(Locale.ROOT);
        this.filteredRecipes.clear();
        for (BrewingGuideRecipe recipe : BrewingGuideRecipes.all()) {
            if (query.isEmpty() || matchesQuery(recipe, query)) {
                this.filteredRecipes.add(recipe);
            }
        }
        this.guidePage = Mth.clamp(this.guidePage, 0, Math.max(0, pageCount() - 1));
    }

    private boolean matchesQuery(BrewingGuideRecipe recipe, String query) {
        if (recipe.inputName().getString().toLowerCase(Locale.ROOT).contains(query)
                || recipe.ingredientStack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                || recipe.outputName().getString().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        for (MobEffectInstance effect : recipe.effects()) {
            if (effect.getEffect().value().getDisplayName().getString()
                    .toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        return false;
    }

    private Component effectSummary(BrewingGuideRecipe recipe) {
        if (recipe.effects().isEmpty()) {
            return recipe.containerMix()
                    ? Component.translatable("screen.youzaiworldcore.brewing.effect_preserved")
                    : Component.translatable("screen.youzaiworldcore.brewing.no_effect");
        }
        Component first = describeEffect(recipe.effects().getFirst());
        if (recipe.effects().size() == 1) {
            return first;
        }
        return Component.literal(first.getString() + " +" + (recipe.effects().size() - 1));
    }

    private List<Component> recipeTooltip(BrewingGuideRecipe recipe) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(recipe.outputName().getString())
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("screen.youzaiworldcore.brewing.input",
                recipe.inputName()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("screen.youzaiworldcore.brewing.ingredient",
                recipe.ingredientStack().getHoverName()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("screen.youzaiworldcore.brewing.output",
                recipe.outputName()).withStyle(ChatFormatting.GRAY));

        if (recipe.effects().isEmpty()) {
            lines.add(Component.translatable("screen.youzaiworldcore.brewing.effect",
                    recipe.containerMix()
                            ? Component.translatable("screen.youzaiworldcore.brewing.effect_preserved")
                            : Component.translatable("screen.youzaiworldcore.brewing.no_effect"))
                    .withStyle(ChatFormatting.DARK_GRAY));
        } else {
            for (int index = 0; index < recipe.effects().size(); index++) {
                Component effect = describeEffect(recipe.effects().get(index));
                lines.add(index == 0
                        ? Component.translatable("screen.youzaiworldcore.brewing.effect", effect)
                                .withStyle(ChatFormatting.GRAY)
                        : Component.literal("  ").append(effect).withStyle(ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    private Component describeEffect(MobEffectInstance effect) {
        MutableComponent name = Component.translatable(effect.getDescriptionId());
        if (effect.getAmplifier() > 0) {
            name.append(" ").append(Component.translatable("potion.potency." + effect.getAmplifier()));
        }
        if (!effect.getEffect().value().isInstantaneous() && effect.getDuration() > 20) {
            return Component.translatable("potion.withDuration", name,
                    Component.literal(StringUtil.formatTickDuration(effect.getDuration(), 20.0F)));
        }
        return name;
    }

    private int pageCount() {
        return (this.filteredRecipes.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE;
    }

    private void changePage(int delta) {
        int totalPages = pageCount();
        if (totalPages == 0) {
            this.guidePage = 0;
            return;
        }
        int oldPage = this.guidePage;
        this.guidePage = Mth.clamp(this.guidePage + delta, 0, totalPages - 1);
        if (oldPage != this.guidePage) {
            guidePages.start(oldPage, guidePage, ROW_W + LIST_X * 2, LIST_HEIGHT, oldPage, System.nanoTime());
            DebugLogger.CLIENT.debug(MODULE, "切换酿造指南页码: {} -> {}", oldPage + 1, this.guidePage + 1);
        }
    }

    // ===== 输入处理 =====

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean isActuallyClick) {
        int mouseX = (int) event.x();
        int mouseY = (int) event.y();
        if (guideOpen && mouseY >= topPos && mouseY < topPos + imageHeight
                && guideReveal.blocks(mouseX, guideLeft(), GUIDE_WIDTH)) return true;
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (this.guideOpen && this.guideSearchBox != null
                    && isInside(mouseX, mouseY,
                            this.guideSearchBox.getX(), this.guideSearchBox.getY(), SEARCH_W, SEARCH_H)) {
                return super.mouseClicked(event, isActuallyClick);
            }
            if (isInside(mouseX, mouseY,
                    this.leftPos + GUIDE_TOGGLE_X, this.topPos + BUTTON_TOP, BUTTON_SIZE, BUTTON_SIZE)) {
                toggleGuide();
                return true;
            }
            if (this.guideOpen && handleGuideClick(mouseX, mouseY)) {
                return true;
            }
        }
        return super.mouseClicked(event, isActuallyClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.guideOpen && isInside(mouseX, mouseY,
                guideLeft(), this.topPos, GUIDE_WIDTH, this.imageHeight) && scrollY != 0.0D) {
            if (!guideReveal.blocks(mouseX, guideLeft(), GUIDE_WIDTH)) changePage(scrollY > 0.0D ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean handleGuideClick(int mouseX, int mouseY) {
        int x = guideLeft();
        int pageY = this.topPos + PAGE_Y;
        if (isInside(mouseX, mouseY, x + 5, pageY, PAGE_BUTTON_W, PAGE_BUTTON_H)) {
            if (guidePage > 0) YzuiRipple.press(previousPress, mouseX - x - 5, mouseY - pageY, PAGE_BUTTON_W, PAGE_BUTTON_H);
            changePage(-1);
            return true;
        }
        if (isInside(mouseX, mouseY,
                x + GUIDE_WIDTH - 5 - PAGE_BUTTON_W, pageY, PAGE_BUTTON_W, PAGE_BUTTON_H)) {
            if (guidePage + 1 < pageCount()) YzuiRipple.press(nextPress, mouseX - x - GUIDE_WIDTH + 5 + PAGE_BUTTON_W,
                    mouseY - pageY, PAGE_BUTTON_W, PAGE_BUTTON_H);
            changePage(1);
            return true;
        }

        int row = (mouseY - (this.topPos + LIST_Y)) / ROW_H;
        if (row >= 0 && row < ROWS_PER_PAGE
                && isInside(mouseX, mouseY, x + LIST_X,
                        this.topPos + LIST_Y + row * ROW_H, ROW_W, ROW_H - 1)) {
            if (guidePages.active()) return true;
            int recipeIndex = this.guidePage * ROWS_PER_PAGE + row;
            if (recipeIndex < this.filteredRecipes.size()) {
                BrewingGuideRecipe recipe = this.filteredRecipes.get(recipeIndex);
                DebugLogger.CLIENT.debug(MODULE, "查看酿造配方: {} + {} -> {}", recipe.inputName().getString(), recipe.ingredientStack().getHoverName().getString(), recipe.outputName().getString());
            }
            this.guideSearchBox.setFocused(false);
            return true;
        }

        if (isInside(mouseX, mouseY, x, this.topPos, GUIDE_WIDTH, this.imageHeight)
                && !isInside(mouseX, mouseY,
                        x + SEARCH_X, this.topPos + SEARCH_Y, SEARCH_W, SEARCH_H)) {
            this.guideSearchBox.setFocused(false);
            return true;
        }
        return false;
    }

    private void toggleGuide() {
        if (!this.guideOpen && !canFitGuide()) {
            DebugLogger.CLIENT.debug(MODULE, "当前界面宽度不足，无法展开酿造指南: width={} required={}", this.width, MAIN_WIDTH + GUIDE_WIDTH + GUIDE_GAP + 2);
            return;
        }

        if (guideOpen && !guideReveal.closing()) {
            guideSearchBox.setFocused(false);
            guideSearchBox.active = false;
            guideReveal.close(() -> setGuideOpen(false));
        } else {
            guideReveal.open();
            setGuideOpen(true);
        }
    }

    private void setGuideOpen(boolean open) {
        boolean oldValue = this.guideOpen;
        this.guideOpen = open;
        if (!open) guidePages.finish();
        positionGuide();
        if (this.guideSearchBox != null) {
            this.guideSearchBox.setVisible(this.guideOpen);
            this.guideSearchBox.active = this.guideOpen;
            if (!this.guideOpen) {
                this.guideSearchBox.setFocused(false);
            }
        }
        DebugLogger.CLIENT.stateChange(MODULE, "brewing_guide", "open", oldValue, this.guideOpen);
    }

    private void positionGuide() {
        positionMainPanel();
        YzuiWorkstationStyle.positionCloseButton(closeButton, leftPos, topPos, imageWidth);
        guideSearchBox.setPosition(guideLeft() + SEARCH_X, topPos + SEARCH_Y);
    }

    // ===== 工具方法 =====

    private int guideLeft() {
        return this.leftPos - GUIDE_GAP - GUIDE_WIDTH;
    }

    private String ellipsize(Component text, int maxWidth) {
        String value = text.getString();
        if (maxWidth <= 0 || this.font.width(value) <= maxWidth) {
            return value;
        }
        String suffix = "...";
        return this.font.plainSubstrByWidth(value, Math.max(0, maxWidth - this.font.width(suffix))) + suffix;
    }

    private void drawCenteredTextWithoutShadow(
            GuiGraphicsExtractor graphics, String text, int centerX, int y, int color) {
        graphics.text(this.font, text, centerX - this.font.width(text) / 2, y, color, false);
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
