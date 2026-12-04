package com.jjkmod;

import com.jjkmod.gametest.JjkGameTests;
import com.jjkmod.registry.ModAttachments;
import com.jjkmod.registry.ModContent;
import com.jjkmod.server.ServerTechniques;
import com.jjkmod.server.TrainingManager;
import com.jjkmod.server.JujutsuCommands;
import com.jjkmod.server.ServerProgression;
import net.neoforged.neoforge.common.NeoForge;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Common entry point (both physical sides). Must never reference client-only classes: everything client/VR lives
 * under {@code com.jjkmod.client} and is bootstrapped from {@link JjkModClient}, which only loads on Dist.CLIENT.
 */
@Mod(JjkMod.MODID)
public class JjkMod {
    public static final String MODID = "jjkmod";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Set by {@link JjkModClient}'s constructor. The dedicated-server GameTest asserts it stays false, proving the
     * server never loads client/VR code.
     */
    public static volatile boolean clientEntrypointLoaded = false;
    /** Set by the static initializers of client VR input classes (same purpose as above). */
    public static volatile boolean clientVrClassesLoaded = false;

    public JjkMod(IEventBus modEventBus, ModContainer modContainer) {
        ModAttachments.register(modEventBus);
        ModContent.register(modEventBus);
        com.jjkmod.registry.ModSounds.register(modEventBus);
        ServerProgression.register(modEventBus, NeoForge.EVENT_BUS);
        ServerTechniques.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerAbilities.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerVessel.register(NeoForge.EVENT_BUS);
        com.jjkmod.registry.ModWorldgen.register(modEventBus);
        com.jjkmod.server.ServerSettings.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerToji.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerPurple.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerMahoraga.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerMissions.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerDomains.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerGod.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerHardcore.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.Fx.register(NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerAdvancements.register(modEventBus, NeoForge.EVENT_BUS);
        com.jjkmod.server.ServerVows.register(NeoForge.EVENT_BUS);
        TrainingManager.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(JujutsuCommands::onRegister);
        JjkGameTests.register(modEventBus);
        LOGGER.info("Jujutsu VR common setup");
    }
}
