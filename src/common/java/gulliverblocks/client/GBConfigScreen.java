package gulliverblocks.client;

import gulliverblocks.GBConfig;
import gulliverblocks.lattice.octree.LatticeOctree;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * In-game settings, opened from Mod Menu (Fabric) or the mod list's Config
 * button (NeoForge). Edits a copy of the config file's values; Done (or
 * Esc) applies it and writes config/lilliput_unbound.json, Cancel drops it.
 * One row per {@link GBConfig#OPTIONS} entry: a slider over the option's
 * range, or an on/off button.
 *
 * Built only from vanilla widgets. Not opened in any automated run so far
 * (no game windows in this phase): on the play-test list.
 */
public class GBConfigScreen extends Screen {
    private static final String KEY = "config.lilliput_unbound.";
    private static final int WIDTH = 310, ROW = 24;

    private final Screen parent;
    private final GBConfig draft;

    public GBConfigScreen(Screen parent) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
        this.draft = GBConfig.SAVED.copy();
    }

    /** What a row shows for a value: the option's text with the value in the game's terms. */
    public static Component label(GBConfig.Option option, int value) {
        String key = KEY + option.key();
        if (option.toggle()) {
            return Component.translatable("options.generic_value", Component.translatable(key),
                    value != 0 ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
        }
        return switch (option.key()) {
            case "minLattice", "maxLattice" -> Component.translatable(key, LatticeOctree.scaleName(value));
            case "randomTickBudgetMs" -> value == 0 ? Component.translatable(key + ".off") : Component.translatable(key, value);
            default -> Component.translatable(key, value);
        };
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int titleWidth = font.width(title);
        addRenderableWidget(new StringWidget(cx - titleWidth / 2, 12, titleWidth, 9, title, font));

        // One column while the rows fit above the note; else two columns of half the width.
        int count = GBConfig.OPTIONS.size();
        boolean two = count * 21 > height - 34 - 40 - 32;
        int rows = two ? (count + 1) / 2 : count;
        int row = Math.max(21, Math.min(ROW, (height - 34 - 40 - 32) / rows));
        int rowWidth = two ? (WIDTH - 6) / 2 : WIDTH;
        int index = 0;
        for (GBConfig.Option option : GBConfig.OPTIONS) {
            int left = cx - WIDTH / 2 + (two && index >= rows ? rowWidth + 6 : 0);
            int y = 32 + (two ? index % rows : index) * row;
            index++;
            Tooltip tooltip = Tooltip.create(Component.translatable(KEY + option.key() + ".tooltip"));
            if (option.toggle()) {
                Button b = Button.builder(label(option, option.get().applyAsInt(draft)), btn -> {
                    int next = option.get().applyAsInt(draft) != 0 ? 0 : 1;
                    option.set().set(draft, next);
                    btn.setMessage(label(option, next));
                }).bounds(left, y, rowWidth, 20).build();
                b.setTooltip(tooltip);
                addRenderableWidget(b);
            } else {
                OptionSlider s = new OptionSlider(left, y, rowWidth, option, draft);
                s.setTooltip(tooltip);
                addRenderableWidget(s);
            }
        }
        int left = cx - WIDTH / 2;

        boolean remote = minecraft != null && minecraft.getConnection() != null && !minecraft.hasSingleplayerServer();
        MultiLineTextWidget note = new MultiLineTextWidget(left, 0, Component.translatable(KEY + (remote ? "note.server" : "note.restart")), font)
                .setMaxWidth(WIDTH)
                .setCentered(true);
        note.setX(cx - note.getWidth() / 2);
        note.setY(height - 34 - note.getHeight());
        addRenderableWidget(note);

        int third = (WIDTH - 8) / 3;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> saveAndClose()).bounds(left, height - 28, third, 20).build());
        addRenderableWidget(Button.builder(Component.translatable(KEY + "reset"), b -> {
            draft.reset();
            rebuildWidgets();
        }).bounds(left + third + 4, height - 28, third, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> back()).bounds(left + 2 * (third + 4), height - 28, third, 20).build());
    }

    private void saveAndClose() {
        GBConfig.apply(draft);
        back();
    }

    private void back() {
        minecraft.gui.setScreen(parent);
    }

    /** Esc keeps the edits, like vanilla option screens. */
    @Override
    public void onClose() {
        saveAndClose();
    }

    /** The edited copy (tests and the play-test checklist). */
    public GBConfig draft() {
        return draft;
    }

    /** A slider over an option's stops. The value only changes once the slider is moved, so a hand-edited value between stops survives. */
    private static final class OptionSlider extends AbstractSliderButton {
        private final GBConfig.Option option;
        private final GBConfig draft;

        OptionSlider(int x, int y, int w, GBConfig.Option option, GBConfig draft) {
            super(x, y, w, 20, Component.empty(), fraction(option, option.get().applyAsInt(draft)));
            this.option = option;
            this.draft = draft;
            updateMessage();
        }

        private static double fraction(GBConfig.Option option, int value) {
            return option.stops() > 1 ? option.stopOf(value) / (double) (option.stops() - 1) : 0.0;
        }

        @Override
        protected void updateMessage() {
            // Null while the super constructor runs.
            if (option != null) setMessage(label(option, option.get().applyAsInt(draft)));
        }

        @Override
        protected void applyValue() {
            option.set().set(draft, option.at((int) Math.round(value * (option.stops() - 1))));
            updateMessage();
        }
    }
}
