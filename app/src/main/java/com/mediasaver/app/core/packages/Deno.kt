package com.mediasaver.app.core.packages

object Deno : PackageBase() {
    override val executableName: String get() = "deno"
    override val packageFolderName: String get() = "deno"
    override val bundledZipName: String get() = "libdeno.zip.so"
    override val canUninstall: Boolean get() = true
    override val bundledVersion: String get() = ""
    override val githubRepo: String  get() = "deniscerri/MediaSaver-packages"
    override val githubPackageName: String  get() = "deno"
    override val apkPackage: String get() = "com.mediasaver.app.deno"
}