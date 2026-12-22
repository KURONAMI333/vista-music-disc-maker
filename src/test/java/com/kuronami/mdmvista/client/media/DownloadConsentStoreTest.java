package com.kuronami.mdmvista.client.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DownloadConsentStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void missingFileIsUndecided() {
        DownloadConsentStore store = new DownloadConsentStore(tempDir);
        assertEquals(DownloadConsentStore.Decision.UNDECIDED, store.current());
        assertFalse(store.isApproved());
        assertFalse(DownloadConsentStore.isApproved(tempDir));
    }

    @Test
    void corruptAndUnknownFilesAreUndecided() throws Exception {
        DownloadConsentStore store = new DownloadConsentStore(tempDir);
        Path file = tempDir.resolve("download-consent.properties");
        List<String> invalid = List.of(
                "not a properties file",
                "",
                "decision=APPROVED\n",
                "version=2\ndecision=APPROVED\n",
                "version=1\ndecision=MAYBE\n",
                "version=1\ndecision=\n",
                "version=1\nversion=1\ndecision=APPROVED\n",
                "version=1\ndecision=APPROVED\ndecision=APPROVED\n",
                "version=1\ndecision=APPROVED\nunknown=1\n");
        for (String content : invalid) {
            Files.writeString(file, content, StandardCharsets.UTF_8);
            assertEquals(DownloadConsentStore.Decision.UNDECIDED, store.current(), "content: " + content);
            assertFalse(store.isApproved(), "content: " + content);
        }
    }

    @Test
    void savesAndReloadsDecisions() throws Exception {
        DownloadConsentStore store = new DownloadConsentStore(tempDir);
        store.save(DownloadConsentStore.Decision.APPROVED);
        assertEquals(DownloadConsentStore.Decision.APPROVED, new DownloadConsentStore(tempDir).current());
        assertTrue(store.isApproved());
        assertTrue(DownloadConsentStore.isApproved(tempDir));
        assertEquals("version=1\ndecision=APPROVED\n",
                Files.readString(tempDir.resolve("download-consent.properties"), StandardCharsets.UTF_8));

        store.save(DownloadConsentStore.Decision.DECLINED);
        assertEquals(DownloadConsentStore.Decision.DECLINED, new DownloadConsentStore(tempDir).current());
        assertFalse(store.isApproved());
        assertEquals("version=1\ndecision=DECLINED\n",
                Files.readString(tempDir.resolve("download-consent.properties"), StandardCharsets.UTF_8));

        store.save(DownloadConsentStore.Decision.UNDECIDED);
        assertEquals(DownloadConsentStore.Decision.UNDECIDED, store.current());
        assertFalse(Files.exists(tempDir.resolve("download-consent.properties")));
        try (var entries = Files.list(tempDir)) {
            assertTrue(entries.noneMatch(path -> path.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    void requireApprovedFollowsFailClosedStore() throws Exception {
        DownloadConsentStore store = new DownloadConsentStore(tempDir);
        assertThrows(DownloadConsentRequiredException.class, () -> DownloadConsentStore.requireApproved(tempDir));

        store.save(DownloadConsentStore.Decision.DECLINED);
        assertThrows(DownloadConsentRequiredException.class, () -> DownloadConsentStore.requireApproved(tempDir));

        store.save(DownloadConsentStore.Decision.APPROVED);
        DownloadConsentStore.requireApproved(tempDir);

        store.save(DownloadConsentStore.Decision.UNDECIDED);
        assertThrows(DownloadConsentRequiredException.class, () -> DownloadConsentStore.requireApproved(tempDir));
        assertThrows(DownloadConsentRequiredException.class, () -> DownloadConsentStore.requireApproved(null));
    }

    @Test
    void describeReturnsRealUrlsForAllSupportedPlatforms() {
        record Case(String os, String arch, String classifier, String ytdlp, String deno) {}
        List<Case> cases = List.of(
                new Case("Windows 11", "amd64", "windows-x86_64",
                        "https://github.com/yt-dlp/yt-dlp/releases/download/2026.08.19/yt-dlp_win.zip",
                        "https://github.com/denoland/deno/releases/download/v2.9.6/deno-x86_64-pc-windows-msvc.zip"),
                new Case("Linux", "amd64", "linux-x86_64",
                        "https://github.com/yt-dlp/yt-dlp/releases/download/2026.08.19/yt-dlp_linux.zip",
                        "https://github.com/denoland/deno/releases/download/v2.9.6/deno-x86_64-unknown-linux-gnu.zip"),
                new Case("Linux", "aarch64", "linux-arm64",
                        "https://github.com/yt-dlp/yt-dlp/releases/download/2026.08.19/yt-dlp_linux_aarch64.zip",
                        "https://github.com/denoland/deno/releases/download/v2.9.6/deno-aarch64-unknown-linux-gnu.zip"),
                new Case("Mac OS X", "aarch64", "macosx-arm64",
                        "https://github.com/yt-dlp/yt-dlp/releases/download/2026.08.19/yt-dlp_macos.zip",
                        "https://github.com/denoland/deno/releases/download/v2.9.6/deno-aarch64-apple-darwin.zip"),
                new Case("Mac OS X", "x86_64", "macosx-x86_64",
                        "https://github.com/yt-dlp/yt-dlp/releases/download/2026.08.19/yt-dlp_macos.zip",
                        "https://github.com/denoland/deno/releases/download/v2.9.6/deno-x86_64-apple-darwin.zip"));
        for (Case item : cases) {
            DownloadConsentStore.DownloadDisclosure disclosure =
                    DownloadConsentStore.describe(tempDir, item.os(), item.arch());
            assertEquals(tempDir.toAbsolutePath().normalize(), disclosure.saveDirectory());
            assertEquals(3, disclosure.items().size());
            assertEquals("FFmpeg & JavaCPP", disclosure.items().get(0).toolName());
            assertEquals(List.of(
                    "https://repo.maven.apache.org/maven2/org/bytedeco/javacpp/1.5.11/javacpp-1.5.11-" + item.classifier() + ".jar",
                    "https://repo.maven.apache.org/maven2/org/bytedeco/ffmpeg/7.1-1.5.11/ffmpeg-7.1-1.5.11-" + item.classifier() + ".jar"),
                    disclosure.items().get(0).urls(), item.os() + "/" + item.arch());
            assertEquals("yt-dlp", disclosure.items().get(1).toolName());
            assertEquals(List.of(item.ytdlp()), disclosure.items().get(1).urls());
            assertEquals("Deno", disclosure.items().get(2).toolName());
            assertEquals(List.of(item.deno()), disclosure.items().get(2).urls());
        }
    }

    @Test
    void describeFallsBackToReleaseBasesForUnsupportedPlatform() {
        DownloadConsentStore.DownloadDisclosure disclosure =
                DownloadConsentStore.describe(tempDir, "SunOS", "sparcv9");
        assertEquals(tempDir.toAbsolutePath().normalize(), disclosure.saveDirectory());
        assertEquals(List.of("https://repo.maven.apache.org/maven2/org/bytedeco/"),
                disclosure.items().get(0).urls());
        assertEquals(List.of("https://github.com/yt-dlp/yt-dlp/releases/tag/2026.08.19"),
                disclosure.items().get(1).urls());
        assertEquals(List.of("https://github.com/denoland/deno/releases/tag/v2.9.6"),
                disclosure.items().get(2).urls());
    }

    @Test
    void hardBlocksNativeRuntimeWithoutConsent() throws Exception {
        DownloadConsentStore store = new DownloadConsentStore(tempDir);
        Path cache = tempDir.resolve("native-cache");
        assertThrows(DownloadConsentRequiredException.class, () -> ManagedNativeRuntime.ensure(cache));
        assertFalse(Files.exists(cache.resolve("archives")));

        store.save(DownloadConsentStore.Decision.DECLINED);
        assertThrows(DownloadConsentRequiredException.class, () -> ManagedNativeRuntime.ensure(cache));
        assertFalse(Files.exists(cache.resolve("archives")));
    }

    @Test
    void hardBlocksYoutubeRuntimeWithoutConsent() throws Exception {
        Path cache = tempDir.resolve("muxed-cache");
        Files.createDirectories(cache);
        Path canonical = cache.toRealPath();
        ManagedYoutubeAcquirer acquirer = new ManagedYoutubeAcquirer(canonical, new ManagedMuxedFileIndex(canonical));
        String video = "https://www.youtube.com/watch?v=dQw4w9WgXcQ";
        java.util.UUID sourceId = java.util.UUID.randomUUID();
        assertThrows(DownloadConsentRequiredException.class, () -> acquirer.resolveStreams(video, () -> true));
        assertThrows(DownloadConsentRequiredException.class,
                () -> acquirer.acquire(sourceId, 1L, "track-1", video, () -> true));
        assertFalse(Files.exists(canonical.resolve("runtime")));

        new DownloadConsentStore(tempDir).save(DownloadConsentStore.Decision.DECLINED);
        assertThrows(DownloadConsentRequiredException.class, () -> acquirer.resolveStreams(video, () -> true));
        assertThrows(DownloadConsentRequiredException.class,
                () -> acquirer.acquire(sourceId, 1L, "track-1", video, () -> true));
        assertFalse(Files.exists(canonical.resolve("runtime")));
    }
}
