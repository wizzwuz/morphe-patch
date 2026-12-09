package app.morphe.patches.morphe_manager.sort

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ThreeRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val SORT_EXT = "Lapp/morphe/extension/manager/SortExtension;"
private const val SORT_CALLBACK = "Lapp/morphe/extension/manager/SortCallback;"
private const val SORT_CALLBACK2 = "Lapp/morphe/extension/manager/SortCallback2;"
private const val SORT_CALLBACK3 = "Lapp/morphe/extension/manager/SortCallback3;"
private const val BRIDGE_IMPL = "Lapp/morphe/extension/manager/ManagerBridgeImpl;"
private const val EXPERT_DIALOG_KT = "Lapp/morphe/manager/ui/screen/home/ExpertModeDialogKt;"
private const val EXPERT_SELECTION = "Lapp/morphe/manager/ui/screen/home/ExpertPatchSelection;"
private const val EXPERT_ACTIONS = "Lapp/morphe/manager/ui/screen/home/ExpertPatchActions;"
private const val PATCH_SECTION_STATE = "Lapp/morphe/manager/ui/screen/home/PatchSectionState;"
private const val PATCH_BUNDLE_SCOPED = "Lapp/morphe/manager/patcher/patch/PatchBundleInfo\$Scoped;"
private const val PATCH_INFO = "Lapp/morphe/manager/patcher/patch/PatchInfo;"
private const val APP_MENU_KT = "Lapp/morphe/manager/ui/screen/shared/AppMenuKt;"
private const val TITLE_ACTION_KT = "Lapp/morphe/manager/ui/screen/shared/TitleActionKt;"
private const val TITLE_ACTION_STYLE = "Lapp/morphe/manager/ui/screen/shared/TitleActionStyle;"
private const val CONFIRM_DIALOG_KT = "Lapp/morphe/manager/ui/screen/shared/ConfirmDialogKt;"
private const val APP_DIALOG_KT = "Lapp/morphe/manager/ui/screen/shared/AppDialogKt;"
private const val USER_MESSAGES = "Lapp/morphe/manager/ui/screen/shared/UserMessages;"
private const val PATCH_SELECTION_UTILS = "Lapp/morphe/manager/util/PatchSelectionUtils;"
private const val DIALOG_HOST_SCOPE = "Lapp/morphe/manager/ui/screen/shared/DialogHostScope;"
private const val COMPOSER = "Landroidx/compose/runtime/Composer;"
private const val MODIFIER = "Landroidx/compose/ui/Modifier;"
private const val FUNCTION0 = "Lkotlin/jvm/functions/Function0;"
private const val FUNCTION1 = "Lkotlin/jvm/functions/Function1;"
private const val FUNCTION2 = "Lkotlin/jvm/functions/Function2;"
private const val FUNCTION3 = "Lkotlin/jvm/functions/Function3;"

@Suppress("unused")
val customSortOptionsPatch = bytecodePatch(
    name = "advance sort",
    description = "Universal patch adding custom sort and bulk-select dropdown options (Select all, Select none, Show non-selected, New patches) to Morphe Manager.",
    default = false,
) {
    extendWith("extensions/extension.mpe")

    execute {
        val expertDialogClass = mutableClassDefByOrNull(EXPERT_DIALOG_KT)
            ?: throw PatchException("Target APK is not a supported Morphe Manager build (ExpertModeDialogKt missing).")

        if (classDefByOrNull("Lapp/morphe/manager/ui/screen/home/PatchSortMode;") != null) {
            throw PatchException("Target APK already has custom PatchSortMode built in.")
        }

        val resolved = resolveTargetApis()
        wireSortCallback()
        wireManagerBridgeImpl(resolved)
        patchExpertModeDialog(expertDialogClass, resolved)
        patchTitleActionsLambda(expertDialogClass)
        patchBundlePatchList(expertDialogClass)
    }
}

private data class ResolvedApis(
    val pairFirstMethod: Method,
    val pairSecondMethod: Method,
    val patchGetNameMethod: Method,
    val bundleGetUidMethod: Method,
    val setExpandedMethod: Method,
    val getOnSelectAllMethod: Method,
    val getOnDeselectAllMethod: Method,
    val holdsUniversalFieldName: String,
    val hasUniversalToEnableMethod: Method,
    val userMessagesShowMethod: Method,
    val userMessagesShowIsDefault: Boolean,
    val titleActionMethod: Method,
    val titleActionToggleFieldName: String,
    val appDropdownMenuMethod: Method,
    val appDropdownMenuItemMethod: Method,
    val dialogHostMethod: Method,
    val confirmDialogMethod: Method,
    val rememberComposableLambdaMethod: Method,
    val mutableStateOfMethod: Method,
    val mutableStateOfIsDefault: Boolean,
    val stateGetValueMethod: Method,
    val mutableStateSetValueMethod: Method,
    val composerStartRestartGroup: Method,
    val composerShouldExecute: Method?,
    val composerGetSkipping: Method?,
    val composerSkipToGroupEnd: Method,
    val composerEndRestartGroup: Method,
    val composerStartReplaceGroup: Method,
    val composerEndReplaceGroup: Method,
    val composerRememberedValue: Method,
    val composerUpdateRememberedValue: Method,
    val composerChangedInt: Method,
    val composerGetInserting: Method,
    val composerCreateNode: Method,
    val composerUseNode: Method,
    val composerStartReusableNode: Method,
    val composerEndNode: Method,
    val composerGetApplier: Method,
    val composerGetCurrentCompositionLocalMap: Method,
    val composerConsume: Method,
    val composerCompanionGetEmpty: Method,
    val scopeUpdateScopeUpdateScope: Method,
    val localContextMethod: Method,
    val boxMeasurePolicyMethod: Method,
    val compositeKeyHashCodeMethod: Method?,
    val compositeKeyHashMethod: Method?,
    val invalidApplierMethod: Method,
    val materializeModifierMethod: Method,
    val alignTopStartMethod: Method,
    val uiNodeGetConstructor: Method,
    val uiNodeGetSetMeasurePolicy: Method,
    val uiNodeGetSetResolvedCompositionLocals: Method,
    val uiNodeGetSetCompositeKeyHash: Method,
    val uiNodeGetApplyOnDeactivatedNodeAssertion: Method?,
    val uiNodeGetSetModifier: Method,
    val updaterConstructorImpl: Method,
    val updaterSetImpl: Method,
    val updaterReconcileImpl: Method?,
    val iconDropdown: Method,
    val iconDoneAll: Method,
    val iconRemoveDone: Method,
    val iconFilterList: Method,
    val iconNewPatches: Method,
)

private fun BytecodePatchContext.requireClass(type: String): ClassDef =
    classDefByOrNull(type) ?: throw PatchException("Required class not found: $type")

private fun ClassDef.requireMethod(name: String, predicate: (Method) -> Boolean = { true }): Method =
    methods.firstOrNull { it.name == name && predicate(it) }
        ?: throw PatchException("Required method $name not found on $type")

private fun BytecodePatchContext.findIconGetter(vararg iconClassPrefixes: String): Method {
    for (name in iconClassPrefixes) {
        val cls = classDefByOrNull("Lcom/composables/icons/materialsymbols/rounded/${name}Kt;") ?: continue
        val getter = cls.methods.firstOrNull {
            it.name == "get$name" && it.returnType == "Landroidx/compose/ui/graphics/vector/ImageVector;"
        }
        if (getter != null) return getter
    }
    throw PatchException("None of the expected MaterialSymbols icons found: ${iconClassPrefixes.joinToString()}")
}

private fun BytecodePatchContext.resolveTargetApis(): ResolvedApis {
    val pairClass = requireClass("Lkotlin/Pair;")
    val patchInfoClass = requireClass(PATCH_INFO)
    val bundleScopedClass = requireClass(PATCH_BUNDLE_SCOPED)
    val sectionStateClass = requireClass(PATCH_SECTION_STATE)
    val expertActionsClass = requireClass(EXPERT_ACTIONS)
    val expertSelectionClass = requireClass(EXPERT_SELECTION)
    val patchUtilsClass = requireClass(PATCH_SELECTION_UTILS)
    val userMessagesClass = requireClass(USER_MESSAGES)
    val titleActionClass = requireClass(TITLE_ACTION_KT)
    val titleActionStyleClass = requireClass(TITLE_ACTION_STYLE)
    val appMenuClass = requireClass(APP_MENU_KT)
    val appDialogClass = requireClass(APP_DIALOG_KT)
    val confirmDialogClass = requireClass(CONFIRM_DIALOG_KT)
    val composableLambdaKt = requireClass("Landroidx/compose/runtime/internal/ComposableLambdaKt;")
    val snapshotStateKt = requireClass("Landroidx/compose/runtime/SnapshotStateKt;")
    val stateClass = requireClass("Landroidx/compose/runtime/State;")
    val mutableStateClass = requireClass("Landroidx/compose/runtime/MutableState;")
    val composerClass = requireClass(COMPOSER)
    val composerCompanionClass = requireClass("Landroidx/compose/runtime/Composer\$Companion;")
    val scopeUpdateScopeClass = requireClass("Landroidx/compose/runtime/ScopeUpdateScope;")
    val androidLocalsClass = requireClass("Landroidx/compose/ui/platform/AndroidCompositionLocals_androidKt;")
    val boxKtClass = requireClass("Landroidx/compose/foundation/layout/BoxKt;")
    val composablesKtClass = requireClass("Landroidx/compose/runtime/ComposablesKt;")
    val composedModifierKtClass = requireClass("Landroidx/compose/ui/ComposedModifierKt;")
    val alignmentCompanionClass = requireClass("Landroidx/compose/ui/Alignment\$Companion;")
    val uiNodeCompanionClass = requireClass("Landroidx/compose/ui/node/ComposeUiNode\$Companion;")
    val updaterClass = requireClass("Landroidx/compose/runtime/Updater;")

    val holdsUniversalField = expertSelectionClass.fields.firstOrNull {
        it.type == FUNCTION2
    } ?: throw PatchException("holdsUniversalPatches field not found on $EXPERT_SELECTION")

    val userMessagesShowDefault = userMessagesClass.methods.firstOrNull {
        it.name == "show\$default" &&
            it.parameterTypes.size >= 3 &&
            it.parameterTypes[1].toString() == "Ljava/lang/String;"
    }
    val userMessagesShowDirect = userMessagesClass.methods.firstOrNull {
        it.name == "show" &&
            it.parameterTypes.firstOrNull()?.toString() == "Ljava/lang/String;"
    }
    val userMessagesShow = userMessagesShowDefault ?: userMessagesShowDirect
        ?: throw PatchException("UserMessages.show method not found")

    val toggleField = titleActionStyleClass.fields.firstOrNull {
        it.name == "Toggle"
    } ?: titleActionStyleClass.fields.firstOrNull {
        it.type == TITLE_ACTION_STYLE
    } ?: throw PatchException("TitleActionStyle.Toggle field not found")

    val confirmDialogMethod = confirmDialogClass.methods.firstOrNull {
        it.name.startsWith("ConfirmDialog") &&
            it.parameterTypes.firstOrNull()?.toString() == DIALOG_HOST_SCOPE
    } ?: throw PatchException("ConfirmDialog method not found on $CONFIRM_DIALOG_KT")

    val mutableStateDefault = snapshotStateKt.methods.firstOrNull {
        it.name == "mutableStateOf\$default"
    }
    val mutableStateDirect = snapshotStateKt.methods.firstOrNull {
        it.name == "mutableStateOf" && it.parameterTypes.size == 2
    }
    val mutableStateOfMethod = mutableStateDefault ?: mutableStateDirect
        ?: throw PatchException("SnapshotStateKt.mutableStateOf not found")

    return ResolvedApis(
        pairFirstMethod = pairClass.requireMethod("getFirst"),
        pairSecondMethod = pairClass.requireMethod("getSecond"),
        patchGetNameMethod = patchInfoClass.requireMethod("getName"),
        bundleGetUidMethod = bundleScopedClass.requireMethod("getUid"),
        setExpandedMethod = sectionStateClass.requireMethod("setExpanded") { it.parameterTypes.size == 3 },
        getOnSelectAllMethod = expertActionsClass.requireMethod("getOnSelectAll"),
        getOnDeselectAllMethod = expertActionsClass.requireMethod("getOnDeselectAll"),
        holdsUniversalFieldName = holdsUniversalField.name,
        hasUniversalToEnableMethod = patchUtilsClass.requireMethod("hasUniversalToEnable") { it.parameterTypes.size == 2 },
        userMessagesShowMethod = userMessagesShow,
        userMessagesShowIsDefault = userMessagesShowDefault != null,
        titleActionMethod = titleActionClass.requireMethod("TitleAction"),
        titleActionToggleFieldName = toggleField.name,
        appDropdownMenuMethod = appMenuClass.requireMethod("AppDropdownMenu"),
        appDropdownMenuItemMethod = appMenuClass.requireMethod("AppDropdownMenuItem"),
        dialogHostMethod = appDialogClass.requireMethod("DialogHost") {
            it.parameterTypes.map { p -> p.toString() } == listOf("Z", FUNCTION3, COMPOSER, "I")
        },
        confirmDialogMethod = confirmDialogMethod,
        rememberComposableLambdaMethod = composableLambdaKt.requireMethod("rememberComposableLambda") {
            it.parameterTypes.size == 5
        },
        mutableStateOfMethod = mutableStateOfMethod,
        mutableStateOfIsDefault = mutableStateDefault != null,
        stateGetValueMethod = stateClass.requireMethod("getValue"),
        mutableStateSetValueMethod = mutableStateClass.requireMethod("setValue"),
        composerStartRestartGroup = composerClass.requireMethod("startRestartGroup"),
        composerShouldExecute = composerClass.methods.firstOrNull { it.name == "shouldExecute" },
        composerGetSkipping = composerClass.methods.firstOrNull { it.name == "getSkipping" },
        composerSkipToGroupEnd = composerClass.requireMethod("skipToGroupEnd"),
        composerEndRestartGroup = composerClass.requireMethod("endRestartGroup"),
        composerStartReplaceGroup = composerClass.requireMethod("startReplaceGroup"),
        composerEndReplaceGroup = composerClass.requireMethod("endReplaceGroup"),
        composerRememberedValue = composerClass.requireMethod("rememberedValue"),
        composerUpdateRememberedValue = composerClass.requireMethod("updateRememberedValue"),
        composerChangedInt = composerClass.requireMethod("changed") {
            it.parameterTypes.map { p -> p.toString() } == listOf("I")
        },
        composerGetInserting = composerClass.requireMethod("getInserting"),
        composerCreateNode = composerClass.requireMethod("createNode"),
        composerUseNode = composerClass.requireMethod("useNode"),
        composerStartReusableNode = composerClass.requireMethod("startReusableNode"),
        composerEndNode = composerClass.requireMethod("endNode"),
        composerGetApplier = composerClass.requireMethod("getApplier"),
        composerGetCurrentCompositionLocalMap = composerClass.requireMethod("getCurrentCompositionLocalMap"),
        composerConsume = composerClass.requireMethod("consume"),
        composerCompanionGetEmpty = composerCompanionClass.requireMethod("getEmpty"),
        scopeUpdateScopeUpdateScope = scopeUpdateScopeClass.requireMethod("updateScope"),
        localContextMethod = androidLocalsClass.requireMethod("getLocalContext"),
        boxMeasurePolicyMethod = boxKtClass.requireMethod("maybeCachedBoxMeasurePolicy"),
        compositeKeyHashCodeMethod = composablesKtClass.methods.firstOrNull { it.name == "getCurrentCompositeKeyHashCode" },
        compositeKeyHashMethod = composablesKtClass.methods.firstOrNull { it.name == "getCurrentCompositeKeyHash" },
        invalidApplierMethod = composablesKtClass.requireMethod("invalidApplier"),
        materializeModifierMethod = composedModifierKtClass.requireMethod("materializeModifier"),
        alignTopStartMethod = alignmentCompanionClass.requireMethod("getTopStart"),
        uiNodeGetConstructor = uiNodeCompanionClass.requireMethod("getConstructor"),
        uiNodeGetSetMeasurePolicy = uiNodeCompanionClass.requireMethod("getSetMeasurePolicy"),
        uiNodeGetSetResolvedCompositionLocals = uiNodeCompanionClass.requireMethod("getSetResolvedCompositionLocals"),
        uiNodeGetSetCompositeKeyHash = uiNodeCompanionClass.requireMethod("getSetCompositeKeyHash"),
        uiNodeGetApplyOnDeactivatedNodeAssertion = uiNodeCompanionClass.methods.firstOrNull {
            it.name == "getApplyOnDeactivatedNodeAssertion"
        },
        uiNodeGetSetModifier = uiNodeCompanionClass.requireMethod("getSetModifier"),
        updaterConstructorImpl = updaterClass.requireMethod("constructor-impl"),
        updaterSetImpl = updaterClass.requireMethod("set-impl"),
        updaterReconcileImpl = updaterClass.methods.firstOrNull { it.name == "reconcile-impl" },
        iconDropdown = findIconGetter("Arrow_drop_down", "Sort", "More_vert", "Filter_alt"),
        iconDoneAll = findIconGetter("Done_all", "Checklist", "Check"),
        iconRemoveDone = findIconGetter("Remove_done", "Close", "Delete_sweep"),
        iconFilterList = findIconGetter("Filter_list", "Sort", "Filter_alt"),
        iconNewPatches = findIconGetter("Auto_fix_high", "Auto_awesome", "Star"),
    )
}

private fun BytecodePatchContext.wireSortCallback() {
    fun wireSingleArity(classType: String, iface: String, params: List<String>, regCount: Int, smali: String) {
        val cbClass = mutableClassDefBy(classType)
        if (!cbClass.interfaces.contains(iface)) {
            cbClass.interfaces.add(iface)
        }
        val impl = MutableMethodImplementation(regCount)
        impl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
        val m = MutableMethod(
            ImmutableMethod(
                classType,
                "invoke",
                params.mapIndexed { i, t -> ImmutableMethodParameter(t, null, "p$i") },
                "Ljava/lang/Object;",
                AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
                null,
                null,
                impl,
            ),
        )
        m.addInstructions(0, smali.trimIndent())
        m.implementation!!.removeInstruction(m.implementation!!.instructions.size - 1)
        cbClass.methods.add(m)
    }

    wireSingleArity(
        SORT_CALLBACK,
        FUNCTION0,
        emptyList(),
        2,
        """
            iget v0, p0, $SORT_CALLBACK->kind:I
            invoke-static {v0}, $SORT_EXT->onAction(I)V
            sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
            return-object v0
        """,
    )

    wireSingleArity(
        SORT_CALLBACK2,
        FUNCTION2,
        listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
        4,
        """
            check-cast p2, Ljava/lang/Integer;
            invoke-virtual {p2}, Ljava/lang/Integer;->intValue()I
            move-result v0
            invoke-static {p1, v0}, $SORT_EXT->renderSortDropdown(Ljava/lang/Object;I)V
            sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
            return-object v0
        """,
    )

    wireSingleArity(
        SORT_CALLBACK3,
        FUNCTION3,
        listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
        6,
        """
            iget v0, p0, $SORT_CALLBACK3->kind:I
            check-cast p3, Ljava/lang/Integer;
            invoke-virtual {p3}, Ljava/lang/Integer;->intValue()I
            move-result v1
            invoke-static {v0, p1, p2, v1}, $SORT_EXT->invokeContentLambda(ILjava/lang/Object;Ljava/lang/Object;I)V
            sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
            return-object v0
        """,
    )
}

private fun MutableClass.replaceBridgeMethod(
    name: String,
    params: List<String>,
    returnType: String,
    registerCount: Int,
    smali: String,
) {
    val existing = methods.firstOrNull {
        it.name == name && it.parameterTypes.map { p -> p.toString() } == params
    } ?: throw PatchException("Bridge method $name($params) not found on $type")

    methods.remove(existing)
    val impl = MutableMethodImplementation(registerCount)
    impl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
    val replacement = MutableMethod(
        ImmutableMethod(
            type,
            name,
            existing.parameters,
            returnType,
            existing.accessFlags,
            null,
            null,
            impl,
        ),
    )
    replacement.addInstructions(0, smali.trimIndent())
    replacement.implementation!!.removeInstruction(replacement.implementation!!.instructions.size - 1)
    methods.add(replacement)
}

private fun BytecodePatchContext.wireManagerBridgeImpl(apis: ResolvedApis) {
    val bridge = mutableClassDefBy(BRIDGE_IMPL)

    bridge.replaceBridgeMethod(
        "getPatchName",
        listOf("Ljava/lang/Object;"),
        "Ljava/lang/String;",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, Lkotlin/Pair;
            invoke-virtual {v0}, ${apis.pairFirstMethod}
            move-result-object v0
            check-cast v0, $PATCH_INFO
            invoke-virtual {v0}, ${apis.patchGetNameMethod}
            move-result-object v0
            return-object v0
        """,
    )

    bridge.replaceBridgeMethod(
        "isPatchEnabled",
        listOf("Ljava/lang/Object;"),
        "Z",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, Lkotlin/Pair;
            invoke-virtual {v0}, ${apis.pairSecondMethod}
            move-result-object v0
            check-cast v0, Ljava/lang/Boolean;
            invoke-virtual {v0}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v0
            return v0
        """,
    )

    bridge.replaceBridgeMethod(
        "getBundleUid",
        listOf("Ljava/lang/Object;"),
        "I",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, $PATCH_BUNDLE_SCOPED
            invoke-virtual {v0}, ${apis.bundleGetUidMethod}
            move-result v0
            return v0
        """,
    )

    bridge.replaceBridgeMethod(
        "holdsUniversal",
        listOf("Ljava/lang/Object;", "I", "Ljava/lang/Object;"),
        "Z",
        7,
        """
            move-object/from16 v0, p1
            check-cast v0, $FUNCTION2
            move/from16 v1, p2
            invoke-static {v1}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v1
            move-object/from16 v2, p3
            invoke-interface {v0, v1, v2}, $FUNCTION2->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v0
            check-cast v0, Ljava/lang/Boolean;
            invoke-virtual {v0}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v0
            return v0
        """,
    )

    bridge.replaceBridgeMethod(
        "hasUniversalToEnable",
        listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
        "Z",
        6,
        """
            sget-object v0, $PATCH_SELECTION_UTILS->INSTANCE:$PATCH_SELECTION_UTILS
            move-object/from16 v1, p1
            check-cast v1, Ljava/util/List;
            move-object/from16 v2, p2
            check-cast v2, $FUNCTION1
            invoke-virtual {v0, v1, v2}, ${apis.hasUniversalToEnableMethod}
            move-result v0
            return v0
        """,
    )

    bridge.replaceBridgeMethod(
        "expandUniversal",
        listOf("Ljava/lang/Object;", "I"),
        "V",
        8,
        """
            move-object/from16 v0, p1
            check-cast v0, $PATCH_SECTION_STATE
            move/from16 v1, p2
            invoke-static {v1}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v1
            const-string v2, "universal"
            const/4 v3, 0x1
            invoke-virtual {v0, v1, v2, v3}, ${apis.setExpandedMethod}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "selectAll",
        listOf("Ljava/lang/Object;", "I", "Ljava/lang/Object;"),
        "V",
        7,
        """
            move-object/from16 v0, p1
            check-cast v0, $EXPERT_ACTIONS
            invoke-virtual {v0}, ${apis.getOnSelectAllMethod}
            move-result-object v0
            move/from16 v1, p2
            invoke-static {v1}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v1
            move-object/from16 v2, p3
            invoke-interface {v0, v1, v2}, $FUNCTION2->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "deselectAll",
        listOf("Ljava/lang/Object;", "I", "Ljava/lang/Object;"),
        "V",
        7,
        """
            move-object/from16 v0, p1
            check-cast v0, $EXPERT_ACTIONS
            invoke-virtual {v0}, ${apis.getOnDeselectAllMethod}
            move-result-object v0
            move/from16 v1, p2
            invoke-static {v1}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v1
            move-object/from16 v2, p3
            invoke-interface {v0, v1, v2}, $FUNCTION2->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            return-void
        """,
    )

    val showSmali = if (apis.userMessagesShowIsDefault) {
        """
            move-object/from16 v0, p1
            check-cast v0, $USER_MESSAGES
            move-object/from16 v1, p2
            const/4 v2, 0x0
            const/4 v3, 0x0
            const/4 v4, 0x6
            const/4 v5, 0x0
            invoke-static/range {v0 .. v5}, ${apis.userMessagesShowMethod}
            return-void
        """
    } else {
        """
            move-object/from16 v0, p1
            check-cast v0, $USER_MESSAGES
            move-object/from16 v1, p2
            const/4 v2, 0x0
            const/4 v3, 0x0
            invoke-virtual {v0, v1, v2, v3}, ${apis.userMessagesShowMethod}
            return-void
        """
    }
    bridge.replaceBridgeMethod(
        "showMessage",
        listOf("Ljava/lang/Object;", "Ljava/lang/String;"),
        "V",
        9,
        showSmali,
    )

    bridge.replaceBridgeMethod(
        "startRestartGroup",
        listOf("Ljava/lang/Object;", "I"),
        "Ljava/lang/Object;",
        5,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            move/from16 v1, p2
            invoke-interface {v0, v1}, ${apis.composerStartRestartGroup}
            move-result-object v0
            return-object v0
        """,
    )

    val shouldExecuteSmali = if (apis.composerShouldExecute != null) {
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            move/from16 v1, p2
            move/from16 v2, p3
            invoke-interface {v0, v1, v2}, ${apis.composerShouldExecute}
            move-result v0
            return v0
        """
    } else if (apis.composerGetSkipping != null) {
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-interface {v0}, ${apis.composerGetSkipping}
            move-result v0
            if-eqz v0, :exec_yes
            move/from16 v0, p2
            if-eqz v0, :exec_no
            :exec_yes
            const/4 v0, 0x1
            return v0
            :exec_no
            const/4 v0, 0x0
            return v0
        """
    } else {
        """
            const/4 v0, 0x1
            return v0
        """
    }
    bridge.replaceBridgeMethod(
        "shouldExecute",
        listOf("Ljava/lang/Object;", "Z", "I"),
        "Z",
        7,
        shouldExecuteSmali,
    )

    bridge.replaceBridgeMethod(
        "skipToGroupEnd",
        listOf("Ljava/lang/Object;"),
        "V",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-interface {v0}, ${apis.composerSkipToGroupEnd}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "endRestartGroup",
        listOf("Ljava/lang/Object;", "I"),
        "V",
        6,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-interface {v0}, ${apis.composerEndRestartGroup}
            move-result-object v0
            if-eqz v0, :done
            new-instance v1, $SORT_CALLBACK2
            move/from16 v2, p2
            invoke-direct {v1, v2}, $SORT_CALLBACK2-><init>(I)V
            invoke-interface {v0, v1}, ${apis.scopeUpdateScopeUpdateScope}
            :done
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "startReplaceGroup",
        listOf("Ljava/lang/Object;", "I"),
        "V",
        5,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            move/from16 v1, p2
            invoke-interface {v0, v1}, ${apis.composerStartReplaceGroup}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "endReplaceGroup",
        listOf("Ljava/lang/Object;"),
        "V",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-interface {v0}, ${apis.composerEndReplaceGroup}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "rememberedValue",
        listOf("Ljava/lang/Object;"),
        "Ljava/lang/Object;",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-interface {v0}, ${apis.composerRememberedValue}
            move-result-object v0
            return-object v0
        """,
    )

    bridge.replaceBridgeMethod(
        "updateRememberedValue",
        listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
        "V",
        5,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            move-object/from16 v1, p2
            invoke-interface {v0, v1}, ${apis.composerUpdateRememberedValue}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "composerEmpty",
        emptyList(),
        "Ljava/lang/Object;",
        2,
        """
            sget-object v0, Landroidx/compose/runtime/Composer;->Companion:Landroidx/compose/runtime/Composer${'$'}Companion;
            invoke-virtual {v0}, ${apis.composerCompanionGetEmpty}
            move-result-object v0
            return-object v0
        """,
    )

    bridge.replaceBridgeMethod(
        "composerChangedInt",
        listOf("Ljava/lang/Object;", "I"),
        "Z",
        5,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            move/from16 v1, p2
            invoke-interface {v0, v1}, ${apis.composerChangedInt}
            move-result v0
            return v0
        """,
    )

    val createStateSmali = if (apis.mutableStateOfIsDefault) {
        """
            move-object/from16 v0, p1
            const/4 v1, 0x0
            const/4 v2, 0x2
            const/4 v3, 0x0
            invoke-static {v0, v1, v2, v3}, ${apis.mutableStateOfMethod}
            move-result-object v0
            return-object v0
        """
    } else {
        """
            move-object/from16 v0, p1
            const/4 v1, 0x0
            invoke-static {v0, v1}, ${apis.mutableStateOfMethod}
            move-result-object v0
            return-object v0
        """
    }
    bridge.replaceBridgeMethod(
        "createMutableState",
        listOf("Ljava/lang/Object;"),
        "Ljava/lang/Object;",
        6,
        createStateSmali,
    )

    bridge.replaceBridgeMethod(
        "getStateValue",
        listOf("Ljava/lang/Object;"),
        "Ljava/lang/Object;",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, Landroidx/compose/runtime/State;
            invoke-interface {v0}, ${apis.stateGetValueMethod}
            move-result-object v0
            return-object v0
        """,
    )

    bridge.replaceBridgeMethod(
        "setStateValue",
        listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
        "V",
        5,
        """
            move-object/from16 v0, p1
            check-cast v0, Landroidx/compose/runtime/MutableState;
            move-object/from16 v1, p2
            invoke-interface {v0, v1}, ${apis.mutableStateSetValueMethod}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "getContext",
        listOf("Ljava/lang/Object;"),
        "Landroid/content/Context;",
        4,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-static {}, ${apis.localContextMethod}
            move-result-object v1
            check-cast v1, Landroidx/compose/runtime/CompositionLocal;
            invoke-interface {v0, v1}, ${apis.composerConsume}
            move-result-object v0
            check-cast v0, Landroid/content/Context;
            return-object v0
        """,
    )

    val hashCodeSmali = if (apis.compositeKeyHashCodeMethod != null) {
        """
            const/4 v1, 0x0
            invoke-static {v2, v1}, ${apis.compositeKeyHashCodeMethod}
            move-result-wide v3
            invoke-static {v3, v4}, Ljava/lang/Long;->hashCode(J)I
            move-result v3
        """
    } else if (apis.compositeKeyHashMethod != null) {
        """
            const/4 v1, 0x0
            invoke-static {v2, v1}, ${apis.compositeKeyHashMethod}
            move-result v3
        """
    } else {
        throw PatchException("Neither getCurrentCompositeKeyHashCode nor getCurrentCompositeKeyHash found")
    }

    val reconcileSmali = if (apis.uiNodeGetApplyOnDeactivatedNodeAssertion != null && apis.updaterReconcileImpl != null) {
        """
            invoke-virtual {v6}, ${apis.uiNodeGetApplyOnDeactivatedNodeAssertion}
            move-result-object v8
            invoke-static {v7, v8}, ${apis.updaterReconcileImpl}
        """
    } else {
        ""
    }

    bridge.replaceBridgeMethod(
        "startBox",
        listOf("Ljava/lang/Object;"),
        "V",
        11,
        """
            sget-object v0, Landroidx/compose/ui/Alignment;->Companion:Landroidx/compose/ui/Alignment${'$'}Companion;
            invoke-virtual {v0}, ${apis.alignTopStartMethod}
            move-result-object v0
            const/4 v1, 0x0
            invoke-static {v0, v1}, ${apis.boxMeasurePolicyMethod}
            move-result-object v0
            move-object/from16 v2, p1
            check-cast v2, $COMPOSER
            $hashCodeSmali
            invoke-interface {v2}, ${apis.composerGetCurrentCompositionLocalMap}
            move-result-object v4
            sget-object v5, Landroidx/compose/ui/Modifier;->Companion:Landroidx/compose/ui/Modifier${'$'}Companion;
            invoke-static {v2, v5}, ${apis.materializeModifierMethod}
            move-result-object v5
            sget-object v6, Landroidx/compose/ui/node/ComposeUiNode;->Companion:Landroidx/compose/ui/node/ComposeUiNode${'$'}Companion;
            invoke-virtual {v6}, ${apis.uiNodeGetConstructor}
            move-result-object v7
            invoke-interface {v2}, ${apis.composerGetApplier}
            move-result-object v8
            if-nez v8, :has_applier
            invoke-static {}, ${apis.invalidApplierMethod}
            :has_applier
            invoke-interface {v2}, ${apis.composerStartReusableNode}
            invoke-interface {v2}, ${apis.composerGetInserting}
            move-result v8
            if-eqz v8, :use_node
            invoke-interface {v2, v7}, ${apis.composerCreateNode}
            goto :node_ready
            :use_node
            invoke-interface {v2}, ${apis.composerUseNode}
            :node_ready
            invoke-static {v2}, ${apis.updaterConstructorImpl}
            move-result-object v7
            invoke-virtual {v6}, ${apis.uiNodeGetSetMeasurePolicy}
            move-result-object v8
            invoke-static {v7, v0, v8}, ${apis.updaterSetImpl}
            invoke-virtual {v6}, ${apis.uiNodeGetSetResolvedCompositionLocals}
            move-result-object v8
            invoke-static {v7, v4, v8}, ${apis.updaterSetImpl}
            invoke-static {v3}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v3
            invoke-virtual {v6}, ${apis.uiNodeGetSetCompositeKeyHash}
            move-result-object v8
            invoke-static {v7, v3, v8}, ${apis.updaterSetImpl}
            $reconcileSmali
            invoke-virtual {v6}, ${apis.uiNodeGetSetModifier}
            move-result-object v8
            invoke-static {v7, v5, v8}, ${apis.updaterSetImpl}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "endBox",
        listOf("Ljava/lang/Object;"),
        "V",
        3,
        """
            move-object/from16 v0, p1
            check-cast v0, $COMPOSER
            invoke-interface {v0}, ${apis.composerEndNode}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "renderTitleAction",
        listOf("Ljava/lang/Object;", "Ljava/lang/String;", "I", "Z", "Z"),
        "V",
        18,
        """
            sget-object v0, Lcom/composables/icons/materialsymbols/MaterialSymbols${'$'}Rounded;->INSTANCE:Lcom/composables/icons/materialsymbols/MaterialSymbols${'$'}Rounded;
            invoke-static {v0}, ${apis.iconDropdown}
            move-result-object v0
            move-object/from16 v1, p2
            new-instance v2, $SORT_CALLBACK
            move/from16 v3, p3
            invoke-direct {v2, v3}, $SORT_CALLBACK-><init>(I)V
            sget-object v3, Landroidx/compose/ui/Modifier;->Companion:Landroidx/compose/ui/Modifier${'$'}Companion;
            sget-object v4, $TITLE_ACTION_STYLE->${apis.titleActionToggleFieldName}:$TITLE_ACTION_STYLE
            move/from16 v5, p4
            move/from16 v6, p5
            const/4 v7, 0x1
            move-object/from16 v8, p1
            check-cast v8, $COMPOSER
            const/4 v9, 0x0
            const/4 v10, 0x0
            invoke-static/range {v0 .. v10}, ${apis.titleActionMethod}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "renderDropdownMenu",
        listOf("Ljava/lang/Object;", "Z", "I", "I"),
        "V",
        13,
        """
            move-object/from16 v4, p1
            check-cast v4, $COMPOSER
            new-instance v0, $SORT_CALLBACK3
            move/from16 v1, p4
            invoke-direct {v0, v1}, $SORT_CALLBACK3-><init>(I)V
            const v1, 0x534f5256
            const/4 v2, 0x1
            const/16 v3, 0x36
            invoke-static {v1, v2, v0, v4, v3}, ${apis.rememberComposableLambdaMethod}
            move-result-object v3
            move/from16 v0, p2
            new-instance v1, $SORT_CALLBACK
            move/from16 v2, p3
            invoke-direct {v1, v2}, $SORT_CALLBACK-><init>(I)V
            sget-object v2, Landroidx/compose/ui/Modifier;->Companion:Landroidx/compose/ui/Modifier${'$'}Companion;
            const/4 v5, 0x0
            const/4 v6, 0x0
            invoke-static/range {v0 .. v6}, ${apis.appDropdownMenuMethod}
            return-void
        """,
    )

    // Build AppDropdownMenuItem dynamically based on parameterTypes in target APK
    val menuItemParams = apis.appDropdownMenuItemMethod.parameterTypes.map { it.toString() }
    val iconReg = menuItemParams.size
    val tmpMenuReg1 = menuItemParams.size + 1
    val tmpMenuReg2 = menuItemParams.size + 2
    val menuItemArgSetup = buildString {
        var boolIdx = 0
        menuItemParams.forEachIndexed { idx, pType ->
            when (pType) {
                "Ljava/lang/String;" -> {
                    if (idx == 0) {
                        appendLine("move-object/from16 v$idx, p2")
                    } else {
                        appendLine("const/4 v$idx, 0x0")
                    }
                }
                FUNCTION0 -> {
                    appendLine("new-instance v$tmpMenuReg1, $SORT_CALLBACK")
                    appendLine("move/from16 v$tmpMenuReg2, p3")
                    appendLine("invoke-direct/range {v$tmpMenuReg1 .. v$tmpMenuReg2}, $SORT_CALLBACK-><init>(I)V")
                    appendLine("move-object/from16 v$idx, v$tmpMenuReg1")
                }
                MODIFIER -> {
                    appendLine("sget-object v$idx, Landroidx/compose/ui/Modifier;->Companion:Landroidx/compose/ui/Modifier${'$'}Companion;")
                }
                "Z" -> {
                    if (boolIdx == 0) {
                        appendLine("move/from16 v$idx, p4")
                    } else {
                        appendLine("const/4 v$idx, 0x0")
                    }
                    boolIdx++
                }
                "Landroidx/compose/ui/graphics/vector/ImageVector;" -> {
                    appendLine("move-object/from16 v$idx, v$iconReg")
                }
                FUNCTION2 -> {
                    appendLine("const/4 v$idx, 0x0")
                }
                COMPOSER -> {
                    appendLine("move-object/from16 v$idx, p1")
                    appendLine("check-cast v$idx, $COMPOSER")
                }
                "I" -> {
                    appendLine("const/4 v$idx, 0x0")
                }
                else -> {
                    appendLine("const/4 v$idx, 0x0")
                }
            }
        }
    }
    val menuItemEndReg = menuItemParams.size - 1
    bridge.replaceBridgeMethod(
        "renderMenuItem",
        listOf("Ljava/lang/Object;", "Ljava/lang/String;", "I", "Z", "I"),
        "V",
        menuItemParams.size + 10,
        """
            sget-object v$iconReg, Lcom/composables/icons/materialsymbols/MaterialSymbols${'$'}Rounded;->INSTANCE:Lcom/composables/icons/materialsymbols/MaterialSymbols${'$'}Rounded;
            move/from16 v$tmpMenuReg1, p5
            const/4 v$tmpMenuReg2, 0x1
            if-ne v$tmpMenuReg1, v$tmpMenuReg2, :chk_2
            invoke-static/range {v$iconReg .. v$iconReg}, ${apis.iconDoneAll}
            move-result-object v$iconReg
            goto :icon_ready
            :chk_2
            const/4 v$tmpMenuReg2, 0x2
            if-ne v$tmpMenuReg1, v$tmpMenuReg2, :chk_3
            invoke-static/range {v$iconReg .. v$iconReg}, ${apis.iconRemoveDone}
            move-result-object v$iconReg
            goto :icon_ready
            :chk_3
            const/4 v$tmpMenuReg2, 0x3
            if-ne v$tmpMenuReg1, v$tmpMenuReg2, :chk_4
            invoke-static/range {v$iconReg .. v$iconReg}, ${apis.iconFilterList}
            move-result-object v$iconReg
            goto :icon_ready
            :chk_4
            invoke-static/range {v$iconReg .. v$iconReg}, ${apis.iconNewPatches}
            move-result-object v$iconReg
            :icon_ready
            $menuItemArgSetup
            invoke-static/range {v0 .. v$menuItemEndReg}, ${apis.appDropdownMenuItemMethod}
            return-void
        """,
    )

    bridge.replaceBridgeMethod(
        "renderDialogHost",
        listOf("Ljava/lang/Object;", "Z", "I"),
        "V",
        10,
        """
            move-object/from16 v2, p1
            check-cast v2, $COMPOSER
            new-instance v0, $SORT_CALLBACK3
            move/from16 v1, p3
            invoke-direct {v0, v1}, $SORT_CALLBACK3-><init>(I)V
            const v1, 0x534f5257
            const/4 v3, 0x1
            const/16 v4, 0x36
            invoke-static {v1, v3, v0, v2, v4}, ${apis.rememberComposableLambdaMethod}
            move-result-object v1
            move/from16 v0, p2
            const/16 v3, 0x30
            invoke-static {v0, v1, v2, v3}, ${apis.dialogHostMethod}
            return-void
        """,
    )

    val confirmParams = apis.confirmDialogMethod.parameterTypes.map { it.toString() }
    val paramCountBeforeComposer = confirmParams.indexOf(COMPOSER)
    val confirmTmpReg = confirmParams.size
    val confirmTmpReg2 = confirmParams.size + 1
    var defaultMask = 0
    for (idx in 7 until paramCountBeforeComposer) {
        defaultMask = defaultMask or (1 shl (idx - 1))
    }
    val confirmArgSetup = buildString {
        var strIdx = 0
        var fn0Idx = 0
        confirmParams.forEachIndexed { idx, pType ->
            when (pType) {
                DIALOG_HOST_SCOPE -> {
                    appendLine("move-object/from16 v$idx, p1")
                    appendLine("check-cast v$idx, $DIALOG_HOST_SCOPE")
                }
                "Ljava/lang/String;" -> {
                    when (strIdx) {
                        0 -> appendLine("move-object/from16 v$idx, p3") // title
                        1 -> appendLine("move-object/from16 v$idx, p5") // primaryText (Enable)
                        else -> appendLine("const/4 v$idx, 0x0")
                    }
                    strIdx++
                }
                FUNCTION0 -> {
                    val regAction = if (fn0Idx == 0) "p6" else "p7"
                    appendLine("new-instance v$confirmTmpReg, $SORT_CALLBACK")
                    appendLine("move/from16 v$confirmTmpReg2, $regAction")
                    appendLine("invoke-direct/range {v$confirmTmpReg .. v$confirmTmpReg2}, $SORT_CALLBACK-><init>(I)V")
                    appendLine("move-object/from16 v$idx, v$confirmTmpReg")
                    fn0Idx++
                }
                "Ljava/lang/CharSequence;" -> {
                    appendLine("move-object/from16 v$idx, p4") // message
                }
                "Z" -> {
                    appendLine("const/4 v$idx, 0x0") // isPrimaryDestructive = false
                }
                COMPOSER -> {
                    appendLine("move-object/from16 v$idx, p2")
                    appendLine("check-cast v$idx, $COMPOSER")
                }
                "I" -> {
                    if (idx == confirmParams.lastIndex) {
                        appendLine("const v$idx, 0x${defaultMask.toString(16)}")
                    } else {
                        appendLine("const/4 v$idx, 0x0")
                    }
                }
                else -> {
                    appendLine("const/4 v$idx, 0x0")
                }
            }
        }
    }
    val confirmEndReg = confirmParams.size - 1
    bridge.replaceBridgeMethod(
        "renderConfirmDialog",
        listOf(
            "Ljava/lang/Object;",
            "Ljava/lang/Object;",
            "Ljava/lang/String;",
            "Ljava/lang/String;",
            "Ljava/lang/String;",
            "I",
            "I",
        ),
        "V",
        confirmParams.size + 10,
        """
            $confirmArgSetup
            invoke-static/range {v0 .. v$confirmEndReg}, ${apis.confirmDialogMethod}
            return-void
        """,
    )
}

private fun BytecodePatchContext.patchExpertModeDialog(
    expertDialogClass: MutableClass,
    apis: ResolvedApis,
) {
    val dialogMethod = expertDialogClass.methods.firstOrNull {
        it.name == "ExpertModeDialog" &&
            it.parameterTypes.map { p -> p.toString() }.contains(EXPERT_SELECTION)
    } ?: throw PatchException("ExpertModeDialog method not found")

    val insns = dialogMethod.instructions
    val listDialogIdx = insns.indexOfFirst {
        (it.opcode == Opcode.INVOKE_STATIC_RANGE || it.opcode == Opcode.INVOKE_STATIC) &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == "Lapp/morphe/manager/ui/screen/shared/ListDialogKt;" &&
                    mr.name.startsWith("ListDialog")
            }
    }
    if (listDialogIdx < 0) throw PatchException("ListDialog call not found in ExpertModeDialog")

    // Find the content lambda construction right before ListDialog
    val contentInitIdx = insns.subList(0, listDialogIdx).indexOfLast { insn ->
        if (insn.opcode != Opcode.INVOKE_DIRECT_RANGE && insn.opcode != Opcode.INVOKE_DIRECT) {
            return@indexOfLast false
        }
        val mr = (insn as ReferenceInstruction).reference as MethodReference
        if (mr.name != "<init>") return@indexOfLast false
        val pTypes = mr.parameterTypes.map { it.toString() }
        pTypes.contains(PATCH_BUNDLE_SCOPED) &&
            pTypes.contains(PATCH_SECTION_STATE) &&
            pTypes.contains(EXPERT_ACTIONS) &&
            pTypes.contains(FUNCTION1) &&
            pTypes.any { it == "Ljava/util/Map;" }
    }
    if (contentInitIdx < 0) throw PatchException("Content lambda constructor not found in ExpertModeDialog")

    val contentInitInsn = insns[contentInitIdx]
    val contentInitRef = (contentInitInsn as ReferenceInstruction).reference as MethodReference
    val lambda13Reg = if (contentInitInsn is RegisterRangeInstruction) {
        contentInitInsn.startRegister
    } else {
        (contentInitInsn as FiveRegisterInstruction).registerC
    }
    val lambda13Class = classDefByOrNull(contentInitRef.definingClass)
        ?: throw PatchException("Content lambda class ${contentInitRef.definingClass} not found")

    // Find the Composer register passed to rememberComposableLambda right after contentInitIdx
    val rememberLambdaIdx = insns.indices.drop(contentInitIdx).first { idx ->
        insns[idx].opcode == Opcode.INVOKE_STATIC &&
            ((insns[idx] as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == "Landroidx/compose/runtime/internal/ComposableLambdaKt;" &&
                    mr.name == "rememberComposableLambda"
            }
    }
    val composerReg = (insns[rememberLambdaIdx] as FiveRegisterInstruction).registerF

    // Compute ExpertPatchSelection parameter register
    val impl = dialogMethod.implementation ?: throw PatchException("ExpertModeDialog has no implementation")
    val paramTypes = dialogMethod.parameterTypes.map { it.toString() }
    val totalParamRegs = paramTypes.sumOf { if (it == "J" || it == "D") 2 else 1 }
    val pStart = impl.registerCount - totalParamRegs
    var selectionReg = pStart
    for (pType in paramTypes) {
        if (pType == EXPERT_SELECTION) break
        selectionReg += if (pType == "J" || pType == "D") 2 else 1
    }

    // Generate helper methods on ExpertModeDialogKt to unpack Lambda13 & ExpertPatchSelection safely
    val bundleField = lambda13Class.fields.firstOrNull { it.type == PATCH_BUNDLE_SCOPED }
        ?: throw PatchException("headBundle field missing on ${lambda13Class.type}")

    // Lambda13 has two Map fields (filteredPatchesByUid before PatchSectionState, and pageListStates after).
    // Resolve the exact field assigned from the first Map parameter in Lambda13.<init>.
    val initMethod = lambda13Class.methods.firstOrNull {
        it.name == "<init>" && it.parameterTypes.size == contentInitRef.parameterTypes.size
    } ?: throw PatchException("Constructor missing on ${lambda13Class.type}")
    val initImpl = initMethod.implementation ?: throw PatchException("Constructor has no implementation on ${lambda13Class.type}")
    val initParamTypes = initMethod.parameterTypes.map { it.toString() }
    val initTotalParamRegs = 1 + initParamTypes.sumOf { if (it == "J" || it == "D") 2 else 1 }
    val initPStart = initImpl.registerCount - initTotalParamRegs
    var firstMapParamReg = -1
    var curReg = initPStart + 1 // skip p0 (this)
    for (pType in initParamTypes) {
        if (pType == "Ljava/util/Map;") {
            firstMapParamReg = curReg
            break
        }
        curReg += if (pType == "J" || pType == "D") 2 else 1
    }
    if (firstMapParamReg < 0) throw PatchException("Map parameter missing on ${lambda13Class.type}.<init>")
    val filteredMapField = initImpl.instructions.firstNotNullOfOrNull { insn ->
        if (insn.opcode == Opcode.IPUT_OBJECT) {
            val tr = insn as TwoRegisterInstruction
            val fr = (insn as ReferenceInstruction).reference as com.android.tools.smali.dexlib2.iface.reference.FieldReference
            if (tr.registerA == firstMapParamReg && fr.definingClass == lambda13Class.type && fr.type == "Ljava/util/Map;") {
                fr
            } else {
                null
            }
        } else {
            null
        }
    } ?: throw PatchException("filteredPatchesByUid field missing on ${lambda13Class.type}")

    val sectionField = lambda13Class.fields.firstOrNull { it.type == PATCH_SECTION_STATE }
        ?: throw PatchException("patchSections field missing on ${lambda13Class.type}")
    val lockField = lambda13Class.fields.firstOrNull { it.type == FUNCTION1 }
        ?: throw PatchException("lockStateOf field missing on ${lambda13Class.type}")
    val actionsField = lambda13Class.fields.firstOrNull { it.type == EXPERT_ACTIONS }
        ?: throw PatchException("patchActions field missing on ${lambda13Class.type}")

    fun addStaticHelper(name: String, paramType: String, regCount: Int, smali: String) {
        val helperImpl = MutableMethodImplementation(regCount)
        helperImpl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
        val helper = MutableMethod(
            ImmutableMethod(
                EXPERT_DIALOG_KT,
                name,
                listOf(ImmutableMethodParameter(paramType, null, "arg")),
                "V",
                AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
                null,
                null,
                helperImpl,
            ),
        )
        helper.addInstructions(0, smali.trimIndent())
        helper.implementation!!.removeInstruction(helper.implementation!!.instructions.size - 1)
        expertDialogClass.methods.add(helper)
    }

    addStaticHelper(
        "morphe_captureListContext",
        lambda13Class.type,
        6,
        """
            iget-object v0, p0, ${lambda13Class.type}->${bundleField.name}:$PATCH_BUNDLE_SCOPED
            iget-object v1, p0, ${lambda13Class.type}->${filteredMapField.name}:Ljava/util/Map;
            iget-object v2, p0, ${lambda13Class.type}->${sectionField.name}:$PATCH_SECTION_STATE
            iget-object v3, p0, ${lambda13Class.type}->${lockField.name}:$FUNCTION1
            iget-object v4, p0, ${lambda13Class.type}->${actionsField.name}:$EXPERT_ACTIONS
            invoke-static/range {v0 .. v4}, $SORT_EXT->setListContext(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V
            return-void
        """,
    )

    addStaticHelper(
        "morphe_captureSelection",
        EXPERT_SELECTION,
        2,
        """
            iget-object v0, p0, $EXPERT_SELECTION->${apis.holdsUniversalFieldName}:$FUNCTION2
            invoke-static {v0}, $SORT_EXT->setHoldsUniversalPatches(Ljava/lang/Object;)V
            return-void
        """,
    )

    // Find UserMessages check-cast if present
    val userMsgCastIdx = insns.indexOfFirst {
        it.opcode == Opcode.CHECK_CAST &&
            ((it as ReferenceInstruction).reference as TypeReference).type == USER_MESSAGES
    }

    // Insert in descending index order
    dialogMethod.addInstructions(
        contentInitIdx + 1,
        """
            invoke-static/range {v$lambda13Reg .. v$lambda13Reg}, $EXPERT_DIALOG_KT->morphe_captureListContext(${lambda13Class.type})V
            invoke-static/range {v$selectionReg .. v$selectionReg}, $EXPERT_DIALOG_KT->morphe_captureSelection($EXPERT_SELECTION)V
            invoke-static/range {v$composerReg .. v$composerReg}, $SORT_EXT->initDialogSession(Ljava/lang/Object;)V
        """.trimIndent(),
    )

    if (userMsgCastIdx >= 0 && userMsgCastIdx < contentInitIdx) {
        val msgReg = (insns[userMsgCastIdx] as OneRegisterInstruction).registerA
        dialogMethod.addInstructions(
            userMsgCastIdx + 1,
            "invoke-static/range {v$msgReg .. v$msgReg}, $SORT_EXT->setUserMessages(Ljava/lang/Object;)V",
        )
    }
}

private fun BytecodePatchContext.patchTitleActionsLambda(expertDialogClass: MutableClass) {
    val titleActionsMethod = expertDialogClass.methods.firstOrNull { method ->
        method.implementation?.instructions?.any { insn ->
            insn is ReferenceInstruction &&
                (insn.reference as? MethodReference)?.let { mr ->
                    mr.definingClass == "Lcom/composables/icons/materialsymbols/rounded/Filter_altKt;" &&
                        mr.name == "getFilter_alt"
                } == true
        } == true
    } ?: throw PatchException("ExpertModeDialog title actions lambda not found")

    val insns = titleActionsMethod.instructions
    val shouldExecIdx = insns.indexOfFirst {
        it.opcode == Opcode.INVOKE_INTERFACE &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == COMPOSER && mr.name == "shouldExecute"
            }
    }
    if (shouldExecIdx >= 0) {
        val composerReg = (insns[shouldExecIdx] as FiveRegisterInstruction).registerC
        val branchIdx = insns.indices.drop(shouldExecIdx).first { insns[it].opcode == Opcode.IF_EQZ }
        titleActionsMethod.addInstructions(
            branchIdx + 1,
            "invoke-static/range {v$composerReg .. v$composerReg}, $SORT_EXT->renderSortDropdown(Ljava/lang/Object;)V",
        )
        return
    }

    val skippingIdx = insns.indexOfFirst {
        it.opcode == Opcode.INVOKE_INTERFACE &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == COMPOSER && mr.name == "getSkipping"
            }
    }
    if (skippingIdx >= 0) {
        val composerReg = (insns[skippingIdx] as FiveRegisterInstruction).registerC
        val branchIdx = insns.indices.drop(skippingIdx).first { insns[it].opcode == Opcode.IF_NEZ }
        titleActionsMethod.addInstructions(
            branchIdx + 1,
            "invoke-static/range {v$composerReg .. v$composerReg}, $SORT_EXT->renderSortDropdown(Ljava/lang/Object;)V",
        )
        return
    }

    throw PatchException("Compose guard not found in title actions lambda")
}

private fun BytecodePatchContext.patchBundlePatchList(expertDialogClass: MutableClass) {
    val bundlePatchListMethod = expertDialogClass.methods.firstOrNull { method ->
        method.name.startsWith("BundlePatchList") &&
            method.implementation?.instructions?.any { insn ->
                insn is ReferenceInstruction &&
                    (insn.reference as? MethodReference)?.let { mr ->
                        mr.definingClass == "Lkotlin/collections/CollectionsKt;" &&
                            mr.name == "sortedWith"
                    } == true
            } == true
    } ?: throw PatchException("BundlePatchList method not found")

    val insns = bundlePatchListMethod.instructions
    val sortedWithIdx = insns.indexOfFirst {
        it.opcode == Opcode.INVOKE_STATIC &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == "Lkotlin/collections/CollectionsKt;" &&
                    mr.name == "sortedWith"
            }
    }
    val patchesReg = (insns[sortedWithIdx] as FiveRegisterInstruction).registerC

    // Find compareByDescending$1.<init>(Set) and its preceding new-instance
    val compareInitIdx = insns.subList(0, sortedWithIdx).indexOfLast {
        it.opcode == Opcode.INVOKE_DIRECT &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.name == "<init>" && mr.parameterTypes.map { p -> p.toString() } == listOf("Ljava/util/Set;")
            }
    }
    if (compareInitIdx < 0) throw PatchException("compareByDescending constructor not found in BundlePatchList")
    val newPatchNamesReg = (insns[compareInitIdx] as FiveRegisterInstruction).registerD

    val firstNewInstanceIdx = insns.subList(0, compareInitIdx).indexOfLast {
        it.opcode == Opcode.NEW_INSTANCE
    }
    if (firstNewInstanceIdx < 0) throw PatchException("compareByDescending new-instance not found")

    // Find rememberedValue() before firstNewInstanceIdx and the changed(newPatchNames) + or-int/2addr right before it
    val rememberedIdx = insns.subList(0, firstNewInstanceIdx).indexOfLast {
        it.opcode == Opcode.INVOKE_INTERFACE &&
            ((it as ReferenceInstruction).reference as MethodReference).let { mr ->
                mr.definingClass == COMPOSER && mr.name == "rememberedValue"
            }
    }
    if (rememberedIdx < 1) throw PatchException("rememberedValue not found before sort in BundlePatchList")

    val composerReg = (insns[rememberedIdx] as FiveRegisterInstruction).registerC
    val orInsn = insns[rememberedIdx - 1]
    val (changedReg, tmpReg) = when (orInsn.opcode) {
        Opcode.OR_INT_2ADDR -> {
            val tr = orInsn as TwoRegisterInstruction
            tr.registerA to tr.registerB
        }
        Opcode.OR_INT -> {
            val tr = orInsn as ThreeRegisterInstruction
            tr.registerA to tr.registerC
        }
        else -> throw PatchException("Unexpected instruction before rememberedValue in BundlePatchList: ${orInsn.opcode}")
    }

    // 1) Replace comparator construction + CollectionsKt.sortedWith (higher index first)
    for (idx in firstNewInstanceIdx until sortedWithIdx) {
        bundlePatchListMethod.replaceInstruction(idx, "nop")
    }
    bundlePatchListMethod.replaceInstruction(
        sortedWithIdx,
        "invoke-static {v$patchesReg, v$newPatchNamesReg}, $SORT_EXT->sortPatches(Ljava/util/List;Ljava/util/Set;)Ljava/util/List;",
    )

    // 2) Inject sortMode into Compose remember invalidation check (lower index)
    bundlePatchListMethod.addInstructions(
        rememberedIdx,
        """
            invoke-static {}, $SORT_EXT->getSortMode()I
            move-result v$tmpReg
            invoke-interface {v$composerReg, v$tmpReg}, $COMPOSER->changed(I)Z
            move-result v$tmpReg
            or-int/2addr v$changedReg, v$tmpReg
        """.trimIndent(),
    )
}
