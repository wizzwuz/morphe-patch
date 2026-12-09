package app.morphe.extension.manager;

import android.content.Context;

@SuppressWarnings("unused")
public interface ManagerBridge {
    String getPatchName(Object pair);
    boolean isPatchEnabled(Object pair);
    int getBundleUid(Object bundle);
    boolean holdsUniversal(Object holdsFn2, int uid, Object patches);
    boolean hasUniversalToEnable(Object patches, Object lockStateOf);
    void expandUniversal(Object patchSections, int bundleUid);
    void selectAll(Object patchActions, int bundleUid, Object patches);
    void deselectAll(Object patchActions, int bundleUid, Object patches);
    void showMessage(Object userMessages, String text);

    Object startRestartGroup(Object composer, int key);
    boolean shouldExecute(Object composer, boolean paramsChanged, int flags);
    void skipToGroupEnd(Object composer);
    void endRestartGroup(Object composer, int callbackKind);
    void startReplaceGroup(Object composer, int key);
    void endReplaceGroup(Object composer);
    Object rememberedValue(Object composer);
    void updateRememberedValue(Object composer, Object value);
    Object composerEmpty();
    boolean composerChangedInt(Object composer, int value);

    Object createMutableState(Object initialValue);
    Object getStateValue(Object state);
    void setStateValue(Object state, Object value);

    Context getContext(Object composer);

    void startBox(Object composer);
    void endBox(Object composer);

    void renderTitleAction(Object composer, String contentDesc, int actionId, boolean active, boolean marked);
    void renderDropdownMenu(Object composer, boolean expanded, int dismissActionId, int contentCallbackKind);
    void renderMenuItem(Object composer, String text, int actionId, boolean selected, int iconKind);
    void renderDialogHost(Object composer, boolean visible, int contentCallbackKind);
    void renderConfirmDialog(
        Object dialogHostScope,
        Object composer,
        String title,
        String message,
        String enableText,
        int confirmActionId,
        int dismissActionId
    );
}
