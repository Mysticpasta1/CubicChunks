package io.github.opencubicchunks.cubicchunks.core;

import io.github.opencubicchunks.cubicchunks.api.world.storage.ICubicStorage;
import io.github.opencubicchunks.cubicchunks.api.world.storage.StorageFormatProviderBase;
import io.github.opencubicchunks.cubicchunks.api.worldgen.VanillaCompatibilityGeneratorProviderBase;
import io.github.opencubicchunks.cubicchunks.core.asm.mixin.ICubicWorldSettings;
import io.github.opencubicchunks.cubicchunks.core.client.ClientEventHandler;
import io.github.opencubicchunks.cubicchunks.core.network.PacketDispatcher;
import io.github.opencubicchunks.cubicchunks.core.server.chunkio.RegionCubeStorage;
import io.github.opencubicchunks.cubicchunks.core.util.CompatHandler;
import io.github.opencubicchunks.cubicchunks.core.util.SideUtils;
import io.github.opencubicchunks.cubicchunks.core.world.type.VanillaCubicWorldType;
import io.github.opencubicchunks.cubicchunks.core.worldgen.generator.vanilla.VanillaCompatibilityGenerator;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nonnull;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.nio.file.Path;

@ParametersAreNonnullByDefault
@Mod(CubicChunks.MODID)
public class CubicChunks {

    public static final String MODID = "cubicchunks";

    public static final int MIN_SUPPORTED_BLOCK_Y = Integer.MIN_VALUE + 4096;
    public static final int MAX_SUPPORTED_BLOCK_Y = Integer.MAX_VALUE - 4095;

    public static final boolean DEBUG_ENABLED = Boolean.getBoolean("cubicchunks.debug");

    @Nonnull
    public static Logger LOGGER = LogManager.getLogger("EarlyCubicChunks");

    private static final String MOD_VERSION;

    static {
        String implementationVersion = CubicChunks.class.getPackage().getImplementationVersion();
        if (implementationVersion == null) {
            LOGGER.error("No implementation version! If this is dev environment, this is normal");
            implementationVersion = "9999.9999.9999.9";
        }
        MOD_VERSION = implementationVersion;
    }

    public CubicChunks() {
        LOGGER = LogManager.getLogger(MODID);

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(this::commonSetup);

        MinecraftForge.EVENT_BUS.register(new CommonEventHandler());
        SideUtils.runForClient(() -> () -> MinecraftForge.EVENT_BUS.register(new ClientEventHandler()));
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            VanillaCubicWorldType.create();
            CompatHandler.init();
            PacketDispatcher.registerPackets();
        });
    }

    @Mod.EventBusSubscriber(modid = CubicChunks.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBusEvents {

        @SubscribeEvent
        public static void registerRegistries(RegistryEvent.NewRegistry evt) {
            VanillaCompatibilityGeneratorProviderBase.init();
            StorageFormatProviderBase.init();
        }

        @SubscribeEvent
        public static void registerVanillaCompatibilityGeneratorProvider(
                RegistryEvent.Register<VanillaCompatibilityGeneratorProviderBase> event
        ) {
            event.getRegistry().register(
                    new VanillaCompatibilityGeneratorProviderBase() {
                        @Override
                        public VanillaCompatibilityGenerator provideGenerator(ChunkGenerator vanillaChunkGenerator, Level level) {
                            return new VanillaCompatibilityGenerator(vanillaChunkGenerator, level);
                        }
                    }
                            .setRegistryName(VanillaCompatibilityGeneratorProviderBase.DEFAULT)
                            .setUnlocalizedName("cubicchunks.gui.worldmenu.cc_default")
            );
        }

        @SubscribeEvent
        public static void registerAnvil3dStorageFormatProvider(
                RegistryEvent.Register<StorageFormatProviderBase> event
        ) {
            event.getRegistry().register(
                    new StorageFormatProviderBase() {
                        @Override
                        public ICubicStorage provideStorage(Level level, Path path) throws IOException {
                            return new RegionCubeStorage(path);
                        }
                    }
                            .setRegistryName(StorageFormatProviderBase.DEFAULT)
                            .setUnlocalizedName("cubicchunks.gui.storagefmt.anvil3d")
            );
        }
    }

    @Mod.EventBusSubscriber(modid = CubicChunks.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBusEvents {

        @SubscribeEvent
        public static void onServerAboutToStart(ServerAboutToStartEvent event) {
            MinecraftServer server = event.getServer();

            SideUtils.runForSide(
                    () -> () -> {
                        if (server.getWorldData() instanceof ICubicWorldSettings settings && settings.isCubic()) {
                            server.setMaxBuildHeight(CubicChunks.MAX_SUPPORTED_BLOCK_Y);
                        }
                    },
                    () -> () -> {
                        // dedicated: handled by mixin or other server-side hooks
                    }
            );
        }

        @SubscribeEvent
        public static void onRegisterCommands(RegisterCommandsEvent event) {
            CubicChunksConfig.registerCommands(event);
        }
    }

    public static void bigWarning(String format, Object... data) {
        StackTraceElement[] trace = Thread.currentThread().getStackTrace();
        LOGGER.log(org.apache.logging.log4j.Level.WARN, "****************************************");
        LOGGER.log(org.apache.logging.log4j.Level.WARN, "* " + format, data);
        for (int i = 2; i < 10 && i < trace.length; i++) {
            LOGGER.log(org.apache.logging.log4j.Level.WARN, "*  at {}{}", trace[i].toString(), i == 9 ? "..." : "");
        }
        LOGGER.log(org.apache.logging.log4j.Level.WARN, "****************************************");
    }

    public static boolean hasOptifine() {
        return ModList.get().isLoaded("optifine");
    }
}
