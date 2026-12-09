package app.morphe.extension.manager;

import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

@SuppressWarnings("unused")
public final class SortExtension {
    public static final int MODE_DEFAULT = 0;
    public static final int MODE_SHOW_NON_SELECTED = 1;
    public static final int MODE_NEW_PATCHES = 2;

    public static final int ACTION_OPEN_MENU = 1;
    public static final int ACTION_DISMISS_MENU = 2;
    public static final int ACTION_SELECT_ALL = 3;
    public static final int ACTION_SELECT_NONE = 4;
    public static final int ACTION_TOGGLE_NON_SELECTED = 5;
    public static final int ACTION_TOGGLE_NEW_PATCHES = 6;
    public static final int ACTION_CONFIRM_UNIVERSAL_ALL = 7;
    public static final int ACTION_DISMISS_UNIVERSAL_ALL = 8;

    public static final int CALLBACK_RECOMPOSE_DROPDOWN = 10;
    public static final int CALLBACK_MENU_CONTENT = 11;
    public static final int CALLBACK_WARNING_CONTENT = 12;

    public static final int ICON_DONE_ALL = 1;
    public static final int ICON_REMOVE_DONE = 2;
    public static final int ICON_FILTER_LIST = 3;
    public static final int ICON_AUTO_FIX_HIGH = 4;

    private static final int GROUP_INIT_SESSION = 0x534F5255;
    private static final int GROUP_RENDER_DROPDOWN = 0x534F5254;
    private static final int GROUP_HEAD_BUNDLE = 0x534F5258;

    private static volatile ManagerBridge bridge;
    private static volatile Object sortModeState;
    private static volatile Object menuExpandedState;
    private static volatile Object warningVisibleState;

    private static volatile Object headBundle;
    private static volatile Map<?, ?> filteredPatchesByUid;
    private static volatile Object patchSections;
    private static volatile Object lockStateOfFn;
    private static volatile Object patchActions;
    private static volatile Object holdsUniversalFn;
    private static volatile Object userMessages;

    private static volatile String strSelectOptions = "Select options";
    private static volatile String strSelectAll = "Select all";
    private static volatile String strSelectNone = "Select none";
    private static volatile String strShowNonSelected = "Show non-selected";
    private static volatile String strNewPatches = "New patches";
    private static volatile String strPendingUniversal = "Tap again for universal patches";
    private static volatile String strWarningTitle = "Enable all universal patches?";
    private static volatile String strWarningMessage =
        "Universal patches are not tested together. Enabling all of them at once can cause conflicts, failed patching, or crashes";
    private static volatile String strEnable = "Enable";
    private static volatile boolean stringsCached = false;

    private SortExtension() {
    }

    public static boolean hasBridge() {
        return bridge != null;
    }

    public static void setBridge(ManagerBridge impl) {
        if (bridge == null) {
            bridge = impl;
        }
    }

    private static ManagerBridge getOrCreateBridge() {
        ManagerBridge b = bridge;
        if (b == null) {
            b = new ManagerBridgeImpl();
            bridge = b;
        }
        return b;
    }

    private static void ensureStates() {
        ManagerBridge b = getOrCreateBridge();
        if (sortModeState == null) {
            sortModeState = b.createMutableState(Integer.valueOf(MODE_DEFAULT));
        }
        if (menuExpandedState == null) {
            menuExpandedState = b.createMutableState(Boolean.FALSE);
        }
        if (warningVisibleState == null) {
            warningVisibleState = b.createMutableState(Boolean.FALSE);
        }
    }

    public static void initDialogSession(Object composer) {
        ManagerBridge b = getOrCreateBridge();
        if (composer == null) {
            return;
        }
        ensureStates();
        b.startReplaceGroup(composer, GROUP_INIT_SESSION);
        Object remembered = b.rememberedValue(composer);
        if (remembered == b.composerEmpty()) {
            b.updateRememberedValue(composer, Boolean.TRUE);
            if (getSortModeRaw() != MODE_DEFAULT) {
                b.setStateValue(sortModeState, Integer.valueOf(MODE_DEFAULT));
            }
            if (isMenuExpandedRaw()) {
                b.setStateValue(menuExpandedState, Boolean.FALSE);
            }
            if (isWarningVisibleRaw()) {
                b.setStateValue(warningVisibleState, Boolean.FALSE);
            }
        }
        b.endReplaceGroup(composer);
    }

    public static void setListContext(
        Object bundle,
        Object filteredMap,
        Object sections,
        Object lockFn,
        Object actions
    ) {
        headBundle = bundle;
        filteredPatchesByUid = (filteredMap instanceof Map) ? (Map<?, ?>) filteredMap : null;
        patchSections = sections;
        lockStateOfFn = lockFn;
        patchActions = actions;
    }

    public static void setHoldsUniversalPatches(Object fn2) {
        holdsUniversalFn = fn2;
    }

    public static void setUserMessages(Object messages) {
        userMessages = messages;
    }

    public static int getSortMode() {
        ManagerBridge b = getOrCreateBridge();
        ensureStates();
        Object val = b.getStateValue(sortModeState);
        return (val instanceof Integer) ? ((Integer) val).intValue() : MODE_DEFAULT;
    }

    private static int getSortModeRaw() {
        ManagerBridge b = bridge;
        if (b == null || sortModeState == null) {
            return MODE_DEFAULT;
        }
        Object val = b.getStateValue(sortModeState);
        return (val instanceof Integer) ? ((Integer) val).intValue() : MODE_DEFAULT;
    }

    private static void setSortMode(int mode) {
        ManagerBridge b = bridge;
        if (b == null) {
            return;
        }
        ensureStates();
        b.setStateValue(sortModeState, Integer.valueOf(mode));
    }

    private static boolean isMenuExpanded() {
        ManagerBridge b = bridge;
        if (b == null) {
            return false;
        }
        ensureStates();
        Object val = b.getStateValue(menuExpandedState);
        return (val instanceof Boolean) && ((Boolean) val).booleanValue();
    }

    private static boolean isMenuExpandedRaw() {
        ManagerBridge b = bridge;
        if (b == null || menuExpandedState == null) {
            return false;
        }
        Object val = b.getStateValue(menuExpandedState);
        return (val instanceof Boolean) && ((Boolean) val).booleanValue();
    }

    private static void setMenuExpanded(boolean expanded) {
        ManagerBridge b = bridge;
        if (b == null) {
            return;
        }
        ensureStates();
        b.setStateValue(menuExpandedState, Boolean.valueOf(expanded));
    }

    private static boolean isWarningVisible() {
        ManagerBridge b = bridge;
        if (b == null) {
            return false;
        }
        ensureStates();
        Object val = b.getStateValue(warningVisibleState);
        return (val instanceof Boolean) && ((Boolean) val).booleanValue();
    }

    private static boolean isWarningVisibleRaw() {
        ManagerBridge b = bridge;
        if (b == null || warningVisibleState == null) {
            return false;
        }
        Object val = b.getStateValue(warningVisibleState);
        return (val instanceof Boolean) && ((Boolean) val).booleanValue();
    }

    private static void setWarningVisible(boolean visible) {
        ManagerBridge b = bridge;
        if (b == null) {
            return;
        }
        ensureStates();
        b.setStateValue(warningVisibleState, Boolean.valueOf(visible));
    }

    @SuppressWarnings("unchecked")
    public static List<Object> sortPatches(List<Object> patches, Set<String> newPatchNames) {
        final int mode = getSortMode();
        if (patches == null || patches.isEmpty() || bridge == null) {
            return patches;
        }
        final ManagerBridge b = bridge;
        final List<Object> sorted = new ArrayList<>(patches);
        Collections.sort(sorted, new Comparator<Object>() {
            @Override
            public int compare(Object a, Object bObj) {
                String aName = safeName(b.getPatchName(a));
                String bName = safeName(b.getPatchName(bObj));
                if (mode == MODE_SHOW_NON_SELECTED) {
                    boolean aEnabled = b.isPatchEnabled(a);
                    boolean bEnabled = b.isPatchEnabled(bObj);
                    int cmp = Boolean.compare(aEnabled, bEnabled);
                    if (cmp != 0) {
                        return cmp;
                    }
                    boolean aNew = newPatchNames != null && newPatchNames.contains(aName);
                    boolean bNew = newPatchNames != null && newPatchNames.contains(bName);
                    cmp = Boolean.compare(bNew, aNew);
                    if (cmp != 0) {
                        return cmp;
                    }
                    return aName.compareTo(bName);
                } else if (mode == MODE_NEW_PATCHES) {
                    boolean aNew = newPatchNames != null && newPatchNames.contains(aName);
                    boolean bNew = newPatchNames != null && newPatchNames.contains(bName);
                    int cmp = Boolean.compare(bNew, aNew);
                    if (cmp != 0) {
                        return cmp;
                    }
                    return aName.compareTo(bName);
                } else {
                    return aName.compareTo(bName);
                }
            }
        });
        return sorted;
    }

    private static String safeName(String name) {
        return name != null ? name : "";
    }

    public static void renderSortDropdown(Object composerObj) {
        renderSortDropdown(composerObj, 0);
    }

    public static void renderSortDropdown(Object composerObj, int changed) {
        ManagerBridge b = getOrCreateBridge();
        if (composerObj == null) {
            return;
        }
        ensureStates();
        Object composer = b.startRestartGroup(composerObj, GROUP_RENDER_DROPDOWN);
        if (b.shouldExecute(composer, false, changed & 1)) {
            cacheStrings(b.getContext(composer));
            b.startReplaceGroup(composer, GROUP_HEAD_BUNDLE);
            if (headBundle != null) {
                b.startBox(composer);
                boolean expanded = isMenuExpanded();
                int mode = getSortMode();
                b.renderTitleAction(
                    composer,
                    strSelectOptions,
                    ACTION_OPEN_MENU,
                    expanded,
                    mode != MODE_DEFAULT
                );
                b.renderDropdownMenu(
                    composer,
                    expanded,
                    ACTION_DISMISS_MENU,
                    CALLBACK_MENU_CONTENT
                );
                b.endBox(composer);
            }
            b.endReplaceGroup(composer);

            b.renderDialogHost(composer, isWarningVisible(), CALLBACK_WARNING_CONTENT);
        } else {
            b.skipToGroupEnd(composer);
        }
        b.endRestartGroup(composer, CALLBACK_RECOMPOSE_DROPDOWN);
    }

    public static void invokeContentLambda(int kind, Object scope, Object composer, int changed) {
        ManagerBridge b = bridge;
        if (b == null || composer == null) {
            return;
        }
        if (kind == CALLBACK_MENU_CONTENT) {
            int mode = getSortMode();
            b.renderMenuItem(composer, strSelectAll, ACTION_SELECT_ALL, false, ICON_DONE_ALL);
            b.renderMenuItem(composer, strSelectNone, ACTION_SELECT_NONE, false, ICON_REMOVE_DONE);
            b.renderMenuItem(
                composer,
                strShowNonSelected,
                ACTION_TOGGLE_NON_SELECTED,
                mode == MODE_SHOW_NON_SELECTED,
                ICON_FILTER_LIST
            );
            b.renderMenuItem(
                composer,
                strNewPatches,
                ACTION_TOGGLE_NEW_PATCHES,
                mode == MODE_NEW_PATCHES,
                ICON_AUTO_FIX_HIGH
            );
        } else if (kind == CALLBACK_WARNING_CONTENT) {
            b.renderConfirmDialog(
                scope,
                composer,
                strWarningTitle,
                strWarningMessage,
                strEnable,
                ACTION_CONFIRM_UNIVERSAL_ALL,
                ACTION_DISMISS_UNIVERSAL_ALL
            );
        }
    }

    public static void onAction(int actionId) {
        switch (actionId) {
            case ACTION_OPEN_MENU:
                setMenuExpanded(true);
                break;
            case ACTION_DISMISS_MENU:
                setMenuExpanded(false);
                break;
            case ACTION_SELECT_ALL:
                onSelectAllClicked();
                break;
            case ACTION_SELECT_NONE:
                onSelectNoneClicked();
                break;
            case ACTION_TOGGLE_NON_SELECTED:
                setMenuExpanded(false);
                setSortMode(getSortModeRaw() == MODE_SHOW_NON_SELECTED ? MODE_DEFAULT : MODE_SHOW_NON_SELECTED);
                break;
            case ACTION_TOGGLE_NEW_PATCHES:
                setMenuExpanded(false);
                setSortMode(getSortModeRaw() == MODE_NEW_PATCHES ? MODE_DEFAULT : MODE_NEW_PATCHES);
                break;
            case ACTION_CONFIRM_UNIVERSAL_ALL:
                onConfirmUniversalAll();
                break;
            case ACTION_DISMISS_UNIVERSAL_ALL:
                setWarningVisible(false);
                break;
            default:
                break;
        }
    }

    private static List<?> getPatchesForBundle(int uid) {
        Map<?, ?> map = filteredPatchesByUid;
        if (map == null) {
            return Collections.emptyList();
        }
        Object list = map.get(Integer.valueOf(uid));
        return (list instanceof List) ? (List<?>) list : Collections.emptyList();
    }

    private static void onSelectAllClicked() {
        setMenuExpanded(false);
        ManagerBridge b = bridge;
        Object bundle = headBundle;
        if (b == null || bundle == null) {
            return;
        }
        int uid = b.getBundleUid(bundle);
        List<?> patches = getPatchesForBundle(uid);
        boolean holdsUniversal = holdsUniversalFn != null && b.holdsUniversal(holdsUniversalFn, uid, patches);
        boolean warn = !holdsUniversal && lockStateOfFn != null && b.hasUniversalToEnable(patches, lockStateOfFn);
        if (warn) {
            setWarningVisible(true);
        } else {
            performSelectAll(uid, patches, holdsUniversal);
        }
    }

    private static void onConfirmUniversalAll() {
        setWarningVisible(false);
        ManagerBridge b = bridge;
        Object bundle = headBundle;
        if (b == null || bundle == null) {
            return;
        }
        int uid = b.getBundleUid(bundle);
        List<?> patches = getPatchesForBundle(uid);
        performSelectAll(uid, patches, false);
    }

    private static void performSelectAll(int uid, List<?> patches, boolean holdsUniversal) {
        ManagerBridge b = bridge;
        if (b == null) {
            return;
        }
        if (!holdsUniversal && patchSections != null) {
            b.expandUniversal(patchSections, uid);
        }
        if (patchActions != null) {
            b.selectAll(patchActions, uid, patches);
        }
        if (holdsUniversal && userMessages != null) {
            b.showMessage(userMessages, strPendingUniversal);
        }
    }

    private static void onSelectNoneClicked() {
        setMenuExpanded(false);
        ManagerBridge b = bridge;
        Object bundle = headBundle;
        if (b == null || bundle == null || patchActions == null) {
            return;
        }
        int uid = b.getBundleUid(bundle);
        List<?> patches = getPatchesForBundle(uid);
        b.deselectAll(patchActions, uid, patches);
    }

    private static void cacheStrings(Context context) {
        if (stringsCached || context == null) {
            return;
        }
        stringsCached = true;
        strSelectOptions = resolveString(context, "select_options", strSelectOptions);
        strSelectAll = resolveString(context, "select_all", strSelectAll);
        strSelectNone = resolveString(context, "select_none", strSelectNone);
        strShowNonSelected = resolveString(context, "show_non_selected", strShowNonSelected);
        strNewPatches = resolveString(context, "new_patches", strNewPatches);
        strPendingUniversal = resolveString(
            context,
            "expert_mode_enable_all_universal_pending",
            strPendingUniversal
        );
        strWarningTitle = resolveString(
            context,
            "expert_mode_universal_all_warning_title",
            strWarningTitle
        );
        strWarningMessage = resolveString(
            context,
            "expert_mode_universal_all_warning_message",
            strWarningMessage
        );
        strEnable = resolveString(context, "enable", strEnable);
    }

    private static String resolveString(Context context, String resName, String fallback) {
        try {
            int id = context.getResources().getIdentifier(resName, "string", context.getPackageName());
            if (id != 0) {
                return context.getString(id);
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
