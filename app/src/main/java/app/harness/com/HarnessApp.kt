package app.harness.com

import android.app.Application

class HarnessApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // The emulator reads its colour table from a static, so it has to be in place before the
        // first session is created or the terminal renders in the library's own palette.
        app.harness.com.shell.ShellTheme.init(this)

        // Notifications for work that finishes while the user is elsewhere.
        app.harness.com.notify.AppPresence.register(this)
        app.harness.com.notify.SessionWatcher.start(this)
        app.harness.com.shell.TerminalHost.onBellRung = { key, title ->
            app.harness.com.notify.SessionWatcher.onBell(this, key, title)
        }
    }
}
