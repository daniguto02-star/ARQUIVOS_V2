package com.dani.arquivos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0A0A0C),
                    surface = Color(0xFF1A1A1E)
                )
            ) {
                AppArquivos()
            }
        }
    }
}

enum class CategoriaItem(
    val titulo: String,
    val icone: ImageVector,
    val corFundo: Color,
    val corIcone: Color
) {
    DOWNLOADS("Downloads", Icons.Rounded.Download, Color(0xFF173634), Color(0xFF4DB6AC)),
    DOCS("Docs", Icons.Rounded.Description, Color(0xFF382E1E), Color(0xFFFFB74D)),
    IMAGENS("Imagens", Icons.Rounded.Image, Color(0xFF381C29), Color(0xFFF06292)),
    AUDIO("Áudio", Icons.Rounded.MusicNote, Color(0xFF21263B), Color(0xFF7986CB)),
    VIDEOS("Vídeos", Icons.Rounded.PlayArrow, Color(0xFF2C1D38), Color(0xFFBA68C8)),
    APK("Instalar arquivos", Icons.Rounded.Android, Color(0xFF233622), Color(0xFF81C784))
}

@Composable
fun AppArquivos() {
    val context = LocalContext.current
    val raizInterna = Environment.getExternalStorageDirectory()

    var pastaAtual by remember { mutableStateOf<File?>(null) }
    var colunasGrade by remember { mutableIntStateOf(5) }
    var filtroExtensoes by remember { mutableStateOf<Set<String>?>(null) }
    var tituloFiltro by remember { mutableStateOf<String?>(null) }

    val espaco = remember { obterEspacoArmazenamento() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A0A0C)
    ) {
        if (pastaAtual == null) {
            TelaInicial(
                espacoUsadoGb = espaco.first,
                espacoTotalGb = espaco.second,
                onAbrirArmazenamentoInterno = {
                    filtroExtensoes = null
                    tituloFiltro = null
                    pastaAtual = raizInterna
                },
                onAbrirCategoria = { cat ->
                    when (cat) {
                        CategoriaItem.DOWNLOADS -> {
                            filtroExtensoes = null
                            tituloFiltro = "Downloads"
                            pastaAtual = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                        }
                        CategoriaItem.DOCS -> {
                            filtroExtensoes = setOf("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "epub")
                            tituloFiltro = "Docs"
                            pastaAtual = raizInterna
                        }
                        CategoriaItem.IMAGENS -> {
                            filtroExtensoes = setOf("jpg", "jpeg", "png", "webp", "gif")
                            tituloFiltro = "Imagens"
                            pastaAtual = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                        }
                        CategoriaItem.AUDIO -> {
                            filtroExtensoes = setOf("mp3", "wav", "ogg", "m4a", "flac")
                            tituloFiltro = "Áudio"
                            pastaAtual = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                        }
                        CategoriaItem.VIDEOS -> {
                            filtroExtensoes = setOf("mp4", "mkv", "avi", "mov", "3gp")
                            tituloFiltro = "Vídeos"
                            pastaAtual = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                        }
                        CategoriaItem.APK -> {
                            filtroExtensoes = setOf("apk")
                            tituloFiltro = "Instalar arquivos"
                            pastaAtual = raizInterna
                        }
                    }
                },
                onAbrirGoogleDrive = { abrirGoogleDrive(context) },
                onPedirPermissaoTotal = { pedirPermissaoManageStorage(context) }
            )
        } else {
            TelaExplorador(
                pastaAtual = pastaAtual!!,
                tituloPersonalizado = tituloFiltro,
                extensoesFiltro = filtroExtensoes,
                colunas = colunasGrade,
                onAlterarColunas = { novasColunas -> colunasGrade = novasColunas },
                onNavegarPasta = { destino ->
                    filtroExtensoes = null
                    tituloFiltro = null
                    pastaAtual = destino
                },
                onVoltar = {
                    val pai = pastaAtual?.parentFile
                    if (filtroExtensoes != null || pastaAtual == raizInterna || pai == null) {
                        filtroExtensoes = null
                        tituloFiltro = null
                        pastaAtual = null
                    } else {
                        pastaAtual = pai
                    }
                }
            )
        }
    }
}

@Composable
fun TelaInicial(
    espacoUsadoGb: Float,
    espacoTotalGb: Float,
    onAbrirArmazenamentoInterno: () -> Unit,
    onAbrirCategoria: (CategoriaItem) -> Unit,
    onAbrirGoogleDrive: () -> Unit,
    onPedirPermissaoTotal: () -> Unit
) {
    val porcentagem = if (espacoTotalGb > 0f) (espacoUsadoGb / espacoTotalGb).coerceIn(0f, 1f) else 0f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Text(
                text = "Meus Arquivos",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1E)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CategoriaItem.entries.chunked(2).forEach { linha ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            linha.forEach { cat ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onAbrirCategoria(cat) }
                                        .padding(vertical = 4.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(cat.corFundo, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = cat.icone,
                                            contentDescription = cat.titulo,
                                            tint = cat.corIcone,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = cat.titulo,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Armazenamento",
                color = Color(0xFF9E9EA8),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1E)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAbrirArmazenamentoInterno() }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Smartphone,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Armazenamento interno",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(porcentagem * 100).toInt()}% usados",
                                color = Color(0xFF64B5F6),
                                fontSize = 13.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${"%.1f".format(espacoUsadoGb)} GB / ${"%.0f".format(espacoTotalGb)} GB",
                                color = Color(0xFFD0D0D8),
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { porcentagem },
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF64B5F6),
                                trackColor = Color(0xFF2E2E36)
                            )
                        }
                    }

                    HorizontalDivider(
                        color = Color(0xFF28282E),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAbrirGoogleDrive() }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cloud,
                            contentDescription = null,
                            tint = Color(0xFFFFCA28),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Drive",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Abrir arquivos na nuvem",
                                color = Color(0xFF9E9EA8),
                                fontSize = 13.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = Color(0xFF7A7A86)
                        )
                    }

                    HorizontalDivider(
                        color = Color(0xFF28282E),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPedirPermissaoTotal() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = Color(0xFF90CAF9),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Permitir acesso total às pastas",
                            color = Color(0xFF90CAF9),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TelaExplorador(
    pastaAtual: File,
    tituloPersonalizado: String?,
    extensoesFiltro: Set<String>?,
    colunas: Int,
    onAlterarColunas: (Int) -> Unit,
    onNavegarPasta: (File) -> Unit,
    onVoltar: () -> Unit
) {
    val itens = remember(pastaAtual, extensoesFiltro) {
        listarItens(pastaAtual, extensoesFiltro)
    }
    val formatoData = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoltar) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = Color.White
                )
            }
            Text(
                text = tituloPersonalizado ?: pastaAtual.name.ifEmpty { "Armazenamento" },
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            listOf(1, 4, 5).forEach { opcao ->
                val ativo = colunas == opcao
                TextButton(
                    onClick = { onAlterarColunas(opcao) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (ativo) Color(0xFF2A2A34) else Color.Transparent)
                ) {
                    Text(
                        text = if (opcao == 1) "Lista" else "${opcao}x${opcao}",
                        color = if (ativo) Color(0xFFFFCA28) else Color(0xFF9E9EA8),
                        fontSize = 12.sp,
                        fontWeight = if (ativo) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        if (itens.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Nenhum item encontrado aqui",
                    color = Color(0xFF8E8E98),
                    fontSize = 14.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(colunas),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(itens) { item ->
                    val isDir = item.isDirectory
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (isDir) onNavegarPasta(item)
                            }
                            .padding(4.dp),
                        horizontalAlignment = if (colunas == 1) Alignment.Start else Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (colunas == 1) Arrangement.Start else Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isDir) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = if (isDir) Color(0xFFFFC107) else Color(0xFF90CAF9),
                                modifier = Modifier.size(
                                    when {
                                        colunas == 1 -> 36.dp
                                        colunas >= 5 -> 38.dp
                                        else -> 46.dp
                                    }
                                )
                            )
                            if (colunas == 1) {
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = item.name,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatoData.format(Date(item.lastModified())),
                                        color = Color(0xFF8E8E98),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        if (colunas > 1) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.name,
                                color = Color.White,
                                fontSize = if (colunas >= 5) 10.sp else 12.sp,
                                lineHeight = if (colunas >= 5) 12.sp else 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            if (colunas < 5) {
                                Text(
                                    text = formatoData.format(Date(item.lastModified())),
                                    color = Color(0xFF8E8E98),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun listarItens(pasta: File, extensoesFiltro: Set<String>?): List<File> {
    if (!pasta.exists() || !pasta.canRead()) return emptyList()
    val filhos = pasta.listFiles() ?: return emptyList()
    return filhos
        .filter { arquivo ->
            if (extensoesFiltro == null) {
                true
            } else {
                !arquivo.isDirectory && extensoesFiltro.contains(arquivo.extension.lowercase())
            }
        }
        .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
}

private fun obterEspacoArmazenamento(): Pair<Float, Float> {
    return try {
        val stat = StatFs(Environment.getExternalStorageDirectory().path)
        val totalBytes = stat.blockCountLong * stat.blockSizeLong
        val disponivelBytes = stat.availableBlocksLong * stat.blockSizeLong
        val usadoBytes = (totalBytes - disponivelBytes).coerceAtLeast(0L)
        val gb = 1024f * 1024f * 1024f
        Pair(usadoBytes / gb, totalBytes / gb)
    } catch (_: Exception) {
        Pair(0f, 0f)
    }
}

private fun abrirGoogleDrive(context: Context) {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "*/*"
        putExtra(
            "android.provider.extra.INITIAL_URI",
            Uri.parse("content://com.google.android.apps.docs.storage/document")
        )
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        context.startActivity(fallback)
    }
}

private fun pedirPermissaoManageStorage(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    }
}
