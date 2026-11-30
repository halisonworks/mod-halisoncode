package halisoncode.relay;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the editor installed as an app (issue #450) and says how to start it the way its own icon does (issue #485):
 * Chrome and Edge do not hand a URL that another program opens to an installed app, so H would always open a tab.
 * The command has no URL and no token: the app opens its start page, and editor.js takes the token from the relay's
 * handoff ({@link RelayServer#openHandoff}).
 * <p>
 * The app is found by the name in the editor's web app manifest, where the browser puts its launcher:
 * <ul>
 *   <li>Windows: the Start menu shortcut {@code Chrome Apps\Halison Code.lnk} (Chrome) or {@code Halison Code.lnk}
 *   (Edge), started with explorer.exe.</li>
 *   <li>Linux: a {@code .desktop} file in {@code ~/.local/share/applications} named Halison Code whose Exec starts a
 *   browser with {@code --app-id}; its Exec line is run.</li>
 *   <li>macOS: {@code ~/Applications/Chrome Apps.localized/Halison Code.app} (or Edge's), started with open.</li>
 * </ul>
 * A renamed or removed app is not found, and H opens a tab as before.
 */
public final class AppLauncher {
    /** The app's name: {@code name} in target/webmanifest.json. */
    public static final String NAME = "Halison Code";

    private AppLauncher() {
    }

    /** The command that starts the installed app on this computer, if there is one. */
    public static Optional<List<String>> find() {
        return find(System.getProperty("os.name", ""), Path.of(System.getProperty("user.home", ".")), System.getenv());
    }

    static Optional<List<String>> find(String os, Path home, Map<String, String> env) {
        String name = os.toLowerCase(Locale.ROOT);
        try {
            if (name.startsWith("windows")) return windows(home, env);
            if (name.startsWith("mac")) return mac(home);
            return linux(home, env);
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static Optional<List<String>> windows(Path home, Map<String, String> env) {
        String appData = env.get("APPDATA");
        Path programs = (appData != null ? Path.of(appData) : home.resolve("AppData").resolve("Roaming"))
                .resolve("Microsoft").resolve("Windows").resolve("Start Menu").resolve("Programs");
        for (Path shortcut : List.of(programs.resolve("Chrome Apps").resolve(NAME + ".lnk"), programs.resolve(NAME + ".lnk"))) {
            if (Files.isRegularFile(shortcut)) return Optional.of(List.of("explorer.exe", shortcut.toString()));
        }
        return Optional.empty();
    }

    private static Optional<List<String>> mac(Path home) {
        for (String folder : List.of("Chrome Apps.localized", "Edge Apps.localized")) {
            Path app = home.resolve("Applications").resolve(folder).resolve(NAME + ".app");
            if (Files.isDirectory(app)) return Optional.of(List.of("open", app.toString()));
        }
        return Optional.empty();
    }

    private static Optional<List<String>> linux(Path home, Map<String, String> env) throws IOException {
        String data = env.get("XDG_DATA_HOME");
        Path dir = (data != null && !data.isBlank() ? Path.of(data) : home.resolve(".local").resolve("share")).resolve("applications");
        if (!Files.isDirectory(dir)) return Optional.empty();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.desktop")) {
            for (Path file : files) {
                Optional<List<String>> command = desktopEntry(Files.readString(file, StandardCharsets.UTF_8));
                if (command.isPresent()) return command;
            }
        }
        return Optional.empty();
    }

    /** The Exec command of a .desktop file for this app (Name=Halison Code, a browser with --app-id), field codes left out. */
    static Optional<List<String>> desktopEntry(String text) {
        boolean entry = false;
        String name = null;
        String exec = null;
        for (String line : text.split("\\R")) {
            String l = line.strip();
            if (l.startsWith("[")) entry = l.equals("[Desktop Entry]");
            else if (entry && l.startsWith("Name=")) name = l.substring(5).strip();
            else if (entry && l.startsWith("Exec=")) exec = l.substring(5).strip();
        }
        if (!NAME.equals(name) || exec == null || !exec.contains("--app-id=")) return Optional.empty();
        List<String> command = new ArrayList<>();
        for (String arg : split(exec)) {
            if (!arg.matches("%[a-zA-Z]")) command.add(arg.replace("%%", "%"));
        }
        return command.isEmpty() ? Optional.empty() : Optional.of(command);
    }

    // The Exec value split into arguments: spaces separate, double quotes group, a backslash escapes the next character.
    private static List<String> split(String exec) {
        List<String> args = new ArrayList<>();
        StringBuilder arg = new StringBuilder();
        boolean quoted = false;
        boolean any = false;
        for (int i = 0; i < exec.length(); i++) {
            char c = exec.charAt(i);
            if (c == '\\' && i + 1 < exec.length()) {
                arg.append(exec.charAt(++i));
                any = true;
            } else if (c == '"') {
                quoted = !quoted;
                any = true;
            } else if (c == ' ' && !quoted) {
                if (any) args.add(arg.toString());
                arg.setLength(0);
                any = false;
            } else {
                arg.append(c);
                any = true;
            }
        }
        if (any) args.add(arg.toString());
        return args;
    }
}
