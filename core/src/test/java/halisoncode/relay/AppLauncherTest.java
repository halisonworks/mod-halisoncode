package halisoncode.relay;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Issue #485: finding the installed editor app where Chrome and Edge put its launcher. */
class AppLauncherTest {
    @TempDir
    Path home;

    @Test
    void windowsFindsChromesStartMenuShortcut() throws IOException {
        Path appData = home.resolve("AppData").resolve("Roaming");
        Path programs = appData.resolve("Microsoft").resolve("Windows").resolve("Start Menu").resolve("Programs");
        assertEquals(Optional.empty(), AppLauncher.find("Windows 11", home, Map.of("APPDATA", appData.toString())), "nothing installed");
        Path shortcut = programs.resolve("Chrome Apps").resolve("Halison Code.lnk");
        Files.createDirectories(shortcut.getParent());
        Files.writeString(shortcut, "");
        assertEquals(Optional.of(List.of("explorer.exe", shortcut.toString())), AppLauncher.find("Windows 11", home, Map.of("APPDATA", appData.toString())));
        // Without APPDATA the default under the home directory.
        assertEquals(Optional.of(List.of("explorer.exe", shortcut.toString())), AppLauncher.find("Windows 10", home, Map.of()));
    }

    @Test
    void windowsFindsEdgesShortcut() throws IOException {
        Path programs = home.resolve("AppData").resolve("Roaming").resolve("Microsoft").resolve("Windows").resolve("Start Menu").resolve("Programs");
        Path shortcut = programs.resolve("Halison Code.lnk");
        Files.createDirectories(programs);
        Files.writeString(shortcut, "");
        assertEquals(Optional.of(List.of("explorer.exe", shortcut.toString())), AppLauncher.find("Windows 11", home, Map.of()));
    }

    @Test
    void macFindsTheAppBundle() throws IOException {
        assertEquals(Optional.empty(), AppLauncher.find("Mac OS X", home, Map.of()), "nothing installed");
        Path app = home.resolve("Applications").resolve("Edge Apps.localized").resolve("Halison Code.app");
        Files.createDirectories(app);
        assertEquals(Optional.of(List.of("open", app.toString())), AppLauncher.find("Mac OS X", home, Map.of()));
    }

    @Test
    void linuxRunsTheDesktopEntrysExec() throws IOException {
        Path dir = home.resolve(".local").resolve("share").resolve("applications");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("chrome-abc-Default.desktop"), """
                #!/usr/bin/env xdg-open
                [Desktop Entry]
                Version=1.0
                Terminal=false
                Type=Application
                Name=Something else
                Exec=/opt/google/chrome/google-chrome --profile-directory=Default --app-id=abc
                """);
        assertEquals(Optional.empty(), AppLauncher.find("Linux", home, Map.of()), "another app");
        Files.writeString(dir.resolve("chrome-def-Default.desktop"), """
                [Desktop Entry]
                Type=Application
                Name=Halison Code
                Exec=/opt/google/chrome/google-chrome "--profile-directory=Profile 1" --app-id=def %U
                Icon=chrome-def-Default

                [Desktop Action Other]
                Name=Not this one
                Exec=other
                """);
        assertEquals(Optional.of(List.of("/opt/google/chrome/google-chrome", "--profile-directory=Profile 1", "--app-id=def")),
                AppLauncher.find("Linux", home, Map.of()));
        // XDG_DATA_HOME moves the directory.
        assertEquals(Optional.empty(), AppLauncher.find("Linux", home, Map.of("XDG_DATA_HOME", home.resolve("elsewhere").toString())));
    }

    @Test
    void aDesktopEntryWithoutAppIdIsNotTheApp() {
        assertEquals(Optional.empty(), AppLauncher.desktopEntry("[Desktop Entry]\nName=Halison Code\nExec=firefox http://127.0.0.1:25580/\n"));
    }
}
