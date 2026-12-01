@file:OptIn(ExperimentalMaterial3Api::class)

package com.worldiptvbest.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.worldiptvbest.app.R
import com.worldiptvbest.app.core.util.Load
import com.worldiptvbest.app.data.update.GhRelease
import com.worldiptvbest.app.data.update.UpdateCheck
import com.worldiptvbest.app.data.update.UpdateRepository
import com.worldiptvbest.app.ui.AppViewModelProvider
import com.worldiptvbest.app.ui.components.*

@Composable
fun UpdatesScreen(vm: UpdatesViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val context = LocalContext.current
    val check by vm.check.collectAsStateWithLifecycle()
    val releases by vm.releases.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val verified by vm.verified.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (check is Load.Idle) vm.check()
        if (releases is Load.Idle) vm.loadHistory()
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Versión instalada: ${vm.currentVersion}", style = MaterialTheme.typography.titleMedium)
            Text("Fuente oficial: github.com/${vm.repo}/releases", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Button(onClick = { vm.check(); vm.loadHistory() }, enabled = check !is Load.Loading) { Text(stringResource(R.string.update_check)) }
        }
        item {
            when (val c = check) {
                is Load.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                is Load.Error -> ErrorBox(c.message, onRetry = { vm.check() })
                is Load.Success -> when (val r = c.data) {
                    is UpdateCheck.UpToDate -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.update_none, r.current))
                    }
                    is UpdateCheck.Available -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.update_available, r.release.version), style = MaterialTheme.typography.titleMedium)
                            r.release.publishedAt?.let { Text(it.take(10), style = MaterialTheme.typography.bodySmall) }
                            Text(r.release.body?.takeIf { it.isNotBlank() } ?: "Sin notas de versión.", style = MaterialTheme.typography.bodyMedium)
                            val p = progress
                            val v = verified
                            when {
                                p != null -> {
                                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                                    TextButton(onClick = { vm.cancelDownload() }) { Text(stringResource(R.string.action_cancel)) }
                                }
                                v != null -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Firma verificada" + if (v.second) " y SHA-256 correcto." else ". (Esta versión no publica suma SHA-256.)",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Button(onClick = { vm.install(context) }) { Text(stringResource(R.string.update_install)) }
                                    Text("Android te pedirá confirmar la instalación. Tus ajustes y listas se conservan.", style = MaterialTheme.typography.bodySmall)
                                }
                                else -> Button(onClick = { vm.download(r.release) }) { Text(stringResource(R.string.update_download)) }
                            }
                        }
                    }
                }
                Load.Idle -> Unit
            }
        }
        error?.let { e -> item { ErrorBox(e) } }
        item { SectionTitle(stringResource(R.string.update_history)) }
        when (val r = releases) {
            is Load.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            is Load.Error -> item { Text(r.message, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            is Load.Success -> if (r.data.isEmpty()) item { Text("Aún no hay versiones publicadas.") } else items(r.data, key = { it.tagName }) { rel ->
                ReleaseItem(rel, isCurrent = UpdateRepository.compareVersions(rel.version, vm.currentVersion) == 0) {
                    rel.htmlUrl?.let { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) }
                }
            }
            Load.Idle -> Unit
        }
    }
}

@Composable
private fun ReleaseItem(rel: GhRelease, isCurrent: Boolean, onOpen: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth().focusHighlight()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rel.name ?: rel.tagName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (isCurrent) StatusPill("Instalada", MaterialTheme.colorScheme.primary)
                if (rel.prerelease) StatusPill("Beta", MaterialTheme.colorScheme.secondary)
            }
            rel.publishedAt?.let { Text(it.take(10), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            rel.body?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 6) }
        }
    }
}
