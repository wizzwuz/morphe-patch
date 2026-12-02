package app.morphe.patches.mpvrx.gestures

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableField
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val EXTENSION_CLASS = "Lapp/morphe/extension/mpvrx/GestureExtension;"

/**
 * Adds simultaneous single/double tap, hide seekbar on double tap,
 * reverse tap sides, and two-finger chapter skip to mpvRx.
 */
@Suppress("unused")
val mpvrxGesturesPatch = bytecodePatch(
    name = "Gesture enhancements",
    description = "Adds simultaneous single/double tap, hide seekbar on double tap, reverse sides, and two-finger chapter skip.",
) {
    compatibleWith(Constants.COMPATIBILITY_MPVRX)
    compatibleWith(Constants.COMPATIBILITY_MPVRX_PLAYSTORE)

    extendWith("extensions/extension.mpe")

    execute {
        val prefsInfo = patchGesturePreferences()
        val vmInfo = patchPlayerViewModel(prefsInfo)
        patchPlayerControls(prefsInfo, vmInfo)
        patchGestureHandler(prefsInfo, vmInfo)
        patchPreferencesUi(prefsInfo)
    }
}

private data class GesturePrefsInfo(
    val prefsClass: MutableClass,
    val boolPrefType: String,
    val enumPrefType: String,
    val prefBaseClass: String,
    val prefGetMethod: MethodReference,
    val prefSetMethod: MethodReference,
    val singleActionEnumType: String,
    val leftSingleTapField: String,
    val rightSingleTapField: String,
    val useSingleTapLRField: String,
    val reverseDoubleTapField: String,
    val dontShowSeekbarField: String,
    val twoFingerSkipField: String,
    val twoFingerDoubleTapField: String,
    val centerSubPosField: FieldReference,
    val leftDoubleTapField: FieldReference,
    val centerDoubleTapField: FieldReference,
    val rightDoubleTapField: FieldReference,
)

private data class PlayerVmInfo(
    val vmClass: MutableClass,
    val getGesturePrefsMethod: MethodReference,
    val pauseUnpauseMethod: MethodReference,
    val handleLeftTapMethod: MutableMethod,
    val handleRightTapMethod: MutableMethod,
    val handleCenterTapMethod: MutableMethod,
    val seekStateField: FieldReference,
    val seekStateGetValueMethod: MethodReference,
    val seekStateClass: String,
    val seekStateAmountField: FieldReference,
    val handleLeftSingleTapName: String,
    val handleRightSingleTapName: String,
    val skipChapterName: String,
)

private fun BytecodePatchContext.patchGesturePreferences(): GesturePrefsInfo {
    val initMethod = GesturePreferencesConstructorFingerprint.method
    val prefsClass = GesturePreferencesConstructorFingerprint.classDef
    val insns = initMethod.instructions

    val centerSingleTapIdx = insns.indexOfFirst {
        it.opcode == Opcode.CONST_STRING &&
            ((it as ReferenceInstruction).reference as StringReference).string == "use_single_tap_for_center"
    }
    val boolCreateRef = (insns.drop(centerSingleTapIdx).first {
        it.opcode == Opcode.INVOKE_VIRTUAL
    } as ReferenceInstruction).reference as MethodReference
    val prefStoreClass = boolCreateRef.definingClass
    val boolPrefType = boolCreateRef.returnType

    val centerDragIdx = insns.indexOfFirst {
        it.opcode == Opcode.CONST_STRING &&
            ((it as ReferenceInstruction).reference as StringReference).string == "center_drag_gesture"
    }
    val enumCreateIdx = insns.indices.drop(centerDragIdx).first {
        insns[it].opcode == Opcode.INVOKE_VIRTUAL &&
            ((insns[it] as ReferenceInstruction).reference as MethodReference).definingClass == prefStoreClass
    }
    val enumCreateRef = (insns[enumCreateIdx] as ReferenceInstruction).reference as MethodReference
    val enumPrefType = enumCreateRef.returnType

    val window = insns.subList(centerDragIdx - 15, enumCreateIdx)
    val sgets = window.filter { it.opcode == Opcode.SGET_OBJECT }
    val serializerField = (sgets.first() as ReferenceInstruction).reference as FieldReference
    val playPauseField = (sgets.last() as ReferenceInstruction).reference as FieldReference
    val singleActionEnumType = playPauseField.definingClass

    val deserializerType = ((window.first { it.opcode == Opcode.NEW_INSTANCE } as ReferenceInstruction).reference as TypeReference).type
    val deserializerArg = (window.first {
        it.opcode == Opcode.CONST_16 || it.opcode == Opcode.CONST_4
    } as NarrowLiteralInstruction).narrowLiteral

    val prefBaseClass = mutableClassDefBy(boolPrefType).superclass!!
    val prefBaseDef = mutableClassDefBy(prefBaseClass)
    val prefGetMethod = prefBaseDef.methods.first {
        it.returnType == "Ljava/lang/Object;" && it.parameterTypes.isEmpty()
    }
    val prefSetMethod = prefBaseDef.methods.first {
        it.returnType == "V" && it.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/Object;")
    }

    fun findInitField(key: String): FieldReference {
        val idx = insns.indexOfFirst {
            it.opcode == Opcode.CONST_STRING &&
                ((it as ReferenceInstruction).reference as StringReference).string == key
        }
        return (insns.drop(idx).first {
            it.opcode == Opcode.IPUT_OBJECT
        } as ReferenceInstruction).reference as FieldReference
    }

    val centerSubPosField = findInitField("center_vertical_subtitle_position_gesture")
    val leftDoubleTapField = findInitField("left_double_tap_gesture")
    val centerDoubleTapField = findInitField("center_drag_gesture")
    val rightDoubleTapField = findInitField("right_drag_gesture")

    val leftSingleTapField = "mpvrx_leftSingleTapGesture"
    val rightSingleTapField = "mpvrx_rightSingleTapGesture"
    val useSingleTapLRField = "mpvrx_useSingleTapForLeftRight"
    val reverseDoubleTapField = "mpvrx_reverseDoubleTap"
    val dontShowSeekbarField = "mpvrx_dontShowSeekBarOnDoubleTap"
    val twoFingerSkipField = "mpvrx_twoFingerTapToSkipChapter"
    val twoFingerDoubleTapField = "mpvrx_twoFingerDoubleTapToSkip"

    val fieldFlags = AccessFlags.PUBLIC.value or AccessFlags.FINAL.value
    listOf(
        leftSingleTapField to enumPrefType,
        rightSingleTapField to enumPrefType,
        useSingleTapLRField to boolPrefType,
        reverseDoubleTapField to boolPrefType,
        dontShowSeekbarField to boolPrefType,
        twoFingerSkipField to boolPrefType,
        twoFingerDoubleTapField to boolPrefType,
    ).forEach { (name, type) ->
        prefsClass.fields.add(
            MutableField(
                ImmutableField(prefsClass.type, name, type, fieldFlags, null, emptySet(), null),
            ),
        )
    }

    // Insert right after "use_single_tap_for_center"'s iput-object so p1 (Lum) is guaranteed live and not yet reused by R8
    val insertIdx = insns.indices.drop(centerSingleTapIdx).first { insns[it].opcode == Opcode.IPUT_OBJECT } + 1
    val pClass = prefsClass.type
    initMethod.addInstructions(
        insertIdx,
        """
            const-string v0, "use_single_tap_for_left_right"
            const/4 v1, 0x1
            invoke-virtual {p1, v0, v1}, $boolCreateRef
            move-result-object v0
            iput-object v0, p0, $pClass->$useSingleTapLRField:$boolPrefType

            const-string v0, "reverse_double_tap"
            const/4 v2, 0x0
            invoke-virtual {p1, v0, v2}, $boolCreateRef
            move-result-object v0
            iput-object v0, p0, $pClass->$reverseDoubleTapField:$boolPrefType

            const-string v0, "dont_show_seekbar_on_double_tap"
            invoke-virtual {p1, v0, v1}, $boolCreateRef
            move-result-object v0
            iput-object v0, p0, $pClass->$dontShowSeekbarField:$boolPrefType

            const-string v0, "two_finger_tap_to_skip_chapter"
            invoke-virtual {p1, v0, v1}, $boolCreateRef
            move-result-object v0
            iput-object v0, p0, $pClass->$twoFingerSkipField:$boolPrefType

            const-string v0, "two_finger_double_tap_to_skip"
            invoke-virtual {p1, v0, v1}, $boolCreateRef
            move-result-object v0
            iput-object v0, p0, $pClass->$twoFingerDoubleTapField:$boolPrefType

            sget-object v0, $serializerField
            new-instance v3, $deserializerType
            const/16 v4, $deserializerArg
            invoke-direct {v3, v4}, $deserializerType-><init>(B)V
            sget-object v2, $playPauseField
            const-string v1, "left_single_tap_gesture"
            invoke-virtual {p1, v1, v2, v0, v3}, $enumCreateRef
            move-result-object v1
            iput-object v1, p0, $pClass->$leftSingleTapField:$enumPrefType

            const-string v1, "right_single_tap_gesture"
            invoke-virtual {p1, v1, v2, v0, v3}, $enumCreateRef
            move-result-object v1
            iput-object v1, p0, $pClass->$rightSingleTapField:$enumPrefType

            const/4 v1, 0x1
            const/4 v2, 0x0
        """.trimIndent(),
    )

    return GesturePrefsInfo(
        prefsClass = prefsClass,
        boolPrefType = boolPrefType,
        enumPrefType = enumPrefType,
        prefBaseClass = prefBaseClass,
        prefGetMethod = prefGetMethod,
        prefSetMethod = prefSetMethod,
        singleActionEnumType = singleActionEnumType,
        leftSingleTapField = leftSingleTapField,
        rightSingleTapField = rightSingleTapField,
        useSingleTapLRField = useSingleTapLRField,
        reverseDoubleTapField = reverseDoubleTapField,
        dontShowSeekbarField = dontShowSeekbarField,
        twoFingerSkipField = twoFingerSkipField,
        twoFingerDoubleTapField = twoFingerDoubleTapField,
        centerSubPosField = centerSubPosField,
        leftDoubleTapField = leftDoubleTapField,
        centerDoubleTapField = centerDoubleTapField,
        rightDoubleTapField = rightDoubleTapField,
    )
}

private fun BytecodePatchContext.patchPlayerViewModel(prefsInfo: GesturePrefsInfo): PlayerVmInfo {
    val vmClass = PlayerViewModelStepChapterFingerprint.classDef
    val stepMethod = PlayerViewModelStepChapterFingerprint.method
    val showTextClass = PlayerUpdatesShowTextToStringFingerprint.classDef
    val seekStateClass = SeekStateToStringFingerprint.classDef

    val getGesturePrefsMethod = vmClass.methods.first {
        it.returnType == prefsInfo.prefsClass.type && it.parameters.isEmpty()
    }

    fun findTapHandler(fieldRef: FieldReference): MutableMethod {
        return vmClass.methods.first { m ->
            m.returnType == "V" && m.parameterTypes.isEmpty() &&
                m.instructions.any {
                    it.opcode == Opcode.IGET_OBJECT &&
                        ((it as ReferenceInstruction).reference as FieldReference).name == fieldRef.name &&
                        ((it as ReferenceInstruction).reference as FieldReference).definingClass == prefsInfo.prefsClass.type
                }
        }
    }

    val handleLeftTapMethod = findTapHandler(prefsInfo.leftDoubleTapField)
    val handleCenterTapMethod = findTapHandler(prefsInfo.centerDoubleTapField)
    val handleRightTapMethod = findTapHandler(prefsInfo.rightDoubleTapField)

    val pauseUnpauseMethod = (handleCenterTapMethod.instructions.first {
        it.opcode == Opcode.INVOKE_VIRTUAL &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == vmClass.type && mr.returnType == "V" && mr.parameterTypes.isEmpty()
            }
    } as ReferenceInstruction).reference as MethodReference

    val handleLeftSingleTapName = "mpvrx_handleLeftSingleTap"
    val handleRightSingleTapName = "mpvrx_handleRightSingleTap"

    fun addClonedTapMethod(newName: String, sourceMethod: MutableMethod, oldFieldRef: FieldReference, newFieldName: String) {
        val cloned = MutableMethod(
            ImmutableMethod(
                vmClass.type,
                newName,
                emptyList(),
                "V",
                AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
                null,
                null,
                sourceMethod.implementation,
            ),
        )
        cloned.instructions.forEachIndexed { idx, insn ->
            if (insn.opcode == Opcode.IGET_OBJECT) {
                val ref = (insn as ReferenceInstruction).reference as FieldReference
                if (ref.definingClass == prefsInfo.prefsClass.type && ref.name == oldFieldRef.name) {
                    val reg = (insn as TwoRegisterInstruction).registerA
                    val objReg = insn.registerB
                    cloned.replaceInstruction(
                        idx,
                        "iget-object v$reg, v$objReg, ${prefsInfo.prefsClass.type}->$newFieldName:${prefsInfo.enumPrefType}",
                    )
                }
            }
        }
        vmClass.methods.add(cloned)
    }

    addClonedTapMethod(handleLeftSingleTapName, handleLeftTapMethod, prefsInfo.leftDoubleTapField, prefsInfo.leftSingleTapField)
    addClonedTapMethod(handleRightSingleTapName, handleRightTapMethod, prefsInfo.rightDoubleTapField, prefsInfo.rightSingleTapField)

    val stepInsns = stepMethod.instructions
    val bookmarkMethod = (stepInsns.first {
        it.opcode == Opcode.INVOKE_STATIC &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.returnType != "V" && mr.parameterTypes.isEmpty()
            }
    } as ReferenceInstruction).reference as MethodReference
    val pairClassDef = mutableClassDefBy(bookmarkMethod.returnType)
    val pairFirstField = pairClassDef.fields.first { it.name == "a" }
    val pairSecondField = pairClassDef.fields.first { it.name == "b" }

    val listCastIdx = stepInsns.indexOfFirst {
        it.opcode == Opcode.CHECK_CAST && ((it as ReferenceInstruction).reference as TypeReference).type == "Ljava/util/List;"
    }
    val segmentType = ((stepInsns.drop(listCastIdx + 1).first {
        it.opcode == Opcode.CHECK_CAST &&
            ((it as ReferenceInstruction).reference as TypeReference).type.startsWith("L")
    } as ReferenceInstruction).reference as TypeReference).type
    val segmentClass = mutableClassDefBy(segmentType)
    val segmentStartField = segmentClass.fields.first { it.type == "F" }
    val segmentNameField = segmentClass.fields.first { it.type == "Ljava/lang/String;" }
    val segmentZeroField = segmentClass.fields.first {
        (it.accessFlags and AccessFlags.STATIC.value) != 0 && it.type == segmentClass.type
    }
    val seekToChapterMethod = (stepInsns.last {
        it.opcode == Opcode.INVOKE_VIRTUAL &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == vmClass.type && mr.parameterTypes.map { p -> p.toString() } == listOf(segmentType)
            }
    } as ReferenceInstruction).reference as MethodReference

    val playbackChaptersField = (stepInsns.subList(0, listCastIdx).last {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == vmClass.type
    } as ReferenceInstruction).reference as FieldReference
    val stateFlowWrapperValueField = mutableClassDefBy(playbackChaptersField.type).fields.first()

    val stateFlowGetValueMethod = (stepInsns.subList(0, listCastIdx).last {
        it.opcode == Opcode.INVOKE_VIRTUAL &&
            ((it as ReferenceInstruction).reference as MethodReference).returnType == "Ljava/lang/Object;"
    } as ReferenceInstruction).reference as MethodReference

    val showTextCtor = showTextClass.methods.first {
        it.name == "<init>" && it.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/String;")
    }
    val showTextUsageMethod = vmClass.methods.first { m ->
        m.instructions.any {
            it.opcode == Opcode.NEW_INSTANCE && ((it as ReferenceInstruction).reference as TypeReference).type == showTextClass.type
        }
    }
    val showTextUsageInsns = showTextUsageMethod.instructions
    val showTextNewIdx = showTextUsageInsns.indexOfFirst {
        it.opcode == Opcode.NEW_INSTANCE && ((it as ReferenceInstruction).reference as TypeReference).type == showTextClass.type
    }
    val playerUpdateField = (showTextUsageInsns.drop(showTextNewIdx).first {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == vmClass.type
    } as ReferenceInstruction).reference as FieldReference
    val playerUpdateCompareAndSet = (showTextUsageInsns.drop(showTextNewIdx).first {
        it.opcode == Opcode.INVOKE_VIRTUAL &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == playerUpdateField.type && mr.returnType == "Z"
            }
    } as ReferenceInstruction).reference as MethodReference

    val seekStateAmountField = seekStateClass.fields.first { it.type == "I" }
    val seekStateUsageMethod = vmClass.methods.first { m ->
        m.instructions.any {
            it.opcode == Opcode.CHECK_CAST &&
                ((it as ReferenceInstruction).reference as TypeReference).type == seekStateClass.type
        }
    }
    val seekStateUsageInsns = seekStateUsageMethod.instructions
    val seekStateCastIdx = seekStateUsageInsns.indexOfFirst {
        it.opcode == Opcode.CHECK_CAST &&
            ((it as ReferenceInstruction).reference as TypeReference).type == seekStateClass.type
    }
    val seekStateField = (seekStateUsageInsns.subList(0, seekStateCastIdx).last {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == vmClass.type
    } as ReferenceInstruction).reference as FieldReference
    val seekStateGetValueMethod = (seekStateUsageInsns.subList(0, seekStateCastIdx).last {
        it.opcode == Opcode.INVOKE_VIRTUAL &&
            ((it as ReferenceInstruction).reference as MethodReference).returnType == "Ljava/lang/Object;"
    } as ReferenceInstruction).reference as MethodReference

    val audiobookCheck = stepInsns.indexOfFirst { it.opcode == Opcode.CMP_LONG }
    val audiobookBookObj = (stepInsns.subList(0, audiobookCheck).last {
        it.opcode == Opcode.SGET_OBJECT
    } as ReferenceInstruction).reference as FieldReference
    val audiobookPositionMethod = (stepInsns.drop(audiobookCheck).first {
        it.opcode == Opcode.INVOKE_VIRTUAL &&
            ((it as ReferenceInstruction).reference as MethodReference).returnType == "J"
    } as ReferenceInstruction).reference as MethodReference

    val numCastIdx = stepInsns.indexOfFirst {
        it.opcode == Opcode.CHECK_CAST && ((it as ReferenceInstruction).reference as TypeReference).type == "Ljava/lang/Number;"
    }
    val itemType = ((stepInsns.subList(0, numCastIdx).last {
        it.opcode == Opcode.CHECK_CAST
    } as ReferenceInstruction).reference as TypeReference).type
    val itemClass = mutableClassDefBy(itemType)
    val itemAudiobookField = itemClass.fields.first { f ->
        f.type != "Ljava/lang/String;" &&
            stepInsns.any { ins -> ins.opcode == Opcode.IGET_OBJECT && (ins as ReferenceInstruction).reference == f }
    }
    val infoClass = mutableClassDefBy(itemAudiobookField.type)
    val infoLongFields = infoClass.fields.filter { it.type == "J" }
    val infoBookIdField = infoLongFields[0]
    val infoTrackIdField = infoLongFields[1]
    val bookClass = mutableClassDefBy(audiobookPositionMethod.definingClass)
    val bookMetaField = bookClass.fields.first { f ->
        stepInsns.any { ins -> ins.opcode == Opcode.IGET_OBJECT && (ins as ReferenceInstruction).reference == f }
    }
    val bookMetaIdField = mutableClassDefBy(bookMetaField.type).fields.first { it.type == "J" }

    val skipChapterName = "mpvrx_skipChapter"
    val skipImpl = MutableMethodImplementation(14)
    skipImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val skipMethod = MutableMethod(
        ImmutableMethod(
            vmClass.type,
            skipChapterName,
            listOf(ImmutableMethodParameter("Z", null, "forward")),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            null,
            null,
            skipImpl,
        ),
    )

    val sfType = stateFlowGetValueMethod.definingClass
    val listGet = "Ljava/util/List;->get(I)Ljava/lang/Object;"
    val listSize = "Ljava/util/List;->size()I"
    val listEmpty = "Ljava/util/List;->isEmpty()Z"

    skipMethod.addInstructions(
        0,
        """
            iget-object v0, p0, ${vmClass.type}->${playbackChaptersField.name}:${playbackChaptersField.type}
            iget-object v0, v0, $stateFlowWrapperValueField
            check-cast v0, $sfType
            invoke-virtual {v0}, $stateFlowGetValueMethod
            move-result-object v0
            check-cast v0, Ljava/util/List;

            invoke-interface {v0}, $listEmpty
            move-result v1
            if-eqz v1, :has_chapters
            const-string v1, "osd_no_chapters"
            invoke-static {v1}, $EXTENSION_CLASS->getText(Ljava/lang/String;)Ljava/lang/String;
            move-result-object v1
            goto :show_osd

            :has_chapters
            invoke-static {}, $bookmarkMethod
            move-result-object v1
            const-wide/16 v2, 0x0
            if-eqz v1, :got_pos
            iget-object v4, v1, $pairFirstField
            check-cast v4, $itemType
            iget-object v1, v1, $pairSecondField
            check-cast v1, Ljava/lang/Number;
            invoke-virtual {v1}, Ljava/lang/Number;->longValue()J
            move-result-wide v2
            iget-object v4, v4, $itemAudiobookField
            if-eqz v4, :got_pos
            sget-object v5, $audiobookBookObj
            iget-object v5, v5, $stateFlowWrapperValueField
            check-cast v5, $sfType
            invoke-virtual {v5}, $stateFlowGetValueMethod
            move-result-object v5
            check-cast v5, ${bookClass.type}
            if-eqz v5, :got_pos
            iget-object v6, v5, $bookMetaField
            iget-wide v6, v6, $bookMetaIdField
            iget-wide v8, v4, $infoBookIdField
            cmp-long v6, v6, v8
            if-nez v6, :got_pos
            iget-wide v6, v4, $infoTrackIdField
            invoke-virtual {v5, v6, v7, v2, v3}, $audiobookPositionMethod
            move-result-wide v2

            :got_pos
            invoke-interface {v0}, $listSize
            move-result v4
            add-int/lit8 v5, v4, -0x1
            const/4 v6, -0x1
            :loop_idx
            if-ltz v5, :found_idx
            invoke-interface {v0, v5}, $listGet
            move-result-object v7
            check-cast v7, $segmentType
            iget v7, v7, $segmentStartField
            const/high16 v8, 0x447a0000
            mul-float/2addr v7, v8
            long-to-float v9, v2
            cmpg-float v7, v7, v9
            if-gtz v7, :next_idx
            move v6, v5
            goto :found_idx
            :next_idx
            add-int/lit8 v5, v5, -0x1
            goto :loop_idx

            :found_idx
            const/4 v5, 0x0
            if-ltz v6, :no_curr
            if-ge v6, v4, :no_curr
            invoke-interface {v0, v6}, $listGet
            move-result-object v5
            check-cast v5, $segmentType

            :no_curr
            if-eqz p1, :skip_back
            if-gez v6, :curr_ge_0
            const/4 v7, 0x0
            goto :check_fwd_bounds
            :curr_ge_0
            add-int/lit8 v7, v6, 0x1
            :check_fwd_bounds
            if-ge v7, v4, :last_chap
            invoke-interface {v0, v7}, $listGet
            move-result-object v8
            check-cast v8, $segmentType
            invoke-virtual {p0, v8}, $seekToChapterMethod
            iget-object v1, v8, $segmentNameField
            invoke-static {v1}, Lkotlin/text/StringsKt;->isBlank(Ljava/lang/CharSequence;)Z
            move-result v9
            if-eqz v9, :fwd_named
            new-instance v1, Ljava/lang/StringBuilder;
            invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V
            const-string v9, "Chapter "
            invoke-virtual {v1, v9}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
            add-int/lit8 v7, v7, 0x1
            invoke-virtual {v1, v7}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;
            invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
            move-result-object v1
            :fwd_named
            const/4 v9, 0x1
            invoke-static {v9, v1}, $EXTENSION_CLASS->formatChapter(ZLjava/lang/String;)Ljava/lang/String;
            move-result-object v1
            goto :show_osd

            :last_chap
            const-string v1, "osd_last_chapter"
            invoke-static {v1}, $EXTENSION_CLASS->getText(Ljava/lang/String;)Ljava/lang/String;
            move-result-object v1
            goto :show_osd

            :skip_back
            if-eqz v5, :check_prev_idx
            long-to-float v7, v2
            iget v8, v5, $segmentStartField
            const/high16 v9, 0x447a0000
            mul-float/2addr v8, v9
            sub-float/2addr v7, v8
            const v8, 0x453b8000
            cmpl-float v7, v7, v8
            if-lez v7, :check_prev_idx
            invoke-virtual {p0, v5}, $seekToChapterMethod
            iget-object v1, v5, $segmentNameField
            invoke-static {v1}, Lkotlin/text/StringsKt;->isBlank(Ljava/lang/CharSequence;)Z
            move-result v9
            if-nez v9, :curr_unnamed
            goto :show_osd
            :curr_unnamed
            new-instance v1, Ljava/lang/StringBuilder;
            invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V
            const-string v9, "Chapter "
            invoke-virtual {v1, v9}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
            add-int/lit8 v6, v6, 0x1
            invoke-virtual {v1, v6}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;
            invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
            move-result-object v1
            goto :show_osd

            :check_prev_idx
            if-lez v6, :first_chap
            add-int/lit8 v7, v6, -0x1
            invoke-interface {v0, v7}, $listGet
            move-result-object v8
            check-cast v8, $segmentType
            invoke-virtual {p0, v8}, $seekToChapterMethod
            iget-object v1, v8, $segmentNameField
            invoke-static {v1}, Lkotlin/text/StringsKt;->isBlank(Ljava/lang/CharSequence;)Z
            move-result v9
            if-eqz v9, :prev_named
            new-instance v1, Ljava/lang/StringBuilder;
            invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V
            const-string v9, "Chapter "
            invoke-virtual {v1, v9}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;
            add-int/lit8 v7, v7, 0x1
            invoke-virtual {v1, v7}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;
            invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;
            move-result-object v1
            :prev_named
            const/4 v9, 0x0
            invoke-static {v9, v1}, $EXTENSION_CLASS->formatChapter(ZLjava/lang/String;)Ljava/lang/String;
            move-result-object v1
            goto :show_osd

            :first_chap
            sget-object v8, $segmentZeroField
            invoke-virtual {p0, v8}, $seekToChapterMethod
            const-string v1, "osd_first_chapter"
            invoke-static {v1}, $EXTENSION_CLASS->getText(Ljava/lang/String;)Ljava/lang/String;
            move-result-object v1

            :show_osd
            new-instance v0, ${showTextClass.type}
            invoke-direct {v0, v1}, $showTextCtor
            iget-object v2, p0, ${vmClass.type}->${playerUpdateField.name}:${playerUpdateField.type}
            const/4 v3, 0x0
            invoke-virtual {v2, v3, v0}, $playerUpdateCompareAndSet
            return-void
        """.trimIndent(),
    )
    vmClass.methods.add(skipMethod)

    return PlayerVmInfo(
        vmClass = vmClass,
        getGesturePrefsMethod = getGesturePrefsMethod,
        pauseUnpauseMethod = pauseUnpauseMethod,
        handleLeftTapMethod = handleLeftTapMethod,
        handleRightTapMethod = handleRightTapMethod,
        handleCenterTapMethod = handleCenterTapMethod,
        seekStateField = seekStateField,
        seekStateGetValueMethod = seekStateGetValueMethod,
        seekStateClass = seekStateClass.type,
        seekStateAmountField = seekStateAmountField,
        handleLeftSingleTapName = handleLeftSingleTapName,
        handleRightSingleTapName = handleRightSingleTapName,
        skipChapterName = skipChapterName,
    )
}

private fun BytecodePatchContext.patchPlayerControls(
    prefsInfo: GesturePrefsInfo,
    vmInfo: PlayerVmInfo,
) {
    val boxClass = PlayerControlsBoxFingerprint.classDef
    val boxMethod = PlayerControlsBoxFingerprint.method
    val vmField = boxClass.fields.first { it.type == vmInfo.vmClass.type }
    val insns = boxMethod.instructions

    val seekbarBoolSetIdx = insns.indices.first { idx ->
        idx >= 25 &&
            idx + 2 < insns.size &&
            (insns[idx].opcode == Opcode.CONST_4 || insns[idx].opcode == Opcode.CONST_16) &&
            (insns[idx] as NarrowLiteralInstruction).narrowLiteral == 1 &&
            insns[idx + 1].opcode == Opcode.GOTO &&
            (insns[idx + 2].opcode == Opcode.CONST_4 || insns[idx + 2].opcode == Opcode.CONST_16) &&
            (insns[idx + 2] as NarrowLiteralInstruction).narrowLiteral == 0 &&
            (insns[idx] as OneRegisterInstruction).registerA == (insns[idx + 2] as OneRegisterInstruction).registerA &&
            insns.subList(idx - 25, idx).any {
                it.opcode == Opcode.IGET_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).definingClass == boxClass.type
            } &&
            insns.subList(idx - 25, idx).count {
                it.opcode == Opcode.INVOKE_STATIC &&
                    ((it as ReferenceInstruction).reference as MethodReference).returnType == "Z"
            } >= 2
    }
    val seekbarReg = (insns[seekbarBoolSetIdx] as OneRegisterInstruction).registerA
    boxMethod.addInstructions(
        seekbarBoolSetIdx + 3,
        """
            move/from16 v5, v$seekbarReg
            if-eqz v5, :mpvrx_skip_dt_hide
            iget-object v5, v0, ${boxClass.type}->${vmField.name}:${vmInfo.vmClass.type}
            invoke-virtual {v5}, ${vmInfo.getGesturePrefsMethod}
            move-result-object v6
            iget-object v6, v6, ${prefsInfo.prefsClass.type}->${prefsInfo.dontShowSeekbarField}:${prefsInfo.boolPrefType}
            invoke-virtual {v6}, ${prefsInfo.prefGetMethod}
            move-result-object v6
            check-cast v6, Ljava/lang/Boolean;
            invoke-virtual {v6}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v6
            if-eqz v6, :mpvrx_skip_dt_hide
            iget-object v5, v5, ${vmInfo.vmClass.type}->${vmInfo.seekStateField.name}:${vmInfo.seekStateField.type}
            invoke-virtual {v5}, ${vmInfo.seekStateGetValueMethod}
            move-result-object v5
            check-cast v5, ${vmInfo.seekStateClass}
            iget v5, v5, ${vmInfo.seekStateAmountField}
            invoke-static {v6, v5}, $EXTENSION_CLASS->shouldHideSeekbarOnDoubleTap(ZI)Z
            move-result v5
            if-eqz v5, :mpvrx_skip_dt_hide
            const/16 v$seekbarReg, 0x0
            :mpvrx_skip_dt_hide
            nop
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.patchGestureHandler(
    prefsInfo: GesturePrefsInfo,
    vmInfo: PlayerVmInfo,
) {
    val doubleTapMethod = GestureHandlerDoubleTapFingerprint.method
    val doubleTapClass = GestureHandlerDoubleTapFingerprint.classDef
    val dtInsns = doubleTapMethod.instructions

    val toggleInsn = dtInsns.first {
        it.opcode == Opcode.INVOKE_STATIC &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.returnType == "V" && mr.parameterTypes.size == 5 &&
                    mr.parameterTypes[0] == "Z" && mr.parameterTypes[1] == "Z" &&
                    mr.parameterTypes[2] == vmInfo.vmClass.type && mr.parameterTypes[3] == "Z"
            }
    } as ReferenceInstruction
    val toggleMethodRef = toggleInsn.reference as MethodReference
    val gestureHandlerClass = mutableClassDefBy(toggleMethodRef.definingClass)

    val loneTapMethod = Fingerprint(
        name = "invokeSuspend",
        returnType = "Ljava/lang/Object;",
        parameters = listOf("Ljava/lang/Object;"),
        filters = listOf(
            methodCall(
                definingClass = gestureHandlerClass.type,
                name = toggleMethodRef.name,
                returnType = "V",
            ),
            methodCall(definingClass = "Ljava/lang/Integer;", name = "valueOf", parameters = listOf("I")),
        ),
    ).method
    val loneTapClass = mutableClassDefBy(loneTapMethod.definingClass)

    val ltInsns = loneTapMethod.instructions
    val ltToggleIdx = ltInsns.indexOfFirst {
        it.opcode == Opcode.INVOKE_STATIC && (it as ReferenceInstruction).reference == toggleMethodRef
    }
    val pendingRegionField = (ltInsns.drop(ltToggleIdx).first {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == loneTapClass.type
    } as ReferenceInstruction).reference as FieldReference
    val mutableStateType = pendingRegionField.type
    val stateGetValueMethod = mutableClassDefBy(mutableStateType).interfaces
        .map { mutableClassDefBy(it) }
        .firstNotNullOfOrNull { iface -> iface.methods.firstOrNull { it.name == "getValue" } }
        ?: mutableClassDefBy(mutableStateType).methods.first { it.name == "getValue" }

    // 1) Lone tap -> simultaneous single tap on left/right
    val loneTapFields = loneTapClass.fields
    val ltBoolFields = loneTapFields.filter { it.type == "Z" }
    val ltRc4Field = loneTapFields.first { it.type == toggleMethodRef.parameterTypes[4].toString() }

    val loneTapHelperName = "mpvrx_handleLoneTap"
    val ltHelperImpl = MutableMethodImplementation(10)
    ltHelperImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val loneTapHelper = MutableMethod(
        ImmutableMethod(
            gestureHandlerClass.type,
            loneTapHelperName,
            listOf(
                ImmutableMethodParameter(loneTapClass.type, null, "lambda"),
                ImmutableMethodParameter(vmInfo.vmClass.type, null, "vm"),
            ),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            ltHelperImpl,
        ),
    )
    loneTapHelper.addInstructions(
        0,
        """
            iget-object v0, p0, ${loneTapClass.type}->${pendingRegionField.name}:$mutableStateType
            invoke-interface {v0}, $stateGetValueMethod
            move-result-object v0
            check-cast v0, Ljava/lang/String;

            invoke-virtual {p1}, ${vmInfo.getGesturePrefsMethod}
            move-result-object v1
            iget-object v2, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.useSingleTapLRField}:${prefsInfo.boolPrefType}
            invoke-virtual {v2}, ${prefsInfo.prefGetMethod}
            move-result-object v2
            check-cast v2, Ljava/lang/Boolean;
            invoke-virtual {v2}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v2

            invoke-static {v0, v2}, $EXTENSION_CLASS->shouldUseSingleTapForSide(Ljava/lang/String;Z)Z
            move-result v2
            if-eqz v2, :normal_toggle

            iget-object v1, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.reverseDoubleTapField}:${prefsInfo.boolPrefType}
            invoke-virtual {v1}, ${prefsInfo.prefGetMethod}
            move-result-object v1
            check-cast v1, Ljava/lang/Boolean;
            invoke-virtual {v1}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v1
            invoke-static {v0, v1}, $EXTENSION_CLASS->effectiveRegion(Ljava/lang/String;Z)Ljava/lang/String;
            move-result-object v0
            const-string v1, "left"
            invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v1
            if-eqz v1, :right_single
            invoke-virtual {p1}, ${vmInfo.vmClass.type}->${vmInfo.handleLeftSingleTapName}()V
            return-void

            :right_single
            invoke-virtual {p1}, ${vmInfo.vmClass.type}->${vmInfo.handleRightSingleTapName}()V
            return-void

            :normal_toggle
            iget-boolean v0, p0, ${loneTapClass.type}->${ltBoolFields[0].name}:Z
            iget-boolean v1, p0, ${loneTapClass.type}->${ltBoolFields[1].name}:Z
            iget-boolean v2, p0, ${loneTapClass.type}->${ltBoolFields[2].name}:Z
            iget-object v3, p0, ${loneTapClass.type}->${ltRc4Field.name}:${ltRc4Field.type}
            invoke-static {v0, v1, p1, v2, v3}, $toggleMethodRef
            return-void
        """.trimIndent(),
    )
    gestureHandlerClass.methods.add(loneTapHelper)

    val toggleVmReg = (ltInsns[ltToggleIdx] as FiveRegisterInstruction).registerE
    loneTapMethod.replaceInstruction(
        ltToggleIdx,
        "invoke-static {p0, v$toggleVmReg}, ${gestureHandlerClass.type}->$loneTapHelperName(${loneTapClass.type}${vmInfo.vmClass.type})V",
    )

    // 2) Reverse double tap sides in Lnf4;->invokeSuspend
    val leftTapCallIdx = dtInsns.indexOfFirst {
        (it.opcode == Opcode.INVOKE_VIRTUAL || it.opcode == Opcode.INVOKE_VIRTUAL_RANGE) &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == vmInfo.vmClass.type && mr.name == vmInfo.handleLeftTapMethod.name
            }
    }
    val rightTapCallIdx = dtInsns.indexOfFirst {
        (it.opcode == Opcode.INVOKE_VIRTUAL || it.opcode == Opcode.INVOKE_VIRTUAL_RANGE) &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == vmInfo.vmClass.type && mr.name == vmInfo.handleRightTapMethod.name
            }
    }
    val leftTapInsn = dtInsns[leftTapCallIdx]
    val dtVmReg = if (leftTapInsn is RegisterRangeInstruction) {
        leftTapInsn.startRegister
    } else {
        (leftTapInsn as FiveRegisterInstruction).registerC
    }
    // Find the Lm95.Y(region, "right") call right before handleRightTap
    val regionCmpIdx = dtInsns.subList(0, rightTapCallIdx).indexOfLast {
        it.opcode == Opcode.INVOKE_STATIC &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.returnType == "Z" && mr.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/Object;", "Ljava/lang/Object;")
            }
    }
    val regionCmpInsn = dtInsns[regionCmpIdx] as FiveRegisterInstruction
    val regionReg = regionCmpInsn.registerC
    val scratchReg = (dtInsns[regionCmpIdx + 1] as OneRegisterInstruction).registerA

    val dtReverseHelperName = "mpvrx_effectiveRegion"
    val revImpl = MutableMethodImplementation(4)
    revImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val revHelper = MutableMethod(
        ImmutableMethod(
            gestureHandlerClass.type,
            dtReverseHelperName,
            listOf(
                ImmutableMethodParameter("Ljava/lang/String;", null, "region"),
                ImmutableMethodParameter(vmInfo.vmClass.type, null, "vm"),
            ),
            "Ljava/lang/String;",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            revImpl,
        ),
    )
    revHelper.addInstructions(
        0,
        """
            invoke-virtual {p1}, ${vmInfo.getGesturePrefsMethod}
            move-result-object v0
            iget-object v0, v0, ${prefsInfo.prefsClass.type}->${prefsInfo.reverseDoubleTapField}:${prefsInfo.boolPrefType}
            invoke-virtual {v0}, ${prefsInfo.prefGetMethod}
            move-result-object v0
            check-cast v0, Ljava/lang/Boolean;
            invoke-virtual {v0}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v0
            invoke-static {p0, v0}, $EXTENSION_CLASS->effectiveRegion(Ljava/lang/String;Z)Ljava/lang/String;
            move-result-object v0
            return-object v0
        """.trimIndent(),
    )
    gestureHandlerClass.methods.add(revHelper)

    doubleTapMethod.addInstructions(
        regionCmpIdx,
        """
            move-object/from16 v$scratchReg, v$dtVmReg
            invoke-static {v$regionReg, v$scratchReg}, ${gestureHandlerClass.type}->$dtReverseHelperName(Ljava/lang/String;${vmInfo.vmClass.type})Ljava/lang/String;
            move-result-object v$regionReg
        """.trimIndent(),
    )

    // 3) Two-finger tap to skip chapter inside Lnf4;->invokeSuspend
    val dtInsnsUpdated = doubleTapMethod.instructions
    val downFieldPutIdx = dtInsnsUpdated.indexOfFirst {
        it.opcode == Opcode.IPUT_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == doubleTapClass.type &&
            ((it as ReferenceInstruction).reference as FieldReference).name == "b"
    }
    val downReg = (dtInsnsUpdated[downFieldPutIdx] as TwoRegisterInstruction).registerA
    val scopeFieldPutIdx = dtInsnsUpdated.subList(0, downFieldPutIdx).indexOfLast {
        it.opcode == Opcode.IPUT_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == doubleTapClass.type
    }
    val scopeReg = (dtInsnsUpdated[scopeFieldPutIdx] as TwoRegisterInstruction).registerA
    val pointerChangeClass = mutableClassDefBy(
        ((dtInsnsUpdated[downFieldPutIdx] as ReferenceInstruction).reference as FieldReference).type,
    )
    val posField = pointerChangeClass.fields.first { it.type == "J" && it.name == "c" }
    val pressedField = pointerChangeClass.fields.first { it.type == "Z" && it.name == "d" }
    val scopeBoundsField = dtInsnsUpdated.first {
        it.opcode == Opcode.IGET_WIDE &&
            ((it as ReferenceInstruction).reference as FieldReference).let { fr ->
                fr.name == "B" && fr.type == "J"
            }
    }.let { (it as ReferenceInstruction).reference as FieldReference }

    // Helper on GestureHandler to begin, track, and finish two-finger pointer gestures (0 scratch regs in Lnf4)
    val nf4ScopeField = doubleTapClass.fields.first { it.type == "Ljava/lang/Object;" && it.name == "s" }

    val beginHelperName = "mpvrx_beginPointer"
    val beginImpl = MutableMethodImplementation(6)
    beginImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val beginHelper = MutableMethod(
        ImmutableMethod(
            gestureHandlerClass.type,
            beginHelperName,
            listOf(
                ImmutableMethodParameter(doubleTapClass.type, null, "lambda"),
                ImmutableMethodParameter(pointerChangeClass.type, null, "down"),
            ),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            beginImpl,
        ),
    )
    beginHelper.addInstructions(
        0,
        """
            iget-object v0, p0, ${doubleTapClass.type}->${nf4ScopeField.name}:Ljava/lang/Object;
            check-cast v0, ${scopeBoundsField.definingClass}
            iget-wide v1, v0, $scopeBoundsField
            const/16 v0, 0x20
            shr-long v1, v1, v0
            long-to-int v0, v1
            iget-wide v1, p1, $posField
            invoke-static {v1, v2, v0}, $EXTENSION_CLASS->beginPointerGesture(JI)V
            return-void
        """.trimIndent(),
    )
    gestureHandlerClass.methods.add(beginHelper)

    val twoFingerTrackHelperName = "mpvrx_trackPointerEvent"
    val tfTrackImpl = MutableMethodImplementation(8)
    tfTrackImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val tfTrackHelper = MutableMethod(
        ImmutableMethod(
            gestureHandlerClass.type,
            twoFingerTrackHelperName,
            listOf(
                ImmutableMethodParameter(doubleTapClass.type, null, "lambda"),
                ImmutableMethodParameter("Ljava/util/List;", null, "changes"),
            ),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            tfTrackImpl,
        ),
    )
    tfTrackHelper.addInstructions(
        0,
        """
            iget-object v0, p0, ${doubleTapClass.type}->${nf4ScopeField.name}:Ljava/lang/Object;
            check-cast v0, ${scopeBoundsField.definingClass}
            iget-wide v1, v0, $scopeBoundsField
            const/16 v0, 0x20
            shr-long v1, v1, v0
            long-to-int v0, v1

            const/4 v1, 0x0
            const/4 v2, 0x0
            invoke-interface {p1}, Ljava/util/List;->iterator()Ljava/util/Iterator;
            move-result-object v3
            :loop
            invoke-interface {v3}, Ljava/util/Iterator;->hasNext()Z
            move-result v4
            if-eqz v4, :done
            invoke-interface {v3}, Ljava/util/Iterator;->next()Ljava/lang/Object;
            move-result-object v4
            check-cast v4, ${pointerChangeClass.type}
            iget-wide v5, v4, $posField
            invoke-static {v5, v6}, $EXTENSION_CLASS->updatePointerDistance(J)V
            iget-boolean v4, v4, $pressedField
            if-eqz v4, :loop
            add-int/lit8 v1, v1, 0x1
            const/16 v4, 0x20
            shr-long/2addr v5, v4
            long-to-int v4, v5
            invoke-static {v4}, Ljava/lang/Float;->intBitsToFloat(I)F
            move-result v4
            add-float/2addr v2, v4
            goto :loop
            :done
            const/4 v3, 0x2
            if-lt v1, v3, :exit
            int-to-float v3, v1
            div-float/2addr v2, v3
            invoke-static {v1, v2, v0}, $EXTENSION_CLASS->updateTwoFingers(IFI)V
            :exit
            return-void
        """.trimIndent(),
    )
    gestureHandlerClass.methods.add(tfTrackHelper)

    val twoFingerFinishHelperName = "mpvrx_finishTwoFingerGesture"
    val tfFinishImpl = MutableMethodImplementation(8)
    tfFinishImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val tfFinishHelper = MutableMethod(
        ImmutableMethod(
            gestureHandlerClass.type,
            twoFingerFinishHelperName,
            listOf(
                ImmutableMethodParameter(doubleTapClass.type, null, "lambda"),
            ),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            tfFinishImpl,
        ),
    )
    val dtVmField = doubleTapClass.fields.first { it.type == vmInfo.vmClass.type }
    val dtBoolFields = doubleTapClass.fields.filter { it.type == "Z" }
    tfFinishHelper.addInstructions(
        0,
        """
            iget-object v0, p0, ${doubleTapClass.type}->${dtVmField.name}:${vmInfo.vmClass.type}
            invoke-virtual {v0}, ${vmInfo.getGesturePrefsMethod}
            move-result-object v1
            iget-object v2, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.twoFingerSkipField}:${prefsInfo.boolPrefType}
            invoke-virtual {v2}, ${prefsInfo.prefGetMethod}
            move-result-object v2
            check-cast v2, Ljava/lang/Boolean;
            invoke-virtual {v2}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v2

            iget-object v3, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.twoFingerDoubleTapField}:${prefsInfo.boolPrefType}
            invoke-virtual {v3}, ${prefsInfo.prefGetMethod}
            move-result-object v3
            check-cast v3, Ljava/lang/Boolean;
            invoke-virtual {v3}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v3

            iget-object v1, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.reverseDoubleTapField}:${prefsInfo.boolPrefType}
            invoke-virtual {v1}, ${prefsInfo.prefGetMethod}
            move-result-object v1
            check-cast v1, Ljava/lang/Boolean;
            invoke-virtual {v1}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v4

            iget-boolean v5, p0, ${doubleTapClass.type}->${dtBoolFields[0].name}:Z
            iget-boolean v6, p0, ${doubleTapClass.type}->${dtBoolFields[1].name}:Z
            const/4 v7, 0x0
            move v1, v2
            move v2, v3
            move v3, v4
            move v4, v5
            move v5, v6
            move v6, v7
            invoke-static/range {v1 .. v6}, $EXTENSION_CLASS->consumeTwoFingerChapterSkip(ZZZZZZ)I
            move-result v1
            if-eqz v1, :done
            if-lez v1, :back
            const/4 v2, 0x1
            invoke-virtual {v0, v2}, ${vmInfo.vmClass.type}->${vmInfo.skipChapterName}(Z)V
            return-void
            :back
            const/4 v2, 0x0
            invoke-virtual {v0, v2}, ${vmInfo.vmClass.type}->${vmInfo.skipChapterName}(Z)V
            :done
            return-void
        """.trimIndent(),
    )
    gestureHandlerClass.methods.add(tfFinishHelper)

    // Hook beginPointerGesture right after down is stored
    val downObjReg = (dtInsnsUpdated[downFieldPutIdx] as TwoRegisterInstruction).registerB
    doubleTapMethod.addInstructions(
        downFieldPutIdx + 1,
        """
            invoke-static {v$downObjReg, v$downReg}, ${gestureHandlerClass.type}->$beginHelperName(${doubleTapClass.type}${pointerChangeClass.type})V
        """.trimIndent(),
    )

    // Hook trackPointerEvent where event.changes (List) is extracted
    val dtInsns2 = doubleTapMethod.instructions
    val eventChangesGetIdx = dtInsns2.indexOfFirst {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).type == "Ljava/util/List;"
    }
    val changesReg = (dtInsns2[eventChangesGetIdx] as TwoRegisterInstruction).registerA
    doubleTapMethod.addInstructions(
        eventChangesGetIdx + 1,
        """
            invoke-static/range {p0 .. p0}, ${gestureHandlerClass.type}->${twoFingerTrackHelperName}Adapter(${doubleTapClass.type})V
        """.trimIndent(),
    )
    // Wait: we need both p0 and changesReg! Since changesReg is v3 (< 16), let's pass v0? No, v0 might not be p0 in all branches;
    // instead, pass changesReg? We already have `v0` = p0 at line 885, or `invoke-static {v0, v$changesReg}` when `v0` is p0!
    // Let's check: in nf4.smali line 2552, v0 IS still p0 (not overwritten until line 4364)!
    doubleTapMethod.replaceInstruction(
        eventChangesGetIdx + 1,
        "invoke-static {v0, v$changesReg}, ${gestureHandlerClass.type}->$twoFingerTrackHelperName(${doubleTapClass.type}Ljava/util/List;)V",
    )

    // Hook finishTwoFingerGesture right before `tapInProgress = false` (end of finally / completedTap)
    val dtInsns3 = doubleTapMethod.instructions
    val setCompletedIdx = dtInsns3.indexOfLast {
        it.opcode == Opcode.INVOKE_INTERFACE &&
            ((it as ReferenceInstruction).reference as MethodReference).name == "setValue"
    }
    doubleTapMethod.addInstructions(
        setCompletedIdx + 1,
        """
            invoke-static/range {p0 .. p0}, ${gestureHandlerClass.type}->$twoFingerFinishHelperName(${doubleTapClass.type})V
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.patchPreferencesUi(prefsInfo: GesturePrefsInfo) {
    // 1) GesturePreferencesScreen (Lig4;)
    val screenMethod = GesturePreferencesScreenFingerprint.method
    val insns = screenMethod.instructions

    val targetStrIdx = insns.indexOfFirst {
        it.opcode == Opcode.CONST && (it as NarrowLiteralInstruction).narrowLiteral == 0x7f130918
    }
    val centerSubIdx = insns.subList(0, targetStrIdx).indexOfLast {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).definingClass == prefsInfo.prefsClass.type
    }
    val collectCall = (insns.drop(centerSubIdx).first {
        it.opcode == Opcode.INVOKE_STATIC &&
            ((it as ReferenceInstruction).reference as MethodReference).parameterTypes.firstOrNull()?.toString() == prefsInfo.prefBaseClass
    } as ReferenceInstruction).reference as MethodReference

    val switchPrefCallIdx = insns.indices.drop(centerSubIdx).first { idx ->
        insns[idx].opcode == Opcode.INVOKE_STATIC_RANGE &&
            ((insns[idx] as ReferenceInstruction).reference as MethodReference).parameterTypes.size >= 14
    }
    val switchPrefRef = (insns[switchPrefCallIdx] as ReferenceInstruction).reference as MethodReference

    val dividerCall = (insns.drop(switchPrefCallIdx).first {
        it.opcode == Opcode.INVOKE_STATIC &&
            ((it as ReferenceInstruction).reference as MethodReference).parameterTypes.size == 3 &&
            ((it as ReferenceInstruction).reference as MethodReference).returnType == "V"
    } as ReferenceInstruction).reference as MethodReference

    // Find Lm60; (Boolean toggle lambda) instantiated right before switchPrefCallIdx
    val toggleInitIdx = insns.subList(centerSubIdx, switchPrefCallIdx).indexOfLast {
        it.opcode == Opcode.INVOKE_DIRECT &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.name == "<init>" &&
                    mr.parameterTypes.map { p -> p.toString() } == listOf(prefsInfo.prefsClass.type, "B")
            }
    } + centerSubIdx
    val toggleLambdaType = ((insns[toggleInitIdx] as ReferenceInstruction).reference as MethodReference).definingClass
    val toggleLambdaClass = mutableClassDefBy(toggleLambdaType)
    val toggleInvoke = toggleLambdaClass.methods.first {
        it.name == "invoke" && it.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/Object;")
    }
    val toggleSwitchByteField = toggleLambdaClass.fields.first { it.type == "B" }
    val togglePrefsField = toggleLambdaClass.fields.first { it.type == prefsInfo.prefsClass.type }

    toggleInvoke.addInstructions(
        0,
        """
            iget-byte v0, p0, $toggleLambdaType->${toggleSwitchByteField.name}:B
            if-gez v0, :mpvrx_orig_toggle
            check-cast p1, Ljava/lang/Boolean;
            invoke-virtual {p1}, Ljava/lang/Object;->getClass()Ljava/lang/Class;
            iget-object v1, p0, $toggleLambdaType->${togglePrefsField.name}:${prefsInfo.prefsClass.type}
            const/4 v2, -0x1
            if-ne v0, v2, :t_rev
            iget-object v1, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.dontShowSeekbarField}:${prefsInfo.boolPrefType}
            goto :t_set
            :t_rev
            const/4 v2, -0x2
            if-ne v0, v2, :t_tf
            iget-object v1, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.reverseDoubleTapField}:${prefsInfo.boolPrefType}
            goto :t_set
            :t_tf
            const/4 v2, -0x3
            if-ne v0, v2, :t_tfdt
            iget-object v1, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.twoFingerSkipField}:${prefsInfo.boolPrefType}
            goto :t_set
            :t_tfdt
            iget-object v1, v1, ${prefsInfo.prefsClass.type}->${prefsInfo.twoFingerDoubleTapField}:${prefsInfo.boolPrefType}
            :t_set
            invoke-virtual {v1, p1}, ${prefsInfo.prefSetMethod}
            sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
            return-object v0
            :mpvrx_orig_toggle
            nop
        """.trimIndent(),
    )

    // 2) Patch Text Composable lambda (Lmv1;) for custom titles & summaries
    val textLambdaMethod = SwitchPreferenceTextLambdaFingerprint.method
    val textLambdaClass = SwitchPreferenceTextLambdaFingerprint.classDef
    val textSwitchByteField = textLambdaClass.fields.first { it.type == "B" }
    val textCallRef = (textLambdaMethod.instructions.first {
        it.opcode == Opcode.INVOKE_STATIC_RANGE &&
            ((it as ReferenceInstruction).reference as MethodReference).parameterTypes.firstOrNull()?.toString() == "Ljava/lang/String;"
    } as ReferenceInstruction).reference as MethodReference
    val textInsns = textLambdaMethod.instructions
    val retReg = (textInsns.first { it.opcode == Opcode.RETURN_OBJECT } as OneRegisterInstruction).registerA
    val unitType = (textInsns.first {
        it.opcode == Opcode.SGET_OBJECT && (it as OneRegisterInstruction).registerA == retReg
    } as ReferenceInstruction).reference as FieldReference

    // Replace unit in toggleInvoke too (in case Lwtc; is obfuscated Unit)
    toggleInvoke.replaceInstruction(
        toggleInvoke.instructions.indexOfFirst {
            it.opcode == Opcode.SGET_OBJECT &&
                ((it as ReferenceInstruction).reference as FieldReference).definingClass == "Lkotlin/Unit;"
        },
        "sget-object v0, $unitType",
    )

    // Add helper on textLambdaClass to render string with Text(...)
    val composerType = textCallRef.parameterTypes[textCallRef.parameterTypes.size - 4].toString()
    textLambdaMethod.addInstructions(
        0,
        """
            move-object/from16 v0, p0
            iget-byte v0, v0, ${textLambdaClass.type}->${textSwitchByteField.name}:B
            if-gez v0, :mpvrx_orig_text
            move-object/from16 v1, p1
            check-cast v1, $composerType
            const/4 v2, -0x1
            if-ne v0, v2, :tx_2
            const-string v6, "dont_show_seekbar_title"
            goto :tx_draw
            :tx_2
            const/4 v2, -0x2
            if-ne v0, v2, :tx_3
            const-string v6, "dont_show_seekbar_summary"
            goto :tx_draw
            :tx_3
            const/4 v2, -0x3
            if-ne v0, v2, :tx_4
            const-string v6, "reverse_double_tap_title"
            goto :tx_draw
            :tx_4
            const/4 v2, -0x4
            if-ne v0, v2, :tx_5
            const-string v6, "reverse_double_tap_summary"
            goto :tx_draw
            :tx_5
            const/4 v2, -0x5
            if-ne v0, v2, :tx_6
            const-string v6, "two_finger_skip_title"
            goto :tx_draw
            :tx_6
            const/4 v2, -0x6
            if-ne v0, v2, :tx_7
            const-string v6, "two_finger_skip_summary"
            goto :tx_draw
            :tx_7
            const/4 v2, -0x7
            if-ne v0, v2, :tx_8
            const-string v6, "two_finger_double_tap_title"
            goto :tx_draw
            :tx_8
            const-string v6, "two_finger_double_tap_summary"
            :tx_draw
            invoke-static {v6}, $EXTENSION_CLASS->getText(Ljava/lang/String;)Ljava/lang/String;
            move-result-object v6
            const/4 v7, 0x0
            const-wide/16 v8, 0x0
            const-wide/16 v10, 0x0
            const/4 v12, 0x0
            const/4 v13, 0x0
            const/4 v14, 0x0
            const-wide/16 v15, 0x0
            const/16 v17, 0x0
            const/16 v18, 0x0
            const-wide/16 v19, 0x0
            const/16 v21, 0x0
            const/16 v22, 0x0
            const/16 v23, 0x0
            const/16 v24, 0x0
            const/16 v25, 0x0
            const/16 v26, 0x0
            move-object/from16 v27, v1
            const/16 v28, 0x0
            const/16 v29, 0x0
            const v30, 0x3fffe
            invoke-static/range {v6 .. v30}, $textCallRef
            sget-object v0, $unitType
            return-object v0
            :mpvrx_orig_text
            nop
        """.trimIndent(),
    )

    // 3) Insert 4 SwitchPreferences + PreferenceDividers right before centerVerticalSubtitlePositionGesture in GesturePreferencesScreen
    val prefsObjReg = (insns[centerSubIdx] as TwoRegisterInstruction).registerB
    val modifierReg = 21
    val composerReg = 7
    val modifierEmptyField = insns.subList(0, centerSubIdx).last {
        it.opcode == Opcode.SGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).let { fr ->
                fr.name == "a" &&
                    mutableClassDefBy(fr.type).interfaces.contains(switchPrefRef.parameterTypes[9].toString())
            }
    }.let { (it as ReferenceInstruction).reference as FieldReference }

    fun switchPrefBlock(
        prefField: String,
        toggleByte: Int,
        titleByte: Int,
        summaryByte: Int,
    ): String = """
        iget-object v1, v$prefsObjReg, ${prefsInfo.prefsClass.type}->$prefField:${prefsInfo.boolPrefType}
        const/4 v14, 0x0
        invoke-static {v1, v$composerReg, v14}, $collectCall
        move-result-object v1
        invoke-interface {v1}, ${collectCall.returnType}->getValue()Ljava/lang/Object;
        move-result-object v1
        check-cast v1, Ljava/lang/Boolean;
        invoke-virtual {v1}, Ljava/lang/Boolean;->booleanValue()Z
        move-result v12
        new-instance v13, $toggleLambdaType
        const/4 v1, $toggleByte
        invoke-direct {v13, vv$prefsObjReg, v1}, $toggleLambdaType-><init>(${prefsInfo.prefsClass.type}B)V
        new-instance v14, ${textLambdaClass.type}
        const/4 v1, $titleByte
        invoke-direct {v14, v1}, ${textLambdaClass.type}-><init>(B)V
        new-instance v15, ${textLambdaClass.type}
        const/4 v1, $summaryByte
        invoke-direct {v15, v1}, ${textLambdaClass.type}-><init>(B)V
        sget-object v21, $modifierEmptyField
        const/16 v16, 0x0
        const/16 v17, 0x0
        const/16 v18, 0x0
        const/16 v19, 0x0
        const/16 v20, 0x0
        const/16 v22, 0x0
        const/16 v23, 0x0
        const/16 v24, 0x0
        move-object/from16 v25, v$composerReg
        const/16 v26, 0xd80
        const/16 v27, 0x0
        const/16 v28, 0x1dd0
        invoke-static/range {v12 .. v28}, $switchPrefRef
        const/4 v1, 0x0
        const/4 v14, 0x0
        invoke-static {v1, v$composerReg, v14}, $dividerCall
    """.trimIndent().replace("vv$prefsObjReg", "v$prefsObjReg")

    screenMethod.addInstructions(
        centerSubIdx,
        """
            ${switchPrefBlock(prefsInfo.dontShowSeekbarField, -1, -1, -2)}
            ${switchPrefBlock(prefsInfo.reverseDoubleTapField, -2, -3, -4)}
            ${switchPrefBlock(prefsInfo.twoFingerSkipField, -3, -5, -6)}
            if-eqz v12, :mpvrx_skip_tfdt_ui
            ${switchPrefBlock(prefsInfo.twoFingerDoubleTapField, -4, -7, -8)}
            :mpvrx_skip_tfdt_ui
            nop
        """.trimIndent(),
    )

    // 4) SearchablePreferences (Lbka;)
    val searchInit = SearchablePreferencesFingerprint.method
    val searchInsns = searchInit.instructions
    val gesturesIdx = searchInsns.indexOfFirst {
        it.opcode == Opcode.CONST_STRING &&
            ((it as ReferenceInstruction).reference as StringReference).string == "Gestures"
    }
    val addIdx = searchInsns.indices.drop(gesturesIdx).first {
        searchInsns[idxOrZero(it)].opcode == Opcode.INVOKE_VIRTUAL &&
            ((searchInsns[it] as ReferenceInstruction).reference as MethodReference).name == "add"
    }
    val zjaCtor = (searchInsns.subList(gesturesIdx, addIdx).last {
        it.opcode == Opcode.INVOKE_DIRECT_RANGE || it.opcode == Opcode.INVOKE_DIRECT
    } as ReferenceInstruction).reference as MethodReference
    val addCall = searchInsns[addIdx] as FiveRegisterInstruction
    val listReg = addCall.registerC
    val addMethodRef = (searchInsns[addIdx] as ReferenceInstruction).reference as MethodReference
    val zjaType = zjaCtor.definingClass
    val screenObjField = searchInsns.subList(0, gesturesIdx).last {
        it.opcode == Opcode.SGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).name == "INSTANCE"
    }.let { (it as ReferenceInstruction).reference as FieldReference }

    fun addSearchPrefBlock(titleKey: String, keywords: List<String>): String {
        val kwRegs = keywords.mapIndexed { i, kw ->
            """
                const-string v${16 + i}, "$kw"
            """.trimIndent()
        }.joinToString("\n")
        return """
            $kwRegs
            filled-new-array/range {v16 .. v${16 + keywords.size - 1}}, [Ljava/lang/String;
            move-result-object v0
            invoke-static {v0}, Ljava/util/Arrays;->asList([Ljava/lang/Object;)Ljava/util/List;
            move-result-object v52
            const/16 v49, 0x0
            const/16 v50, 0x0
            const-string v0, "$titleKey"
            invoke-static {v0}, $EXTENSION_CLASS->getText(Ljava/lang/String;)Ljava/lang/String;
            move-result-object v51
            const-string v53, "Gestures"
            sget-object v54, $screenObjField
            const/16 v55, 0x0
            const/16 v56, 0x0
            const/16 v57, 0x18b
            new-instance v48, $zjaType
            invoke-direct/range {v48 .. v57}, $zjaCtor
            move-object/from16 v0, v48
            invoke-virtual {v$listReg, v0}, $addMethodRef
        """.trimIndent()
    }

    searchInit.addInstructions(
        addIdx + 1,
        """
            ${addSearchPrefBlock("dont_show_seekbar_title", listOf("double", "tap", "seekbar", "timeline", "seek", "hide"))}
            ${addSearchPrefBlock("reverse_double_tap_title", listOf("reverse", "invert", "double", "tap", "sides"))}
            ${addSearchPrefBlock("two_finger_skip_title", listOf("two finger", "double finger", "chapter", "skip", "tap"))}
        """.trimIndent(),
    )
}

private fun idxOrZero(i: Int): Int = i
