package com.mediasaver.app.core.packages

import com.mediasaver.app.BuildConfig

object Python : PackageBase() {
    override val executableName: String get() = "python"
    override val packageFolderName: String get() = "python"
    override val bundledZipName: String get() = "libpython.zip.so"
    override val bundledVersion: String get() = if (BuildConfig.FLAVOR == "izzy") "v3.12.11" else "v3.14.8"
    override val canUninstall: Boolean get() = false
    override val githubRepo: String  get() = "deniscerri/ytdlnis-packages"
    override val githubPackageName: String get() = "python"
    override val apkPackage: String get() = "com.mediasaver.app.python"
    override val commands: Map<String, String> get() = super.commands + ("python3" to "libpython.so")
}