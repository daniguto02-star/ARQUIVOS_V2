package com.dani.arquivos

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.Settings
import android.util.Rational
import android.webkit.MimeTypeMap
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val EXTENSOES_VIDEO = setOf("mp4", "mkv", "avi", "mov", "3gp", "webm", "m4v")
private val EXTENSOES_IMAGEM = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
private val EXTENSOES_AUDIO = setOf("mp3", "wav", "ogg", "m4a", "flac", "aac", "opus")
private val EXTENSOES_TEXTO = setOf("txt", "md", "json", "xml", "csv", "log", "kt", "java", "py", "html", "css", "js", "ini", "cfg")

class MainActivity : ComponentActivity() {
    var emModoPip by mutableStateOf(false)
        private set

    var pedidoPipAtivo by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF0A0A0C),
                    surface = Color(0xFF1A1A1E)
                )
            ) {
                AppArquivos(
                    emModoPip = emModoPip,
                    pedidoPipAtivo = pedidoPipAtivo,
                    onSolicitarPip = { dispararPictureInPicture(this) }
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pedidoPipAtivo && !emModoPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            dispararPictureInPicture(this, silencioso = true)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        emModoPip = isInPictureInPictureMode
    }
}

private fun dispararPictureInPicture(activity: Activity, silencioso: Boolean = false) {
    val suporta = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    if (!suporta) {
        if (!silencioso) {
            Toast.makeText(activity, "Picture-in-Picture não suportado neste dispositivo", Toast.LENGTH_SHORT).show()
        }
        return
    }
    try {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(true)
            builder.setSeamlessResizeEnabled(true)
        }
        val params = builder.build()
        activity.setPictureInPictureParams(params)
        val ok = activity.enterPictureInPictureMode(params)
        if (!ok && !silencioso) {
            Toast.makeText(activity, "Ative PiP para 'Arquivos' nas configurações do aparelho", Toast.LENGTH_LONG).show()
        }
    } catch (_: Exception) {
        if (!silencioso) {
            Toast.makeText(activity, "Não foi possível abrir janela flutuante agora", Toast.LENGTH_SHORT).show()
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
fun AppArquivos(
    emModoPip: Boolean = false,
    pedidoPipAtivo: Boolean = false,
    onSolicitarPip: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val raizInterna = Environment.getExternalStorageDirectory()

    var pastaAtual by remember { mutableStateOf<File?>(null) }
    var arquivoAberto by remember { mutableStateOf<File?>(null) }
    var listaArquivosContexto by remember { mutableStateOf<List<File>>(emptyList()) }
    var colunasGrade by remember { mutableIntStateOf(5) }
    var filtroExtensoes by remember { mutableStateOf<Set<String>?>(null) }
    var tituloFiltro by remember { mutableStateOf<String?>(null) }

    val espaco = remember { obterEspacoArmazenamento() }

    val voltarUmNivel: () -> Unit = {
        if (arquivoAberto != null) {
            activity?.pedidoPipAtivo = false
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

    BackHandler(enabled = !emModoPip && (arquivoAberto != null || pastaAtual != null)) {
        voltarUmNivel()
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .then(if (!emModoPip) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
        color = Color(0xFF0A0A0C)
    ) {
        when {
            arquivoAberto != null -> {
                val proximoVideo = remember(arquivoAberto, listaArquivosContexto) {
                    val atual = arquivoAberto
                    if (atual == null) null
                    else {
                        val videos = listaArquivosContexto.filter { it.extension.lowercase() in EXTENSOES_VIDEO }
                        val idx = videos.indexOfFirst { it.absolutePath == atual.absolutePath }
                        if (idx >= 0 && idx + 1 < videos.size) videos[idx + 1] else null
                    }
                }
                TelaVisualizadorInterno(
                    arquivo = arquivoAberto!!,
                    proximoVideo = proximoVideo,
                    onSelecionarVideo = { prox -> arquivoAberto = prox },
                    emModoPip = emModoPip,
                    onSolicitarPip = onSolicitarPip,
                    onFechar = {
                        activity?.pedidoPipAtivo = false
                        arquivoAberto = null
                    },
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
                                filtroExtensoes = EXTENSOES_IMAGEM
                                tituloFiltro = "Imagens"
                                pastaAtual = raizInterna
                            }
                            CategoriaItem.AUDIO -> {
                                filtroExtensoes = EXTENSOES_AUDIO
                                tituloFiltro = "Áudio"
                                pastaAtual = raizInterna
                            }
                            CategoriaItem.VIDEOS -> {
                                filtroExtensoes = EXTENSOES_VIDEO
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
                    onAbrirArquivo = { arquivo, itensDaLista ->
                        val ext = arquivo.extension.lowercase()
                        if (ext == "apk") {
                            instalarApk(context, arquivo)
                        } else {
                            listaArquivosContexto = itensDaLista.filter { !it.isDirectory }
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
    proximoVideo: File?,
    onSelecionarVideo: (File) -> Unit,
    emModoPip: Boolean,
    onSolicitarPip: () -> Unit,
    onFechar: () -> Unit,
    onAbrirExterno: () -> Unit
) {
    val ext = arquivo.extension.lowercase()
    val ehVideo = ext in EXTENSOES_VIDEO

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
    ) {
        if (!emModoPip && !ehVideo) {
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
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when {
                ehVideo -> {
                    ReprodutorVideoAvancado(
                        arquivo = arquivo,
                        proximoVideo = proximoVideo,
                        onSelecionarVideo = onSelecionarVideo,
                        emModoPip = emModoPip,
                        onSolicitarPip = onSolicitarPip,
                        onVoltar = onFechar,
                        onAbrirExterno = onAbrirExterno
                    )
                }
                ext in EXTENSOES_IMAGEM -> {
                    VisualizadorImagem(arquivo)
                }
                ext in EXTENSOES_AUDIO -> {
                    ReprodutorAudio(arquivo)
                }
                ext == "pdf" -> {
                    VisualizadorPdf(arquivo)
                }
                ext in EXTENSOES_TEXTO -> {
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
fun ReprodutorVideoAvancado(
    arquivo: File,
    proximoVideo: File?,
    onSelecionarVideo: (File) -> Unit,
    emModoPip: Boolean,
    onSolicitarPip: () -> Unit,
    onVoltar: () -> Unit,
    onAbrirExterno: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val mainActivity = context as? MainActivity
    val lifecycleOwner = activity as? LifecycleOwner
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var audioBackgroundPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var usandoAudioBackground by remember { mutableStateOf(false) }

    var tocando by remember(arquivo) { mutableStateOf(true) }
    var posicaoMs by remember(arquivo) { mutableIntStateOf(0) }
    var duracaoMs by remember(arquivo) { mutableIntStateOf(1) }
    var velocidade by remember { mutableFloatStateOf(1.0f) }

    var autoplayProximo by remember { mutableStateOf(true) }
    var loopMesmoVideo by remember { mutableStateOf(false) }
    var tocarEmSegundoPlano by remember { mutableStateOf(true) }
    var mostrarControles by remember { mutableStateOf(true) }
    var mostrarVelocidades by remember { mutableStateOf(false) }
    var modoEdicaoAberto by remember { mutableStateOf(false) }

    var feedbackGesto by remember { mutableStateOf<String?>(null) }
    var brilhoAtual by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.6f
        )
    }
    var volumeAtual by remember {
        mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
    }
    val volumeMaximo = remember {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    val velocidadesDisponiveis = listOf(0.25f, 0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

    LaunchedEffect(arquivo) {
        mainActivity?.pedidoPipAtivo = true
    }

    fun aplicarVelocidadeSegura(mp: MediaPlayer?, novaVel: Float) {
        if (mp == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            val estavaTocando = mp.isPlaying
            val params = mp.playbackParams.setSpeed(novaVel)
            mp.playbackParams = params
            if (!estavaTocando) {
                mp.pause()
            }
        } catch (_: Exception) {
        }
    }

    fun aplicarVelocidade(novaVel: Float) {
        velocidade = novaVel
        aplicarVelocidadeSegura(mediaPlayerRef, novaVel)
        aplicarVelocidadeSegura(audioBackgroundPlayer, novaVel)
    }

    fun acionarFimDoVideo() {
        when {
            loopMesmoVideo -> {
                posicaoMs = 0
                try {
                    videoViewRef?.seekTo(0)
                    videoViewRef?.start()
                    aplicarVelocidadeSegura(mediaPlayerRef, velocidade)
                } catch (_: Exception) {
                }
                tocando = true
            }
            autoplayProximo && proximoVideo != null -> {
                onSelecionarVideo(proximoVideo)
            }
            else -> {
                tocando = false
            }
        }
    }

    fun buscarPara(novoMs: Int, mensagem: String? = null) {
        val alvo = novoMs.coerceIn(0, duracaoMs)
        posicaoMs = alvo
        try {
            if (usandoAudioBackground) {
                audioBackgroundPlayer?.seekTo(alvo)
            } else {
                videoViewRef?.seekTo(alvo)
            }
        } catch (_: Exception) {
        }
        if (mensagem != null) {
            feedbackGesto = mensagem
        }
    }

    fun alternarPlayPause() {
        try {
            if (usandoAudioBackground) {
                val bg = audioBackgroundPlayer ?: return
                if (bg.isPlaying) {
                    bg.pause()
                    tocando = false
                } else {
                    bg.start()
                    aplicarVelocidadeSegura(bg, velocidade)
                    tocando = true
                }
                return
            }
            val vv = videoViewRef ?: return
            if (vv.isPlaying) {
                vv.pause()
                tocando = false
            } else {
                vv.start()
                aplicarVelocidadeSegura(mediaPlayerRef, velocidade)
                tocando = true
            }
        } catch (_: Exception) {
        }
    }

    fun pararAudioBackground() {
        usandoAudioBackground = false
        try {
            audioBackgroundPlayer?.let { bg ->
                if (bg.isPlaying) bg.stop()
                bg.release()
            }
        } catch (_: Exception) {
        }
        audioBackgroundPlayer = null
    }

    fun iniciarAudioBackground(posicaoInicialMs: Int) {
        pararAudioBackground()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                setDataSource(arquivo.absolutePath)
                prepare()
                seekTo(posicaoInicialMs.coerceAtLeast(0))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && velocidade != 1.0f) {
                    playbackParams = playbackParams.setSpeed(velocidade)
                }
                setOnCompletionListener {
                    if (loopMesmoVideo) {
                        seekTo(0)
                        start()
                    } else if (autoplayProximo && proximoVideo != null) {
                        onSelecionarVideo(proximoVideo)
                    } else {
                        tocando = false
                    }
                }
                start()
            }
            audioBackgroundPlayer = mp
            usandoAudioBackground = true
        } catch (_: Exception) {
        }
    }

    fun capturarQuadroReal() {
        val posAtual = try {
            if (usandoAudioBackground) audioBackgroundPlayer?.currentPosition ?: posicaoMs
            else videoViewRef?.currentPosition ?: posicaoMs
        } catch (_: Exception) {
            posicaoMs
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(arquivo.absolutePath)
            val tempoUs = (posAtual.coerceAtLeast(0)) * 1000L
            val frame = retriever.getFrameAtTime(tempoUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(tempoUs)

            if (frame == null) {
                Toast.makeText(context, "Não foi possível extrair o quadro do vídeo", Toast.LENGTH_SHORT).show()
                return
            }

            val pastaCapturas = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "ArquivosCapturas"
            )
            if (!pastaCapturas.exists()) pastaCapturas.mkdirs()

            val nome = "CAP_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.png"
            val destino = File(pastaCapturas, nome)
            FileOutputStream(destino).use { out ->
                frame.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            Toast.makeText(context, "Captura salva em Pictures/ArquivosCapturas/$nome", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Erro ao capturar tela: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    DisposableEffect(arquivo) {
        onDispose {
            pararAudioBackground()
        }
    }

    DisposableEffect(lifecycleOwner, tocarEmSegundoPlano, emModoPip, tocando, posicaoMs) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val posRetomada = if (usandoAudioBackground) {
                        audioBackgroundPlayer?.currentPosition ?: posicaoMs
                    } else {
                        posicaoMs
                    }
                    pararAudioBackground()
                    try {
                        videoViewRef?.let { vv ->
                            vv.seekTo(posRetomada)
                            if (tocando && !vv.isPlaying) {
                                vv.start()
                                aplicarVelocidadeSegura(mediaPlayerRef, velocidade)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val posAtual = try {
                        videoViewRef?.currentPosition ?: posicaoMs
                    } catch (_: Exception) {
                        posicaoMs
                    }
                    posicaoMs = posAtual
                    if (tocarEmSegundoPlano && tocando && !emModoPip) {
                        try {
                            videoViewRef?.pause()
                        } catch (_: Exception) {
                        }
                        iniciarAudioBackground(posAtual)
                    } else if (!emModoPip) {
                        try {
                            videoViewRef?.pause()
                        } catch (_: Exception) {
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(feedbackGesto) {
        if (feedbackGesto != null) {
            delay(850)
            feedbackGesto = null
        }
    }

    LaunchedEffect(tocando, arquivo, autoplayProximo, loopMesmoVideo, usandoAudioBackground) {
        while (true) {
            try {
                if (usandoAudioBackground) {
                    audioBackgroundPlayer?.let { bg ->
                        val dur = bg.duration
                        if (dur > 0) duracaoMs = dur
                        if (bg.isPlaying) {
                            posicaoMs = bg.currentPosition
                        }
                    }
                } else {
                    videoViewRef?.let { vv ->
                        val dur = vv.duration
                        if (dur > 0) duracaoMs = dur
                        if (vv.isPlaying) {
                            val atual = vv.currentPosition
                            posicaoMs = atual
                            tocando = true
                            if (dur > 1000 && atual >= dur - 450) {
                                acionarFimDoVideo()
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
            delay(500)
        }
    }

    if (modoEdicaoAberto && !emModoPip) {
        EditorVideoTela(
            arquivo = arquivo,
            duracaoMs = duracaoMs,
            posicaoInicialMs = posicaoMs,
            onFechar = { modoEdicaoAberto = false }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        key(arquivo.absolutePath) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.fromFile(arquivo))
                        setOnPreparedListener { mp ->
                            mediaPlayerRef = mp
                            duracaoMs = duration.coerceAtLeast(1)
                            if (posicaoMs > 0) {
                                seekTo(posicaoMs)
                            }
                            if (velocidade != 1.0f) {
                                aplicarVelocidadeSegura(mp, velocidade)
                            }
                            if (tocando) {
                                start()
                            }
                        }
                        setOnCompletionListener {
                            acionarFimDoVideo()
                        }
                    }.also { videoViewRef = it }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!emModoPip) {
            var acumBrilho = 0f
            var acumVolumePx = 0f
            var acumSeekMs = 0
            var gestoHorizontalAtivo = false

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(arquivo, duracaoMs) {
                        detectTapGestures(
                            onTap = { mostrarControles = !mostrarControles },
                            onDoubleTap = { offset ->
                                if (offset.x < size.width / 2f) {
                                    buscarPara(posicaoMs - 10_000, "⏪ -10s")
                                } else {
                                    buscarPara(posicaoMs + 10_000, "⏩ +10s")
                                }
                            }
                        )
                    }
                    .pointerInput(arquivo, duracaoMs) {
                        detectDragGestures(
                            onDragStart = {
                                acumBrilho = 0f
                                acumVolumePx = 0f
                                acumSeekMs = 0
                                gestoHorizontalAtivo = false
                            },
                            onDragEnd = {
                                if (gestoHorizontalAtivo && acumSeekMs != 0) {
                                    buscarPara(posicaoMs + acumSeekMs)
                                }
                                gestoHorizontalAtivo = false
                                acumSeekMs = 0
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x
                                val dy = dragAmount.y

                                if (!gestoHorizontalAtivo && abs(dx) > abs(dy) * 1.3f && abs(dx) > 6f) {
                                    gestoHorizontalAtivo = true
                                }

                                if (gestoHorizontalAtivo) {
                                    val deltaMs = ((dx / size.width.coerceAtLeast(1)) * 60_000f).toInt()
                                    acumSeekMs += deltaMs
                                    val alvoPreview = (posicaoMs + acumSeekMs).coerceIn(0, duracaoMs)
                                    val sinal = if (acumSeekMs >= 0) "+" else ""
                                    feedbackGesto = "${formatarTempo(alvoPreview)} ($sinal${acumSeekMs / 1000}s)"
                                } else {
                                    val ladoEsquerdo = change.position.x < size.width / 2f
                                    if (ladoEsquerdo) {
                                        acumBrilho += -dy / 420f
                                        val novoBrilho = (brilhoAtual + acumBrilho).coerceIn(0.05f, 1.0f)
                                        brilhoAtual = novoBrilho
                                        acumBrilho = 0f
                                        activity?.window?.let { win ->
                                            val lp = win.attributes
                                            lp.screenBrightness = novoBrilho
                                            win.attributes = lp
                                        }
                                        feedbackGesto = "☀️ Brilho: ${(novoBrilho * 100).toInt()}%"
                                    } else {
                                        acumVolumePx += -dy
                                        val passos = (acumVolumePx / 22f).toInt()
                                        if (passos != 0) {
                                            val volSistema = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            val novoVol = (volSistema + passos).coerceIn(0, volumeMaximo)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, novoVol, 0)
                                            volumeAtual = novoVol
                                            acumVolumePx -= passos * 22f
                                            val pct = ((novoVol.toFloat() / volumeMaximo) * 100).toInt()
                                            feedbackGesto = "🔊 Volume: $pct%"
                                        }
                                    }
                                }
                            }
                        )
                    }
            )
        }

        if (feedbackGesto != null && !emModoPip) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC18181E), RoundedCornerShape(16.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = feedbackGesto!!,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (!emModoPip && mostrarControles) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0x990A0A0C))
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    mainActivity?.pedidoPipAtivo = false
                    pararAudioBackground()
                    onVoltar()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
                }
                Text(
                    text = arquivo.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { modoEdicaoAberto = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar vídeo", tint = Color(0xFFCE93D8))
                }
                IconButton(onClick = { capturarQuadroReal() }) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = "Capturar tela", tint = Color(0xFF4DB6AC))
                }
                IconButton(onClick = { onSolicitarPip() }) {
                    Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = "Janela flutuante", tint = Color(0xFFFFCA28))
                }
                IconButton(onClick = onAbrirExterno) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir fora", tint = Color(0xFF90CAF9))
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xCC0A0A0C))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = mostrarVelocidades || velocidade != 1.0f,
                        onClick = { mostrarVelocidades = !mostrarVelocidades },
                        label = { Text("${velocidade}x", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )

                    FilterChip(
                        selected = autoplayProximo,
                        onClick = { autoplayProximo = !autoplayProximo },
                        label = { Text("Autoplay (próximo)", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )

                    FilterChip(
                        selected = loopMesmoVideo,
                        onClick = { loopMesmoVideo = !loopMesmoVideo },
                        label = { Text("Loop", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.RepeatOne, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )

                    FilterChip(
                        selected = tocarEmSegundoPlano,
                        onClick = { tocarEmSegundoPlano = !tocarEmSegundoPlano },
                        label = { Text("2º plano / Tela off", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }

                if (mostrarVelocidades) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        velocidadesDisponiveis.forEach { vel ->
                            val selecionada = velocidade == vel
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selecionada) Color(0xFFBA68C8) else Color(0xFF22222B))
                                    .clickable {
                                        aplicarVelocidade(vel)
                                        mostrarVelocidades = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${vel}x",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (selecionada) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                Slider(
                    value = posicaoMs.toFloat().coerceIn(0f, duracaoMs.toFloat()),
                    onValueChange = { valor ->
                        buscarPara(valor.toInt())
                    },
                    valueRange = 0f..duracaoMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFBA68C8),
                        activeTrackColor = Color(0xFFBA68C8)
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatarTempo(posicaoMs)} / ${formatarTempo(duracaoMs)}",
                        color = Color(0xFFD0D0D8),
                        fontSize = 12.sp
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { buscarPara(posicaoMs - 10_000, "⏪ -10s") }) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Voltar 10s", tint = Color.White)
                        }
                        FilledIconButton(
                            onClick = { alternarPlayPause() },
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFFBA68C8))
                        ) {
                            Icon(
                                imageVector = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White
                            )
                        }
                        IconButton(onClick = { buscarPara(posicaoMs + 10_000, "⏩ +10s") }) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Avançar 10s", tint = Color.White)
                        }
                        if (proximoVideo != null) {
                            IconButton(onClick = { onSelecionarVideo(proximoVideo) }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Próximo vídeo", tint = Color(0xFFBA68C8))
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class AbaEditorVideo(val rotulo: String, val icone: ImageVector) {
    EDITOR("Editor", Icons.Rounded.ContentCut),
    MUSICA("Música", Icons.Rounded.MusicNote),
    LEGENDAS("Legendas", Icons.Rounded.Title),
    PROPORCAO("Proporção", Icons.Rounded.Crop),
    AJUSTAR("Ajustar", Icons.Rounded.Tune),
    FILTROS("Filtros", Icons.Rounded.AutoAwesome)
}

@Composable
fun EditorVideoTela(
    arquivo: File,
    duracaoMs: Int,
    posicaoInicialMs: Int,
    onFechar: () -> Unit
) {
    val context = LocalContext.current
    var abaAtiva by remember { mutableStateOf(AbaEditorVideo.EDITOR) }
    var tempoAtualMs by remember { mutableIntStateOf(posicaoInicialMs.coerceIn(0, duracaoMs.coerceAtLeast(1))) }
    var inicioCorteMs by remember { mutableIntStateOf(0) }
    var fimCorteMs by remember { mutableIntStateOf(duracaoMs.coerceAtLeast(1000)) }
    var legendaTexto by remember { mutableStateOf("") }
    var proporcaoLabel by remember { mutableStateOf("Original") }
    var filtroNome by remember { mutableStateOf("Original") }
    var brilhoEdicao by remember { mutableFloatStateOf(0f) }
    var volumeEdicao by remember { mutableFloatStateOf(1f) }

    val historico = remember { mutableStateListOf<String>() }
    val refeitos = remember { mutableStateListOf<String>() }

    var quadroPreview by remember(arquivo) { mutableStateOf<Bitmap?>(null) }
    var miniaturas by remember(arquivo) { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(arquivo, tempoAtualMs) {
        withContext(Dispatchers.IO) {
            val retr = MediaMetadataRetriever()
            try {
                retr.setDataSource(arquivo.absolutePath)
                quadroPreview = retr.getFrameAtTime(tempoAtualMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                if (miniaturas.isEmpty()) {
                    val durUs = (duracaoMs.coerceAtLeast(1000)) * 1000L
                    val thumbs = (0..5).mapNotNull { i ->
                        retr.getFrameAtTime((durUs * i) / 6L, MediaMetadataRetriever.OPTION_CLOSEST)
                    }
                    miniaturas = thumbs
                }
            } catch (_: Exception) {
            } finally {
                try { retr.release() } catch (_: Exception) {}
            }
        }
    }

    val aspectRatioModifier = when (proporcaoLabel) {
        "9:16" -> Modifier.aspectRatio(9f / 16f)
        "16:9" -> Modifier.aspectRatio(16f / 9f)
        "1:1" -> Modifier.aspectRatio(1f)
        "4:3" -> Modifier.aspectRatio(4f / 3f)
        else -> Modifier.fillMaxWidth().height(230.dp)
    }

    val colorFilterFiltro: ColorFilter? = when (filtroNome) {
        "P&B" -> ColorFilter.colorMatrix(ComposeColorMatrix().apply { setToSaturation(0f) })
       "Sépia" -> ColorFilter.colorMatrix(
            ComposeColorMatrix(
                floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        "Vívido" -> ColorFilter.colorMatrix(ComposeColorMatrix().apply { setToSaturation(1.45f) })
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
    ) {
        // Topo: X e Salvar (inspirado na tela 3 e 4)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onFechar) {
                Icon(Icons.Rounded.Close, contentDescription = "Fechar editor", tint = Color.White)
            }
            Text(
                text = "Editar Vídeo",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Button(
                onClick = {
                    val pastaSaida = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "ArquivosCapturas"
                    )
                    if (!pastaSaida.exists()) pastaSaida.mkdirs()
                    val nome = "EDIT_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.png"
                    val destino = File(pastaSaida, nome)
                    try {
                        val bmp = quadroPreview
                        if (bmp != null) {
                            FileOutputStream(destino).use { out ->
                                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                            }
                        }
                        Toast.makeText(
                            context,
                            "Edição salva (${formatarTempo(inicioCorteMs)} - ${formatarTempo(fimCorteMs)}) em $nome",
                            Toast.LENGTH_LONG
                        ).show()
                        onFechar()
                    } catch (_: Exception) {
                        Toast.makeText(context, "Erro ao salvar edição", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBA68C8))
            ) {
                Text("Salvar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        // Área de prévia central
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141418))
                    .then(aspectRatioModifier),
                contentAlignment = Alignment.Center
            ) {
                if (quadroPreview != null) {
                    Image(
                        bitmap = quadroPreview!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilterFiltro,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                alpha = (1f + brilhoEdicao * 0.25f).coerceIn(0.4f, 1.2f)
                            )
                    )
                }
                if (legendaTexto.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp, start = 12.dp, end = 12.dp)
                            .background(Color(0xAA000000), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = legendaTexto,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Tempo atual / duração + Desfazer / Refazer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatarTempo(tempoAtualMs)}  |  ${formatarTempo(duracaoMs)}",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = {
                        if (historico.isNotEmpty()) {
                            refeitos.add(historico.removeAt(historico.lastIndex))
                            Toast.makeText(context, "Desfeito", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Desfazer", tint = Color.White)
                }
                IconButton(
                    onClick = {
                        if (refeitos.isNotEmpty()) {
                            historico.add(refeitos.removeAt(refeitos.lastIndex))
                            Toast.makeText(context, "Refeito", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Refazer", tint = Color.White)
                }
            }
        }

        // Linha do tempo com quadros e botão +
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1A1A1E))
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (miniaturas.isNotEmpty()) {
                    miniaturas.forEachIndexed { idx, bmp ->
                        val alvoMs = ((duracaoMs.coerceAtLeast(1000)) * idx) / miniaturas.size.coerceAtLeast(1)
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 56.dp, height = 52.dp)
                                .clickable { tempoAtualMs = alvoMs }
                        )
                    }
                } else {
                    Text(
                        text = "Linha do tempo • ${formatarTempo(inicioCorteMs)} até ${formatarTempo(fimCorteMs)}",
                        color = Color(0xFF9E9EA8),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .clickable {
                        inicioCorteMs = tempoAtualMs
                        historico.add("Corte em ${formatarTempo(tempoAtualMs)}")
                        Toast.makeText(context, "Ponto de corte marcado em ${formatarTempo(tempoAtualMs)}", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Marcar corte", tint = Color.Black)
            }
        }

        // Controles da aba selecionada
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141418))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (abaAtiva) {
                AbaEditorVideo.EDITOR -> {
                    Text("Cortar intervalo: ${formatarTempo(inicioCorteMs)} - ${formatarTempo(fimCorteMs)}", color = Color(0xFFD0D0D8), fontSize = 12.sp)
                    Slider(
                        value = tempoAtualMs.toFloat().coerceIn(0f, duracaoMs.coerceAtLeast(1).toFloat()),
                        onValueChange = {
                            tempoAtualMs = it.toInt()
                            fimCorteMs = tempoAtualMs.coerceAtLeast(inicioCorteMs + 500)
                        },
                        valueRange = 0f..duracaoMs.coerceAtLeast(1).toFloat()
                    )
                }
                AbaEditorVideo.MUSICA -> {
                    Text("Volume da faixa: ${(volumeEdicao * 100).toInt()}%", color = Color(0xFFD0D0D8), fontSize = 12.sp)
                    Slider(value = volumeEdicao, onValueChange = { volumeEdicao = it }, valueRange = 0f..1.5f)
                }
                AbaEditorVideo.LEGENDAS -> {
                    OutlinedTextField(
                        value = legendaTexto,
                        onValueChange = { legendaTexto = it },
                        placeholder = { Text("Digite a legenda do vídeo...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                AbaEditorVideo.PROPORCAO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Original", "16:9", "9:16", "1:1", "4:3").forEach { prop ->
                            FilterChip(
                                selected = proporcaoLabel == prop,
                                onClick = { proporcaoLabel = prop },
                                label = { Text(prop, fontSize = 12.sp) }
                            )
                        }
                    }
                }
                AbaEditorVideo.AJUSTAR -> {
                    Text("Exposição / Brilho: ${(brilhoEdicao * 100).toInt()}%", color = Color(0xFFD0D0D8), fontSize = 12.sp)
                    Slider(value = brilhoEdicao, onValueChange = { brilhoEdicao = it }, valueRange = -1f..1f)
                }
                AbaEditorVideo.FILTROS -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Original", "P&B", "Sépia", "Vívido").forEach { f ->
                            FilterChip(
                                selected = filtroNome == f,
                                onClick = { filtroNome = f },
                                label = { Text(f, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }
        }

        // Barra inferior com ícones (Editor, Música, Legendas, Proporção, Ajustar, Filtros)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0A0C))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AbaEditorVideo.entries.forEach { aba ->
                val ativa = abaAtiva == aba
                Column(
                    modifier = Modifier
                        .clickable { abaAtiva = aba }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = aba.icone,
                        contentDescription = aba.rotulo,
                        tint = if (ativa) Color(0xFFBA68C8) else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = aba.rotulo,
                        color = if (ativa) Color(0xFFBA68C8) else Color(0xFFD0D0D8),
                        fontSize = 11.sp
                    )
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
    onAbrirArquivo: (File, List<File>) -> Unit,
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
                                    onAbrirArquivo(item, itens)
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
        in EXTENSOES_IMAGEM -> Icons.Rounded.Image
        in EXTENSOES_VIDEO -> Icons.Rounded.PlayCircle
        in EXTENSOES_AUDIO -> Icons.Rounded.MusicNote
        "pdf" -> Icons.Rounded.PictureAsPdf
        "apk", "apks", "xapk" -> Icons.Rounded.Android
        else -> Icons.Rounded.InsertDriveFile
    }
}

private fun corParaArquivo(file: File): Color {
    return when (file.extension.lowercase()) {
        in EXTENSOES_IMAGEM -> Color(0xFFF06292)
        in EXTENSOES_VIDEO -> Color(0xFFBA68C8)
        in EXTENSOES_AUDIO -> Color(0xFF7986CB)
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
