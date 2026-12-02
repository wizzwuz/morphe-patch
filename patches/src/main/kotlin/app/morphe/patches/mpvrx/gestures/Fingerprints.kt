package app.morphe.patches.mpvrx.gestures

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.literal
import app.morphe.patcher.opcode
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode

internal object GesturePreferencesConstructorFingerprint : Fingerprint(
    name = "<init>",
    returnType = "V",
    parameters = listOf("L"),
    filters = listOf(
        string("show_seekbar_during_horizontal_seeking"),
        string("center_drag_gesture"),
        string("use_single_tap_for_center"),
    ),
)

internal object PlayerViewModelStepChapterFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("I"),
    filters = listOf(
        literal(1000.0f),
        literal(3000.0f),
    ),
)

internal object PlayerViewModelSeekToChapterFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("L"),
    filters = listOf(
        opcode(Opcode.MUL_FLOAT_2ADDR),
        string("absolute+exact"),
        string("seek"),
    ),
)

internal object PlayerUpdatesShowTextToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("ShowText(value="),
    ),
)

internal object SeekStateToStringFingerprint : Fingerprint(
    name = "toString",
    returnType = "Ljava/lang/String;",
    filters = listOf(
        string("SeekState(text="),
    ),
)

internal object PlayerControlsBoxFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
    filters = listOf(
        literal(0x1873a11a),
    ),
)

internal object GestureHandlerDoubleTapFingerprint : Fingerprint(
    name = "invokeSuspend",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
    filters = listOf(
        literal(0x42c80000), // 100.0f
        literal(0x3c23d70a), // 0.01f
    ),
)

internal object GesturePreferencesScreenFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
    filters = listOf(
        literal(0x7f13083e),
        literal(0x7f130918),
    ),
)

internal object SwitchPreferenceTextLambdaFingerprint : Fingerprint(
    name = "invoke",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
    filters = listOf(
        literal(0x7f130918),
        literal(0x3fffe),
    ),
)

internal object SearchablePreferencesFingerprint : Fingerprint(
    name = "<clinit>",
    returnType = "V",
    filters = listOf(
        string("confirm"),
        string("playback"),
        string("Gestures"),
    ),
)
