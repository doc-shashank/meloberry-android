package com.meloberry.android.ui.specs.tier1

import java.io.File

internal fun resolveLocalAssetFile(assetsRootPath: String, rawPath: String?): File? {
    if (rawPath.isNullOrBlank() || assetsRootPath.isBlank()) return null
    val normalized = rawPath.trim().replace('\\', '/').trimStart('/')
    if (normalized.contains("..") || normalized.contains('\u0000')) return null

    val root = File(assetsRootPath)
    val candidates = buildList {
        add(File(root, normalized))
        if (normalized.startsWith("assets/")) {
            val stripped = normalized.removePrefix("assets/")
            add(File(root, stripped))
            root.parentFile?.let { add(File(it, normalized)) }
        } else {
            add(File(root, "assets/$normalized"))
        }
    }

    val rootParentCanonical = root.parentFile?.canonicalPath ?: root.canonicalPath
    return candidates.firstOrNull { candidate ->
        runCatching {
            val c = candidate.canonicalFile
            c.exists() && c.isFile && c.path.startsWith(rootParentCanonical)
        }.getOrDefault(false)
    }
}
