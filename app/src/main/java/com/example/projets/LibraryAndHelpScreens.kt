package com.example.projets

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.LibraryItemEntity
import com.example.data.model.LibraryCategory
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SoftGold
import com.example.ui.theme.StatusErrorRed
import com.example.ui.theme.StatusVerifyOrange
import com.example.ui.theme.TextSecondary

/**
 * Écran Bibliothèque personnelle & Sources libres de droits (Partie 10).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    items: List<LibraryItemEntity>,
    onBack: () -> Unit,
    onAddItem: (Uri, LibraryCategory) -> Unit,
    onToggleFavorite: (LibraryItemEntity) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(LibraryCategory.MUSIQUE) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { onAddItem(it, selectedCategory) }
    }

    val filtered = items.filter { it.category == selectedCategory.name }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianSurface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                title = { Text("Bibliothèque personnelle", color = Color.White) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LibraryCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, maxLines = 1) }
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        val mime = when (selectedCategory) {
                            LibraryCategory.MUSIQUE, LibraryCategory.EFFETS_SONORES -> arrayOf("audio/*")
                            LibraryCategory.VIDEOS_AMBIANCE -> arrayOf("video/*")
                            LibraryCategory.POLICES -> arrayOf("font/*", "application/octet-stream", "*/*")
                        }
                        picker.launch(mime)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianBg),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Importer (${selectedCategory.label})", fontWeight = FontWeight.Bold)
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Text(
                        "Aucun élément enregistré dans « ${selectedCategory.label} ».",
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.displayName,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onToggleFavorite(item) }) {
                                Icon(
                                    imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Favori",
                                    tint = if (item.isFavorite) BurnishedGold else TextSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteItem(item.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer", tint = StatusErrorRed)
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCardElevated),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BurnishedGold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Sources libres de droits",
                            style = MaterialTheme.typography.titleMedium,
                            color = SoftGold
                        )
                        Text(
                            "Vérifiez toujours la licence de chaque fichier avant toute publication.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StatusVerifyOrange
                        )
                        val sources = listOf(
                            "Pixabay (Vidéos, Musiques, Effets)" to "https://pixabay.com",
                            "Mixkit (Vidéos & Sons gratuits)" to "https://mixkit.co",
                            "Freesound (Effets sonores)" to "https://freesound.org"
                        )
                        sources.forEach { (label, url) ->
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(46.dp)
                            ) {
                                Text(label, color = Color.White, modifier = Modifier.weight(1f))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = BurnishedGold)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

/**
 * Écran Aide en français expliquant le flux complet (Partie 10).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(onBack: () -> Unit) {
    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianSurface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                title = { Text("Guide complet QuranCut", color = Color.White) }
            )
        }
    ) { innerPadding ->
        val steps = listOf(
            "1. Analyse dans Google Colab" to
                "Exécutez votre script Python quran_sous_titres.py sur la récitation audio/vidéo dans Google Colab pour générer le fichier analyse.json avec les mots Uthmani et leurs horodatages.",
            "2. Importation des médias et de analyse.json" to
                "Créez un projet dans QuranCut, importez vos vidéos ou images d'ambiance ainsi que l'audio de récitation via « Médias », puis importez analyse.json via « Légendes Coran ».",
            "3. Montage et style visuel" to
                "Enchaînez vos fonds sur la timeline (fondu enchaîné réglable), ajustez le style minimal des légendes (police Amiri Quran, 39 % de hauteur par défaut, surbrillance dorée optionnelle), ajoutez filtres, effets ou textes libres.",
            "4. Vérification obligatoire avant export" to
                "Ouvrez « Vérifier ». Les versets orange (< 80 % ou partiels) bloquent l'export. Touchez un verset pour l'écouter 3 secondes avant le début, corrigez la sourate/verset (rechargement depuis api.alquran.cloud) ou décalez de ±0,1 s, puis validez.",
            "5. Exportation et partage" to
                "Une fois tous les versets validés, ouvrez « Exporter » (720p ou 1080p, 30 ips). Le rendu utilise exactement le même moteur Canvas et Audio que l'aperçu, puis enregistrez dans la galerie ou partagez directement."
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(steps) { (title, desc) ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianSurface, RoundedCornerShape(14.dp))
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = BurnishedGold)
                    Text(desc, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        }
    }
}
