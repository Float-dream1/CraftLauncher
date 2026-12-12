package com.craftlauncher.loader;

import com.craftlauncher.download.ProgressListener;

import java.util.function.BooleanSupplier;

/// Installs one loader build into the game directory.
public interface LoaderInstaller {

    /// Installs the loader and returns the produced version id.
    ///
    /// @param target loader build to install
    /// @param listener progress receiver
    /// @param cancelled polled to support cancellation
    /// @return installed version id (usable by the launcher)
    /// @throws Exception when the installation fails
    String install(LoaderVersion target, ProgressListener listener, BooleanSupplier cancelled) throws Exception;
}
