package pekaeds.ui.listeners;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import pekaec.ui.UnsavedChangesDialog;
import pekaeds.ui.main.PekaEDSGUI;

public class MainUIWindowListener extends WindowAdapter {
    private PekaEDSGUI gui;
    
    public MainUIWindowListener(PekaEDSGUI ui) {
        this.gui = ui;
    }
    
    @Override
    public void windowClosing(WindowEvent e) {
        super.windowClosing(e);
    
        if (gui.unsavedChangesPresent()) {
            UnsavedChangesDialog.show(gui, true);
        } else {
            gui.close();
        }
    }
}
