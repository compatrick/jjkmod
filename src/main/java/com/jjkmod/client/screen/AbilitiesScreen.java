package com.jjkmod.client.screen;

import com.jjkmod.client.ClientController;
import com.jjkmod.client.ClientProgression;
import com.jjkmod.client.ClientTraining;
import com.jjkmod.core.ability.Ability;
import com.jjkmod.core.ability.AbilityRoster;
import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.ability.Forms;
import com.jjkmod.core.innate.InnateRoster;
import com.jjkmod.core.spin.ProgressionData;
import com.jjkmod.network.Payloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.List;

/**
 * The ability wheel/menu (spec 2): the active innate's abilities with Cast, V-select, Copy-store; God's innate channel
 * (nested wheel); Heavenly Restriction; the new-innate tutorial; and the universal techniques.
 */
public final class AbilitiesScreen extends Screen {
    private final Screen parent;
    private final AbilityService svc = new AbilityService(AbilityRoster.defaults(), Forms.defaults(), InnateRoster.defaults());

    public AbilitiesScreen(Screen parent) {
        super(Component.translatable("jjkmod.abilities.title"));
        this.parent = parent;
    }

    static void request(String action, String arg) {
        ClientPacketDistributor.sendToServer(new Payloads.AbilityRequest(action, arg == null ? "" : arg));
    }

    @Override
    protected void init() {
        ProgressionData d = ClientProgression.data();
        boolean creative = ClientProgression.creative();
        String active = svc.activeInnate(d, creative);
        int x = width / 2 - 170;
        int y = 44;

        if (svc.godEquipped(d, creative)) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.abilities.channel"),
                    b -> minecraft.setScreen(new ChannelScreen(this))).bounds(x, y - 20, 160, 18).build());
        }
        boolean copyOwned = svc.ownsInnate(d, "jjkmod:copy", creative);
        List<Ability> list = active == null ? List.of() : svc.roster().forInnate(active);
        for (Ability a : list) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.techniques.cast"), b -> {
                request("cast", a.id());
                onClose();
            }).bounds(x + 200, y, 46, 18).build());
            Button sel = addRenderableWidget(Button.builder(Component.literal(a.id().equals(ClientController.get().selectedTechnique()) ? "[V]" : "V"), b -> {
                ClientController.get().selectTechnique(a.id());
                rebuildWidgets();
            }).bounds(x + 248, y, 30, 18).build());
            sel.setTooltip(Tooltip.create(Component.translatable("jjkmod.techniques.select_tip")));
            if (copyOwned && svc.canStoreInCopy(d, a.id(), creative)) {
                Button cp = addRenderableWidget(Button.builder(Component.literal(a.id().equals(d.copySlot) ? "[C]" : "C"),
                        b -> request("set_copy", a.id())).bounds(x + 280, y, 26, 18).build());
                cp.setTooltip(Tooltip.create(Component.translatable("jjkmod.abilities.copy_tip")));
            }
            y += 20;
        }
        y += 6;
        Button tut = addRenderableWidget(Button.builder(Component.translatable("jjkmod.abilities.tutorial"), b -> {
            request("innate_tutorial", active);
            onClose();
        }).bounds(x, y, 120, 18).build());
        tut.active = active != null && !ClientTraining.active();
        Button hr = addRenderableWidget(Button.builder(Component.translatable(d.restricted ? "jjkmod.abilities.restriction_off" : "jjkmod.abilities.restriction_on"),
                b -> {
                    request("restriction", "");
                    onClose();
                }).bounds(x + 124, y, 140, 18).build());
        hr.active = creative || d.restricted; // obtain method TBD by the creator (D-043): Creative only for now
        hr.setTooltip(Tooltip.create(Component.translatable("jjkmod.abilities.restriction_tip")));
        y += 22;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.techniques"),
                b -> minecraft.setScreen(new TechniquesScreen(this))).bounds(x, y, 120, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.menu.collection"),
                b -> minecraft.setScreen(new CollectionScreen(this))).bounds(x + 124, y, 100, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(x + 228, y, 80, 18).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ProgressionData d = ClientProgression.data();
        boolean creative = ClientProgression.creative();
        String active = svc.activeInnate(d, creative);
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        String innateName = active == null ? Component.translatable("jjkmod.abilities.none").getString()
                : InnateRoster.defaults().get(active).map(i -> i.name()).orElse(active);
        g.drawCenteredString(font, Component.translatable(svc.godEquipped(d, creative) ? "jjkmod.abilities.channelling" : "jjkmod.abilities.innate", innateName),
                width / 2, 20, 0xFFFFD27F);
        if (d.form != null) {
            g.drawCenteredString(font, Component.translatable("jjkmod.abilities.form",
                    Forms.defaults().get(d.form).map(Forms.Form::name).orElse(d.form)), width / 2, 30, 0xFFFF8888);
        }
        long now = minecraft.level == null ? 0 : minecraft.level.getGameTime();
        int x = width / 2 - 170;
        int y = 48;
        if (active != null) {
            for (Ability a : svc.roster().forInnate(active)) {
                var check = svc.check(d, a.id(), creative ? com.jjkmod.core.energy.CursedEnergy.Mode.CREATIVE
                        : com.jjkmod.core.energy.CursedEnergy.Mode.SURVIVAL, false, now, false);
                int color = check == AbilityService.Check.OK ? 0xFFFFFFFF : 0xFF999999;
                g.drawString(font, a.name(), x, y - 4, color);
                String status = check == AbilityService.Check.OK
                        ? Component.translatable("jjkmod.abilities.cost", (int) a.cost(), (int) a.cooldown()).getString()
                        : Component.translatable("jjkmod.abilities.status." + check.name().toLowerCase(), a.minFingers()).getString();
                g.drawString(font, status, x, y + 5, check == AbilityService.Check.OK ? 0xFF9FD3FF : 0xFFFF9966);
                y += 20;
            }
        }
        if (d.copySlot != null) {
            g.drawString(font, Component.translatable("jjkmod.abilities.copy_slot",
                    svc.roster().get(d.copySlot).map(Ability::name).orElse("?")), x, height - 14, 0xFFAAAAAA);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
