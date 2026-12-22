package pk2.filesystem;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the installed PK2 assets via Steam's local library metadata. */
public final class SteamHelper {

    public static final int PK2_APP_ID = 4268170;

    // Steam's quoted KeyValues fields, including escaped quotes/backslashes.
    private static final String VDF_VALUE = "\"((?:\\\\.|[^\"\\\\])*)\"";
    private static final Pattern LIBRARY_PATH = Pattern.compile(
            "\"(?:path|[0-9]+)\"\\s*" + VDF_VALUE, Pattern.CASE_INSENSITIVE);
    private static final Pattern INSTALL_DIR = Pattern.compile(
            "\"installdir\"\\s*" + VDF_VALUE, Pattern.CASE_INSENSITIVE);
    private static final Pattern REGISTRY_VALUE = Pattern.compile(
            "\\s+REG_(?:SZ|EXPAND_SZ)\\s+(.+)$", Pattern.CASE_INSENSITIVE);

    private SteamHelper() {}

    /**
     * @return the PK2 resource root containing gfx/pk2stuff.bmp, or null
     */
    public static File findPK2() {
        return findPK2(steamRoots());
    }

    /** Package-private overload for tests with synthetic Steam libraries. */
    static File findPK2(Iterable<File> roots) {
        Set<File> libraries = new LinkedHashSet<>();

        for (File root : roots) {
            addLibrary(libraries, root);

            // Current and older locations of Steam's library metadata.
            readLibraryFolders(new File(root, "steamapps/libraryfolders.vdf"), libraries);
            readLibraryFolders(new File(root, "config/libraryfolders.vdf"), libraries);
        }

        for (File library : libraries) {
            File steamapps = new File(library, "steamapps");
            File manifest = new File(steamapps, "appmanifest_" + PK2_APP_ID + ".acf");
            String dir = readInstallDir(manifest);
            if (dir == null || dir.isEmpty() || dir.equals(".") || dir.equals("..")
                    || dir.contains("/") || dir.contains("\\") || dir.contains(":")) {
                continue;
            }

            File install = new File(new File(steamapps, "common"), dir);
            File assets = findAssets(install);
            if (assets != null) {
                return assets;
            }
        }

        return null;
    }

    private static Set<File> steamRoots() {
        Set<File> roots = new LinkedHashSet<>();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        File home = new File(System.getProperty("user.home", "."));

        if (os.startsWith("windows")) {
            addRegistryRoot(roots, "HKCU\\Software\\Valve\\Steam", "SteamPath");
            addRegistryRoot(roots, "HKLM\\SOFTWARE\\WOW6432Node\\Valve\\Steam", "InstallPath");
            addRegistryRoot(roots, "HKLM\\SOFTWARE\\Valve\\Steam", "InstallPath");

            addChildFromEnv(roots, "ProgramFiles(x86)", "Steam");
            addChildFromEnv(roots, "ProgramFiles", "Steam");
            addChildFromEnv(roots, "ProgramW6432", "Steam");
        } else {
            addLibrary(roots, new File(home, ".steam/steam"));
            addLibrary(roots, new File(home, ".steam/root"));
            addLibrary(roots, new File(home, ".local/share/Steam"));

            addChildFromEnv(roots, "XDG_DATA_HOME", "Steam");

            // Steam itself installed as a Flatpak.
            addLibrary(roots, new File(home, ".var/app/com.valvesoftware.Steam/data/Steam"));
            addLibrary(roots, new File(home, ".var/app/com.valvesoftware.Steam/.local/share/Steam"));

            if (os.contains("mac")) {
                addLibrary(roots, new File(home, "Library/Application Support/Steam"));
            }
        }

        return roots;
    }

    private static void addChildFromEnv(Set<File> dirs, String env, String child) {
        String value = System.getenv(env);
        if (value != null && !value.isEmpty() && new File(value).isAbsolute()) {
            addLibrary(dirs, new File(value, child));
        }
    }

    private static void addLibrary(Set<File> dirs, File path) {
        if (path == null || !path.isDirectory()) {
            return;
        }

        try {
            dirs.add(path.getCanonicalFile());
        } catch (IOException e) {
            dirs.add(path.getAbsoluteFile());
        }
    }

    private static void addRegistryRoot(Set<File> roots, String key, String value) {
        Process process = null;
        try {
            process = new ProcessBuilder("reg.exe", "query", key, "/v", value)
                    .redirectErrorStream(true)
                    .start();

            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                return;
            }

            if (process.exitValue() != 0) {
                return;
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    Matcher matcher = REGISTRY_VALUE.matcher(line);
                    if (matcher.find()) {
                        addLibrary(roots, new File(matcher.group(1).trim()));
                    }
                }
            }
        } catch (IOException e) {
            // Steam may not be installed; continue with standard paths.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private static void readLibraryFolders(File vdf, Set<File> libraries) {
        String text = readText(vdf);
        if (text == null) {
            return;
        }

        Matcher matcher = LIBRARY_PATH.matcher(text);
        while (matcher.find()) {
            File library = new File(unescape(matcher.group(1)));

            // Legacy VDF uses numeric keys for library paths. Modern VDF
            // also has numeric app entries, which are not absolute paths.
            if (library.isAbsolute()) {
                addLibrary(libraries, library);
            }
        }
    }

    private static String readInstallDir(File acf) {
        String text = readText(acf);
        if (text == null) {
            return null;
        }

        Matcher matcher = INSTALL_DIR.matcher(text);
        return matcher.find() ? unescape(matcher.group(1)) : null;
    }

    private static String readText(File file) {
        if (!file.isFile()) {
            return null;
        }
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private static String unescape(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(i + 1);
                if (next == '\\' || next == '"') {
                    result.append(next);
                    i++;
                    continue;
                }
            }
            result.append(c);
        }
        return result.toString();
    }

    private static File findAssets(File installation) {
        for (File root : new File[] {
                installation,
                new File(installation, "assets"),
                new File(installation, "res")
        }) {
            if (new File(root, "gfx/pk2stuff.bmp").isFile()) {
                return root;
            }
        }
        return null;
    }

    public static void main(String ars[]){

        File path = findPK2();
        if (path == null) {
            System.err.println("Pekka Kana 2 not found.");
            System.exit(1);
        }
        System.out.println(findPK2());
    }
}
