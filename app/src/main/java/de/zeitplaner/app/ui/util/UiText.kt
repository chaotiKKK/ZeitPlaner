package de.zeitplaner.app.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import de.zeitplaner.app.domain.diabetes.DiabetesSettingsError
import de.zeitplaner.app.domain.diabetes.GlucoseSource
import de.zeitplaner.app.domain.diabetes.GlucoseStatus
import de.zeitplaner.app.domain.model.DocumentStatus
import de.zeitplaner.app.domain.model.DocumentType
import de.zeitplaner.app.domain.model.PlanMode
import de.zeitplaner.app.domain.model.Priority
import de.zeitplaner.app.domain.model.QuietHoursMode
import de.zeitplaner.app.domain.model.RecurrenceType
import de.zeitplaner.app.domain.planner.TrafficLight

/** Inline bilingual UI text: German is primary, English is the fallback for English system locales. */
@Composable
fun tr(de: String, en: String): String {
    val locales = LocalConfiguration.current.locales
    val language = if (locales.isEmpty) "de" else locales[0].language
    return if (language == "en") en else de
}

@Composable
fun isEnglishUi(): Boolean {
    val locales = LocalConfiguration.current.locales
    val language = if (locales.isEmpty) "de" else locales[0].language
    return language == "en"
}

@Composable
fun Priority.label(): String = when (this) {
    Priority.LOW -> tr("Niedrig", "Low")
    Priority.MEDIUM -> tr("Mittel", "Medium")
    Priority.HIGH -> tr("Hoch", "High")
    Priority.CRITICAL -> tr("Kritisch", "Critical")
}

@Composable
fun RecurrenceType.label(): String = when (this) {
    RecurrenceType.ONCE -> tr("Einmalig", "Once")
    RecurrenceType.DAILY -> tr("Täglich", "Daily")
    RecurrenceType.WEEKLY -> tr("Wöchentlich", "Weekly")
    RecurrenceType.EVERY_N_WEEKS -> tr("Alle N Wochen", "Every N weeks")
    RecurrenceType.MONTHLY -> tr("Monatlich", "Monthly")
    RecurrenceType.QUARTERLY -> tr("Quartalsweise", "Quarterly")
    RecurrenceType.YEARLY -> tr("Jährlich", "Yearly")
}

@Composable
fun recurrenceDescription(type: RecurrenceType, nWeeks: Int): String = when (type) {
    RecurrenceType.EVERY_N_WEEKS -> tr("Alle $nWeeks Wochen", "Every $nWeeks weeks")
    else -> type.label()
}

@Composable
fun QuietHoursMode.label(): String = when (this) {
    QuietHoursMode.GLOBAL -> tr("Global", "Global")
    QuietHoursMode.CUSTOM -> tr("Eigene Zeiten", "Custom times")
    QuietHoursMode.OFF -> tr("Aus", "Off")
}

@Composable
fun PlanMode.label(): String = when (this) {
    PlanMode.PERIOD -> tr("Zeitraum prüfen", "Check period")
    PlanMode.EARLIEST -> tr("Zeitraum berechnen", "Calculate period")
}

@Composable
fun TrafficLight.label(): String = when (this) {
    TrafficLight.GREEN -> tr("Realistisch", "Realistic")
    TrafficLight.YELLOW -> tr("Machbar, aber knapp", "Feasible, but tight")
    TrafficLight.RED -> tr("Unrealistisch", "Unrealistic")
}

@Composable
fun TrafficLight.shortHint(): String = when (this) {
    TrafficLight.GREEN -> tr("unter 80 % Auslastung", "below 80% utilization")
    TrafficLight.YELLOW -> tr("80–100 % Auslastung", "80–100% utilization")
    TrafficLight.RED -> tr("über 100 % Auslastung", "over 100% utilization")
}

@Composable
fun TrafficLight.emoji(): String = when (this) {
    TrafficLight.GREEN -> "🟢"
    TrafficLight.YELLOW -> "🟡"
    TrafficLight.RED -> "🔴"
}

@Composable
fun DocumentType.label(): String = when (this) {
    DocumentType.LETTER -> tr("Brief", "Letter")
    DocumentType.INVOICE -> tr("Rechnung", "Invoice")
    DocumentType.OFFICIAL -> tr("Behörde", "Official")
    DocumentType.CONTRACT -> tr("Vertrag", "Contract")
    DocumentType.NOTICE -> tr("Mitteilung", "Notice")
    DocumentType.OTHER -> tr("Sonstiges", "Other")
}

@Composable
fun DocumentType.emoji(): String = when (this) {
    DocumentType.LETTER -> "✉️"
    DocumentType.INVOICE -> "🧾"
    DocumentType.OFFICIAL -> "🏛️"
    DocumentType.CONTRACT -> "📑"
    DocumentType.NOTICE -> "📢"
    DocumentType.OTHER -> "📄"
}

@Composable
fun DocumentStatus.label(): String = when (this) {
    DocumentStatus.NEW -> tr("Neu", "New")
    DocumentStatus.TO_DO -> tr("Zu erledigen", "To do")
    DocumentStatus.WAITING -> tr("Wartet", "Waiting")
    DocumentStatus.DONE -> tr("Erledigt", "Done")
    DocumentStatus.ARCHIVED -> tr("Archiviert", "Archived")
}

fun glucoseStatusLabel(status: GlucoseStatus, english: Boolean): String = when (status) {
    GlucoseStatus.URGENT_LOW -> if (english) "Critically low" else "Kritisch niedrig"
    GlucoseStatus.LOW -> if (english) "Low" else "Niedrig"
    GlucoseStatus.IN_RANGE -> if (english) "In target range" else "Im Zielbereich"
    GlucoseStatus.HIGH -> if (english) "High" else "Hoch"
    GlucoseStatus.URGENT_HIGH -> if (english) "Critically high" else "Kritisch hoch"
}

@Composable
fun GlucoseStatus.label(): String = glucoseStatusLabel(this, isEnglishUi())

fun diabetesSettingsErrorText(error: DiabetesSettingsError, english: Boolean): String = when (error) {
    DiabetesSettingsError.URGENT_LOW_RANGE ->
        if (english) "Urgent-low threshold must be between 35 and 100 mg/dL." else "Kritisch-niedrig-Grenze muss zwischen 35 und 100 mg/dL liegen."

    DiabetesSettingsError.LOW_RANGE ->
        if (english) "Target low threshold must be between 45 and 150 mg/dL." else "Zielbereich-Untergrenze muss zwischen 45 und 150 mg/dL liegen."

    DiabetesSettingsError.HIGH_RANGE ->
        if (english) "Target high threshold must be between 120 and 350 mg/dL." else "Zielbereich-Obergrenze muss zwischen 120 und 350 mg/dL liegen."

    DiabetesSettingsError.URGENT_HIGH_RANGE ->
        if (english) "Urgent-high threshold must be between 180 and 450 mg/dL." else "Kritisch-hoch-Grenze muss zwischen 180 und 450 mg/dL liegen."

    DiabetesSettingsError.ORDER ->
        if (english) {
            "Thresholds must increase: urgent low < target low < target high < urgent high."
        } else {
            "Die Grenzen müssen aufsteigend sein: kritisch niedrig < Ziel von < Ziel bis < kritisch hoch."
        }

    DiabetesSettingsError.REPEAT_RANGE ->
        if (english) "Repeat interval must be between 5 and 240 minutes." else "Wiederholung muss zwischen 5 und 240 Minuten liegen."
}

@Composable
fun GlucoseSource.label(): String = when (this) {
    GlucoseSource.MANUAL -> tr("Manuell", "Manual")
    GlucoseSource.HEALTH_CONNECT -> "Health Connect"
    GlucoseSource.CSV -> "CSV"
}
