package org.stypox.dicio.skills.navigation

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import android.net.Uri
import org.dicio.numbers.unit.Number
import org.dicio.skill.context.SkillContext
import org.dicio.skill.skill.SkillInfo
import org.dicio.skill.skill.SkillOutput
import org.dicio.skill.standard.StandardRecognizerData
import org.dicio.skill.standard.StandardRecognizerSkill
import org.stypox.dicio.sentences.Sentences.Navigation
import java.util.Locale

class NavigationSkill(correspondingSkillInfo: SkillInfo, data: StandardRecognizerData<Navigation>)
    : StandardRecognizerSkill<Navigation>(correspondingSkillInfo, data) {
    override suspend fun generateOutput(ctx: SkillContext, inputData: Navigation): SkillOutput {
        val placeToNavigate: String = when (inputData) {
            is Navigation.Query -> inputData.where ?: return NavigationOutput(null)
        }

        val npf = ctx.parserFormatter
        val cleanPlaceToNavigate = if (npf == null) {
            // No number parser available, feed the spoken input directly to the map application.
            placeToNavigate.trim { it <= ' ' }
        } else {
            val strNums: List<Any> = npf
                .extractNumber(placeToNavigate)
                .preferOrdinal(true)
                .parseMixedWithText()
                .flatMap { item ->
                    if (item is String) {
                        // allows checking whether there are two single letters next to each other
                        splitWordsAndKeepInBetween.findAll(item).map { it.value }
                    } else {
                        sequenceOf(item)
                    }
                }

            // Given an address of "9546 19 avenue", the building number is 9546 and the street
            // number is 19.
            //
            // Known issues:
            // - Saying the building number using its digits one by one results in undesired spaces
            //   in between each one
            // - Saying the building number using partial grouping of its digits (but not all of
            //   them) e.g. "ninety five forty six" also results in undesired spaces in between each
            //   partial grouping
            //
            // Based on these known issues, for the example address given above, the speech provided
            // by the user should be "nine thousand five hundred forty six nineteen(th) avenue".
            val placeToNavigateSB = StringBuilder()
            for (i in strNums.indices) {
                val curr = strNums[i]
                if (curr is String) {
                    if (i in 1..<(strNums.size - 1)
                        && isSingleDigit(strNums[i - 1])
                        && curr.isBlank()
                        && isSingleDigit(strNums[i + 1])
                    ) {
                        // two consecutive digits or single letters likely go together,
                        // so don't add the space
                        continue
                    }
                    placeToNavigateSB.append(curr)
                } else if (curr is Number) {
                    if (curr.isInteger) {
                        placeToNavigateSB.append(curr.integerValue())
                    } else {
                        placeToNavigateSB.append(curr.decimalValue())
                    }
                } else {
                    throw RuntimeException("Item $curr is neither String nor Number")
                }
            }
            placeToNavigateSB.toString().trim { it <= ' ' }
        }

        val uriGeoSimple = String.format(Locale.ENGLISH, "geo:0,0?q=%s", cleanPlaceToNavigate)
        val launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriGeoSimple))
        launchIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        // prefer HERE WeGo when installed, opening turn-by-turn directions directly
        val hereWeGo = "com.here.app.maps"
        val hereInstalled = Intent(launchIntent).setPackage(hereWeGo)
            .resolveActivity(ctx.android.packageManager) != null
        if (hereInstalled) {
            val coords = withContext(Dispatchers.IO) { geocode(ctx.android, cleanPlaceToNavigate) }
            val candidates = buildList {
                if (coords != null) {
                    // different WeGo versions handle different links, try them in turn
                    add("here.directions://v1.0/mylocation/${coords.first},${coords.second},${Uri.encode(cleanPlaceToNavigate)}?m=d")
                    add("https://share.here.com/r/mylocation/${coords.first},${coords.second}?m=d")
                }
            }.map { Intent(Intent.ACTION_VIEW, Uri.parse(it)).setPackage(hereWeGo) } +
                Intent(launchIntent).setPackage(hereWeGo)
            val chosen = candidates.firstOrNull {
                it.resolveActivity(ctx.android.packageManager) != null
            }
            if (chosen != null) {
                ctx.android.startActivity(chosen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return NavigationOutput(cleanPlaceToNavigate)
            }
        }

        ctx.android.startActivity(launchIntent)

        return NavigationOutput(cleanPlaceToNavigate)
    }

    companion object {
        /** Resolves a place name to latitude/longitude with the system Geocoder, then Nominatim. */
        @Suppress("DEPRECATION")
        private fun geocode(context: Context, query: String): Pair<Double, Double>? {
            try {
                val address = Geocoder(context).getFromLocationName(query, 1)?.firstOrNull()
                if (address != null) return Pair(address.latitude, address.longitude)
            } catch (_: Exception) {
            }
            try {
                val url = "https://nominatim.openstreetmap.org/search?format=json&limit=1&q=" +
                    Uri.encode(query)
                val request = Request.Builder().url(url).header("User-Agent", "Dicio-Android").build()
                OkHttpClient().newCall(request).execute().use { response ->
                    val array = JSONArray(response.body?.string() ?: return null)
                    if (array.length() > 0) {
                        val o = array.getJSONObject(0)
                        return Pair(o.getString("lat").toDouble(), o.getString("lon").toDouble())
                    }
                }
            } catch (_: Exception) {
            }
            return null
        }

        val splitWordsAndKeepInBetween = Regex("""\p{L}+|[^\p{L}]""")

        fun isSingleDigit(strOrNum: Any): Boolean {
            return when (strOrNum) {
                is String -> strOrNum.length <= 1
                is Number -> strOrNum.isInteger && strOrNum.integerValue() in 0..<10
                else -> throw RuntimeException("Item $strOrNum is neither String nor Number")
            }
        }
    }
}
