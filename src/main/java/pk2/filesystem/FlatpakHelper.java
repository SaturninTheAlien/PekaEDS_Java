package pk2.filesystem;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

public class FlatpakHelper {

    private static final String APP_ID = "net.pistegamez.PekkaKana2";
    private static final String[] PREFERRED_BRANCHES = {"stable", "master", "test"};

    public static File findPK2() {
        for (String branch : PREFERRED_BRANCHES) {
            if (Thread.currentThread().isInterrupted()) {
                return null;
            }

            File assetsPath = findPK2(branch);
            if (assetsPath != null) {
                return assetsPath;
            }
        }

        return null;
    }

    public static File findPK2(String branch) {
        Process process = null;

        try {
            process = new ProcessBuilder(
                "flatpak", "info", "--show-location",
                APP_ID + "//" + branch
            )
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();

            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                return null;
            }

            if (process.exitValue() != 0) {
                return null;
            }

            String location = new String(
                process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
            ).trim();

            if (location.isEmpty()) {
                return null;
            }

            File assetsPath = new File(
                location, "files/share/games/pekka-kana-2/res"
            );

            return assetsPath.isDirectory() ? assetsPath : null;

        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    public static File getDataPath(){
        String home = System.getProperty("user.home");
        return Paths.get(home, ".var/app/net.pistegamez.PekkaKana2/").toFile();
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
