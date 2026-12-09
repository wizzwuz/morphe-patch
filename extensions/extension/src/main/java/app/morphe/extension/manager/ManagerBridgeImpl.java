package app.morphe.extension.manager;

import android.content.Context;

@SuppressWarnings("unused")
public final class ManagerBridgeImpl implements ManagerBridge {
    @Override
    public String getPatchName(Object pair) {
        return "";
    }

    @Override
    public boolean isPatchEnabled(Object pair) {
        return false;
    }

    @Override
    public int getBundleUid(Object bundle) {
        return 0;
    }

    @Override
    public boolean holdsUniversal(Object holdsFn2, int uid, Object patches) {
        return false;
    }

    @Override
    public boolean hasUniversalToEnable(Object patches, Object lockStateOf) {
        return false;
    }

    @Override
    public void expandUniversal(Object patchSections, int bundleUid) {
    }

    @Override
    public void selectAll(Object patchActions, int bundleUid, Object patches) {
    }

    @Override
    public void deselectAll(Object patchActions, int bundleUid, Object patches) {
    }

    @Override
    public void showMessage(Object userMessages, String text) {
    }

    @Override
    public Object startRestartGroup(Object composer, int key) {
        return composer;
    }

    @Override
    public boolean shouldExecute(Object composer, boolean paramsChanged, int flags) {
        return false;
    }

    @Override
    public void skipToGroupEnd(Object composer) {
    }

    @Override
    public void endRestartGroup(Object composer, int callbackKind) {
    }

    @Override
    public void startReplaceGroup(Object composer, int key) {
    }

    @Override
    public void endReplaceGroup(Object composer) {
    }

    @Override
    public Object rememberedValue(Object composer) {
        return null;
    }

    @Override
    public void updateRememberedValue(Object composer, Object value) {
    }

    @Override
    public Object composerEmpty() {
        return null;
    }

    @Override
    public boolean composerChangedInt(Object composer, int value) {
        return false;
    }

    @Override
    public Object createMutableState(Object initialValue) {
        return null;
    }

    @Override
    public Object getStateValue(Object state) {
        return null;
    }

    @Override
    public void setStateValue(Object state, Object value) {
    }

    @Override
    public Context getContext(Object composer) {
        return null;
    }

    @Override
    public void startBox(Object composer) {
    }

    @Override
    public void endBox(Object composer) {
    }

    @Override
    public void renderTitleAction(Object composer, String contentDesc, int actionId, boolean active, boolean marked) {
    }

    @Override
    public void renderDropdownMenu(Object composer, boolean expanded, int dismissActionId, int contentCallbackKind) {
    }

    @Override
    public void renderMenuItem(Object composer, String text, int actionId, boolean selected, int iconKind) {
    }

    @Override
    public void renderDialogHost(Object composer, boolean visible, int contentCallbackKind) {
    }

    @Override
    public void renderConfirmDialog(
        Object dialogHostScope,
        Object composer,
        String title,
        String message,
        String enableText,
        int confirmActionId,
        int dismissActionId
    ) {
    }
}
