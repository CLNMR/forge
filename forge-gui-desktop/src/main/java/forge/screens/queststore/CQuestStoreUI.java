package forge.screens.queststore;

import forge.gui.framework.ICDoc;

/** Controller for the modern quest store screen. */
public enum CQuestStoreUI implements ICDoc {
    SINGLETON_INSTANCE;

    @Override
    public void register() {
    }

    @Override
    public void initialize() {
    }

    @Override
    public void update() {
        VQuestStoreUI.SINGLETON_INSTANCE.open();
    }
}
