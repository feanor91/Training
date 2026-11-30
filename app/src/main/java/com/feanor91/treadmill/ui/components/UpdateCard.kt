package com.feanor91.treadmill.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.feanor91.treadmill.update.UpdateState

/**
 * Mise à jour de l'application depuis les Releases GitHub. [full] : carte permanente des Réglages (avec le bouton
 * de vérification) ; sinon bandeau de l'accueil, affiché seulement quand il y a quelque chose à faire.
 */
@Composable
fun UpdateCard(full: Boolean) {
    val updater = appContainer().updater
    val state by updater.state.collectAsState()

    val visible = full || state is UpdateState.Available || state is UpdateState.Downloading ||
        state is UpdateState.ReadyToInstall || state is UpdateState.NeedsPermission
    if (!visible) return

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (full) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val s = state) {
                is UpdateState.Available -> {
                    Text("Nouvelle version disponible (build ${s.build})", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Installée : build ${updater.currentBuild}" + if (s.sizeBytes > 0) " · ${"%.1f".format(s.sizeBytes / 1_000_000.0)} Mo" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(updater::download) { Text("Télécharger") }
                }
                is UpdateState.Downloading -> {
                    Text("Téléchargement… ${s.percent} %", style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
                }
                UpdateState.ReadyToInstall -> {
                    Text("Mise à jour téléchargée", style = MaterialTheme.typography.titleSmall)
                    Text("Android va demander de confirmer l'installation ; vos données sont conservées.", style = MaterialTheme.typography.bodySmall)
                    Button(updater::install) { Text("Installer") }
                }
                UpdateState.NeedsPermission -> {
                    Text("Autorisation requise", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Autorisez cette appli à installer des applications dans le réglage qui vient de s'ouvrir, puis revenez ici et touchez Installer.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(updater::install) { Text("Installer") }
                }
                else -> {
                    Text("Mise à jour de l'application", style = MaterialTheme.typography.titleSmall)
                    Text(
                        when (s) {
                            UpdateState.Checking -> "Vérification…"
                            UpdateState.UpToDate -> "Vous avez la dernière version (build ${updater.currentBuild})."
                            is UpdateState.Failed -> s.message
                            else -> "Build installé : ${updater.currentBuild}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row { OutlinedButton({ updater.check() }, enabled = s != UpdateState.Checking) { Text("Vérifier les mises à jour") } }
                }
            }
        }
    }
}
