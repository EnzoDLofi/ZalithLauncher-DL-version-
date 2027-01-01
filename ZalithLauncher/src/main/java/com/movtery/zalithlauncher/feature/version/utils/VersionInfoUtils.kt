package com.movtery.zalithlauncher.feature.version.utils

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.feature.log.Logging
import com.movtery.zalithlauncher.feature.version.VersionInfo
import net.kdt.pojavlaunch.Tools
import java.io.File

class VersionInfoUtils {
    companion object {
        private const val VERSION_PATTERN = """(\d+\.\d+\.\d+|\d{2}w\d{2}[a-z])"""

        // "1.20.4-OptiFine_HD_U_I7_pre3"       -> 1.20.4
        // "1.21.3-OptiFine_HD_U_J2_pre6"       -> 1.21.3
        private val OPTIFINE_ID_REGEX = """$VERSION_PATTERN-OptiFine""".toRegex()
        // "1.20.2-forge-48.1.0"                -> 1.20.2
        // "1.21.3-forge-53.0.23"               -> 1.21.3
        private val FORGE_REGEX = """$VERSION_PATTERN-forge""".toRegex()
        // "1.7.10-Forge10.13.4.1614-1.7.10"    -> 1.7.10
        private val FORGE_OLD_REGEX = """^$VERSION_PATTERN-Forge""".toRegex()
        // "fabric-loader-0.15.7-1.20.4"        -> 1.20.4
        // "fabric-loader-0.16.9-1.21.3"        -> 1.21.3
        private val FABRIC_REGEX = """fabric-loader-[\w.-]+-$VERSION_PATTERN""".toRegex()
        // "quilt-loader-0.23.1-1.20.4"         -> 1.20.4
        // "quilt-loader-0.27.1-beta.1-1.21.3"  -> 1.21.3
        private val QUILT_REGEX = """quilt-loader-[\w.-]+-$VERSION_PATTERN""".toRegex()

        private val LOADER_DETECTORS = listOf<(String) -> String?>(
            { id ->
                OPTIFINE_ID_REGEX.find(id)?.groupValues?.get(1)
            },
            { id ->
                FORGE_REGEX.find(id)?.groupValues?.get(1)
            },
            { id ->
                FORGE_OLD_REGEX.find(id)?.groupValues?.get(1)
            },
            { id ->
                FABRIC_REGEX.find(id)?.groupValues?.get(1)
            },
            { id ->
                QUILT_REGEX.find(id)?.groupValues?.get(1)
            }
        )

        /**
         * 在版本的json文件中，找到版本信息
         * @return 版本号、ModLoader信息
         */
        fun parseJson(jsonFile: File): VersionInfo? {
            return runCatching {
                val json = Tools.read(jsonFile)
                val jsonObject = JsonParser.parseString(json).asJsonObject
                val (versionId, loaderInfo) = detectMinecraftAndLoader(jsonObject)
                VersionInfo(versionId, loaderInfo?.let { arrayOf(it) })
            }.getOrElse {
                Logging.e("VersionInfoUtils", "Error parsing version json", it)
                null
            }
        }

        private fun detectMinecraftAndLoader(versionJson: JsonObject): Pair<String, VersionInfo.LoaderInfo?> {
            var mcVersion: String? = null

            // HMCL versions take precedence over the libraries list.
            if (versionJson.has("patches") && versionJson.get("patches").isJsonArray) {
                val patches = versionJson.getAsJsonArray("patches")
                if (patches.size() > 0) {
                    val minecraft = patches[0].asJsonObject
                    if (minecraft.has("version")) {
                        mcVersion = minecraft.get("version").asString
                    }
                }
            }

            var loaderInfo: VersionInfo.LoaderInfo? = null
            val libraries = versionJson.getAsJsonArray("libraries")
            if (libraries != null) {
                // Both values can be discovered in one pass instead of parsing every library twice.
                for (libElement in libraries) {
                    val name = libElement.asJsonObject.get("name").asString
                    val firstSeparator = name.indexOf(':')
                    val secondSeparator = name.indexOf(':', firstSeparator + 1)
                    val thirdSeparator = if (secondSeparator >= 0) name.indexOf(':', secondSeparator + 1) else -1
                    val group = name.substring(0, firstSeparator)
                    val artifact = name.substring(
                        firstSeparator + 1,
                        if (secondSeparator >= 0) secondSeparator else name.length
                    )
                    val version = if (secondSeparator >= 0) {
                        name.substring(
                            secondSeparator + 1,
                            if (thirdSeparator >= 0) thirdSeparator else name.length
                        )
                    } else ""

                    if (mcVersion == null &&
                        group == "net.minecraft" &&
                        (artifact == "client" || artifact == "server")
                    ) {
                        mcVersion = version
                    }

                    if (loaderInfo == null) {
                        loaderInfo = when {
                            // Fabric
                            group == "net.fabricmc" && artifact == "fabric-loader" ->
                                VersionInfo.LoaderInfo("Fabric", version)

                            // Forge
                            group == "net.minecraftforge" && (artifact == "forge" || artifact == "fmlloader") -> {
                                val firstHyphen = version.indexOf('-')
                                val lastHyphen = version.lastIndexOf('-')
                                val forgeVersion = when {
                                    // New format: 1.21.4-54.0.26 -> 54.0.26
                                    firstHyphen >= 0 && firstHyphen == lastHyphen ->
                                        version.substring(firstHyphen + 1)
                                    // Old format: 1.7.10-10.13.4.1614-1.7.10 -> 10.13.4.1614
                                    firstHyphen >= 0 && firstHyphen != lastHyphen -> {
                                        val secondHyphen = version.indexOf('-', firstHyphen + 1)
                                        if (version.substring(0, firstHyphen) == version.substring(lastHyphen + 1)) {
                                            version.substring(firstHyphen + 1, secondHyphen)
                                        } else {
                                            version
                                        }
                                    }
                                    else -> version
                                }
                                VersionInfo.LoaderInfo("Forge", forgeVersion)
                            }

                            // NeoForge
                            group == "net.neoforged.fancymodloader" && artifact == "loader" -> {
                                val neoVersion = versionJson.getAsJsonObject("arguments")
                                    ?.getAsJsonArray("game")
                                    ?.findNeoForgeVersion()
                                    ?: version
                                VersionInfo.LoaderInfo("NeoForge", neoVersion)
                            }

                            // OptiFine
                            (group == "optifine" || group == "net.optifine") && artifact == "OptiFine" ->
                                VersionInfo.LoaderInfo("OptiFine", version)

                            // Quilt
                            group == "org.quiltmc" && artifact == "quilt-loader" ->
                                VersionInfo.LoaderInfo("Quilt", version)

                            // LiteLoader
                            group == "com.mumfrey" && artifact == "liteloader" ->
                                VersionInfo.LoaderInfo("LiteLoader", version)

                            else -> null
                        }
                    }

                    if (mcVersion != null && loaderInfo != null) break
                }
            }

            val detectedVersion = mcVersion ?: run {
                val id = versionJson["id"].asString
                if (versionJson.has("inheritsFrom")) versionJson["inheritsFrom"].asString
                // Try to parse the Minecraft version from the ID.
                else LOADER_DETECTORS.firstNotNullOfOrNull { it(id) } ?: id
            }

            Logging.i("VersionInfoUtils", "Detected Minecraft version: $detectedVersion")
            loaderInfo?.let { Logging.i("VersionInfoUtils", "Detected ModLoader: $it") }
            return detectedVersion to loaderInfo
        }

        /**
         * NeoForge会将版本号存放到游戏参数内
         * 尝试在 arguments: { "game": [] } 中寻找NeoForge的版本
         */
        private fun JsonArray.findNeoForgeVersion(): String? {
            val args = this.mapNotNull { it.takeIf(JsonElement::isJsonPrimitive)?.asString }
            return args.zipWithNext().find { it.first == "--fml.neoForgeVersion" }?.second
        }
    }
}
