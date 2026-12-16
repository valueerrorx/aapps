package solutions.xapient.aapps.core.ui

import androidx.compose.runtime.Composable

// Bildschirm bleibt an, solange dieses Composable sichtbar ist
@Composable
expect fun KeepScreenOn()

// Laufende Runde oder Messung: solange sichtbar, kein Bewertungsdialog
@Composable
expect fun Busy()
