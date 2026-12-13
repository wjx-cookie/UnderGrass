package undergrass.config.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import undergrass.config.ConfigOptions;
import undergrass.config.PortalConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 模组菜单里点开的配置屏幕：零第三方依赖，只用原版 GUI 组件。
 *
 * 直接编辑 ConfigOptions.OPTIONS 里列出的两个 properties 文件；
 * 保存后立刻 reload 门配置（光照检测发生在启动期，那几项标注重启生效）。
 * 分页是为了不引入滚动列表这种版本敏感的组件。
 */
public final class UnderGrassConfigScreen extends Screen {
    private static final int PER_PAGE = 8;
    private static final int ROW_HEIGHT = 30;
    private static final int TOP = 38;

    private final Screen parent;
    private final List<ConfigOptions.Option> options = ConfigOptions.visible();
    private final List<EditBox> boxes = new ArrayList<>();
    private Map<String, Properties> files;
    private int page;

    public UnderGrassConfigScreen(Screen parent) {
        super(Component.translatable("undergrass.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        boxes.clear();
        files = ConfigOptions.loadAll();
        int start = page * PER_PAGE;
        int boxX = width / 2;
        int boxW = Math.max(60, width - boxX - 20);
        for (int i = 0; i < PER_PAGE && start + i < options.size(); i++) {
            ConfigOptions.Option option = options.get(start + i);
            int y = TOP + i * ROW_HEIGHT;
            EditBox box = new EditBox(font, boxX, y, boxW, 20,
                    Component.literal(option.key()));
            box.setMaxLength(1024);
            box.setValue(files.get(option.file()).getProperty(option.key(), option.def()));
            boxes.add(box);
            addRenderableWidget(box);
        }
        int by = height - 28;
        addRenderableWidget(Button.builder(Component.translatable("undergrass.config.prev"),
                b -> changePage(-1)).bounds(20, by, 52, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("undergrass.config.next"),
                b -> changePage(1)).bounds(76, by, 52, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("undergrass.config.reset"),
                b -> resetPage()).bounds(132, by, 68, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("undergrass.config.save"),
                b -> save()).bounds(width - 90, by, 70, 20).build());
    }

    private void changePage(int delta) {
        stashPage(); // 先在内存里留住本页编辑，翻页不会丢
        int pages = (options.size() + PER_PAGE - 1) / PER_PAGE;
        page = Math.max(0, Math.min(pages - 1, page + delta));
        rebuildWidgets();
    }

    private void stashPage() {
        int start = page * PER_PAGE;
        for (int i = 0; i < boxes.size(); i++) {
            ConfigOptions.Option option = options.get(start + i);
            files.get(option.file()).setProperty(option.key(), boxes.get(i).getValue().trim());
        }
    }

    private void resetPage() {
        int start = page * PER_PAGE;
        for (int i = 0; i < boxes.size(); i++) {
            boxes.get(i).setValue(options.get(start + i).def());
        }
    }

    private void save() {
        stashPage();
        ConfigOptions.saveAll(files);
        PortalConfig.reload();
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
        int start = page * PER_PAGE;
        for (int i = 0; i < boxes.size(); i++) {
            ConfigOptions.Option option = options.get(start + i);
            int y = TOP + i * ROW_HEIGHT;
            graphics.drawString(font, option.key(), 20, y + 2, 0xFFFFFF);
            graphics.drawString(font, option.comment(), 20, y + 13, 0x9A9A9A);
        }
        int pages = (options.size() + PER_PAGE - 1) / PER_PAGE;
        graphics.drawCenteredString(font, (page + 1) + " / " + pages, width / 2, height - 22, 0xC0C0C0);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
