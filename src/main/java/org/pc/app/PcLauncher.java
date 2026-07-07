package org.pc.app;

import javafx.application.Application;

public class PcLauncher {
    public static void main(String[] args) {
        NativeLibraryBootstrap.ensureNativeLibraryPath(args);
        Application.launch(PcApplication.class, args);
    }
}
