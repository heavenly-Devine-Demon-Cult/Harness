package app.harness.com.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.harness.com.R
import app.harness.com.shell.ShellPaths
import app.harness.com.ui.theme.Palette
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Measured disk usage breakdown for Harness's private Linux environment and caches. */
data class StorageBreakdown(
    val linuxBytes: Long,
    val projectsBytes: Long,
    val aptCacheBytes: Long,
    val updatesCacheBytes: Long,
) {
    val cacheBytes: Long get() = aptCacheBytes + updatesCacheBytes
    val totalBytes: Long get() = linuxBytes + projectsBytes + cacheBytes
}

/**
 * Settings card showing disk usage for the Linux rootfs, projects, and reclaimable caches,
 * with safe one-tap cleanup for downloaded `apt` packages and cached update APKs.
 */
@Composable
fun StorageCard(refreshKey: Any? = Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var breakdown by remember { mutableStateOf<StorageBreakdown?>(null) }
    var busy by remember { mutableStateOf(false) }
    var clearedBytes by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(refreshKey, reload) {
        breakdown = withContext(Dispatchers.IO) { measureStorage(context) }
    }

    val calculating = stringResource(R.string.shell_size_calculating)
    val current = breakdown

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Palette.Card)
            .padding(18.dp),
    ) {
        InfoLine(
            label = stringResource(R.string.storage_linux),
            value = current?.let { formatStorageBytes(it.linuxBytes) } ?: calculating,
            mono = true,
        )
        HairlineDivider()
        InfoLine(
            label = stringResource(R.string.storage_projects),
            value = current?.let { formatStorageBytes(it.projectsBytes) } ?: calculating,
            mono = true,
        )
        HairlineDivider()
        InfoLine(
            label = stringResource(R.string.storage_caches),
            value = current?.let { formatStorageBytes(it.cacheBytes) } ?: calculating,
            mono = true,
        )
        HairlineDivider()
        InfoLine(
            label = stringResource(R.string.storage_total),
            value = current?.let { formatStorageBytes(it.totalBytes) } ?: calculating,
            mono = true,
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = clearedBytes?.let {
                stringResource(R.string.storage_cleared, formatStorageBytes(it))
            } ?: stringResource(R.string.storage_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = if (clearedBytes != null) Palette.Text else Palette.TextDim,
        )

        val actions = buildList<Pair<String, () -> Unit>> {
            add(stringResource(R.string.storage_refresh) to {
                if (!busy) {
                    clearedBytes = null
                    breakdown = null
                    reload++
                }
            })
            if (current != null && current.cacheBytes > 0L && !busy) {
                add(stringResource(R.string.storage_clear_caches) to {
                    busy = true
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { clearCaches(context) }
                        clearedBytes = freed
                        breakdown = withContext(Dispatchers.IO) { measureStorage(context) }
                        busy = false
                    }
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        ActionRow(items = actions)
    }
}

internal fun measureStorage(context: Context): StorageBreakdown {
    val rootfs = ShellPaths.rootfsDir(context)
    val projects = File(rootfs, "root/projects")
    val aptArchives = File(rootfs, "var/cache/apt/archives")
    val updatesCache = File(context.cacheDir, "updates")

    val projectsBytes = dirSizeBytes(projects)
    val aptCacheBytes = aptCacheSizeBytes(aptArchives)
    val updatesCacheBytes = dirSizeBytes(updatesCache)
    val totalRootfs = dirSizeBytes(rootfs, skipDirs = setOf(projects, aptArchives))

    return StorageBreakdown(
        linuxBytes = totalRootfs,
        projectsBytes = projectsBytes,
        aptCacheBytes = aptCacheBytes,
        updatesCacheBytes = updatesCacheBytes,
    )
}

internal fun clearCaches(context: Context): Long {
    val aptArchives = File(ShellPaths.rootfsDir(context), "var/cache/apt/archives")
    val updatesCache = File(context.cacheDir, "updates")
    return clearAptCache(aptArchives) + clearDirectoryContents(updatesCache)
}

/** Sums regular file sizes under [root] without following symlinks. */
internal fun dirSizeBytes(root: File, skipDirs: Set<File> = emptySet()): Long {
    if (!root.exists()) return 0L
    val skippedPaths = skipDirs.mapNotNull { runCatching { it.canonicalFile }.getOrNull() }.toSet()
    var total = 0L
    val stack = ArrayDeque<File>()
    stack.add(root)
    while (stack.isNotEmpty()) {
        val current = stack.removeLast()
        if (isSymlink(current)) continue
        if (skippedPaths.isNotEmpty()) {
            val canonical = runCatching { current.canonicalFile }.getOrNull()
            if (canonical != null && canonical in skippedPaths) continue
        }
        if (current.isFile) {
            total += current.length().coerceAtLeast(0L)
        } else if (current.isDirectory) {
            current.listFiles()?.forEach { stack.add(it) }
        }
    }
    return total
}

/** Sums removable `.deb` files inside `apt/archives` and `apt/archives/partial`. */
internal fun aptCacheSizeBytes(archivesDir: File): Long {
    if (!archivesDir.isDirectory) return 0L
    var total = 0L
    archivesDir.listFiles()?.forEach { entry ->
        if (entry.isFile && !isSymlink(entry) && entry.name.endsWith(".deb")) {
            total += entry.length().coerceAtLeast(0L)
        }
    }
    val partial = File(archivesDir, "partial")
    if (partial.isDirectory && !isSymlink(partial)) {
        total += dirSizeBytes(partial)
    }
    return total
}

/** Removes downloaded `.deb` packages while keeping the `lock` file and `partial` folder intact. */
internal fun clearAptCache(archivesDir: File): Long {
    if (!archivesDir.isDirectory) return 0L
    var freed = 0L
    archivesDir.listFiles()?.forEach { entry ->
        if (entry.isFile && !isSymlink(entry) && entry.name.endsWith(".deb")) {
            val size = entry.length().coerceAtLeast(0L)
            if (entry.delete()) freed += size
        }
    }
    val partial = File(archivesDir, "partial")
    if (partial.isDirectory && !isSymlink(partial)) {
        freed += clearDirectoryContents(partial)
    }
    return freed
}

/** Deletes files and subdirectories inside [dir] without removing [dir] itself. */
internal fun clearDirectoryContents(dir: File): Long {
    if (!dir.isDirectory || isSymlink(dir)) return 0L
    var freed = 0L
    dir.listFiles()?.forEach { entry ->
        if (isSymlink(entry)) {
            entry.delete()
        } else if (entry.isFile) {
            val size = entry.length().coerceAtLeast(0L)
            if (entry.delete()) freed += size
        } else if (entry.isDirectory) {
            freed += clearDirectoryContents(entry)
            entry.delete()
        }
    }
    return freed
}

internal fun formatStorageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe >= 1L shl 30 -> String.format(Locale.US, "%.2f GB", safe / (1L shl 30).toDouble())
        safe >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", safe / (1L shl 20).toDouble())
        safe >= 1L shl 10 -> String.format(Locale.US, "%.0f KB", safe / (1L shl 10).toDouble())
        else -> "$safe B"
    }
}

private fun isSymlink(file: File): Boolean =
    runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)
