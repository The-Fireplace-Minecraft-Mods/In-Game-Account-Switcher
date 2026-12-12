/*
 * In-Game Account Switcher is a mod for Minecraft that allows you to change your logged in account in-game, without restarting Minecraft.
 * Copyright (C) 2015-2022 The_Fireplace
 * Copyright (C) 2021-2026 VidTu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>
 */

package ru.vidtu.ias.screen;

import net.minecraft.ChatFormatting;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else
/*import net.minecraft.client.gui.GuiGraphics;*/
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import ru.vidtu.ias.platform.IInput;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.vidtu.ias.IAS;
import ru.vidtu.ias.account.Account;
import ru.vidtu.ias.config.IASStorage;
import ru.vidtu.ias.platform.IStonecutter;
import ru.vidtu.ias.config.IASConfig;

import java.time.Duration;

public final class AccountScreen extends Screen {
    /**
     * Logger for this class.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger("IAS/AccountScreen");

    /**
     * Parent screen, {@code null} if none.
     */
    private final Screen parent;

    /**
     * Search widget.
     */
    private EditBox search;

    /**
     * Account list widget.
     */
    private AccountList list;

    /**
     * Player skin widget.
     */
    private PlayerSkinWidget skin;

    /**
     * Login button.
     */
    private Button login;

    /**
     * Offline login button.
     */
    private Button offlineLogin;

    /**
     * Edit button.
     */
    private Button edit;

    /**
     * Edit button.
     */
    private Button delete;

    /**
     * Creates a new screen.
     *
     * @param parent Parent screen, {@code null} if none
     */
    public AccountScreen(Screen parent) {
        super(Component.translatable("ias.accounts"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        // Bruh.
        assert this.minecraft != null;

        // Disabled check.
        if (IAS.disabled()) {
            final Screen alert = new AlertScreen(this::onClose, Component.translatable("ias.disabled.title").withStyle(ChatFormatting.RED),
                    Component.translatable("ias.disabled.text"), CommonComponents.GUI_BACK, true);
            //$ set_screen 'this.minecraft' 'alert'
            this.minecraft.gui.setScreen(alert);
            return;
        }

        // Disclaimer.
        if (!IASStorage.gameDisclaimerShown) {
            final Screen alert = new AlertScreen(() -> {
                // Save disclaimer.
                try {
                    IAS.gameDisclaimerShownStorage();
                } catch (Throwable t) {
                    LOGGER.error("Unable to set or write game disclaimer state.", t);
                }

                // Set screen.
                //$ set_screen 'this.minecraft' this
                this.minecraft.gui.setScreen(this);
            }, Component.translatable("ias.disclaimer.title").withStyle(ChatFormatting.YELLOW),
                    Component.translatable("ias.disclaimer.text"), CommonComponents.GUI_CONTINUE, false);
            //$ set_screen 'this.minecraft' 'alert'
            this.minecraft.gui.setScreen(alert);
            return;
        }

        // Add search widget.
        this.search = new EditBox(this.font, this.width / 2 - 75, 11, 150, 20, this.search, Component.translatable("ias.accounts.search"));
        this.search.setHint(this.search.getMessage().copy().withStyle(ChatFormatting.DARK_GRAY));
        this.addRenderableWidget(this.search);

        // Add skin renderer.
        if (this.skin == null) {
            this.skin = new PlayerSkinWidget(85, 120, this.minecraft.getEntityModels(), () -> {
                // Return default if list is removed. (for whatever reason)
                if (this.list == null) return DefaultPlayerSkin.get(IStonecutter.NIL_UUID);

                // Return default if nothing is selected. (for whatever reason)
                AccountEntry selected = this.list.getSelected();
                if (selected == null) return DefaultPlayerSkin.get(IStonecutter.NIL_UUID);

                // Return skin of selected.
                return this.list.skin(selected);
            });
        }
        this.skin.setPosition(5, this.height / 2 - 60);
        this.addRenderableWidget(this.skin);

        // Add login button.
        this.login = Button.builder(Component.translatable("ias.accounts.login"), btn -> {
            this.list.login(true, IASConfig.closeOnLogin ? () -> {
                //$ set_screen 'this.minecraft' 'this.parent'
                this.minecraft.gui.setScreen(this.parent);
            } : null);
        })
            .bounds(this.width / 2 - 50 - 100 - 4, this.height - 24 - 24, 100, 20).build();
        this.addRenderableWidget(this.login);

        // Add offline login button.
        this.offlineLogin = Button.builder(Component.translatable("ias.accounts.offlineLogin"), btn -> {
            this.list.login(false, IASConfig.closeOnLogin ? () -> {
                //$ set_screen 'this.minecraft' 'this.parent'
                this.minecraft.gui.setScreen(this.parent);
            } : null);
        })
            .bounds(this.width / 2 - 50 - 100 - 4, this.height - 24, 100, 20)
            .build();
        this.addRenderableWidget(this.offlineLogin);

        // Add edit button.
        this.edit = Button.builder(Component.translatable("ias.accounts.edit"), btn -> this.list.edit())
                .bounds(this.width / 2 - 50, this.height - 24 - 24, 100, 20)
                .build();
        this.addRenderableWidget(this.edit);

        // Add delete button.
        //? if >=1.21.10 {
        this.delete = Button.builder(Component.translatable("ias.accounts.delete"), btn -> this.list.delete(!this.minecraft.hasShiftDown()))
        //?} else
        /*this.delete = Button.builder(Component.translatable("ias.accounts.delete"), btn -> this.list.delete(!Screen.hasShiftDown()))*/
                .bounds(this.width / 2 - 50, this.height - 24, 100, 20)
                .build();
        this.addRenderableWidget(this.delete);

        // Add edit button.
        this.addRenderableWidget(Button.builder(Component.translatable("ias.accounts.add"), btn -> this.list.add())
                .bounds(this.width / 2 + 50 + 4, this.height - 24 - 24, 100, 20)
                .build());

        // Add delete button.
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, btn -> {
            //$ set_screen 'this.minecraft' 'this.parent'
            this.minecraft.gui.setScreen(this.parent);
        })
                .bounds(this.width / 2 + 50 + 4, this.height - 24, 100, 20)
                .build());

        // Add account list.
        if (this.list != null) {
            this.list.setRectangle(this.width, this.height - 24 - 24 - 4 - 34, 0, 34);
        } else {
            this.list = new AccountList(this, this.minecraft, this.width, this.height - 24 - 24 - 4 - 34, 34, 12);
        }
        this.addRenderableWidget(this.list);

        // Update the list.
        this.search.setResponder(this.list::update);
        this.list.update(this.search.getValue());
        this.updateSelected();
    }

    @Override
    public void onClose() {
        // Bruh.
        assert this.minecraft != null;

        // Close to parent.
        //$ set_screen 'this.minecraft' 'this.parent'
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    //? if >=26.4 {
    public void extractRenderState(GuiGraphicsExtractor graphics) {
    //? } elif >=26.1 {
    /*public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
    *///?} else
    /*public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {*/
        // Render background and widgets.
        //? if >=26.4 {
        super.extractRenderState(graphics);
        //? } elif >=26.1 {
        /*super.extractRenderState(graphics, mouseX, mouseY, delta);
        *///?} else
        /*super.render(graphics, mouseX, mouseY, delta);*/

        // Render title.
        //? if >=26.1 {
        graphics.centeredText(this.font, this.title, this.width / 2, 1, 0xFF_FF_FF_FF);
        //?} else
        /*graphics.drawCenteredString(this.font, this.title, this.width / 2, 1, 0xFF_FF_FF_FF);*/
    }

    /**
     * Gets the search.
     *
     * @return Search widget
     */
    EditBox search() {
        return this.search;
    }

    /**
     * Updates the selected entry.
     */
    void updateSelected() {
        // Get the selected.
        AccountEntry selected = this.list != null ? this.list.getSelected() : null;

        // Nothing is selected.
        if (selected == null) {
            // Disable every button.
            this.login.active = this.offlineLogin.active = this.edit.active = this.delete.active = false;

            // Hide tooltip, if exists.
            this.login.setTooltip(null);

            // Hide skin.
            //? if >=26.4 {
            this.skin.setVisible(false);
            //?} else {
            /*this.skin.visible = false;
            *///?}

            // Stop here.
            return;
        }

        // Enable always-on buttons.
        this.offlineLogin.active = this.edit.active = this.delete.active = true;

        // Enable online login button if we can log in.
        if (selected.account().canLogin()) {
            this.login.active = true;
            this.login.setTooltip(null);
        } else {
            this.login.active = false;
            this.login.setTooltip(Tooltip.create(Component.translatable("ias.accounts.login.offline")));
            this.login.setTooltipDelay(Duration.ZERO);
        }

        // Show skin.
        //? if >=26.4 {
        this.skin.setVisible(true);
        //?} else {
        /*this.skin.visible = true;
        *///?}
    }

    @Override
    //? if >=1.21.10 {
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        boolean shift = event.hasShiftDown();
        boolean control = event.hasControlDown();
        boolean select = event.isSelection();
    //?} else {
    /*public boolean keyPressed(int key, int scan, int mods) {
        boolean shift = Screen.hasShiftDown();
        boolean control = Screen.hasControlDown();
        boolean select = net.minecraft.client.gui.navigation.CommonInputs.selected(key);
    *///?}
        // Bruh.
        assert this.minecraft != null;

        // Shift+Down or Page Down to swap down.
        if ((key == IInput.DOWN && shift) || key == IInput.PAGE_DOWN) {
            this.list.swapDown(this.list.getSelected());
            return true;
        }

        // Shift+Up or Page Up to swap up.
        if ((key == IInput.UP && shift) || key == IInput.PAGE_UP) {
            this.list.swapUp(this.list.getSelected());
            return true;
        }

        // Ctrl+C to copy name. (Ctrl+Shift+C to copy UUID) {
        if (key == IInput.C && control) {
            AccountEntry selected = this.list.getSelected();
            if (selected != null) {
                Account account = selected.account();
                this.minecraft.keyboardHandler.setClipboard(shift ? account.uuid().toString() : account.name());
                return true;
            }
        }

        // Skip if handled by super.
        //? if >=1.21.10 {
        if (super.keyPressed(event)) {
        //?} else
        /*if (super.keyPressed(key, scan, mods)) {*/
            return true;
        }

        // Enter or Numpad Enter to log in.
        if (select) {
            this.list.login(!shift, IASConfig.closeOnLogin ? () -> {
                //$set_screen 'this.minecraft' 'this.parent'
                this.minecraft.gui.setScreen(this.parent);
            } : null);
            return true;
        }

        // Delete or Numpad Minus to delete.
        if (key == IInput.DELETE || key == IInput.SUBTRACT) {
            this.list.delete(!shift);
            return true;
        }

        // CTRL+N or Numpad Plus to add.
        if ((key == IInput.N && control) || key == IInput.ADD) {
            this.list.add();
            return true;
        }

        // CTRL+R or Numpad Asterisk to edit.
        if ((key == IInput.R && control) || key == IInput.MULTIPLY) {
            this.list.edit();
            return true;
        }

        // Not handled.
        return false;
    }


    /**
     * Gets the parent screen.
     *
     * @return Parent screen
     */
    Screen parent() {
        return this.parent;
    }
    

    @Override
    public String toString() {
        return "AccountScreen{" +
                "list=" + this.list +
                '}';
    }
}
