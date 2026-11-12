package com.pokemetrics.app.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pokemetrics.app.ui.DownloadState
import com.pokemetrics.app.ui.ImagePack

/** Dejar bajadas las imágenes de todos los Pokémon, para verlas sin conexión. */
@Composable
fun ImagesDialog(
    contextLabel: String,
    state: DownloadState?,
    onDownload: (ImagePack) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = state?.running == true
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Imágenes sin conexión") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Las imágenes se bajan de internet la primera vez que se ven (del repositorio público " +
                        "de PokeAPI) y se quedan guardadas en el móvil. Aquí puedes bajar de una vez las de " +
                        "todos los Pokémon de $contextLabel.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (running) "${state.pack.label}: ${state.done} de ${state.total}"
                        else "${state.pack.label}: listo (${state.done} de ${state.total})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(
                        progress = { if (state.total == 0) 1f else state.done.toFloat() / state.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!running) {
                    ImagePack.entries.forEach { pack ->
                        OutlinedButton(onClick = { onDownload(pack) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(pack.label)
                                Text(pack.detail, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (running) "Seguir en segundo plano" else "Cerrar") } },
        dismissButton = { if (running) TextButton(onClick = onCancel) { Text("Parar") } },
    )
}
