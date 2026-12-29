package app.harness.com.shell

import java.io.File
import java.nio.file.Files

/** Standalone Codex CLI reads its own config, unlike ACP's session/new registration. */
internal object CodexBrowser {
    private val registration = """
        [mcp_servers.harness-browser]
        command = "/opt/node/bin/node"
        args = ["${ShellSetup.BROWSER_TOOL}", "mcp"]
    """.trimIndent()

    // An inline TOML table cannot be extended by a later table header.
    private val inlineServers = Regex("""(?m)^\s*["']?mcp_servers["']?\s*=""")

    @Synchronized
    fun install(rootfs: File) {
        val home = File(rootfs, "root")
        val codex = File(home, ".codex")
        val config = File(codex, "config.toml")
        val marker = File(home, ".harness/codex-browser-v1")
        if (marker.exists()) return
        if (listOf(home, codex, config, marker.parentFile!!).any { Files.isSymbolicLink(it.toPath()) }) return
        if (config.exists() && !config.isFile) return
        val existing = if (config.isFile) config.readText() else ""
        // Preserve custom and disabled entries. A subsequent 'codex mcp remove'
        // must survive normal app startup and environment refreshes.
        if ("harness-browser" !in existing && !inlineServers.containsMatchIn(existing)) {
            codex.mkdirs()
            val gap = if (existing.isEmpty()) "" else if (existing.endsWith('\n')) "\n" else "\n\n"
            config.appendText(gap + registration + "\n")
        }
        marker.parentFile!!.mkdirs()
        marker.createNewFile()
    }
}
