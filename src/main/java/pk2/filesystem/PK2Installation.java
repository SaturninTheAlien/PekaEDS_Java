package pk2.filesystem;

import java.io.File;
import java.util.List;

public final class PK2Installation {

    private final File assetsPath;
    private final File dataPath;
    
    private final List<String> launchCommand;
    private final String name;


    public PK2Installation(File assetsPath, File dataPath,
                       List<String> launchCommand) {
        this(assetsPath, dataPath, launchCommand, null);
    }

    public PK2Installation(File assetsPath, File dataPath,
                       List<String> launchCommand, String name) {
        this.assetsPath = assetsPath;
        this.dataPath = dataPath;
        this.launchCommand = List.copyOf(launchCommand);
        this.name = name;
    }

    public File getAssetsPath() {
        return assetsPath;
    }

    public File getDataPath() {
        return dataPath;
    }

    public List<String> getLaunchCommand() {
        return launchCommand;
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return name != null ? name : "PK2 in: " + assetsPath;
    }
}