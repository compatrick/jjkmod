package com.jjkmod.client.screen;

import com.jjkmod.client.ClientProgression;
import com.jjkmod.client.JjkClientConfig;
import com.jjkmod.core.ability.AbilityService;
import com.jjkmod.core.innate.Innate;
import com.jjkmod.core.innate.InnateRoster;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * God of Jujutsu's nested wheel (spec 2): choose which innate to channel. Favourites (toggled with the star button
 * beside each innate) are listed first and remembered in the client config.
 */
public final class ChannelScreen extends Screen {
    private final Screen parent;
    /** Which hand the next pick is for: false = dominant hand (godChannel), true = off hand (godChannelOff). */
    private static boolean offHand;

    public ChannelScreen(Screen parent) {
        super(Component.translatable("jjkmod.channel.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        List<String> favs = new ArrayList<>(JjkClientConfig.GOD_FAVOURITES.get());
        List<Innate> list = new ArrayList<>(InnateRoster.defaults().all().stream().filter(i -> !i.id().equals(AbilityService.GOD)).toList());
        list.sort((a, b) -> Boolean.compare(favs.contains(b.id()), favs.contains(a.id())));
        int cols = 3, w = 120;
        int x0 = width / 2 - (cols * (w + 22)) / 2;
        int y0 = 54;
        // An innate in each hand (user request): pick which hand this list sets.
        var dom = com.jjkmod.client.ClientController.get().profile().dominantHand;
        String domName = dom == com.jjkmod.core.input.HandSide.RIGHT ? "Right" : "Left";
        String offName = dom == com.jjkmod.core.input.HandSide.RIGHT ? "Left" : "Right";
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.channel.hand_main", domName), b -> {
            offHand = false;
            rebuildWidgets();
        }).bounds(width / 2 - 154, 26, 150, 20).build()).active = offHand;
        addRenderableWidget(Button.builder(Component.translatable("jjkmod.channel.hand_off", offName), b -> {
            offHand = true;
            rebuildWidgets();
        }).bounds(width / 2 + 4, 26, 150, 20).build()).active = !offHand;
        String current = offHand ? ClientProgression.data().godChannelOff : ClientProgression.data().godChannel;
        for (int i = 0; i < list.size(); i++) {
            Innate in = list.get(i);
            int x = x0 + (i % cols) * (w + 22), y = y0 + (i / cols) * 20;
            if (y > height - 40) break;
            Component label = Component.literal((in.id().equals(current) ? "▶ " : "") + in.name()).withColor(in.grade().color());
            addRenderableWidget(Button.builder(label, b -> {
                AbilitiesScreen.request(offHand ? "channel_off" : "channel", in.id());
                minecraft.setScreen(parent);
            }).bounds(x, y, w, 18).build());
            boolean fav = favs.contains(in.id());
            addRenderableWidget(Button.builder(Component.literal(fav ? "★" : "☆"), b -> {
                List<String> f = new ArrayList<>(JjkClientConfig.GOD_FAVOURITES.get());
                if (!f.remove(in.id())) f.add(in.id());
                JjkClientConfig.GOD_FAVOURITES.set(f);
                rebuildWidgets();
            }).bounds(x + w + 2, y, 18, 18).build());
        }
        if (offHand) {
            addRenderableWidget(Button.builder(Component.translatable("jjkmod.channel.off_none"), b -> {
                AbilitiesScreen.request("channel_off", "none");
                minecraft.setScreen(parent);
            }).bounds(width / 2 - 154, height - 26, 100, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose()).bounds(width / 2 - 50, height - 26, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFD86B);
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
