package app.revanced.patches.muse.region

import app.revanced.patcher.extensions.InstructionExtensions.replaceInstructions
import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

/**
 * Muse reports the country it thinks you are in, using TelephonyManager.getSimCountryIso() with a
 * fallback to getNetworkCountryIso(). Network country is the mobile network, not the exit IP, so a
 * VPN cannot change it and the app keeps claiming IN.
 *
 * This patch replaces that resolver with the constant "us".
 *
 * The class is obfuscated (LX/6Gh on 1062601612), so it is located structurally: the static method
 * taking a Context and returning a String, whose instructions call getSimCountryIso.
 */
@Suppress("unused")
val forceUsCountryPatch = bytecodePatch(
    name = "Force country as US",
    description = "Replaces the SIM/network country resolver with \"us\" so region-gated " +
        "features do not see an unsupported country.",
) {
    compatibleWith("com.facebook.aura")

    execute {
        val target = context.classes.firstNotNullOfOrNull { classDef ->
            classDef.methods.firstOrNull { method ->
                method.returnType == "Ljava/lang/String;" &&
                    method.parameterTypes.map { it.toString() } == listOf("Landroid/content/Context;") &&
                    method.implementation?.instructions?.any { instruction ->
                        (instruction as? ReferenceInstruction)
                            ?.reference
                            ?.toString()
                            ?.contains("getSimCountryIso") == true
                    } == true
            }?.let { classDef to it }
        } ?: throw PatchException("Could not find the country resolver")

        val (classDef, originalMethod) = target
        val method = context.classBy { it.type == classDef.type }!!.mutableClass.methods
            .first { it.name == originalMethod.name && it.parameterTypes == originalMethod.parameterTypes }

        method.replaceInstructions(
            0,
            method.implementation!!.instructions.size,
            """
                const-string v0, "us"
                return-object v0
            """,
        )
    }
}
