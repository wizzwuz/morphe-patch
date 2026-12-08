package app.morphe.patches.morphe_manager.sort

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

@Suppress("unused")
val customSortOptionsPatch = bytecodePatch(
    name = "Custom sort options",
    description = "Universal patch for custom sort options across all Morphe Manager versions.",
    default = true,
) {
    val homeAppDefaultSort by stringOption(
        key = "homeAppDefaultSort",
        title = "Default home app sort mode",
        description = "Default sort mode for home apps (RECOMMENDED, MANUAL, NAME_ASC, NAME_DESC, UPDATES_FIRST, RECENTLY_PATCHED).",
        default = "RECOMMENDED",
        values = mapOf(
            "Recommended" to "RECOMMENDED",
            "Manual" to "MANUAL",
            "Name (A-Z)" to "NAME_ASC",
            "Name (Z-A)" to "NAME_DESC",
            "Updates first" to "UPDATES_FIRST",
            "Recently patched" to "RECENTLY_PATCHED",
        ),
        required = true,
    )

    val sourceBundleDefaultSort by stringOption(
        key = "sourceBundleDefaultSort",
        title = "Default source bundle sort mode",
        description = "Default sort mode for patch bundle sources (MANUAL, LAST_UPDATED, NAME_ASC, NAME_DESC, ENABLED_FIRST).",
        default = "MANUAL",
        values = mapOf(
            "Manual" to "MANUAL",
            "Last updated" to "LAST_UPDATED",
            "Name (A-Z)" to "NAME_ASC",
            "Name (Z-A)" to "NAME_DESC",
            "Enabled first" to "ENABLED_FIRST",
        ),
        required = true,
    )

    execute {
        val targetHomeSort = homeAppDefaultSort ?: "RECOMMENDED"
        val targetSourceSort = sourceBundleDefaultSort ?: "MANUAL"

        var patchedAny = false

        // Match HomeAppSortMode.fromPreference(String) across any obfuscation or version
        runCatching {
            Fingerprint(
                returnType = "L",
                parameters = listOf("Ljava/lang/String;"),
                filters = listOf(
                    string("RECENTLY_PATCHED"),
                    string("UPDATES_FIRST"),
                ),
            ).method.addInstructions(
                0,
                """
                    if-nez p0, :cond_custom_home
                    const-string p0, "$targetHomeSort"
                    :cond_custom_home
                    nop
                """.trimIndent(),
            )
            patchedAny = true
        }

        // Match SourceBundleSortMode.fromPreference(String) across any obfuscation or version
        runCatching {
            Fingerprint(
                returnType = "L",
                parameters = listOf("Ljava/lang/String;"),
                filters = listOf(
                    string("ENABLED_FIRST"),
                    string("LAST_UPDATED"),
                ),
            ).method.addInstructions(
                0,
                """
                    if-nez p0, :cond_custom_source
                    const-string p0, "$targetSourceSort"
                    :cond_custom_source
                    nop
                """.trimIndent(),
            )
            patchedAny = true
        }

        // Fallback: scan classes for preference default helpers referencing sort keys
        if (!patchedAny) {
            classes.forEach { cls ->
                cls.methods.forEach { method ->
                    val impl = method.implementation ?: return@forEach
                    val hasSortKey = impl.instructions.any { ins ->
                        val ref = (ins as? ReferenceInstruction)?.reference?.toString().orEmpty()
                        ref.contains("source_bundle_sort_mode") || ref.contains("home_app_sort_mode")
                    }
                    if (hasSortKey && method.returnType == "Ljava/lang/String;") {
                        val chosen = if (impl.instructions.any {
                                ((it as? ReferenceInstruction)?.reference?.toString().orEmpty()).contains("source_bundle")
                            }
                        ) targetSourceSort else targetHomeSort
                        method.addInstructions(
                            0,
                            """
                                const-string v0, "$chosen"
                                return-object v0
                            """.trimIndent(),
                        )
                        patchedAny = true
                    }
                }
            }
        }

        if (!patchedAny) {
            throw IllegalStateException("No Morphe Manager sort targets found in APK.")
        }
    }
}
