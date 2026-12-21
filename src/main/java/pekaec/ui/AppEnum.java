package pekaec.ui;

public enum AppEnum {
    NOT_SELECTED("App not selected", false),
    EPISODE_MODE("Episode Mode", true),
    LEVEL_EDITOR("Level Editor", true),
    SPRITE_EDITOR("Sprite Editor", true),
    EPISODE_PACKER("Episode packing tool", true);

    private final String label;
    private final boolean visible;

    AppEnum(String label, boolean visible){
        this.label = label;
        this.visible = visible;
    }

    @Override
    public String toString() {
        return label;
    }

    public boolean isVisible(){
        return this.visible;
    }
}
