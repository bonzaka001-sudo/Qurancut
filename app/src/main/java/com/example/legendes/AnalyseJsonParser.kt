package com.example.legendes

import com.example.data.model.AnalyseJsonDocument
import com.example.data.model.QuranEvent
import com.example.data.model.QuranWord
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Résultat de la validation et de l'importation d'un fichier analyse.json.
 */
sealed interface AnalyseParseResult {
    data class Success(val document: AnalyseJsonDocument) : AnalyseParseResult
    data class Error(val message: String) : AnalyseParseResult
}

/**
 * Valide et parse le format exact de analyse.json généré par quran_sous_titres.py.
 * RÈGLE ABSOLUE : ne jamais modifier ou normaliser les caractères arabes du champ "raw".
 */
object AnalyseJsonParser {

    fun parse(jsonText: String): AnalyseParseResult {
        if (jsonText.isBlank()) {
            return AnalyseParseResult.Error("Le fichier analyse.json est vide.")
        }

        val root = try {
            JSONObject(jsonText)
        } catch (e: Exception) {
            return AnalyseParseResult.Error(
                "Format JSON invalide : impossible de lire le fichier (${e.localizedMessage ?: "erreur de syntaxe"})."
            )
        }

        if (!root.has("evenements") || root.isNull("evenements")) {
            return AnalyseParseResult.Error(
                "Format incorrect : le champ obligatoire « evenements » est absent."
            )
        }

        val eventsArray = root.optJSONArray("evenements")
            ?: return AnalyseParseResult.Error(
                "Format incorrect : « evenements » doit être une liste JSON."
            )

        if (eventsArray.length() == 0) {
            return AnalyseParseResult.Error(
                "Aucun événement coranique trouvé dans « evenements »."
            )
        }

        val largeur = root.optInt("largeur", 720).coerceAtLeast(100)
        val hauteur = root.optInt("hauteur", 1280).coerceAtLeast(100)
        val duree = root.optDouble("duree", 0.0)
        val audioSeul = root.optBoolean("audio_seul", false)

        val parsedEvents = mutableListOf<QuranEvent>()
        for (i in 0 until eventsArray.length()) {
            val evObj = eventsArray.optJSONObject(i)
                ?: return AnalyseParseResult.Error(
                    "Événement #${i + 1} invalide : un objet JSON était attendu."
                )

            if (!evObj.has("sourate") || !evObj.has("verset")) {
                return AnalyseParseResult.Error(
                    "Événement #${i + 1} invalide : « sourate » et « verset » sont obligatoires."
                )
            }

            val sourate = evObj.optInt("sourate", -1)
            val verset = evObj.optInt("verset", -1)
            if (sourate !in 1..114) {
                return AnalyseParseResult.Error(
                    "Événement #${i + 1} invalide : numéro de sourate ($sourate) hors limite (1 à 114)."
                )
            }
            if (verset < 0) {
                return AnalyseParseResult.Error(
                    "Événement #${i + 1} invalide : numéro de verset ($verset) négatif."
                )
            }

            if (!evObj.has("debut") || !evObj.has("fin")) {
                return AnalyseParseResult.Error(
                    "Événement #${i + 1} (${sourate}:${verset}) invalide : « debut » et « fin » sont obligatoires."
                )
            }
            val debut = evObj.optDouble("debut", -1.0)
            val fin = evObj.optDouble("fin", -1.0)
            if (debut.isNaN() || fin.isNaN() || debut < 0.0 || fin <= debut) {
                return AnalyseParseResult.Error(
                    "Événement #${i + 1} (${sourate}:${verset}) : horodatage invalide (debut=$debut, fin=$fin)."
                )
            }

            val titre = evObj.optString("titre", "Sourate $sourate | Verset $verset")
            val traduction = evObj.optString("traduction", "")
            val complet = if (evObj.has("complet")) evObj.optBoolean("complet", true) else true
            val fiabilite = if (evObj.has("fiabilite")) {
                evObj.optDouble("fiabilite", 1.0).coerceIn(0.0, 1.0)
            } else {
                1.0
            }

            val motsArray: JSONArray = evObj.optJSONArray("mots")
                ?: return AnalyseParseResult.Error(
                    "Événement #${i + 1} (${sourate}:${verset}) : la liste « mots » est manquante."
                )

            if (motsArray.length() == 0) {
                return AnalyseParseResult.Error(
                    "Événement #${i + 1} (${sourate}:${verset}) : la liste « mots » est vide."
                )
            }

            val mots = mutableListOf<QuranWord>()
            for (j in 0 until motsArray.length()) {
                val wordObj = motsArray.optJSONObject(j)
                    ?: return AnalyseParseResult.Error(
                        "Événement #${i + 1}, mot #${j + 1} invalide : objet JSON attendu."
                    )

                if (!wordObj.has("raw")) {
                    return AnalyseParseResult.Error(
                        "Événement #${i + 1}, mot #${j + 1} : le champ « raw » est manquant."
                    )
                }
                // Copie EXACTE sans aucun trim/normalisation susceptibles d'altérer les signes arabes
                val raw = wordObj.getString("raw")
                if (raw.isEmpty()) {
                    return AnalyseParseResult.Error(
                        "Événement #${i + 1}, mot #${j + 1} : « raw » est vide."
                    )
                }
                val wDebut = wordObj.optDouble("debut", debut)
                val wFin = wordObj.optDouble("fin", fin)
                val sure = wordObj.optDouble("sure", 1.0)

                mots.add(
                    QuranWord(
                        raw = raw,
                        debut = wDebut,
                        fin = wFin.coerceAtLeast(wDebut + 0.05),
                        sure = sure
                    )
                )
            }

            parsedEvents.add(
                QuranEvent(
                    id = UUID.randomUUID().toString(),
                    sourate = sourate,
                    verset = verset,
                    titre = titre,
                    traduction = traduction,
                    debut = debut,
                    fin = fin,
                    complet = complet,
                    fiabilite = fiabilite,
                    mots = mots,
                    isValidated = false
                )
            )
        }

        return AnalyseParseResult.Success(
            AnalyseJsonDocument(
                largeur = largeur,
                hauteur = hauteur,
                duree = duree,
                audio_seul = audioSeul,
                evenements = parsedEvents
            )
        )
    }
}
