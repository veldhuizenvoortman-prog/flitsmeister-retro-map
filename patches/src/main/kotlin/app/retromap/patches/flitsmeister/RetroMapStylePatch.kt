package app.retromap.patches.flitsmeister

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import app.morphe.patcher.patch.stringOption
import com.android.tools.smali.dexlib2.AccessFlags
import java.util.logging.Logger

private const val STYLE_ASSET = "retromap/retro_style.json"
private const val STYLE_URI = "asset://$STYLE_ASSET"

val FLITSMEISTER = Compatibility(
    name = "Flitsmeister",
    packageName = "nl.flitsmeister",
    apkFileType = ApkFileType.APKM,
    appIconColor = 0x0A2A6B,
    targets = listOf(
        // Geanalyseerd: MapLibre-stijl wordt geladen in één centrale loader
        // (telefoon + Android Auto). Nog niet op een toestel getest.
        AppTarget(version = "15.0"),
        AppTarget(version = null, isExperimental = true),
    ),
)

/**
 * Kaart-SDK's die Flitsmeister kan gebruiken. De klassen van deze SDK's worden
 * niet geobfusceerd (ze praten via JNI met native code), dus de namen zijn stabiel.
 *
 * Elke methode krijgt als eerste parameter een stijl-URI of stijl-JSON.
 * We overschrijven die parameter met onze eigen stijl.
 */
private val styleEntryPoints = listOf(
    // MapLibre 10+
    "Lorg/maplibre/android/maps/Style\$Builder;" to setOf("fromUri", "fromUrl"),
    "Lorg/maplibre/android/maps/MapLibreMap;" to setOf("setStyle"),
    // MapLibre 9 / Mapbox v9 en ouder
    "Lcom/mapbox/mapboxsdk/maps/Style\$Builder;" to setOf("fromUri", "fromUrl"),
    "Lcom/mapbox/mapboxsdk/maps/MapboxMap;" to setOf("setStyle"),
    // Mapbox Maps SDK v10 / v11
    "Lcom/mapbox/maps/MapboxMap;" to setOf("loadStyleUri", "loadStyle", "setStyleURI"),
)

private val jsonEntryPoints = listOf(
    "Lorg/maplibre/android/maps/Style\$Builder;",
    "Lcom/mapbox/mapboxsdk/maps/Style\$Builder;",
)

private fun styleFingerprint(definingClass: String, names: Set<String>) = Fingerprint(
    definingClass = definingClass,
    custom = { method, _ ->
        method.name in names &&
            method.parameterTypes.firstOrNull()?.toString() == "Ljava/lang/String;" &&
            !AccessFlags.NATIVE.isSet(method.accessFlags) &&
            !AccessFlags.ABSTRACT.isSet(method.accessFlags) &&
            method.implementation != null
    },
)

@Suppress("unused")
val retroMapStylePatch = patch(
    name = "Retro kaartstijl",
    description = "Vervangt de kaart van Flitsmeister door een retro pixel-game stijl " +
        "(eigen ontwerp, kaartdata van OpenStreetMap via OpenFreeMap).",
    default = true,
) {
    compatibleWith(FLITSMEISTER)

    val customStyleUrl by stringOption(
        key = "customStyleUrl",
        default = null,
        title = "Eigen stijl-URL (optioneel)",
        description = "Laat leeg voor de meegeleverde retro-stijl. Vul een https-URL naar " +
            "een MapLibre/Mapbox style.json in om een andere stijl te gebruiken.",
    )

    execute {
        val logger = Logger.getLogger("RetroMapStylePatch")
        val styleUri = customStyleUrl?.takeIf { it.isNotBlank() } ?: STYLE_URI

        // 1. Stijlbestand in de APK zetten (assets/retromap/retro_style.json).
        if (styleUri == STYLE_URI) {
            val style = object {}.javaClass.classLoader
                .getResourceAsStream("retromap/retro_style.json")
                ?: throw PatchException("retro_style.json ontbreekt in de patch bundle")
            resourceFile("assets/$STYLE_ASSET", copy = false).apply {
                parentFile.mkdirs()
                outputStream().use { out -> style.use { it.copyTo(out) } }
            }
        }

        // 2. Flitsmeister 15.0 laadt de stijl soms als JSON (uit cache, base64).
        //    Style.Builder.fromJson(json) sturen we door naar fromUri(onze stijl).
        //    Dit geldt voor telefoon én Android Auto: beide gebruiken dezelfde loader.
        var hooked = 0
        jsonEntryPoints.forEach { builderClass ->
            styleFingerprint(builderClass, setOf("fromJson")).matchAllOrNull()?.forEach { match ->
                match.method.addInstructions(
                    0,
                    """
                        const-string p1, "$styleUri"
                        invoke-virtual { p0, p1 }, $builderClass->fromUri(Ljava/lang/String;)$builderClass
                        move-result-object p1
                        return-object p1
                    """,
                )
                hooked++
                logger.info("fromJson omgeleid in $builderClass")
            }
        }

        // 3. Elke aanroep die een kaartstijl via URI laadt, naar onze stijl laten wijzen.
        styleEntryPoints.forEach { (definingClass, names) ->
            styleFingerprint(definingClass, names).matchAllOrNull()?.forEach { match ->
                // p1 is de eerste parameter (p0 = this). Statische methodes bestaan hier niet.
                match.method.addInstruction(0, "const-string p1, \"$styleUri\"")
                hooked++
                logger.info("Kaartstijl omgeleid in ${match.classDef.type}->${match.method.name}")
            }
        }

        if (hooked == 0) {
            throw PatchException(
                "Geen bekende kaart-SDK gevonden in deze Flitsmeister-versie. " +
                    "Flitsmeister gebruikt waarschijnlijk een andere kaartengine."
            )
        }
    }
}
