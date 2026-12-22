package com.kuronami.mdmvista.client.media;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;

/** Persists the player's explicit decision about downloading external video tools. Missing or malformed state is undecided. */
public final class DownloadConsentStore {
    public enum Decision { UNDECIDED, APPROVED, DECLINED }

    public record DownloadItem(String toolName, List<String> urls) {
        public DownloadItem {
            Objects.requireNonNull(toolName, "toolName");
            urls = List.copyOf(urls);
        }
    }

    public record DownloadDisclosure(List<DownloadItem> items, Path saveDirectory) {
        public DownloadDisclosure {
            items = List.copyOf(items);
            Objects.requireNonNull(saveDirectory, "saveDirectory");
        }
    }

    private static final String FILE_NAME = "download-consent.properties";
    private static final String VERSION = "1";
    private final Path addonRoot;
    private final Path file;

    public DownloadConsentStore(Path addonRoot) {
        this.addonRoot = Objects.requireNonNull(addonRoot, "addonRoot").toAbsolutePath().normalize();
        this.file = this.addonRoot.resolve(FILE_NAME);
    }

    public Path addonRoot() {
        return addonRoot;
    }

    public Decision current() {
        try {
            if (!Files.isRegularFile(file)) return Decision.UNDECIDED;
            String version = null;
            String decision = null;
            for (String raw : Files.readString(file, StandardCharsets.UTF_8).split("\\R")) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int equals = line.indexOf('=');
                if (equals <= 0) return Decision.UNDECIDED;
                String key = line.substring(0, equals).trim();
                String value = line.substring(equals + 1).trim();
                if ("version".equals(key)) {
                    if (version != null) return Decision.UNDECIDED;
                    version = value;
                } else if ("decision".equals(key)) {
                    if (decision != null) return Decision.UNDECIDED;
                    decision = value;
                } else {
                    return Decision.UNDECIDED;
                }
            }
            if (!VERSION.equals(version) || decision == null) return Decision.UNDECIDED;
            return switch (decision) {
                case "APPROVED" -> Decision.APPROVED;
                case "DECLINED" -> Decision.DECLINED;
                default -> Decision.UNDECIDED;
            };
        } catch (IOException | RuntimeException unreadable) {
            return Decision.UNDECIDED;
        }
    }

    public void save(Decision decision) throws IOException {
        Objects.requireNonNull(decision, "decision");
        if (decision == Decision.UNDECIDED) {
            Files.deleteIfExists(file);
            return;
        }
        Files.createDirectories(addonRoot);
        String payload = "version=" + VERSION + "\ndecision=" + decision.name() + "\n";
        Path temporary = Files.createTempFile(addonRoot, ".download-consent-", ".tmp");
        try {
            Files.writeString(temporary, payload, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public boolean isApproved() {
        return current() == Decision.APPROVED;
    }

    public static boolean isApproved(Path addonRoot) {
        return addonRoot != null && new DownloadConsentStore(addonRoot).isApproved();
    }

    public static void requireApproved(Path addonRoot) throws DownloadConsentRequiredException {
        if (!isApproved(addonRoot))
            throw new DownloadConsentRequiredException("external tool download requires user consent");
    }

    public static DownloadDisclosure describe(Path addonRoot) {
        return describe(addonRoot, System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
    }

    public static DownloadDisclosure describe(Path addonRoot, String osName, String osArch) {
        Objects.requireNonNull(addonRoot, "addonRoot");
        String os = osName == null ? "" : osName;
        String arch = osArch == null ? "" : osArch;
        List<String> nativeUrls;
        try {
            nativeUrls = ManagedNativeRuntime.downloadUrls(os, arch);
        } catch (RuntimeException unsupported) {
            nativeUrls = List.of(ManagedNativeRuntime.MAVEN_BASE);
        }
        List<DownloadItem> items = List.of(
                new DownloadItem("FFmpeg & JavaCPP", nativeUrls),
                new DownloadItem("yt-dlp", ManagedYoutubeAcquirer.ytdlpUrls(os, arch)),
                new DownloadItem("Deno", ManagedYoutubeAcquirer.denoUrls(os, arch)));
        return new DownloadDisclosure(items, addonRoot.toAbsolutePath().normalize());
    }
}
