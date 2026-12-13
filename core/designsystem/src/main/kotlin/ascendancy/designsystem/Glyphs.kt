package ascendancy.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** RepublicOS line icons share a 24-point canvas and rounded 1.65-point stroke. */
object Glyphs {
    private fun icon(name: String, data: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = PathParser().parsePathString(data).toNodes(),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.65f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()

    val SpaceDashboard = icon("Lage", "M4 4H11V12H4Z M15 4H20V8H15Z M4 16H11V20H4Z M15 12H20V20H15Z")
    val Public = icon("Galaxis", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M3 12H21 M12 3C6 7 6 17 12 21C18 17 18 7 12 3Z")
    val AccountTree = icon("Verwaltung", "M9 3H15V8H9Z M3 16H9V21H3Z M15 16H21V21H15Z M12 8V12 M6 16V12H18V16")
    val Sensors = icon("Signal", "M8 8C5.7 10.3 5.7 13.7 8 16 M16 8C18.3 10.3 18.3 13.7 16 16 M5 5C1 9 1 15 5 19 M19 5C23 9 23 15 19 19 M13.5 12A1.5 1.5 0 1 1 10.5 12A1.5 1.5 0 1 1 13.5 12Z")
    val Badge = icon("Personal", "M5 6H19V21H5Z M9 6V3H15V6 M14 12A2 2 0 1 1 10 12A2 2 0 1 1 14 12Z M8.5 18C9 15.5 15 15.5 15.5 18")
    val Hub = icon("Verband", "M9 9H15V15H9Z M12 3V9 M12 15V21 M3 12H9 M15 12H21 M10 3H14 M10 21H14 M3 10V14 M21 10V14")
    val Construction = icon("Werft", "M3 19H21V21H3Z M5 19V5H19L15 9H5 M10 9V19 M18 7V14 M16 14H20V17H16Z")
    val Description = icon("Akte", "M6 3H14L18 7V21H6Z M14 3V8H18 M9 12H15 M9 16H15")
    val Article = icon("Meldung", "M5 4H19V20H5Z M8 8H16 M8 12H16 M8 16H13")
    val WarningAmber = icon("Warnung", "M12 3L22 20H2Z M12 9V14 M12 17H12.01")
    val AccountBalance = icon("Konto", "M3 8L12 3L21 8Z M6 10V17 M12 10V17 M18 10V17 M4 18H20 M3 21H21")
    val Save = icon("Speichern", "M4 4H17L20 7V20H4Z M8 4V10H16V4 M8 20V14H16V20")
    val Tune = icon("Einstellungen", "M4 6H20 M4 12H20 M4 18H20 M8 4V8 M16 10V14 M11 16V20")
    val Home = icon("Hauptmenü", "M3 11L12 3L21 11 M6 9V21H18V9 M10 21V15H14V21")
    val Adjust = icon("System", "M20 12A8 8 0 1 1 4 12A8 8 0 1 1 20 12Z M14.5 12A2.5 2.5 0 1 1 9.5 12A2.5 2.5 0 1 1 14.5 12Z")
    val Add = icon("Vergrößern", "M5 12H19 M12 5V19")
    val Remove = icon("Verkleinern", "M5 12H19")
    val Search = icon("Suche", "M16 10A6 6 0 1 1 4 10A6 6 0 1 1 16 10Z M14.5 14.5L20 20")
    val PauseCircle = icon("Pause", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M10 8V16 M14 8V16")
    val PlayCircle = icon("Weiter", "M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12Z M10 8L16 12L10 16Z")
    val BookmarkBorder = icon("Favorit", "M7 4H17V20L12 16L7 20Z")
    val BookmarkAdded = icon("Gemerkt", "M7 4H17V20L12 16L7 20Z M9.5 10.5L11.5 12.5L15 8.5")
    val AltRoute = icon("Kurs", "M6 21V15C6 10 17 12 17 6V3 M13 7L17 3L21 7 M6 14C6 10 7 8 7 5 M4 7L7 4L10 7")
    val History = icon("Verlauf", "M5 8A8 8 0 1 1 4 15 M5 4V9H10 M12 8V12L16 14")
    val ReceiptLong = icon("Buchung", "M6 3H18V21L15 19L12 21L9 19L6 21Z M9 7H15 M9 11H15 M9 15H13")
    val Folder = icon("Ordner", "M3 5H9L11 7H21V19H3Z")
    val AddPhotoAlternate = icon("Bild hinzufügen", "M15 5H4V20H20V11 M18 3V9 M15 6H21 M4 17L9 12L13 16L16 14L20 18 M8 8H8.01")
}
