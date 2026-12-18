package com.kuronami.mdmvista.client.media;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManagedNativeRuntimeTest {
    @Test
    void resolvesWindowsX86_64() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Windows 11", "amd64");
        assertEquals("windows-x86_64", platform.classifier());
        assertEquals("windows", platform.os());
        assertEquals("x86_64", platform.arch());
    }

    @Test
    void resolvesMacOsArm64() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Mac OS X", "aarch64");
        assertEquals("macosx-arm64", platform.classifier());
        assertEquals("macosx", platform.os());
        assertEquals("arm64", platform.arch());
    }

    @Test
    void resolvesDarwinArm64() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Darwin", "aarch64");
        assertEquals("macosx-arm64", platform.classifier());
        assertEquals("macosx", platform.os());
        assertEquals("arm64", platform.arch());
    }

    @Test
    void resolvesMacOsX86_64() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Mac OS X", "x86_64");
        assertEquals("macosx-x86_64", platform.classifier());
        assertEquals("macosx", platform.os());
        assertEquals("x86_64", platform.arch());
    }

    @Test
    void resolvesLinuxX86_64() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Linux", "amd64");
        assertEquals("linux-x86_64", platform.classifier());
        assertEquals("linux", platform.os());
        assertEquals("x86_64", platform.arch());
    }

    @Test
    void resolvesLinuxArm64() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Linux", "aarch64");
        assertEquals("linux-arm64", platform.classifier());
        assertEquals("linux", platform.os());
        assertEquals("arm64", platform.arch());
    }

    @Test
    void rejectsUnsupportedPlatform() {
        assertThrows(UnsupportedOperationException.class,
                () -> ManagedNativeRuntime.platform("SunOS", "sparcv9"));
        assertThrows(UnsupportedOperationException.class,
                () -> ManagedNativeRuntime.platform("Linux", "ppc64le"));
    }

    @Test
    void artifactsUsePlatformClassifierAndPinnedHashes() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Linux", "amd64");
        List<ManagedNativeRuntime.Artifact> artifacts = ManagedNativeRuntime.artifacts(platform);
        assertEquals(2, artifacts.size());
        assertEquals("javacpp-1.5.11-linux-x86_64.jar", artifacts.get(0).name());
        assertEquals("c0c12bc792a02034176122d822237cce8f36d55d1c6a402533464caa4180fcb2", artifacts.get(0).sha256());
        assertEquals("org/bytedeco/javacpp/linux-x86_64/", artifacts.get(0).prefix());
        assertEquals("ffmpeg-7.1-1.5.11-linux-x86_64.jar", artifacts.get(1).name());
        assertEquals("69a5079b881336676115d1250cdc239e89652d6c58a6bd35e84cb880e735cbbf", artifacts.get(1).sha256());
        assertEquals("org/bytedeco/ffmpeg/linux-x86_64/", artifacts.get(1).prefix());
    }

    @Test
    void linuxX86_64LoadsDrmBeforeAvutil() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Linux", "amd64");
        List<ManagedNativeRuntime.NativeLibrary> libraries = ManagedNativeRuntime.nativeLibraries(platform);
        int drm = indexOfFile(libraries, "libdrm.so.2");
        int avutil = indexOfFile(libraries, "libavutil.so.59");
        assertTrue(drm >= 0, "libdrm.so.2 must be present");
        assertTrue(avutil >= 0, "libavutil.so.59 must be present");
        assertTrue(drm < avutil, "libdrm.so.2 must load before libavutil.so.59");
        assertEquals("drm@.2", libraries.get(drm).key());
        assertEquals("avutil@.59", libraries.get(avutil).key());
        assertEquals("libjnijavacpp.so", libraries.stream()
                .filter(library -> library.key().equals("jnijavacpp")).findFirst().orElseThrow().file());
        assertFalse(libraries.stream().anyMatch(library -> library.file().endsWith(".dylib")));
        assertFalse(libraries.stream().anyMatch(library -> library.file().endsWith(".dll")));
    }

    @Test
    void linuxArm64LoadsAlsaBeforeAvdevice() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Linux", "aarch64");
        List<ManagedNativeRuntime.NativeLibrary> libraries = ManagedNativeRuntime.nativeLibraries(platform);
        int asound = indexOfFile(libraries, "libasound.so.2");
        int avdevice = indexOfFile(libraries, "libavdevice.so.61");
        assertTrue(asound >= 0, "libasound.so.2 must be present");
        assertTrue(avdevice >= 0, "libavdevice.so.61 must be present");
        assertTrue(asound < avdevice, "libasound.so.2 must load before libavdevice.so.61");
        assertEquals("asound@.2", libraries.get(asound).key());
        assertEquals("libavutil.so.59", libraries.get(indexOfFile(libraries, "libavutil.so.59")).file());
    }

    @Test
    void macOsArm64UsesDylibsWithoutDrm() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Darwin", "aarch64");
        List<ManagedNativeRuntime.NativeLibrary> libraries = ManagedNativeRuntime.nativeLibraries(platform);
        assertEquals("libjnijavacpp.dylib", libraries.get(0).file());
        assertFalse(libraries.stream().anyMatch(library -> library.file().endsWith(".so") || library.file().endsWith(".dll")));
        assertFalse(libraries.stream().anyMatch(library -> library.file().equals("libdrm.so.2")));
        assertFalse(libraries.stream().anyMatch(library -> library.file().equals("libatomic.1.dylib")));
        int avutil = indexOfFile(libraries, "libavutil.59.dylib");
        assertTrue(avutil > 0);
        assertEquals("avutil@.59", libraries.get(avutil).key());
        assertEquals("jniavcodec", libraries.get(indexOfFile(libraries, "libjniavcodec.dylib")).key());
    }

    @Test
    void macOsX86_64LoadsAtomicBeforeAvutil() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Mac OS X", "x86_64");
        List<ManagedNativeRuntime.NativeLibrary> libraries = ManagedNativeRuntime.nativeLibraries(platform);
        int atomic = indexOfFile(libraries, "libatomic.1.dylib");
        int avutil = indexOfFile(libraries, "libavutil.59.dylib");
        assertTrue(atomic >= 0, "libatomic.1.dylib must be present");
        assertTrue(atomic < avutil, "libatomic.1.dylib must load before libavutil");
        assertEquals("atomic@.1", libraries.get(atomic).key());
    }

    @Test
    void windowsUsesDllsWithoutPrefix() {
        ManagedNativeRuntime.Platform platform = ManagedNativeRuntime.platform("Windows 11", "amd64");
        List<ManagedNativeRuntime.NativeLibrary> libraries = ManagedNativeRuntime.nativeLibraries(platform);
        assertEquals("jnijavacpp.dll", libraries.get(0).file());
        assertEquals("jnijavacpp", libraries.get(0).key());
        assertEquals("avutil-59.dll", libraries.get(indexOfFile(libraries, "avutil-59.dll")).file());
        assertEquals("avutil-59", libraries.get(indexOfFile(libraries, "avutil-59.dll")).key());
        assertFalse(libraries.stream().anyMatch(library -> library.file().startsWith("lib")));
    }

    @Test
    void recognizesNativeFileNames() {
        assertTrue(ManagedNativeRuntime.isNative("avcodec-61.dll"));
        assertTrue(ManagedNativeRuntime.isNative("libavcodec.dylib"));
        assertTrue(ManagedNativeRuntime.isNative("libavutil.so"));
        assertTrue(ManagedNativeRuntime.isNative("libavutil.so.59"));
        assertTrue(ManagedNativeRuntime.isNative("libdrm.so.2"));
        assertFalse(ManagedNativeRuntime.isNative("ffmpeg"));
        assertFalse(ManagedNativeRuntime.isNative("ffprobe"));
        assertFalse(ManagedNativeRuntime.isNative("libavutil.so."));
        assertFalse(ManagedNativeRuntime.isNative("libavutil.so.59a"));
        assertFalse(ManagedNativeRuntime.isNative("native-files.sha256"));
    }

    @Test
    void checksRequiredNativesPerPlatform() {
        ManagedNativeRuntime.Platform windows = ManagedNativeRuntime.platform("Windows 10", "amd64");
        Map<String, String> windowsIndex = new LinkedHashMap<>();
        windowsIndex.put("jnijavacpp.dll", "0");
        windowsIndex.put("jniavcodec.dll", "0");
        assertTrue(ManagedNativeRuntime.hasRequiredNatives(windows, windowsIndex));
        assertFalse(ManagedNativeRuntime.hasRequiredNatives(windows, Map.of("libjnijavacpp.so", "0", "libjniavcodec.so", "0")));

        ManagedNativeRuntime.Platform linux = ManagedNativeRuntime.platform("Linux", "amd64");
        Map<String, String> linuxIndex = new LinkedHashMap<>();
        linuxIndex.put("libjnijavacpp.so", "0");
        linuxIndex.put("libjniavcodec.so", "0");
        assertTrue(ManagedNativeRuntime.hasRequiredNatives(linux, linuxIndex));
        assertFalse(ManagedNativeRuntime.hasRequiredNatives(linux, Map.of("libjnijavacpp.so", "0")));

        ManagedNativeRuntime.Platform mac = ManagedNativeRuntime.platform("Darwin", "aarch64");
        Map<String, String> macIndex = new LinkedHashMap<>();
        macIndex.put("libjnijavacpp.dylib", "0");
        macIndex.put("libjniavcodec.dylib", "0");
        assertTrue(ManagedNativeRuntime.hasRequiredNatives(mac, macIndex));
        assertFalse(ManagedNativeRuntime.hasRequiredNatives(mac, Map.of("jnijavacpp.dll", "0", "jniavcodec.dll", "0")));
        macIndex.put("libatomic.1.dylib", "0");
        assertFalse(ManagedNativeRuntime.hasRequiredNatives(mac, macIndex));
    }

    private static int indexOfFile(List<ManagedNativeRuntime.NativeLibrary> libraries, String file) {
        for (int i = 0; i < libraries.size(); i++) {
            if (libraries.get(i).file().equals(file)) return i;
        }
        return -1;
    }
}
