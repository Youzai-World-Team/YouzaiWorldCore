package top.csituka.youzaiworldcore.client.screen.options;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import top.csituka.youzaiworldcore.client.animation.GuiAnimationController;
import top.csituka.youzaiworldcore.client.animation.YzuiPageMotion;
import top.csituka.youzaiworldcore.client.config.ClientExternalSettings;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiListRow;
import top.csituka.youzaiworldcore.client.render.YzuiPageWindow;
import top.csituka.youzaiworldcore.client.render.YzuiSlider;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.widget.CheckboxButton;
import top.csituka.youzaiworldcore.client.screen.widget.DropdownButton;
import top.csituka.youzaiworldcore.client.screen.widget.UiPreferenceDropdown;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiStyleOverride;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** MD3 设置列表；使用原版列表的滚动、键盘焦点和旁白机制，行内控件随布局同步移动。 */
final class SettingsList extends ContainerObjectSelectionList<SettingsList.Row> {
    private final YzuiPageMotion<List<LeavingRow>> motion = new YzuiPageMotion<>();
    private final List<Row> allRows = new ArrayList<>();
    private Row selectedSection;
    private boolean separateSections;
    private String query = "";
    private SettingsViewState viewState = new SettingsViewState();
    private boolean positioned;
    private boolean measuredWithOppoSans;
    private final boolean grouped;
    private final YzuiPageWindow pageWindow;

    void useViewState(SettingsViewState state) {
        viewState = state;
    }

    void rememberView() {
        if (!positioned)
            return;
        if (!query.isBlank()) {
            viewState.searchQuery = query;
            viewState.searchScroll = scrollAmount();
        } else if (separateSections && viewState.section != null) {
            viewState.sectionScroll.put(viewState.section, scrollAmount());
        }
    }

    SettingsList(int x, int y, int width, int height) {
        this(x, y, width, height, true, x + width);
    }

    SettingsList(int x, int y, int width, int height, boolean grouped, int screenWidth) {
        super(Minecraft.getInstance(), width, height, y, 40);
        this.grouped = grouped;
        setX(x);
        centerListVertically = false;
        pageWindow = YzuiPageWindow.around(getRowLeft(), getRowWidth(), screenWidth);
    }

    void setRows(List<Row> rows, String query) {
        setRows(rows, query, false, null);
    }

    void setRows(List<Row> rows, String query, boolean separateSections, Row selectedSection) {
        allRows.clear();
        allRows.addAll(rows);
        this.separateSections = separateSections;
        this.selectedSection = selectedSection != null && selectedSection.navigation && rows.contains(selectedSection)
                ? selectedSection
                : rows.stream().filter(row -> row.navigation && row.key().equals(viewState.section)).findFirst()
                        .orElseGet(() -> rows.stream().filter(row -> row.navigation).findFirst().orElse(null));
        motion.finish();
        rebuildRows(query);
    }

    void filter(String query) {
        // 切页后清空搜索框的回调无需再次重建列表。
        if (this.query.equals(query))
            return;
        motion.finish();
        rebuildRows(query);
    }

    /** 原地重新测量换行与行高，保留滚动位置和下拉框尚未应用的选项。 */
    void refreshFont() {
        if (measuredWithOppoSans == ClientExternalSettings.isOppoSansEnabled()) return;
        motion.finish();
        rebuildRows(query);
    }

    private void rebuildRows(String query) {
        measuredWithOppoSans = ClientExternalSettings.isOppoSansEnabled();
        rememberView();
        this.query = query;
        closePopups();
        setFocused(null);
        setDragging(false);
        clearEntries();
        Row section = null;
        Row previous = null;
        String group = "";
        boolean searching = !query.isBlank();
        for (Row row : allRows) {
            if (row.heading) {
                previous = null;
                if (row.navigation) {
                    section = row;
                    group = "";
                } else {
                    group = row.label.getString();
                }
            }
            row.section = section;
            // 一级标题由分页栏显示。键位重置等位于第一个标题之前的公共操作在每一页保留。
            if (searching) {
                String category = section == null ? "" : section.label.getString();
                if (row.heading || !matches(query, category + " " + group + " " + row.searchText()))
                    continue;
                row.breadcrumb = Component.literal(category.isEmpty() ? group
                        : category + (group.isBlank() ? "" : " › " + group));
            } else {
                if (separateSections && (row.navigation || section != null && section != selectedSection))
                    continue;
                row.breadcrumb = Component.empty();
            }
            // 搜索可能隐藏组内任意行，圆角只取决于筛选结果，不随滚动视口变化。
            if (row.restartWarning) {
                previous = null;
            } else if (!row.heading) {
                row.first = previous == null;
                row.last = true;
                row.drawGroup = grouped;
                if (previous != null && grouped)
                    previous.last = false;
                previous = row;
            }
            addEntry(row, row.heightFor(getRowWidth()));
        }
        viewState.section = selectedSection == null ? null : selectedSection.key();
        double restored = !query.isBlank() ? query.equals(viewState.searchQuery) ? viewState.searchScroll : 0
                : separateSections && viewState.section != null
                        ? viewState.sectionScroll.getOrDefault(viewState.section, 0d)
                        : 0;
        setScrollAmount(restored);
        positioned = true;
    }

    static boolean matches(String query, String text) {
        String normalized = normalize(text);
        for (String word : normalize(query).split("\\s+")) {
            if (!normalized.contains(word))
                return false;
        }
        return true;
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).strip();
    }

    Row selectedSection() {
        return selectedSection;
    }

    /** 切换分页时恢复该页的浏览位置，搜索结果另存滚动进度。 */
    void showSection(Row row) {
        if (row == selectedSection && query.isBlank())
            return;
        int from = allRows.indexOf(activeSection());
        int to = allRows.indexOf(row);
        List<LeavingRow> leaving = from >= 0 && from != to && GuiAnimationController.isEnabled()
                ? children().stream().filter(this::inView).map(LeavingRow::new).toList() : List.of();
        selectedSection = row;
        rebuildRows("");
        motion.start(from, to, pageWindow.travel(), getHeight(), leaving, System.nanoTime());
        DebugLogger.CLIENT.debug("YzuiSettings", "切换设置分页：{}", row.label.getString());
    }

    /** 搜索时按首个可见结果高亮分页，滚动到底部时选中最后一项所属分页。 */
    Row activeSection() {
        if (separateSections && query.isBlank())
            return selectedSection;
        if (children().isEmpty())
            return null;
        if (scrollAmount() > 0 && scrollAmount() >= maxScrollAmount())
            return children().getLast().section;
        for (Row row : children()) {
            if (row.getY() + row.getHeight() > getY() + 2)
                return row.section;
        }
        return children().getLast().section;
    }

    @SuppressWarnings("null")
    private List<DropdownButton> dropdowns() {
        return children().stream().flatMap(row -> row.children().stream())
                .filter(DropdownButton.class::isInstance).map(DropdownButton.class::cast).toList();
    }

    @SuppressWarnings("null")
    void closePopups() {
        dropdowns().forEach(DropdownButton::closePopup);
    }

    /** 下拉菜单在列表裁剪之后绘制，并优先处理覆盖到其他行的点击。 */
    void renderPopups(GuiGraphicsExtractor g, int x, int y, float tick) {
        if (motion.active())
            return;
        for (DropdownButton dropdown : dropdowns()) {
            if (dropdown.getY() >= getY() && dropdown.getBottom() <= getBottom()) {
                dropdown.renderPopup(g, x, y, tick, getY(), getBottom(), 0);
            } else
                dropdown.closePopup();
        }
    }

    boolean popupClicked(MouseButtonEvent event, boolean doubleClick) {
        if (isMouseOver(event.x(), event.y()))
            motion.finish();
        for (DropdownButton dropdown : dropdowns()) {
            if (!dropdown.isOpen())
                continue;
            if (dropdown.isMouseOver(event.x(), event.y()))
                return dropdown.mouseClicked(event, doubleClick);
            dropdown.closePopup();
        }
        return false;
    }

    boolean popupKeyPressed(KeyEvent event) {
        for (DropdownButton dropdown : dropdowns()) {
            if (dropdown.isOpen() && dropdown.keyPressed(event))
                return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        for (DropdownButton dropdown : dropdowns()) {
            if (dropdown.isOpen() && dropdown.mouseScrolled(x, y, dx, dy))
                return true;
        }
        closePopups();
        return super.mouseScrolled(x, y, dx, dy);
    }

    /** 在列表子类中访问原版受保护的 Entry 类型，语言选择仍走其公开 setSelected 方法。 */
    @SuppressWarnings({ "rawtypes", "unchecked" })
    static void selectNativeEntry(AbstractSelectionList list, Object entry) {
        list.setSelected((AbstractSelectionList.Entry) entry);
    }

    @Override
    public int getRowWidth() {
        return Math.max(1, getWidth() - 12);
    }

    @Override
    public int getRowLeft() {
        return getX() + 2;
    }

    @Override
    protected int scrollBarX() {
        return getRight() - 5;
    }

    private boolean inView(Row row) {
        return row.getY() + row.getHeight() > getY() && row.getY() < getBottom();
    }

    // 搜索结果和多页共享的操作会复用同一行。仅保留旧页可见行的排版，不复制或重定位控件。
    private record LeavingRow(Row row, int y, int height, boolean first, boolean last,
            List<FormattedCharSequence> path, int widgetY) {
        LeavingRow(Row row) {
            this(row, row.getY(), row.getHeight(), row.first, row.last, row.pathLines,
                    row.widgets.isEmpty() ? 0 : row.widgets.getFirst().getY());
        }
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        if (listener != null)
            motion.finish();
        super.setFocused(listener);
    }

    @Override
    protected void enableScissor(@SuppressWarnings("null") GuiGraphicsExtractor g) {
        if (motion.active())
            pageWindow.clip(g, getY(), getBottom());
        else
            super.enableScissor(g);
    }

    @SuppressWarnings("null")
    @Override
    protected void extractListItems(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
        // 原版在此方法外裁剪视口、绘制滚动条。旧页只绘制，焦点和旁白树中始终只有目标页。
        var leaving = motion.sample(System.nanoTime());
        YzuiPageWindow.drawList(g, leaving != null ? pageWindow.fade() : 0, getHeight(), scrollAmount(), maxScrollAmount(), () -> {
            if (leaving == null) super.extractListItems(g, mouseX, mouseY, tick);
            else drawPages(g, tick, leaving);
        });
    }

    private void drawPages(GuiGraphicsExtractor g, float tick, List<LeavingRow> leaving) {
        for (LeavingRow old : leaving)
            motion.draw(g, true, old.y - getY(), () -> old.row.draw(g, -1, -1, tick, old));
        for (Row row : children()) {
            if (inView(row))
                motion.draw(g, false, row.getY() - getY(), () -> row.extractContent(g, -1, -1, false, tick));
        }
    }

    @Override
    protected void extractListBackground(@SuppressWarnings("null") GuiGraphicsExtractor g) {
    }

    @Override
    protected void extractListSeparators(@SuppressWarnings("null") GuiGraphicsExtractor g) {
    }

    @SuppressWarnings("null")
    @Override
    public void updateWidgetNarration(@SuppressWarnings("null") NarrationElementOutput output) {
        Row row = getHovered() != null ? getHovered() : getFocused();
        if (row != null) {
            if (!row.breadcrumb.getString().isEmpty())
                output.add(NarratedElementType.HINT, row.breadcrumb);
            if (!row.label.getString().isEmpty())
                output.add(NarratedElementType.TITLE, row.label);
            if (!row.detail.getString().isEmpty())
                output.add(NarratedElementType.HINT, row.detail);
        }
        super.updateWidgetNarration(output);
    }

    /** 一行可容纳设置控件、带说明的操作、分组标题或只读信息。 */
    static final class Row extends ContainerObjectSelectionList.Entry<Row> {
        final Component label;
        final Component detail;
        final List<AbstractWidget> widgets;
        final boolean heading;
        boolean navigation;
        private static final int PADDING = YzuiListRow.PADDING;
        private static final int GAP = YzuiListRow.GAP;
        private static final int LINE_HEIGHT = 12;
        private static final int WARNING_ICON_SIZE = 16;
        private static final MdiIcon WARNING_ICON = MdiIcon.of("alert-outline");
        private boolean restartWarning;
        private boolean first = true, last = true, drawGroup = true;
        private List<FormattedCharSequence> pathLines = List.of();
        private List<FormattedCharSequence> labelLines = List.of();
        private List<FormattedCharSequence> detailLines = List.of();
        String sectionId;
        private Component breadcrumb = Component.empty();
        private Row section;
        private final Identifier icon;
        private final boolean choice;
        private boolean inline;
        private int controlWidth;
        private final boolean slider;
        private String keywords;

        private Row(Component label, Component detail, List<AbstractWidget> widgets,
                boolean heading, Identifier icon, String keywords) {
            this.detail = detail;
            List<AbstractWidget> controls = widgets.stream().map(SettingsChoiceControl::adapt).toList();
            this.widgets = controls.size() == 1 && controls.getFirst() instanceof UiPreferenceDropdown preference
                    ? List.of(preference, preference.applyButton()) : controls;
            this.slider = this.widgets.size() == 1 && this.widgets.getFirst() instanceof AbstractSliderButton;
            if (slider)
                YzuiStyleOverride.set(this.widgets.getFirst(), YzuiStyleOverride.STYLE_SETTINGS_SLIDER);
            this.choice = !heading && icon == null && controls.size() == 1
                    && (this.widgets.getFirst() instanceof CheckboxButton
                            || this.widgets.getFirst() instanceof DropdownButton)
                    && (!label.getString().isEmpty() || !this.widgets.getFirst().getMessage().getString().isEmpty());
            this.label = choice && label.getString().isEmpty() ? this.widgets.getFirst().getMessage() : label;
            if (choice) {
                if (this.widgets.getFirst() instanceof CheckboxButton checkbox)
                    checkbox.setLabelVisible(false);
                if (this.widgets.getFirst() instanceof DropdownButton dropdown)
                    dropdown.setLabelVisible(false);
            }
            this.heading = heading;
            this.navigation = heading;
            this.icon = icon;
            this.keywords = keywords;
        }

        static Row widget(AbstractWidget widget) {
            if (widget instanceof FocusableTextWidget text && !SettingsWidgets.hasClickableText(text.getMessage())) {
                Component label = text.getMessage().copy().setStyle(Style.EMPTY);
                // 世界设置等页面把分类标题直接放在布局里，不经过 OptionsList.HeaderEntry。
                if (text.getMessage().getStyle().isBold() && text.getMessage().getStyle().isUnderlined())
                    return subheading(label);
                return text(label, Component.empty());
            }
            return new Row(Component.empty(), Component.empty(), List.of(widget), false, null, "");
        }

        static Row controls(Component label, Component detail, AbstractWidget... widgets) {
            return new Row(label, detail, List.of(widgets), false, null, "");
        }

        static Row text(Component label, Component detail) {
            return new Row(label, detail, List.of(), false, null, "");
        }

        static Row heading(Component label) {
            return new Row(label.copy().setStyle(Style.EMPTY), Component.empty(), List.of(), true, null, "");
        }

        static Row subheading(Component label) {
            Row row = heading(label);
            row.navigation = false;
            return row;
        }

        /** 原版视频页把重启提示放在标题栏。保留原文和显隐时机，让它独立换行和参与搜索。 */
        static Row nativeHeader(Component label) {
            if (!SettingsWidgets.key(label, "options.restartRequired"))
                return subheading(label);
            Row row = text(label.copy().setStyle(Style.EMPTY), Component.empty());
            row.restartWarning = true;
            return row;
        }

        void addSearchTerms(String terms) {
            keywords += " " + terms;
        }

        String key() {
            return sectionId == null ? label.getString() : sectionId;
        }

        static Row pack(Component label, Component detail, Identifier icon, String id, AbstractWidget... widgets) {
            return new Row(label, detail, List.of(widgets), false, icon, id);
        }

        private String searchText() {
            StringBuilder text = new StringBuilder(label.getString()).append(' ').append(detail.getString())
                    .append(' ').append(keywords);
            for (AbstractWidget widget : widgets)
                text.append(' ').append(SettingsChoiceControl.searchText(widget));
            return text.toString();
        }

        @SuppressWarnings("null")
        int heightFor(int width) {
            if (heading)
                return 26;
            int inner = Math.max(1, width - 2 * PADDING);
            // 开关和下拉值始终在右侧；窄屏的组合操作与资源包整组放到说明下方。
            inline = choice || !widgets.isEmpty() && !slider && icon == null
                    && (!label.getString().isEmpty() || !detail.getString().isEmpty())
                    && (widgets.size() == 1 || width >= 340);
            controlWidth = inner;
            if (inline) {
                int limit = choice || widgets.size() > 1 ? 216 : 160;
                controlWidth = widgets.getFirst() instanceof CheckboxButton ? Math.min(44, inner)
                        : Math.max(1, Math.min(limit, inner / 2));
            }
            int iconSize = icon == null ? 0 : 32;
            if (restartWarning) iconSize = WARNING_ICON_SIZE;
            int iconWidth = iconSize == 0 ? 0 : iconSize + PADDING;
            int textWidth = Math.max(1, inner - iconWidth - (inline ? controlWidth + PADDING : 0));
            var font = Minecraft.getInstance().font;
            pathLines = breadcrumb.getString().isEmpty() ? List.of() : font.split(breadcrumb, inner);
            labelLines = label.getString().isEmpty() ? List.of() : font.split(label, textWidth);
            detailLines = detail.getString().isEmpty() ? List.of() : font.split(detail, textWidth);
            if (widgets.size() == 1 && widgets.getFirst() instanceof MultiLineTextWidget text)
                text.setMaxWidth(inner).setMaxRows(Integer.MAX_VALUE);
            int content = Math.max(iconSize, textHeight());
            if (!widgets.isEmpty()) {
                if (inline)
                    content = Math.max(content, controlHeight());
                else
                    content += (content == 0 ? 0 : PADDING) + controlHeight();
            }
            return Math.max(YzuiListRow.MIN_HEIGHT, 2 * PADDING + pathHeight() + content) + GAP;
        }

        private int textHeight() {
            return (labelLines.size() + detailLines.size()) * LINE_HEIGHT;
        }

        private int pathHeight() {
            return pathLines.isEmpty() ? 0 : pathLines.size() * LINE_HEIGHT + 4;
        }

        private int controlHeight() {
            if (slider)
                return YzuiSlider.HEADER_HEIGHT + YzuiSlider.TRACK_AREA_HEIGHT;
            if (widgets.size() == 1 && widgets.getFirst() instanceof MultiLineTextWidget text)
                return text.getHeight();
            return 24;
        }

        private int contentY() {
            return getY() + PADDING + pathHeight();
        }

        private int contentHeight() {
            return getHeight() - GAP - 2 * PADDING - pathHeight();
        }

        private void positionWidgets() {
            if (widgets.isEmpty() || getWidth() <= 0)
                return;
            int left = getX() + getWidth() - PADDING - controlWidth;
            int height = controlHeight();
            int space = contentHeight() - height;
            int y = contentY() + (inline ? space / 2 : space);
            if (widgets.size() == 1 && widgets.getFirst() instanceof MultiLineTextWidget text) {
                // 保留原生富文本的链接点击与键盘操作，长说明可以完整滚动阅读。
                text.setX(left);
                text.setY(contentY() + (contentHeight() - height) / 2);
                int color = YzuiTheme.text() & 0xFFFFFF;
                var currentColor = text.getMessage().getStyle().getColor();
                if (currentColor == null || currentColor.getValue() != color)
                    text.setMessage(text.getMessage().copy().withColor(color));
                return;
            }
            if (slider) {
                // 标题不参与拖动。原版手柄左右各留 4，控件再内缩 7，与前端的 22 dp 边距对齐。
                int inset = YzuiSlider.SIDE_PADDING;
                widgets.getFirst().setRectangle(Math.max(1, controlWidth - 2 * inset), YzuiSlider.TRACK_AREA_HEIGHT,
                        left + inset, y + YzuiSlider.HEADER_HEIGHT);
                return;
            }
            if (widgets.getFirst() instanceof UiPreferenceDropdown preference) {
                preference.layout(left, y, controlWidth, height);
                return;
            }
            int gap = 6;
            int itemWidth = Math.max(1, (controlWidth - (widgets.size() - 1) * gap) / widgets.size());
            for (int i = 0; i < widgets.size(); i++)
                widgets.get(i).setRectangle(itemWidth, height, left + i * (itemWidth + gap), y);
        }

        @Override
        public void setX(int value) {
            super.setX(value);
            positionWidgets();
        }

        @Override
        public void setY(int value) {
            super.setY(value);
            positionWidgets();
        }

        @Override
        public void setWidth(int value) {
            super.setWidth(value);
            positionWidgets();
        }

        @Override
        public void setHeight(int value) {
            super.setHeight(value);
            positionWidgets();
        }

        @SuppressWarnings("null")
        @Override
        public void extractContent(@SuppressWarnings("null") GuiGraphicsExtractor g, int mouseX, int mouseY,
                boolean hovered, float tick) {
            widgets.forEach(SettingsChoiceControl::synchronize);
            positionWidgets();
            draw(g, mouseX, mouseY, tick, null);
        }

        @SuppressWarnings("null")
        private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick,
                @Nullable LeavingRow old) {
            var font = Minecraft.getInstance().font;
            int x = getX(), y = old == null ? getY() : old.y, width = getWidth();
            int height = old == null ? getHeight() : old.height;
            var path = old == null ? pathLines : old.path;
            if (heading) {
                YzuiTheme.label(g, font, label, x + PADDING, y + 10, width - 2 * PADDING,
                        YzuiTheme.pageAccent(), false);
                return;
            }
            if (restartWarning) {
                RoundedRect.panel(g, x, y, width, height - GAP, 8, 8, 0, YzuiTheme.palette().warningContainer());
            } else if (drawGroup) {
                YzuiListRow.draw(g, x, y, width, height - GAP, old == null ? first : old.first,
                        old == null ? last : old.last, 0, false, 1f);
            }
            int color = restartWarning ? YzuiTheme.palette().warning() : YzuiTheme.text();
            int textX = x + PADDING, textY = y + PADDING;
            for (var line : path) {
                g.text(font, line, textX, textY, restartWarning ? color : YzuiTheme.textMuted(), false);
                textY += LINE_HEIGHT;
            }
            int contentY = path.isEmpty() ? textY : textY + 4;
            int blockHeight = widgets.isEmpty() || inline ? y + height - GAP - PADDING - contentY
                    : Math.max(icon == null ? 0 : 32, textHeight());
            if (restartWarning) {
                WARNING_ICON.render(g, textX, contentY + (blockHeight - WARNING_ICON_SIZE) / 2f, WARNING_ICON_SIZE, color);
                textX += WARNING_ICON_SIZE + PADDING;
            } else if (icon != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, icon, textX, contentY + (blockHeight - 32) / 2, 0, 0, 32, 32, 32, 32);
                textX += 32 + PADDING;
            }
            textY = contentY + (blockHeight - textHeight() + LINE_HEIGHT - font.lineHeight) / 2;
            for (var line : labelLines) {
                g.text(font, line, textX, textY, color, false);
                textY += LINE_HEIGHT;
            }
            for (var line : detailLines) {
                g.text(font, line, textX, textY, YzuiTheme.textMuted(), false);
                textY += LINE_HEIGHT;
            }
            if (old == null || widgets.isEmpty()) {
                drawWidgets(g, mouseX, mouseY, tick);
                return;
            }
            g.pose().pushMatrix();
            try {
                g.pose().translate(0, old.widgetY - widgets.getFirst().getY());
                drawWidgets(g, mouseX, mouseY, tick);
            } finally {
                g.pose().popMatrix();
            }
        }

        @SuppressWarnings("null")
        private void drawWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            for (AbstractWidget widget : widgets) {
                if (widget instanceof FocusableTextWidget text) {
                    // 链接继续使用原版文字布局与命中区域，只绘制文字，绕过焦点背景和黑色边框。
                    text.visitLines(g.textRendererForWidget(text, text.isMouseOver(mouseX, mouseY)
                            ? GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR
                            : GuiGraphicsExtractor.HoveredTextEffects.NONE));
                } else
                    widget.extractRenderState(g, mouseX, mouseY, tick);
            }
        }

        /** 开关的文字区与右侧开关共用同一条点击路径，仍由原控件判断按钮和禁用状态。 */
        @Override
        public boolean mouseClicked(@SuppressWarnings("null") MouseButtonEvent event, boolean doubleClick) {
            if (choice && widgets.getFirst() instanceof CheckboxButton toggle
                    && event.x() >= getX() && event.x() < toggle.getX()
                    && event.y() >= getY() && event.y() < getY() + getHeight() - GAP) {
                event = new MouseButtonEvent(toggle.getX() + 1, toggle.getY() + 1, event.buttonInfo());
            }
            return super.mouseClicked(event, doubleClick);
        }

        /** 原版行在点击后重新分派焦点。同一个下拉框先失焦再获焦会立即收起刚打开的菜单。 */
        @Override
        public void setFocused(@Nullable GuiEventListener listener) {
            if (listener instanceof DropdownButton && getFocused() == listener)
                return;
            super.setFocused(listener);
        }

        @SuppressWarnings("null")
        @Override
        public List<? extends GuiEventListener> children() {
            widgets.forEach(SettingsChoiceControl::synchronize);
            return widgets;
        }

        @SuppressWarnings("null")
        @Override
        public List<? extends NarratableEntry> narratables() {
            return widgets;
        }

    }
}
