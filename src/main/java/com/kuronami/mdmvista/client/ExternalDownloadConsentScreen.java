package com.kuronami.mdmvista.client;

import com.kuronami.mdmvista.client.media.DownloadConsentStore;
import com.kuronami.mdmvista.client.media.DownloadConsentStore.Decision;
import com.kuronami.mdmvista.client.media.DownloadConsentStore.DownloadDisclosure;
import com.kuronami.mdmvista.client.media.DownloadConsentStore.DownloadItem;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractScrollWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

/** In-game consent screen shown before any external video tool is downloaded. */
public final class ExternalDownloadConsentScreen extends Screen {
    private static final System.Logger LOGGER = System.getLogger(ExternalDownloadConsentScreen.class.getName());
    private static final int COLOR_HEADING = 0xFFFFFF;
    private static final int COLOR_BODY = 0xD0D0D0;
    private static final int COLOR_MUTED = 0xA0A0A0;
    private static final int LINE_HEIGHT = 11;

    private final @Nullable Screen parent;
    private final DownloadConsentStore consentStore;
    private final DownloadDisclosure disclosure;
    private final List<Row> rows = new ArrayList<>();
    private Decision status = Decision.UNDECIDED;
    private int rowsHeight;
    private int contentWidth;

    public ExternalDownloadConsentScreen(@Nullable Screen parent, DownloadConsentStore consentStore, Path addonRoot) {
        super(Component.translatable("mdm_vista.consent.title"));
        this.parent = parent;
        this.consentStore = java.util.Objects.requireNonNull(consentStore, "consentStore");
        this.disclosure = DownloadConsentStore.describe(java.util.Objects.requireNonNull(addonRoot, "addonRoot"));
    }

    @Override
    protected void init() {
        this.status = consentStore.current();
        this.rows.clear();
        int margin = 12;
        int buttonGap = 8;
        int buttonHeight = 20;
        int reservedScrollbar = 8;
        int panelWidth = Math.min(440, Math.max(120, this.width - 2 * margin - reservedScrollbar));
        int panelLeft = (this.width - panelWidth - reservedScrollbar) / 2;
        int panelTop = 26;
        int buttonsTop = this.height - buttonHeight - 10;
        int panelHeight = Math.max(40, buttonsTop - panelTop - 8);
        this.contentWidth = Math.max(60, panelWidth - 16);
        buildRows();

        ConsentPanel panel = new ConsentPanel(panelLeft, panelTop, panelWidth, panelHeight);
        addRenderableWidget(panel);

        int available = Math.max(80, this.width - 2 * margin);
        int buttonWidth = Math.min(165, Math.max(60, (available - buttonGap) / 2));
        int totalWidth = buttonWidth * 2 + buttonGap;
        int buttonLeft = (this.width - totalWidth) / 2;
        addRenderableWidget(Button.builder(Component.translatable("mdm_vista.consent.approve"), button -> saveAndClose(Decision.APPROVED))
                .bounds(buttonLeft, buttonsTop, buttonWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(Component.translatable("mdm_vista.consent.decline"), button -> saveAndClose(Decision.DECLINED))
                .bounds(buttonLeft + buttonWidth + buttonGap, buttonsTop, buttonWidth, buttonHeight).build());
    }

    private void buildRows() {
        int y = 2;
        y = addHeading("mdm_vista.consent.section.purpose", y);
        y = addWrappedText(Component.translatable("mdm_vista.consent.purpose"), 0, COLOR_BODY, y);
        y = addHeading("mdm_vista.consent.section.tools", y + 6);
        y = addWrappedText(Component.translatable("mdm_vista.consent.sha256"), 0, COLOR_MUTED, y);
        for (DownloadItem item : disclosure.items()) {
            y = addWrappedText(Component.literal(item.toolName()), 0, COLOR_HEADING, y + 2);
            for (String url : item.urls()) {
                y = addWrappedText(Component.literal(url), 8, COLOR_BODY, y);
            }
        }
        y = addHeading("mdm_vista.consent.section.save", y + 6);
        y = addWrappedText(Component.literal(disclosure.saveDirectory().toString()), 0, COLOR_BODY, y);
        y = addHeading("mdm_vista.consent.section.status", y + 6);
        y = addWrappedText(Component.translatable(statusKey(status)), 0, COLOR_HEADING, y);
        this.rowsHeight = y + 4;
    }

    private int addHeading(String translationKey, int y) {
        return addWrappedText(Component.translatable(translationKey), 0, COLOR_HEADING, y);
    }

    private int addWrappedText(Component text, int indent, int color, int y) {
        int available = Math.max(24, contentWidth - indent);
        for (FormattedCharSequence wrapped : font.split(text, available)) {
            rows.add(new Row(wrapped, color, indent, y));
            y += LINE_HEIGHT;
        }
        return y;
    }

    private void saveAndClose(Decision decision) {
        try {
            consentStore.save(decision);
        } catch (IOException failure) {
            LOGGER.log(System.Logger.Level.WARNING, "Unable to save external download consent", failure);
        }
        onClose();
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(font, title, this.width / 2, 10, COLOR_HEADING);
    }

    private static String statusKey(Decision decision) {
        return switch (decision) {
            case APPROVED -> "mdm_vista.consent.status.approved";
            case DECLINED -> "mdm_vista.consent.status.declined";
            case UNDECIDED -> "mdm_vista.consent.status.undecided";
        };
    }

    private record Row(FormattedCharSequence text, int color, int indent, int y) {}

    private final class ConsentPanel extends AbstractScrollWidget {
        ConsentPanel(int x, int y, int width, int height) {
            super(x, y, width, height, ExternalDownloadConsentScreen.this.title);
        }

        @Override
        protected int getInnerHeight() {
            return rowsHeight + 8;
        }

        @Override
        protected double scrollRate() {
            return LINE_HEIGHT;
        }

        @Override
        protected void renderContents(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            for (Row row : rows) {
                guiGraphics.drawString(ExternalDownloadConsentScreen.this.font, row.text(),
                        getX() + 8 + row.indent(), getY() + 4 + row.y(), row.color(), false);
            }
        }

        @Override
        protected void updateWidgetNarration(net.minecraft.client.gui.narration.NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
