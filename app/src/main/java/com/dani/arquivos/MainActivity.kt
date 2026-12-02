package com.dani.arquivos

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
    var arquivoAberto by remember { mutableStateOf<File?>(null) }
    var colunasGrade by remember { mutableIntStateOf(5) }
    var filtroExtensoes by remember { mutableStateOf<Set<String>?>(null) }
    var tituloFiltro by remember { mutableStateOf<String?>(null) }

    val espaco = remember { obterEspacoArmazenamento() }

    val voltarUmNivel: () -> Unit = {
        if (arquivoAberto != null) {
            arquivoAberto = null
        } else {
            val atual = pastaAtual
            val pai = atual?.parentFile
            if (filtroExtensoes != null || atual == null || atual == raizInterna || pai == null) {
                filtroExtensoes = null
                tituloFiltro = null
                pastaAtual = null
            } else {
                pastaAtual = pai
            }
        }
    }

    BackHandler(enabled = arquivoAberto != null || pastaAtual != null) {
        voltarUmNivel()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = Color(0xFF0A0A0C)
    ) {
        when {
            arquivoAberto != null -> {
                TelaVisualizadorInterno(
                    arquivo = arquivoAberto!!,
                    onFechar = { arquivoAberto = null },
                    onAbrirExterno = { abrirArquivoExterno(context, arquivoAberto!!) }
                )
            }
            pastaAtual == null -> {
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
                                filtroExtensoes = setOf("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "epub", "csv", "md", "json", "xml")
                                tituloFiltro = "Docs"
                                pastaAtual = raizInterna
                            }
                            CategoriaItem.IMAGENS -> {
                                filtroExtensoes = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
                                tituloFiltro = "Imagens"
                                pastaAtual = raizInterna
                            }
                            CategoriaItem.AUDIO -> {
                                filtroExtensoes = setOf("mp3", "wav", "ogg", "m4a", "flac", "aac", "opus")
                                tituloFiltro = "Áudio"
                                pastaAtual = raizInterna
                            }
                            CategoriaItem.VIDEOS -> {
                                filtroExtensoes = setOf("mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v")
                                tituloFiltro = "Vídeos"
                                pastaAtual = raizInterna
                            }
                            CategoriaItem.APK -> {
                                filtroExtensoes = setOf("apk", "apks", "xapk")
                                tituloFiltro = "Instalar arquivos"
                                pastaAtual = raizInterna
                            }
                        }
                    },
                    onAbrirGoogleDrive = { abrirGoogleDrive(context) },
                    onPedirPermissaoTotal = { pedirPermissaoManageStorage(context) }
                )
            }
            else -> {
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
                    onAbrirArquivo = { arquivo ->
                        val ext = arquivo.extension.lowercase()
                        if (ext == "apk") {
                            instalarApk(context, arquivo)
                        } else {
                            arquivoAberto = arquivo
                        }
                    },
                    onVoltar = voltarUmNivel
                )
            }
        }
    }
}

@Composable
fun TelaVisualizadorInterno(
    arquivo: File,
    onFechar: () -> Unit,
    onAbrirExterno: () -> Unit
) {
    val ext = arquivo.extension.lowercase()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
    ) {
        // Barra superior do visualizador interno
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141418))
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onFechar) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Voltar",
                    tint = Color.White
                )
            }
            Text(
                text = arquivo.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAbrirExterno) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Abrir fora",
                    tint = Color(0xFF90CAF9)
                )
            }
        }

        // Conteúdo de acordo com o tipo do arquivo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when (ext) {
                "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic" -> {
                    VisualizadorImagem(arquivo)
                }
                "mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v" -> {
                    ReprodutorVideo(arquivo)
                }
                "mp3", "wav", "ogg", "m4a", "flac", "aac", "opus" -> {
                    ReprodutorAudio(arquivo)
                }
                "pdf" -> {
                    VisualizadorPdf(arquivo)
                }
                "txt", "md", "json", "xml", "csv", "log", "kt", "java", "py", "html", "css", "js", "ini", "cfg" -> {
                    VisualizadorTexto(arquivo)
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.InsertDriveFile,
                            contentDescription = null,
                            tint = Color(0xFF90CAF9),
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = arquivo.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Tamanho: ${formatarTamanho(arquivo.length())}",
                            color = Color(0xFF9E9EA8),
                            fontSize = 13.sp
                        )
                        Button(
                            onClick = onAbrirExterno,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A2A34))
                        ) {
                            Text("Abrir com outro aplicativo", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VisualizadorImagem(arquivo: File) {
    var bitmap by remember(arquivo) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(arquivo) { mutableFloatStateOf(1f) }
    var offset by remember(arquivo) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(arquivo) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(arquivo.absolutePath, options)
                var sample = 1
                while (options.outWidth / sample > 2048 || options.outHeight / sample > 2048) {
                    sample *= 2
                }
                val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(arquivo.absolutePath, decodeOptions)
            } catch (_: Exception) {
                null
            }
        }
    }

    if (bitmap == null) {
        CircularProgressIndicator(color = Color(0xFF64B5F6))
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale > 1f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = arquivo.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }
    }
}

@Composable
fun ReprodutorVideo(arquivo: File) {
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                val controller = MediaController(ctx)
                controller.setAnchorView(this)
                setMediaController(controller)
                setVideoURI(Uri.fromFile(arquivo))
                setOnPreparedListener { mp ->
                    mp.isLooping = false
                    start()
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
fun ReprodutorAudio(arquivo: File) {
    var tocando by remember { mutableStateOf(false) }
    var posicaoMs by remember { mutableIntStateOf(0) }
    var duracaoMs by remember { mutableIntStateOf(1) }

    val player = remember(arquivo) {
        MediaPlayer().apply {
            try {
                setDataSource(arquivo.absolutePath)
                prepare()
                duracaoMs = duration.coerceAtLeast(1)
                start()
                tocando = true
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(player) {
        player.setOnCompletionListener {
            tocando = false
            posicaoMs = 0
        }
        onDispose {
            try {
                if (player.isPlaying) player.stop()
                player.release()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(tocando) {
        while (tocando) {
            try {
                posicaoMs = player.currentPosition
            } catch (_: Exception) {
            }
            delay(300)
        }
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A1E)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .background(Color(0xFF21263B), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF7986CB),
                    modifier = Modifier.size(44.dp)
                )
            }

            Text(
                text = arquivo.nameWithoutExtension,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Slider(
                value = posicaoMs.toFloat().coerceIn(0f, duracaoMs.toFloat()),
                onValueChange = { novoValor ->
                    posicaoMs = novoValor.toInt()
                    try {
                        player.seekTo(posicaoMs)
                    } catch (_: Exception) {
                    }
                },
                valueRange = 0f..duracaoMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF7986CB),
                    activeTrackColor = Color(0xFF7986CB)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatarTempo(posicaoMs), color = Color(0xFF9E9EA8), fontSize = 12.sp)
                Text(formatarTempo(duracaoMs), color = Color(0xFF9E9EA8), fontSize = 12.sp)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    val destino = (posicaoMs - 10_000).coerceAtLeast(0)
                    player.seekTo(destino)
                    posicaoMs = destino
                }) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(32.dp))
                }

                FilledIconButton(
                    onClick = {
                        if (player.isPlaying) {
                            player.pause()
                            tocando = false
                        } else {
                            player.start()
                            tocando = true
                        }
                    },
                    modifier = Modifier.size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF7986CB))
                ) {
                    Icon(
                        imageVector = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(onClick = {
                    val destino = (posicaoMs + 10_000).coerceAtMost(duracaoMs)
                    player.seekTo(destino)
                    posicaoMs = destino
                }) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

@Composable
fun VisualizadorPdf(arquivo: File) {
    var paginaAtual by remember(arquivo) { mutableIntStateOf(0) }
    var totalPaginas by remember(arquivo) { mutableIntStateOf(0) }
    var bitmapPagina by remember(arquivo) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(arquivo) { mutableFloatStateOf(1f) }
    var offset by remember(arquivo) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(arquivo, paginaAtual) {
        scale = 1f
        offset = Offset.Zero
        withContext(Dispatchers.IO) {
            try {
                val pfd = ParcelFileDescriptor.open(arquivo, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                totalPaginas = renderer.pageCount
                if (totalPaginas > 0) {
                    val index = paginaAtual.coerceIn(0, totalPaginas - 1)
                    val page = renderer.openPage(index)
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmapPagina = bmp
                }
                renderer.close()
                pfd.close()
            } catch (_: Exception) {
                bitmapPagina = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(paginaAtual) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        offset = if (scale > 1f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (bitmapPagina != null) {
                Image(
                    bitmap = bitmapPagina!!.asImageBitmap(),
                    contentDescription = "Página ${paginaAtual + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            } else {
                CircularProgressIndicator(color = Color(0xFFFFB74D))
            }
        }

        if (totalPaginas > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141418))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { if (paginaAtual > 0) paginaAtual-- },
                    enabled = paginaAtual > 0
                ) {
                    Text("Anterior", color = if (paginaAtual > 0) Color.White else Color.Gray)
                }

                Text(
                    text = "Página ${paginaAtual + 1} de $totalPaginas",
                    color = Color(0xFFFFB74D),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                TextButton(
                    onClick = { if (paginaAtual < totalPaginas - 1) paginaAtual++ },
                    enabled = paginaAtual < totalPaginas - 1
                ) {
                    Text("Próxima", color = if (paginaAtual < totalPaginas - 1) Color.White else Color.Gray)
                }
            }
        }
    }
}

@Composable
fun VisualizadorTexto(arquivo: File) {
    var texto by remember(arquivo) { mutableStateOf("Carregando...") }

    LaunchedEffect(arquivo) {
        texto = withContext(Dispatchers.IO) {
            try {
                if (arquivo.length() > 1024 * 1024) {
                    arquivo.bufferedReader().use { reader ->
                        val buffer = CharArray(100_000)
                        val lidos = reader.read(buffer)
                        if (lidos > 0) String(buffer, 0, lidos) + "\n\n... (arquivo grande truncado)" else ""
                    }
                } else {
                    arquivo.readText()
                }
            } catch (e: Exception) {
                "Erro ao ler texto: ${e.message}"
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Text(
            text = texto,
            color = Color(0xFFE4E4EC),
            fontSize = 14.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 20.sp
        )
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
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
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
    onAbrirArquivo: (File) -> Unit,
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
                .padding(horizontal = 8.dp, vertical = 10.dp),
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
                                if (isDir) {
                                    onNavegarPasta(item)
                                } else {
                                    onAbrirArquivo(item)
                                }
                            }
                            .padding(4.dp),
                        horizontalAlignment = if (colunas == 1) Alignment.Start else Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = if (colunas == 1) Arrangement.Start else Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isDir) Icons.Rounded.Folder else iconeParaArquivo(item),
                                contentDescription = null,
                                tint = if (isDir) Color(0xFFFFC107) else corParaArquivo(item),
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

private fun iconeParaArquivo(file: File): ImageVector {
    return when (file.extension.lowercase()) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic" -> Icons.Rounded.Image
        "mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v" -> Icons.Rounded.PlayCircle
        "mp3", "wav", "ogg", "m4a", "flac", "aac", "opus" -> Icons.Rounded.MusicNote
        "pdf" -> Icons.Rounded.PictureAsPdf
        "apk", "apks", "xapk" -> Icons.Rounded.Android
        else -> Icons.Rounded.InsertDriveFile
    }
}

private fun corParaArquivo(file: File): Color {
    return when (file.extension.lowercase()) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic" -> Color(0xFFF06292)
        "mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v" -> Color(0xFFBA68C8)
        "mp3", "wav", "ogg", "m4a", "flac", "aac", "opus" -> Color(0xFF7986CB)
        "pdf" -> Color(0xFFFF8A65)
        "apk", "apks", "xapk" -> Color(0xFF81C784)
        else -> Color(0xFF90CAF9)
    }
}

private fun listarItens(pasta: File, extensoesFiltro: Set<String>?): List<File> {
    if (!pasta.exists() || !pasta.canRead()) return emptyList()

    if (extensoesFiltro == null) {
        val filhos = pasta.listFiles() ?: return emptyList()
        return filhos
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    val encontrados = mutableListOf<File>()
    fun varrer(dir: File, profundidade: Int) {
        if (profundidade > 6) return
        val lista = dir.listFiles() ?: return
        for (f in lista) {
            val nome = f.name
            if (nome.startsWith(".")) continue
            if (f.isDirectory) {
                if (nome.equals("Android", ignoreCase = true)) continue
                varrer(f, profundidade + 1)
            } else if (extensoesFiltro.contains(f.extension.lowercase())) {
                encontrados.add(f)
            }
        }
    }
    varrer(pasta, 0)
    return encontrados.sortedByDescending { it.lastModified() }
}

private fun instalarApk(context: Context, arquivo: File) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            Toast.makeText(context, "Ative 'Permitir desta fonte' para instalar APKs", Toast.LENGTH_LONG).show()
            context.startActivity(permIntent)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", arquivo)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Não foi possível iniciar o instalador para ${arquivo.name}", Toast.LENGTH_SHORT).show()
    }
}

private fun abrirArquivoExterno(context: Context, arquivo: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", arquivo)
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(arquivo.extension.lowercase()) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Abrir com"))
    } catch (_: Exception) {
        Toast.makeText(context, "Nenhum app encontrado para ${arquivo.name}", Toast.LENGTH_SHORT).show()
    }
}

private fun formatarTempo(ms: Int): String {
    val totalSeg = (ms / 1000).coerceAtLeast(0)
    val min = totalSeg / 60
    val seg = totalSeg % 60
    return "%02d:%02d".format(min, seg)
}

private fun formatarTamanho(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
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
