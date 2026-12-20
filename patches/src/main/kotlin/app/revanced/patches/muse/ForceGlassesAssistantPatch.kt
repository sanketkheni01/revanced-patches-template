package app.revanced.patches.muse.glasses

import app.revanced.patcher.extensions.InstructionExtensions.replaceInstructions
import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags

private const val CONTROLLER =
    "Lcom/facebook/aura/partners/wearables/glassesconnect/GlassesCommsFeatureController;"

/**
 * Muse decides whether its glasses-connect feature is offerable and hides the whole thing when the
 * answer is UNAVAILABLE. The state is an enum returned by
 * GlassesCommsFeatureController.A02(LX/2Sm;)Ljava/lang/Enum; with the constants
 * LOADING, HIDDEN, UNAVAILABLE, NOT_SET_UP and SET_UP.
 *
 * This patch makes that method return NOT_SET_UP, so the UI offers setup instead of hiding the
 * feature, independently of the wearables connector catalog entry.
 *
 * The enum class name is obfuscated (LX/1iB on 1062601612), so the constant is resolved by the
 * static field named NOT_SET_UP on whichever java.lang.Enum subclass declares it.
 */
@Suppress("unused")
val forceGlassesAssistantPatch = bytecodePatch(
    name = "Force glasses connect as offered",
    description = "Makes the glasses feature report NOT_SET_UP instead of hidden or unavailable, " +
        "so the setup flow can be started outside the US beta.",
) {
    compatibleWith("com.facebook.aura")

    execute {
        val enumClass = context.classes.firstOrNull { classDef ->
            classDef.superclass == "Ljava/lang/Enum;" && classDef.fields.any { field ->
                field.name == "NOT_SET_UP" && AccessFlags.STATIC.isSet(field.accessFlags)
            }
        } ?: throw PatchException("Could not find the glasses feature state enum")

        val constantField = enumClass.fields.first {
            it.name == "NOT_SET_UP" && AccessFlags.STATIC.isSet(it.accessFlags)
        }

        val controller = context.classBy { it.type == CONTROLLER }
            ?: throw PatchException("Could not find GlassesCommsFeatureController")

        val method = controller.mutableClass.methods.firstOrNull { candidate ->
            candidate.returnType == "Ljava/lang/Enum;" &&
                candidate.parameterTypes.map { it.toString() } == listOf("LX/2Sm;")
        } ?: throw PatchException("Could not find the glasses state method")

        method.replaceInstructions(
            0,
            method.implementation!!.instructions.size,
            """
                sget-object v0, ${enumClass.type}->NOT_SET_UP:${constantField.type}
                return-object v0
            """,
        )
    }
}
