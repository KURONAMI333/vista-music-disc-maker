package com.kuronami.mdmvista.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import com.kuronami.mdmvista.client.media.DownloadConsentStore;
import com.kuronami.mdmvista.client.media.ManagedMuxedFileIndex;
import com.kuronami.mdmvista.client.media.MuxedFilePlaybackProvider;
import com.kuronami.musicdiscmaker.client.audio.PlaybackSessionRegistry;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client-only addon bootstrap. Registers the exact-source provider and addon-owned managed acquisition path. */
public final class MdmVistaClient {
    private static final System.Logger LOGGER = System.getLogger(MdmVistaClient.class.getName());
    private static final AtomicBoolean promptedThisSession = new AtomicBoolean();
    private static AutoCloseable providerRegistration;
    private static volatile Path addonRoot;
    private static volatile DownloadConsentStore consentStore;
    private MdmVistaClient() {}

    public static void register() {
        if (providerRegistration != null || !MdmPlaybackCapabilities.available()) return;
        try {
            ClientFeedSessions.setFeedRemovalHandler(MdmVistaFeedVideoSource.INSTANCE::release);
            Path cache = addonRoot().resolve("muxed-cache");
            Files.createDirectories(cache);
            cache = cache.toRealPath();
            providerRegistration = PlaybackSessionRegistry.register(
                    new MuxedFilePlaybackProvider(cache, new ManagedMuxedFileIndex(cache),
                            consentStore(), MdmVistaClient::promptExternalDownloadConsent));
            LOGGER.log(System.Logger.Level.INFO, "MDM × Vista managed YouTube provider enabled at {0}", cache);
        } catch (Exception failure) {
            LOGGER.log(System.Logger.Level.WARNING, "MDM × Vista local muxed cache unavailable", failure);
        }
    }

    public static void registerConfigScreen(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (modContainer, parent) -> new ExternalDownloadConsentScreen(parent, consentStore(), addonRoot()));
    }

    public static void promptExternalDownloadConsent() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.level == null) return;
            if (minecraft.screen instanceof ExternalDownloadConsentScreen) return;
            if (consentStore().current() != DownloadConsentStore.Decision.UNDECIDED) return;
            if (!promptedThisSession.compareAndSet(false, true)) return;
            minecraft.setScreen(new ExternalDownloadConsentScreen(minecraft.screen, consentStore(), addonRoot()));
        });
    }

    public static void resetPromptState() {
        promptedThisSession.set(false);
    }

    public static Path addonRoot() {
        Path root = addonRoot;
        if (root != null) return root;
        synchronized (MdmVistaClient.class) {
            if (addonRoot != null) return addonRoot;
            try {
                Path dir = FMLPaths.GAMEDIR.get().resolve("mdm-vista");
                Files.createDirectories(dir);
                addonRoot = dir.toRealPath();
            } catch (IOException failure) {
                throw new UncheckedIOException("MDM × Vista addon directory unavailable", failure);
            }
            return addonRoot;
        }
    }

    public static DownloadConsentStore consentStore() {
        DownloadConsentStore store = consentStore;
        if (store != null) return store;
        synchronized (MdmVistaClient.class) {
            if (consentStore == null) consentStore = new DownloadConsentStore(addonRoot());
            return consentStore;
        }
    }
}
