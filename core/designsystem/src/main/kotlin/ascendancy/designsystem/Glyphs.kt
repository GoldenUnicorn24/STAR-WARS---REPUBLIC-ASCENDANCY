package ascendancy.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** RepublicOS 2.0 vector icons share a 24-point optical grid and refined 1.65-point rounded stroke. */
object Glyphs {
    private fun icon(name: String, data: String, strokeWidth: Float = 1.65f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                pathData = PathParser().parsePathString(data).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()

    // Core navigation destinations
    val SpaceDashboard = icon("Lage", "M4 4H10.5V11.5H4Z M13.5 4H20V8.5H13.5Z M4 14.5H10.5V20H4Z M13.5 11.5H20V20H13.5Z")
    val Public = icon("Galaxis", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M3.4 12H20.6 M12 3C7.2 6.8 7.2 17.2 12 21C16.8 17.2 16.8 6.8 12 3Z")
    val AccountTree = icon("Verwaltung", "M8.5 3.5H15.5V8H8.5Z M3 16H9V20.5H3Z M15 16H21V20.5H15Z M12 8V12 M6 16V12H18V16")
    val Sensors = icon("Signal", "M8.4 8.4C6.4 10.4 6.4 13.6 8.4 15.6 M15.6 8.4C17.6 10.4 17.6 13.6 15.6 15.6 M5.5 5.5C2 9 2 15 5.5 18.5 M18.5 5.5C22 9 22 15 18.5 18.5 M13.5 12A1.5 1.5 0 1 1 10.5 12A1.5 1.5 0 1 1 13.5 12Z")
    val Badge = icon("Personal", "M5 5.5H19V20.5H5Z M9 5.5V3H15V5.5 M14 11.5A2 2 0 1 1 10 11.5A2 2 0 1 1 14 11.5Z M8.5 17.5C9.2 15.2 14.8 15.2 15.5 17.5")

    // Naval, shipyard, tactical & strategic actions
    val Crest = icon("Republik", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M12 3.5V8 M12 16V20.5 M3.5 12H8 M16 12H20.5 M6 6L9 9 M15 15L18 18 M18 6L15 9 M9 15L6 18 M14.2 12A2.2 2.2 0 1 1 9.8 12A2.2 2.2 0 1 1 14.2 12Z", 1.5f)
    val Hub = icon("Verband", "M12 3L16 12L12 15.5L8 12Z M12 15.5V21 M6 15L3 19L8 17.5 M18 15L21 19L16 17.5")
    val Ship = icon("Schiff", "M12 2.5L17 14.5L19.5 18L14 16.8L12 21L10 16.8L4.5 18L7 14.5Z M12 7.5V13.5")
    val Construction = icon("Werft", "M3 19.5H21 M5 19.5V5.5H18.5L15 9H5 M10 9V19.5 M17.5 7.5V13.5 M15.5 13.5H19.5V16.5H15.5Z")
    val Description = icon("Akte", "M6 3H14L18 7V21H6Z M14 3V8H18 M9 12H15 M9 16H14")
    val Article = icon("Meldung", "M4.5 4.5H19.5V19.5H4.5Z M8 8.5H16 M8 12H16 M8 15.5H12.5")
    val WarningAmber = icon("Warnung", "M12 3.5L21.5 19.5H2.5Z M12 9.5V14 M12 17H12.01")
    val AccountBalance = icon("Konto", "M3 8L12 3.5L21 8Z M6.5 10.5V17 M12 10.5V17 M17.5 10.5V17 M4 18H20 M3 20.5H21")
    val Credits = icon("Credits", "M12 3.5A8.5 8.5 0 1 1 3.5 12A8.5 8.5 0 1 1 12 3.5Z M15 9.2C14.2 8.2 13.2 7.8 12 7.8C10 7.8 8.8 9.2 8.8 12C8.8 14.8 10 16.2 12 16.2C13.2 16.2 14.2 15.8 15 14.8 M8 10.8H13 M8 13.2H13")
    val Alloy = icon("Legierung", "M12 3L20 7.5V16.5L12 21L4 16.5V7.5Z M12 12L20 7.5 M12 12L4 7.5 M12 12V21")
    val Fuel = icon("Treibstoff", "M12 3.5C12 3.5 6.5 10 6.5 14.2A5.5 5.5 0 0 0 17.5 14.2C17.5 10 12 3.5 12 3.5Z M9.8 14.5C9.8 15.8 10.8 16.8 12 16.8")
    val Shield = icon("Schilde", "M12 3L19.5 6.2V11.8C19.5 16.4 16.3 19.7 12 21C7.7 19.7 4.5 16.4 4.5 11.8V6.2Z")
    val Crosshair = icon("Ziel", "M20 12A8 8 0 1 1 4 12A8 8 0 1 1 20 12Z M12 2.5V6 M12 18V21.5 M2.5 12H6 M18 12H21.5 M13.5 12A1.5 1.5 0 1 1 10.5 12A1.5 1.5 0 1 1 13.5 12Z")
    val Camera = icon("Kamera", "M3.5 7H15.5V17H3.5Z M15.5 10.5L20.5 7.5V16.5L15.5 13.5 M11 12A1.6 1.6 0 1 1 7.8 12A1.6 1.6 0 1 1 11 12Z")
    val Layers = icon("Ebenen", "M12 4L21 8.5L12 13L3 8.5Z M3 13L12 17.5L21 13 M3 16.8L12 21L21 16.8")
    val Calendar = icon("Kalender", "M4 6H20V20H4Z M4 10.5H20 M8.5 3.5V7.5 M15.5 3.5V7.5 M8 14H11 M13 14H16")
    val Check = icon("Bestätigt", "M5 12.5L9.5 17L19 7.5")
    val Close = icon("Schließen", "M6 6L18 18 M18 6L6 18")
    val ChevronRight = icon("Weiter", "M9.5 6L15.5 12L9.5 18")
    val Save = icon("Speichern", "M4.5 4.5H16.5L19.5 7.5V19.5H4.5Z M8 4.5V9.5H15.5V4.5 M8 19.5V14H16V19.5")
    val Tune = icon("Einstellungen", "M4 6H20 M4 12H20 M4 18H20 M8.5 4V8 M15.5 10V14 M10.5 16V20")
    val Home = icon("Hauptmenü", "M3.5 11L12 3.5L20.5 11 M6 9.5V20.5H18V9.5 M10 20.5V14.5H14V20.5")
    val Adjust = icon("System", "M19.5 12A7.5 7.5 0 1 1 4.5 12A7.5 7.5 0 1 1 19.5 12Z M14.5 12A2.5 2.5 0 1 1 9.5 12A2.5 2.5 0 1 1 14.5 12Z")
    val Add = icon("Vergrößern", "M5 12H19 M12 5V19")
    val Remove = icon("Verkleinern", "M5 12H19")
    val Search = icon("Suche", "M16 10A6 6 0 1 1 4 10A6 6 0 1 1 16 10Z M14.5 14.5L20 20")
    val PauseCircle = icon("Pause", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M9.5 8.5V15.5 M14.5 8.5V15.5")
    val PlayCircle = icon("Weiter", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M10 8.5L16 12L10 15.5Z")
    val FastForward = icon("Beschleunigen", "M4 7.5L11 12L4 16.5Z M13 7.5L20 12L13 16.5Z")
    val BookmarkBorder = icon("Favorit", "M7 4H17V20L12 16L7 20Z")
    val BookmarkAdded = icon("Gemerkt", "M7 4H17V20L12 16L7 20Z M9.5 10.5L11.5 12.5L15 8.5")
    val AltRoute = icon("Kurs", "M6 21V15C6 10 17 12 17 6V3 M13 7L17 3L21 7 M6 14C6 10 7 8 7 5 M4 7L7 4L10 7")
    val History = icon("Verlauf", "M5 8A8 8 0 1 1 4 15 M5 4V9H10 M12 8V12L15.5 14")
    val ReceiptLong = icon("Buchung", "M6 3H18V21L15 19L12 21L9 19L6 21Z M9 7H15 M9 11H15 M9 15H13")
    val Folder = icon("Ordner", "M3.5 5.5H9.5L11.5 7.5H20.5V18.5H3.5Z")
    val AddPhotoAlternate = icon("Bild hinzufügen", "M15 5H4V20H20V11 M18 3V9 M15 6H21 M4 17L9 12L13 16L16 14L20 18 M8 8H8.01")
    val Crop = icon("Zuschneiden", "M7 3V17H21 M3 7H17V21")
    val Delete = icon("Entfernen", "M4 7H20 M9 4H15 M7 7V19.5H17V7 M10 11V16 M14 11V16")
    val Clock = icon("Zeit", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M12 7V12L15.5 14")

    // RepublicOS 3.0 additions: hierarchy, careers, relationships, compact HUD, orbital bodies
    val ExpandMore = icon("Aufklappen", "M6 9.5L12 15.5L18 9.5")
    val ExpandLess = icon("Einklappen", "M6 14.5L12 8.5L18 14.5")
    val Star = icon("Stärke", "M12 3.5L14.7 9L20.5 9.8L16.2 14L17.2 19.8L12 17L6.8 19.8L7.8 14L3.5 9.8L9.3 9Z")
    val Heart = icon("Partnerschaft", "M12 20C12 20 4.5 14.8 4.5 9.4A4.2 4.2 0 0 1 12 6.8A4.2 4.2 0 0 1 19.5 9.4C19.5 14.8 12 20 12 20Z")
    val Award = icon("Rang", "M12 3.5A5.5 5.5 0 1 1 6.5 9A5.5 5.5 0 1 1 12 3.5Z M8.5 13.8L7 20.5L12 18L17 20.5L15.5 13.8")
    val TrendingUp = icon("Entwicklung", "M4 17L9.5 11.5L13.5 15L20 7.5 M15 7.5H20V12.5")
    val Handshake = icon("Beziehung", "M3.5 11.5L8 7H12L15.5 10.5 M20.5 11.5L16 7H13.5 M7.5 14.5L10.5 17.5C11.5 18.5 13 18.5 14 17.5L19 12.5 M4 12.5L7.5 16")
    val Filter = icon("Filter", "M4 6H20 M7 12H17 M10 18H14")
    val Fullscreen = icon("Vollbild", "M4 9V4H9 M15 4H20V9 M20 15V20H15 M9 20H4V15")
    val FullscreenExit = icon("Vollbild verlassen", "M9 4V9H4 M20 9H15V4 M15 20V15H20 M4 15H9V20")
    val Orbit = icon("Orbit", "M14.5 12A2.5 2.5 0 1 1 9.5 12A2.5 2.5 0 1 1 14.5 12Z M20.5 9.5C21.5 11.8 18.5 15 13.8 16.8C9.1 18.6 4.5 18.2 3.5 15.9C2.5 13.6 5.5 10.4 10.2 8.6C14.9 6.8 19.5 7.2 20.5 9.5Z")
    val Flag = icon("Kontrolle", "M5.5 20.5V4.5H18.5L15.5 9.5L18.5 14.5H5.5")
    val Compare = icon("Vergleich", "M9 4V20 M4 8H9 M4 12H9 M4 16H9 M15 4V20 M15 8H20 M15 12H20 M15 16H20")

    // RepublicOS 4.0 UI glyphs
    val Lock = icon("Gesperrt", "M6.5 11H17.5V20H6.5Z M8.5 11V8A3.5 3.5 0 0 1 15.5 8V11 M12 14.5V16.8")
    val ArrowBack = icon("Zurück", "M15 5.5L8.5 12L15 18.5")
    val Bolt = icon("Schnellaktion", "M13.5 2.5L5.5 13H11.5L10.5 21.5L18.5 11H12.5Z")
    val Sliders = icon("Steuerzentrale", "M4 7H9 M13 7H20 M11 5V9 M4 12H14 M18 12H20 M16 10V14 M4 17H7 M11 17H20 M9 15V19")
    val MoreHoriz = icon("Aktionen", "M6.5 12A1.2 1.2 0 1 1 4.1 12A1.2 1.2 0 1 1 6.5 12Z M13.2 12A1.2 1.2 0 1 1 10.8 12A1.2 1.2 0 1 1 13.2 12Z M19.9 12A1.2 1.2 0 1 1 17.5 12A1.2 1.2 0 1 1 19.9 12Z")
    val PersonAdd = icon("Ernennen", "M13 8A3.5 3.5 0 1 1 6 8A3.5 3.5 0 1 1 13 8Z M3.5 19C4.2 15.6 7 14 9.5 14C12 14 14.8 15.6 15.5 19 M18.5 8.5V14.5 M15.5 11.5H21.5")

    // RepublicOS 4.0 Clone Wars-era vector insignias (eigenständige Spielgestaltung; strictly 8-spoke Republic roundel, never 6-spoke Imperial cog)
    val EmblemRepublic = icon(
        "Galaktische Republik",
        // Outer ring + inner ring + 8 radial spokes (0°, 45°, 90°, 135°, 180°, 225°, 270°, 315°) + center hub
        "M21.5 12A9.5 9.5 0 1 1 2.5 12A9.5 9.5 0 1 1 21.5 12Z " +
            "M18.2 12A6.2 6.2 0 1 1 5.8 12A6.2 6.2 0 1 1 18.2 12Z " +
            "M14.4 12A2.4 2.4 0 1 1 9.6 12A2.4 2.4 0 1 1 14.4 12Z " +
            "M12 2.7V9.4 M12 14.6V21.3 M2.7 12H9.4 M14.6 12H21.3 " +
            "M5.4 5.4L10.2 10.2 M13.8 13.8L18.6 18.6 M18.6 5.4L13.8 10.2 M10.2 13.8L5.4 18.6",
        1.35f,
    )

    val EmblemSeparatist = icon(
        "Konföderation unabhängiger Systeme",
        // Authentic 6-sided CIS double-hexagonal geometry with 6 radial vertex bridges
        "M12 2.5L20.2 7.25V16.75L12 21.5L3.8 16.75V7.25Z " +
            "M12 6.4L16.85 9.2V14.8L12 17.6L7.15 14.8V9.2Z " +
            "M12 2.5V6.4 M20.2 7.25L16.85 9.2 M20.2 16.75L16.85 14.8 " +
            "M12 21.5V17.6 M3.8 16.75L7.15 14.8 M3.8 7.25L7.15 9.2",
        1.45f,
    )

    val EmblemJedi = icon(
        "Jedi-Orden",
        // Symmetrical winged crest flanking central vertical blade & starlight peak
        "M12 2.5V21.5 M9.8 6.5L12 3.5L14.2 6.5 M10.2 17.5H13.8 " +
            "M9.2 16.5C5.2 15.2 3.2 11.4 3.6 7C5.8 9.2 7.4 10.6 9.6 11.4 " +
            "M14.8 16.5C18.8 15.2 20.8 11.4 20.4 7C18.2 9.2 16.6 10.6 14.4 11.4 " +
            "M9.2 13.8C6.6 12.8 5.2 10.6 5.4 8.2 M14.8 13.8C17.4 12.8 18.8 10.6 18.6 8.2",
        1.45f,
    )

    val EmblemNavy = icon(
        "Republic Navy",
        // Open-Circle-inspired split naval ring with twin delta fleet wings
        "M10 3.2A9 9 0 0 0 10 20.8 M14 3.2A9 9 0 0 1 14 20.8 " +
            "M12 4.5L15.4 13.5L12 16.2L8.6 13.5Z M12 16.2V19.8 M7.2 15.2L12 17.5L16.8 15.2",
        1.45f,
    )

    val EmblemGar = icon(
        "Grand Army of the Republic",
        // Armored Clone Wars shield with vertical command visor & double chevron
        "M12 2.8L19.5 5.8V12.2C19.5 16.6 16.2 19.9 12 21.4C7.8 19.9 4.5 16.6 4.5 12.2V5.8Z " +
            "M7.6 9H16.4 M12 9V17.4 M8.2 13.4L12 16.2L15.8 13.4",
        1.45f,
    )

    val EmblemHighCommand = icon(
        "Republikanisches Oberkommando",
        // 8-spoke command core framed by upper & lower strategic command arcs
        "M15.8 12A3.8 3.8 0 1 1 8.2 12A3.8 3.8 0 1 1 15.8 12Z " +
            "M12 4.2V8.2 M12 15.8V19.8 M4.2 12H8.2 M15.8 12H19.8 " +
            "M6.8 6.8L9.3 9.3 M14.7 14.7L17.2 17.2 M17.2 6.8L14.7 9.3 M9.3 14.7L6.8 17.2 " +
            "M5 5.2C7 3.2 9.4 2.4 12 2.4C14.6 2.4 17 3.2 19 5.2 " +
            "M5 18.8C7 20.8 9.4 21.6 12 21.6C14.6 21.6 17 20.8 19 18.8",
        1.35f,
    )

    val EmblemIntelligence = icon(
        "Republikanischer Geheimdienst",
        // Dual-aperture orbital reconnaissance iris & crosshairs
        "M2.8 12C5.2 7.2 8.4 5.2 12 5.2C15.6 5.2 18.8 7.2 21.2 12C18.8 16.8 15.6 18.8 12 18.8C8.4 18.8 5.2 16.8 2.8 12Z " +
            "M15.2 12A3.2 3.2 0 1 1 8.8 12A3.2 3.2 0 1 1 15.2 12Z " +
            "M12 2.5V5.2 M12 18.8V21.5 M12 10.6V13.4 M10.6 12H13.4",
        1.45f,
    )

    val EmblemKdy = icon(
        "Kuat Drive Yards",
        // Orbital ring shipyard gantry framing wedge-shaped capital hull keel
        "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z " +
            "M12 4.8L17.2 16.8H6.8Z M12 4.8V16.8 M6.2 12H17.8",
        1.45f,
    )

    val EmblemTechnoUnion = icon(
        "Techno-Union",
        // Precision mechanical turbine & tri-node industrial core
        "M12 3L19.8 7.5V16.5L12 21L4.2 16.5V7.5Z " +
            "M14.8 12A2.8 2.8 0 1 1 9.2 12A2.8 2.8 0 1 1 14.8 12Z " +
            "M12 3V9.2 M19.8 16.5L14.4 13.4 M4.2 16.5L9.6 13.4",
        1.45f,
    )

    val EmblemKamino = icon(
        "Kamino Ausbildungskommando",
        // Tipoca spire above twin Kaminoan oceanic wave crests
        "M12 3.2L15.4 10.5H8.6Z M12 10.5V14.5 M6.5 14.5H17.5 " +
            "M3.5 17.2C5.8 15.6 8.2 15.6 10.5 17.2C12.8 18.8 15.2 18.8 17.5 17.2C18.8 16.3 19.8 16.2 20.8 16.8 " +
            "M4.8 20.2C7.2 18.8 9.6 18.8 12 20.2C14.4 21.5 16.8 21.5 19.2 20.2",
        1.45f,
    )

    val EmblemNeutral = icon(
        "Unabhängige Systeme",
        // Balanced twin-arc astrogation star compass
        "M12 3L14.5 9.5L21 12L14.5 14.5L12 21L9.5 14.5L3 12L9.5 9.5Z " +
            "M18.2 5.8A8.8 8.8 0 0 1 18.2 18.2 M5.8 18.2A8.8 8.8 0 0 1 5.8 5.8",
        1.4f,
    )
}

