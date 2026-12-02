package app.morphe.extension.mpvrx;

import java.util.Locale;

/**
 * Runtime helpers for mpvRx gesture customization patches.
 */
@SuppressWarnings("unused")
public final class GestureExtension {
    private static final long TWO_FINGER_TAP_MAX_DURATION_MS = 350L;
    private static final float TWO_FINGER_TAP_MAX_DISTANCE_PX = 150f;
    private static final long TWO_FINGER_DOUBLE_TAP_TIMEOUT_MS = 400L;

    private static float startX = 0f;
    private static float startY = 0f;
    private static long startTimeMs = 0L;
    private static boolean twoFingersSimultaneous = false;
    private static float maxDistance = 0f;
    private static String tapSide = "left";

    private static int twoFingerTapCount = 0;
    private static long lastTwoFingerTapTime = 0L;
    private static String lastTwoFingerTapSide = null;

    private GestureExtension() {
    }

    public static String effectiveRegion(String region, boolean reverseDoubleTap) {
        if (!reverseDoubleTap || region == null) {
            return region;
        }
        if ("left".equals(region)) {
            return "right";
        }
        if ("right".equals(region)) {
            return "left";
        }
        return region;
    }

    public static boolean shouldUseSingleTapForSide(String region, boolean useSingleTapForLeftRight) {
        return useSingleTapForLeftRight && ("left".equals(region) || "right".equals(region));
    }

    public static boolean shouldHideSeekbarOnDoubleTap(
        boolean dontShowSeekBarOnDoubleTap,
        int doubleTapSeekAmount
    ) {
        return dontShowSeekBarOnDoubleTap && doubleTapSeekAmount != 0;
    }

    public static void beginPointerGesture(long packedOffset, int viewWidth) {
        startX = Float.intBitsToFloat((int) (packedOffset >> 32));
        startY = Float.intBitsToFloat((int) packedOffset);
        startTimeMs = System.currentTimeMillis();
        twoFingersSimultaneous = false;
        maxDistance = 0f;
        tapSide = (startX < (viewWidth / 2f)) ? "left" : "right";
    }

    public static void updatePointerDistance(long packedOffset) {
        float x = Float.intBitsToFloat((int) (packedOffset >> 32));
        float y = Float.intBitsToFloat((int) packedOffset);
        float dx = x - startX;
        float dy = y - startY;
        float dist = (float) Math.hypot(dx, dy);
        if (dist > maxDistance) {
            maxDistance = dist;
        }
    }

    public static void updateTwoFingers(int pressedCount, float avgX, int viewWidth) {
        if (pressedCount >= 2) {
            twoFingersSimultaneous = true;
            tapSide = (avgX < (viewWidth / 2f)) ? "left" : "right";
        }
    }

    /**
     * Evaluates whether the completed pointer gesture was a valid two-finger chapter skip.
     *
     * @return 1 for next chapter, -1 for previous chapter, 0 for no action.
     */
    public static int consumeTwoFingerChapterSkip(
        boolean enabled,
        boolean doubleTapRequired,
        boolean reverseDoubleTap,
        boolean controlsLocked,
        boolean anyPanelShown,
        boolean allowGesturesInPanels
    ) {
        if (!enabled || controlsLocked || (anyPanelShown && !allowGesturesInPanels)) {
            return 0;
        }
        long duration = System.currentTimeMillis() - startTimeMs;
        if (!twoFingersSimultaneous
            || duration >= TWO_FINGER_TAP_MAX_DURATION_MS
            || maxDistance >= TWO_FINGER_TAP_MAX_DISTANCE_PX) {
            return 0;
        }

        long now = System.currentTimeMillis();
        String side = tapSide;
        boolean forward = reverseDoubleTap ? "left".equals(side) : "right".equals(side);

        if (doubleTapRequired) {
            if (twoFingerTapCount == 1
                && (now - lastTwoFingerTapTime) < TWO_FINGER_DOUBLE_TAP_TIMEOUT_MS
                && side.equals(lastTwoFingerTapSide)) {
                twoFingerTapCount = 0;
                lastTwoFingerTapSide = null;
                return forward ? 1 : -1;
            }
            lastTwoFingerTapTime = now;
            lastTwoFingerTapSide = side;
            twoFingerTapCount = 1;
            return 0;
        }

        twoFingerTapCount = 0;
        lastTwoFingerTapSide = null;
        return forward ? 1 : -1;
    }

    private static boolean isRussian() {
        return "ru".equalsIgnoreCase(Locale.getDefault().getLanguage());
    }

    public static String getText(String key) {
        boolean ru = isRussian();
        switch (key) {
            case "dont_show_seekbar_title":
                return ru
                    ? "Не показывать строку поиска при двойном нажатии"
                    : "Don't show seekbar on double tap";
            case "dont_show_seekbar_summary":
                return ru
                    ? "Скрывать шкалу времени при перемотке двойным нажатием"
                    : "Hide the timeline seekbar while double tapping to seek";
            case "reverse_double_tap_title":
                return ru
                    ? "Инвертировать стороны жестов"
                    : "Reverse double tap / two-finger sides";
            case "reverse_double_tap_summary":
                return ru
                    ? "Поменять местами стороны для перемотки и переключения глав"
                    : "Invert left and right sides for seek and chapter skip gestures";
            case "two_finger_skip_title":
                return ru
                    ? "Нажатие двумя пальцами для пропуска глав"
                    : "Two-finger tap to skip chapters";
            case "two_finger_skip_summary":
                return ru
                    ? "Нажатие двумя пальцами слева — переход к предыдущей главе, справа — к следующей"
                    : "Tap with two fingers on the left to go to the previous chapter, right to go to the next chapter";
            case "two_finger_double_tap_title":
                return ru
                    ? "Требовать двойное нажатие двумя пальцами"
                    : "Require two-finger double tap";
            case "two_finger_double_tap_summary":
                return ru
                    ? "Требовать двойное касание двумя пальцами для предотвращения случайных срабатываний"
                    : "Require a double tap with two fingers to avoid accidental chapter skips";
            case "osd_no_chapters":
                return ru ? "Нет глав" : "No chapters";
            case "osd_first_chapter":
                return ru ? "Первая глава" : "First chapter";
            case "osd_last_chapter":
                return ru ? "Последняя глава" : "Last chapter";
            default:
                return key;
        }
    }

    public static String formatChapter(boolean next, String name) {
        boolean ru = isRussian();
        if (next) {
            return (ru ? "След: " : "Next: ") + name;
        }
        return (ru ? "Пред: " : "Previous: ") + name;
    }
}
