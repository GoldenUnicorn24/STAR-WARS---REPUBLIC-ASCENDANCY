package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.ScenarioDesk
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An own beginning as a small file: career, character, company, rules and starting position. It never touches a running campaign. */
@Serializable
data class Scenario(val name: String, val note: String = "", val draft: OriginDraft)

object ScenarioFile {
    const val VERSION = 1
    const val EXTENSION = "ascendancy-szenario"
    const val MAX_BYTES = 1024 * 1024
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Serializable
    private data class Envelope(val kind: String = "ascendancy.scenario", val version: Int, val sha256: String, val payload: String)

    fun encode(scenario: Scenario): ByteArray { problem(scenario)?.let { throw IllegalArgumentException(it) }
        // The place in the form and the handle of the draft belong to this phone and not to the scenario.
        val payload = json.encodeToString(Scenario.serializer(), scenario.copy(draft = scenario.draft.copy(stepIndex = 0, page = SetupPage.IDENTITY, id = "")))
        return json.encodeToString(Envelope.serializer(), Envelope(version = VERSION, sha256 = SaveCodec.digest(payload), payload = payload)).encodeToByteArray().also { require(it.size <= MAX_BYTES) { "Das Szenario ist zu groß." } } }

    fun decode(bytes: ByteArray): Scenario {
        require(bytes.size in 1..MAX_BYTES) { "Die Datei ist leer oder zu groß für ein Szenario." }
        val envelope = try { json.decodeFromString(Envelope.serializer(), bytes.decodeToString(throwOnInvalidSequence = true)) } catch (_: Exception) { throw IllegalArgumentException("Das ist keine Szenariodatei.") }
        require(envelope.kind == "ascendancy.scenario") { "Das ist keine Szenariodatei." }
        require(envelope.version in 1..VERSION) { "Dieses Szenario stammt aus einer neueren Fassung des Spiels." }
        require(envelope.sha256 == SaveCodec.digest(envelope.payload)) { "Die Datei ist beschädigt. Die Prüfsumme stimmt nicht." }
        val scenario = try { json.decodeFromString(Scenario.serializer(), envelope.payload) } catch (_: Exception) { throw IllegalArgumentException("Das Szenario enthält unbekannte Angaben.") }
        val clean = scenario.copy(draft = scenario.draft.copy(portrait = scenario.draft.portrait?.takeIf(SaveCodec::validPortrait), stepIndex = 0, page = SetupPage.IDENTITY, id = ""))
        problem(clean)?.let { throw IllegalArgumentException(it) }
        return clean
    }

    /** Every id and every number is checked against this version of the game before anything is taken over. */
    fun problem(s: Scenario): String? { val d = s.draft
        return when {
            s.name.trim().length !in 2..40 || s.name.any(Char::isISOControl) -> "Der Name des Szenarios braucht 2 bis 40 Zeichen."
            s.note.length > 300 -> "Die Beschreibung ist zu lang."
            d.name.length > 40 || d.name.any(Char::isISOControl) -> "Der Name der Figur ist ungültig."
            d.template != null && LifePath.entries.none { it.key == d.template } -> "Diese Laufbahn kennt das Spiel nicht."
            OpeningScenario.systems.none { it.id.value == d.homeworldId } -> "Diese Heimatwelt kennt das Spiel nicht."
            !d.rules.valid -> "Die Spielregeln passen nicht zusammen."
            d.choices.size > 40 || d.note.length > 2_000 -> "Die Vorgeschichte ist zu lang."
            else -> ScenarioDesk.problem(d) ?: StartAge.problem(d) ?: Encounters.problems(d).firstOrNull()
        } }
}
