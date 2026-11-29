package com.example.projets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.QuranEvent
import com.example.timeline.formatSeconds
import com.example.ui.theme.AmiriQuranFontFamily
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusValidGreen
import com.example.ui.theme.StatusVerifyOrange
import com.example.ui.theme.TextSecondary

/**
 * Écran « Vérifier les légendes » (Partie 5 — obligatoire avant l'export).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyLegendsScreen(
    events: List<QuranEvent>,
    isFetchingVerse: Boolean,
    isPlaying: Boolean,
    statusBanner: String? = null,
    onClearBanner: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onBack: () -> Unit,
    onAuditionEvent: (QuranEvent) -> Unit,
    onShiftTiming: (String, Double, Double) -> Unit,
    onReloadFromAlQuran: (String, Int, Int) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onMarkValidated: (String) -> Unit,
    onValidateAll: () -> Unit
) {
    val pendingCount = events.count { it.requiresVerification }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        if (!statusBanner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusBanner)
            onClearBanner()
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianSurface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("verify_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text("Vérifier les légendes", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            text = if (pendingCount > 0) "$pendingCount verset(s) à vérifier" else "Tous les versets sont validés",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (pendingCount > 0) StatusVerifyOrange else StatusValidGreen
                        )
                    }
                },
                actions = {
                    if (isPlaying) {
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(Icons.Default.Pause, contentDescription = "Mettre en pause", tint = BurnishedGold)
                        }
                    }
                    if (events.isNotEmpty()) {
                        TextButton(
                            onClick = onValidateAll,
                            modifier = Modifier.testTag("validate_all_button")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tout valider", color = BurnishedGold, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Avertissement obligatoire (Partie 5)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StatusVerifyOrange.copy(alpha = 0.16f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = StatusVerifyOrange)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.verify_always_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            }

            if (isFetchingVerse) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = BurnishedGold, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Chargement depuis api.alquran.cloud...", color = BurnishedGold, style = MaterialTheme.typography.labelMedium)
                }
            }

            if (events.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Aucune légende coranique importée. Importez d'abord analyse.json.",
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(events, key = { it.id }) { event ->
                        VerifyVerseCard(
                            event = event,
                            onAudition = { onAuditionEvent(event) },
                            onShiftTiming = { ds, de -> onShiftTiming(event.id, ds, de) },
                            onReload = { s, a -> onReloadFromAlQuran(event.id, s, a) },
                            onDelete = { onDeleteEvent(event.id) },
                            onValidate = { onMarkValidated(event.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerifyVerseCard(
    event: QuranEvent,
    onAudition: () -> Unit,
    onShiftTiming: (Double, Double) -> Unit,
    onReload: (Int, Int) -> Unit,
    onDelete: () -> Unit,
    onValidate: () -> Unit
) {
    val isOrange = event.requiresVerification
    val statusColor = if (isOrange) StatusVerifyOrange else StatusValidGreen
    val statusLabel = if (isOrange) "À vérifier" else "Validé"
    val fullArabic = remember(event.mots) { event.mots.joinToString(" ") { it.raw } }

    var surahText by remember(event.id, event.sourate) { mutableStateOf(event.sourate.toString()) }
    var ayahText by remember(event.id, event.verset) { mutableStateOf(event.verset.toString()) }

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, statusColor.copy(alpha = 0.75f), RoundedCornerShape(14.dp))
            .clickable { onAudition() }
            .testTag("verify_verse_${event.sourate}_${event.verset}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // En-tête : Référence + Fiabilité + Statut
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Sourate ${event.sourate}:${event.verset} • ${(event.fiabilite * 100).toInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "${formatSeconds(event.debut)} → ${formatSeconds(event.fin)}${if (!event.complet) " • Verset partiel" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Texte arabe complet (Amiri Quran, RTL, non modifié)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = fullArabic,
                    fontFamily = AmiriQuranFontFamily,
                    fontSize = 22.sp,
                    lineHeight = 38.sp,
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianCardElevated)
                        .padding(12.dp)
                )
            }

            // Traduction française si disponible (pour vérification visuelle)
            if (event.traduction.isNotBlank()) {
                Text(
                    text = event.traduction,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            // Bouton d'écoute -3s avant le début
            OutlinedButton(
                onClick = onAudition,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = BurnishedGold)
                Spacer(Modifier.width(6.dp))
                Text("Écouter à l'oreille (-3 s avant le début)", color = BurnishedGold)
            }

            // Décalage début / fin ±0.1 s
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Début : ${formatSeconds(event.debut)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { onShiftTiming(-0.1, 0.0) }, modifier = Modifier.weight(1f)) {
                            Text("-0,1s", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { onShiftTiming(0.1, 0.0) }, modifier = Modifier.weight(1f)) {
                            Text("+0,1s", fontSize = 11.sp)
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fin : ${formatSeconds(event.fin)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { onShiftTiming(0.0, -0.1) }, modifier = Modifier.weight(1f)) {
                            Text("-0,1s", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { onShiftTiming(0.0, 0.1) }, modifier = Modifier.weight(1f)) {
                            Text("+0,1s", fontSize = 11.sp)
                        }
                    }
                }
            }

            // Corriger sourate / verset depuis api.alquran.cloud
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = surahText,
                    onValueChange = { surahText = it.filter(Char::isDigit) },
                    label = { Text("Sourate") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = ayahText,
                    onValueChange = { ayahText = it.filter(Char::isDigit) },
                    label = { Text("Verset") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val s = surahText.toIntOrNull() ?: event.sourate
                        val a = ayahText.toIntOrNull() ?: event.verset.coerceAtLeast(1)
                        onReload(s, a)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianCardElevated, contentColor = BurnishedGold),
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = "Recharger depuis api.alquran.cloud")
                }
            }

            // Actions Valider / Supprimer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer", tint = StatusErrorRed)
                }
                Button(
                    onClick = onValidate,
                    enabled = isOrange,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StatusValidGreen,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("validate_verse_${event.id}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isOrange) "Marquer comme Validé" else "Validé", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
