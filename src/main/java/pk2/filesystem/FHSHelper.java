package pk2.filesystem;

import java.io.File;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class FHSHelper {

    private static File prefPath = null;
    private static File settingsFile = null;


    public static boolean isWindows(){
        String os = System.getProperty("os.name").toLowerCase();
        return os.contains("win");
    }


    public static void preparePaths(){

        String dotLocalPath = Paths.get("piste-gamez", "peka-eds-java").toString();
        //Windows
        if(isWindows()){
            String appdata = System.getenv("APPDATA");
            prefPath = Paths.get(appdata, dotLocalPath).toFile();
        }
        //Linux and MacOS
        else{
            String home = System.getProperty("user.home");
            prefPath = Paths.get(home, ".local/share/", dotLocalPath).toFile();
        }

        if(!prefPath.exists()){
            prefPath.mkdirs();
        }
        settingsFile = Paths.get(prefPath.getPath(), "settings.dat").toFile();
    }
    /**
     * @return
     * the directory for saving the settings, autosaves and so on
     */

    public static File getPrefPath(){
        return prefPath;
    }


    public static File getPrefPath(String filename){
        return Paths.get(prefPath.getAbsolutePath(), filename).toFile();
    }

    @Deprecated(forRemoval = true)
    public static File getPrefPathGame(){
        throw new RuntimeException("getPrefPathGame is not implemented");
    }

    public static File getSettingsFile(){
        return settingsFile;
    }

    /**
     * 
     * @return
     * username from the OS
     */
    public static String getSystemUserName(){

        String s = System.getProperty("user.name");
        if(s!=null)return s;

        s = System.getenv("USER");
        if(s!=null)return s;

        return System.getenv("USERNAME");
    }

    private static File findDataPath(){
        String s = Paths.get("piste-gamez", "pekka-kana-2").toString();

        //Windows
        if(isWindows()){
            String appdata = System.getenv("APPDATA");
            return Paths.get(appdata, s).toFile();
        }
        //Linux and MacOS
        else{
            String home = System.getProperty("user.home");
            return Paths.get(home, ".local/share/", s).toFile();
        }
    }


    public static PK2Installation findSteam(){
        File dataPath = findDataPath();
        File pk2_steam = SteamHelper.findPK2();
        if(pk2_steam!=null){
            pk2_steam = pk2_steam.getAbsoluteFile();
            String exe = Paths.get(pk2_steam.toString(), isWindows() ? "pk2.exe" : "pekka-kana-2.sh" ).toString();
            return new PK2Installation(pk2_steam, dataPath, List.of(exe), "Steam");
        }

        return null;
    }


    public static PK2Installation findFlatpak(){
        if(isWindows())return null;

        File pk2_flatpak = FlatpakHelper.findPK2();
        if(pk2_flatpak!=null){
            return new PK2Installation(pk2_flatpak.getAbsoluteFile(), FlatpakHelper.getDataPath(),
             List.of("flatpak", "run", "net.pistegamez.PekkaKana2"), "Flatpak");
        }
        return null;
    }

    public static PK2Installation findWindows(){
        if(!isWindows())return null;

        File programFiles = new File("C:\\Program Files\\Piste Gamez\\Pekka Kana 2");
        String exe = Paths.get(programFiles.toString(), "pk2.exe").toString();
        if(programFiles.exists()){
            return new PK2Installation(programFiles, findDataPath(), List.of(exe));
        }

        return null;
    }


    public static List<PK2Installation> findFHS(){
        List<PK2Installation> installations = new ArrayList<>();
        File dataPath = findDataPath();
        
        File usr_share = new File("/usr/share/games/pekka-kana-2");
        if(usr_share.exists()){
            installations.add(new PK2Installation(usr_share, dataPath, List.of("/usr/games/pekka-kana-2")));
        }

        File local_share = new File("/usr/local/share/games/pekka-kana-2");
        if(local_share.exists()){
            installations.add(new PK2Installation(local_share, dataPath, List.of("/usr/local/games/pekka-kana-2")));
        }

        File opt_pk2 = new File("/opt/piste-gamez/pekka-kana-2");
        if(opt_pk2.exists()){
            installations.add(new PK2Installation(opt_pk2, dataPath, List.of("/opt/piste-gamez/pekka-kana-2/bin/pekka-kana-2")));
        }

        return installations;
    }


    public static List<PK2Installation> findInstallations() {
        List<PK2Installation> installations = new ArrayList<>();

        PK2Installation steam = findSteam();
        if (steam != null) installations.add(steam);

        if(isWindows()){
            PK2Installation programFiles = findWindows();
            if(programFiles != null) installations.add(programFiles);

        } else {
            PK2Installation flatpak = findFlatpak();
            if (flatpak != null) installations.add(flatpak);

            installations.addAll(findFHS());
        }

        return installations;
    }

    public static void main(String args[]){
        List<PK2Installation> installations = findInstallations();
        int n = installations.size();
        System.out.println("Found "+Integer.toString(n)+" installations");

        for(int i=0;i<n;++i){
            System.out.println("# "+ Integer.toString(i));
            PK2Installation installation = installations.get(i);
            System.out.println(installation.getAssetsPath());
            System.out.println(installation.getDataPath());
        }
    }
    
}
