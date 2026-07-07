package org.pc.app;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

final class NativeLibraryBootstrap {
    private static final String REEXEC_PROPERTY = "sipvoip.native.bootstrap.reexec";
    private static final String PATH_SEPARATOR = System.getProperty("path.separator");

    private NativeLibraryBootstrap() {
    }

    static void ensureNativeLibraryPath(String[] args) {
        Path projectRoot = findProjectRoot();
        List<Path> libraryPaths = nativeLibraryPaths(projectRoot);
        if (libraryPaths.stream().allMatch(NativeLibraryBootstrap::isOnJavaLibraryPath)) {
            return;
        }
        if (Boolean.getBoolean(REEXEC_PROPERTY)) {
            printNativePathHelp(libraryPaths);
            return;
        }
        reexecWithNativeLibraryPath(args, libraryPaths);
    }

    private static void reexecWithNativeLibraryPath(String[] args, List<Path> libraryPaths) {
        List<String> command = new ArrayList<>();
        command.add(javaExecutable());
        command.add("-Djava.library.path=" + joinPaths(libraryPaths));
        command.add("-D" + REEXEC_PROPERTY + "=true");
        copySystemProperty(command, "file.encoding");
        copySystemProperty(command, "sipvoip.realtime.ws.uri");
        copySystemProperty(command, "sipvoip.sip.localPort");

        String modulePath = System.getProperty("jdk.module.path");
        if (modulePath != null && !modulePath.isBlank()) {
            command.add("--module-path");
            command.add(modulePath);
            command.add("--add-modules");
            command.add("javafx.controls");
        }

        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(PcLauncher.class.getName());
        command.addAll(Arrays.asList(args == null ? new String[0] : args));

        ProcessBuilder processBuilder = new ProcessBuilder(command).inheritIO();
        processBuilder.environment().merge("LD_LIBRARY_PATH", joinPaths(libraryPaths), NativeLibraryBootstrap::mergePathValue);
        try {
            Process process = processBuilder.start();
            int exitCode = process.waitFor();
            System.exit(exitCode);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to restart with native library path", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while restarting with native library path", exception);
        }
    }

    private static List<Path> nativeLibraryPaths(Path projectRoot) {
        return List.of(
                projectRoot.resolve("lib/pjproject/pjsip-apps/src/swig/java/output").normalize().toAbsolutePath(),
                projectRoot.resolve("lib/native/linux-x86_64/lib").normalize().toAbsolutePath(),
                projectRoot.resolve("lib/openh264").normalize().toAbsolutePath()
        );
    }

    private static Path findProjectRoot() {
        return findFrom(Path.of(System.getProperty("user.dir")))
                .or(() -> findFrom(classLocation()))
                .orElse(Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize());
    }

    private static Optional<Path> findFrom(Path start) {
        Path current = start == null ? null : start.toAbsolutePath().normalize();
        if (current != null && Files.isRegularFile(current)) {
            current = current.getParent();
        }
        while (current != null) {
            if (Files.exists(current.resolve("pom.xml"))
                    && Files.exists(current.resolve("lib/pjproject/pjsip-apps/src/swig/java/output/libpjsua2.so"))) {
                return Optional.of(current);
            }
            current = current.getParent();
        }
        return Optional.empty();
    }

    private static Path classLocation() {
        try {
            return Path.of(NativeLibraryBootstrap.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (Exception exception) {
            return null;
        }
    }

    private static boolean isOnJavaLibraryPath(Path path) {
        String javaLibraryPath = System.getProperty("java.library.path", "");
        return Arrays.stream(javaLibraryPath.split(PATH_SEPARATOR))
                .filter(value -> !value.isBlank())
                .map(value -> Path.of(value).toAbsolutePath().normalize())
                .anyMatch(existingPath -> Objects.equals(existingPath, path));
    }

    private static String javaExecutable() {
        String executable = isWindows() ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", executable).toString();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private static void copySystemProperty(List<String> command, String propertyName) {
        String value = System.getProperty(propertyName);
        if (value != null && !value.isBlank()) {
            command.add("-D" + propertyName + "=" + value);
        }
    }

    private static String joinPaths(List<Path> paths) {
        return String.join(PATH_SEPARATOR, paths.stream().map(Path::toString).toList());
    }

    private static String mergePathValue(String existingValue, String extraValue) {
        if (existingValue == null || existingValue.isBlank()) {
            return extraValue;
        }
        return extraValue + PATH_SEPARATOR + existingValue;
    }

    private static void printNativePathHelp(List<Path> libraryPaths) {
        System.err.println("Native libraries are not on java.library.path. Add this VM option:");
        System.err.println("-Djava.library.path=" + joinPaths(libraryPaths));
    }
}
