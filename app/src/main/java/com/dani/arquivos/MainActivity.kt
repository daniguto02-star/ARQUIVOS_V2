package com.dani.arquivos

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.location.Geocoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
                    background = Color(0xFF0E0E12),
                    surface = Color(0xFF18181F),
                    primary = Color(0xFF4DB6AC)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0E0E12)) {
                    AppGerenciadorArquivos()
                }
            }
        }
    }
}

enum class TelaAtual {
    INICIO,
    EXPLORADOR,
    OTG,
    LIXEIRA,
    VISUALIZADOR_IMAGEM,
    PLAYER_VIDEO
}

data class ItemOtg(
    val uri: Uri,
    val documentId: String,
    val nome: String,
    val mimeType: String?,
    val tamanho: Long,
    val ePasta: Boolean
)

data class ItemLixeiraUnificada(
    val id: String,
    val nome: String,
    val tamanho: Long,
    val dataExclusao: Long,
    val arquivoLocal: File? = null,
    val mediaStoreUri: Uri? = null,
    val eDoSistema: Boolean = false
)

data class DetalhesImagem(
    val nome: String,
    val caminho: String,
    val tamanho: String,
    val dataHora: String,
    val resolucao: String,
    val camera: String,
    val localizacao: String,
    val latitude: Double?,
    val longitude: Double?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppGerenciadorArquivos() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var telaAtual by remember { mutableStateOf(TelaAtual.INICIO) }
    var pastaAtual by remember { mutableStateOf(Environment.getExternalStorageDirectory()) }
    var tituloExplorador by remember { mutableStateOf<String?>(null) }
    var extensoesFiltro by remember { mutableStateOf<Set<String>?>(null) }
    var mostrarOcultos by remember { mutableStateOf(false) }
    var colunasGrid by remember { mutableIntStateOf(1) }
    var versaoLista by remember { mutableIntStateOf(0) }

    // Estado OTG dinâmico
    var usbConectado by remember { mutableStateOf(verificarUsbConectado(context)) }
    var otgTreeUri by remember { mutableStateOf<Uri?>(carregarUriOtgSalva(context)) }
    var nomeDispositivoUsb by remember { mutableStateOf(obterNomeDispositivoUsb(context)) }

    // Mídia aberta
    var arquivoAberto by remember { mutableStateOf<File?>(null) }
    var listaMidiasContexto by remember { mutableStateOf<List<File>>(emptyList()) }

    // Permissões de armazenamento
    val permissaoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { versaoLista++ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                }
            }
        } else {
            permissaoLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    // Monitorar conexão e desconexão do Pen Drive OTG em tempo real
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    UsbManager.ACTION_USB_DEVICE_ATTACHED,
                    Intent.ACTION_MEDIA_MOUNTED -> {
                        usbConectado = true
                        nomeDispositivoUsb = obterNomeDispositivoUsb(ctx)
                    }
                    UsbManager.ACTION_USB_DEVICE_DETACHED,
                    Intent.ACTION_MEDIA_UNMOUNTED,
                    Intent.ACTION_MEDIA_REMOVED,
                    Intent.ACTION_MEDIA_EJECT -> {
                        usbConectado = verificarUsbConectado(ctx)
                        if (!usbConectado) {
                            if (telaAtual == TelaAtual.OTG) telaAtual = TelaAtual.INICIO
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val seletorOtgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) { }
            salvarUriOtg(context, uri)
            otgTreeUri = uri
            telaAtual = TelaAtual.OTG
        }
    }

    BackHandler(enabled = telaAtual != TelaAtual.INICIO) {
        when (telaAtual) {
            TelaAtual.VISUALIZADOR_IMAGEM, TelaAtual.PLAYER_VIDEO -> {
                telaAtual = TelaAtual.EXPLORADOR
            }
            TelaAtual.EXPLORADOR -> {
                val raiz = Environment.getExternalStorageDirectory()
                if (extensoesFiltro == null && pastaAtual.absolutePath != raiz.absolutePath && pastaAtual.parentFile != null) {
                    pastaAtual = pastaAtual.parentFile!!
                } else {
                    telaAtual = TelaAtual.INICIO
                }
            }
            else -> telaAtual = TelaAtual.INICIO
        }
    }

    when (telaAtual) {
        TelaAtual.INICIO -> {
            TelaInicial(
                usbConectado = usbConectado,
                nomeDispositivoUsb = nomeDispositivoUsb,
                mostrarOcultos = mostrarOcultos,
                onAlternarOcultos = { mostrarOcultos = !mostrarOcultos },
                onAbrirCategoria = { titulo, exts ->
                    tituloExplorador = titulo
                    extensoesFiltro = exts
                    pastaAtual = Environment.getExternalStorageDirectory()
                    telaAtual = TelaAtual.EXPLORADOR
                },
                onAbrirArmazenamentoInterno = {
                    tituloExplorador = "Armazenamento Interno"
                    extensoesFiltro = null
                    pastaAtual = Environment.getExternalStorageDirectory()
                    telaAtual = TelaAtual.EXPLORADOR
                },
                onAbrirOtg = {
                    if (otgTreeUri != null) {
                        telaAtual = TelaAtual.OTG
                    } else {
                        seletorOtgLauncher.launch(null)
                    }
                },
                onEjetarOtg = {
                    otgTreeUri?.let { uri ->
                        try {
                            context.contentResolver.releasePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        } catch (_: Exception) { }
                    }
                    salvarUriOtg(context, null)
                    otgTreeUri = null
                    usbConectado = false
                    Toast.makeText(context, "Dispositivo USB desconectado do app. Pode remover com segurança.", Toast.LENGTH_LONG).show()
                    try {
                        context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
                    } catch (_: Exception) { }
                },
                onAbrirLixeira = {
                    telaAtual = TelaAtual.LIXEIRA
                }
            )
        }

        TelaAtual.EXPLORADOR -> {
            TelaExplorador(
                pastaAtual = pastaAtual,
                tituloPersonalizado = tituloExplorador,
                extensoesFiltro = extensoesFiltro,
                mostrarOcultos = mostrarOcultos,
                onAlternarOcultos = { mostrarOcultos = !mostrarOcultos },
                colunas = colunasGrid,
                versaoLista = versaoLista,
                onAlterarColunas = { colunasGrid = it },
                onNavegarPasta = { novaPasta ->
                    extensoesFiltro = null
                    tituloExplorador = null
                    pastaAtual = novaPasta
                },
                onAbrirArquivo = { arquivo, lista ->
                    arquivoAberto = arquivo
                    listaMidiasContexto = lista
                    val ext = arquivo.extension.lowercase()
                    when {
                        ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") -> {
                            telaAtual = TelaAtual.VISUALIZADOR_IMAGEM
                        }
                        ext in setOf("mp4", "mkv", "avi", "mov", "webm", "3gp") -> {
                            telaAtual = TelaAtual.PLAYER_VIDEO
                        }
                        else -> abrirArquivoExterno(context, arquivo)
                    }
                },
                onVoltar = {
                    val raiz = Environment.getExternalStorageDirectory()
                    if (extensoesFiltro == null && pastaAtual.absolutePath != raiz.absolutePath && pastaAtual.parentFile != null) {
                        pastaAtual = pastaAtual.parentFile!!
                    } else {
                        telaAtual = TelaAtual.INICIO
                    }
                },
                onListaAlterada = { versaoLista++ }
            )
        }

        TelaAtual.OTG -> {
            val uri = otgTreeUri
            if (uri == null) {
                telaAtual = TelaAtual.INICIO
            } else {
                TelaExploradorOtg(
                    arvoreUri = uri,
                    mostrarOcultos = mostrarOcultos,
                    onAlternarOcultos = { mostrarOcultos = !mostrarOcultos },
                    onTrocarOtg = { seletorOtgLauncher.launch(null) },
                    onEjetarOtg = {
                        try {
                            context.contentResolver.releasePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            )
                        } catch (_: Exception) { }
                        salvarUriOtg(context, null)
                        otgTreeUri = null
                        usbConectado = false
                        telaAtual = TelaAtual.INICIO
                        Toast.makeText(context, "Drive USB ejetado com segurança.", Toast.LENGTH_SHORT).show()
                    },
                    onVoltar = { telaAtual = TelaAtual.INICIO }
                )
            }
        }

        TelaAtual.LIXEIRA -> {
            TelaLixeiraUnificada(
                onVoltar = {
                    versaoLista++
                    telaAtual = TelaAtual.INICIO
                }
            )
        }

        TelaAtual.VISUALIZADOR_IMAGEM -> {
            val arq = arquivoAberto
            if (arq == null || !arq.exists()) {
                telaAtual = TelaAtual.EXPLORADOR
            } else {
                TelaVisualizadorImagem(
                    arquivoInicial = arq,
                    listaImagens = listaMidiasContexto.filter {
                        it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic")
                    },
                    onEditarNaGaleria = { file -> abrirEditorDaGaleria(context, file, "image/*") },
                    onVoltar = {
                        versaoLista++
                        telaAtual = TelaAtual.EXPLORADOR
                    }
                )
            }
        }

        TelaAtual.PLAYER_VIDEO -> {
            val arq = arquivoAberto
            if (arq == null || !arq.exists()) {
                telaAtual = TelaAtual.EXPLORADOR
            } else {
                TelaPlayerVideoComPinca(
                    arquivo = arq,
                    onEditarNaGaleria = { file -> abrirEditorDaGaleria(context, file, "video/*") },
                    onVoltar = { telaAtual = TelaAtual.EXPLORADOR }
                )
            }
        }
    }
}

@Composable
fun TelaInicial(
    usbConectado: Boolean,
    nomeDispositivoUsb: String,
    mostrarOcultos: Boolean,
    onAlternarOcultos: () -> Unit,
    onAbrirCategoria: (String, Set<String>) -> Unit,
    onAbrirArmazenamentoInterno: () -> Unit,
    onAbrirOtg: () -> Unit,
    onEjetarOtg: () -> Unit,
    onAbrirLixeira: () -> Unit
) {
    val stat = remember { StatFs(Environment.getExternalStorageDirectory().path) }
    val totalBytes = stat.totalBytes
    val livreBytes = stat.availableBytes
    val usadoBytes = totalBytes - livreBytes

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Meus Arquivos",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = mostrarOcultos,
                    onClick = onAlternarOcultos,
                    label = { Text(if (mostrarOcultos) "Ocultos: ON" else "Ocultos: OFF", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (mostrarOcultos) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }

        // Categorias rápidas
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CardCategoria(
                    titulo = "Imagens",
                    icone = Icons.Rounded.Image,
                    cor = Color(0xFF4DB6AC),
                    modifier = Modifier.weight(1f)
                ) {
                    onAbrirCategoria("Imagens", setOf("jpg", "jpeg", "png", "webp", "gif", "heic"))
                }
                CardCategoria(
                    titulo = "Vídeos",
                    icone = Icons.Rounded.VideoLibrary,
                    cor = Color(0xFFFF8A65),
                    modifier = Modifier.weight(1f)
                ) {
                    onAbrirCategoria("Vídeos", setOf("mp4", "mkv", "avi", "mov", "webm", "3gp"))
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CardCategoria(
                    titulo = "Áudio",
                    icone = Icons.Rounded.MusicNote,
                    cor = Color(0xFF9575CD),
                    modifier = Modifier.weight(1f)
                ) {
                    onAbrirCategoria("Áudio", setOf("mp3", "m4a", "flac", "wav", "ogg", "aac"))
                }
                CardCategoria(
                    titulo = "Documentos",
                    icone = Icons.Rounded.Description,
                    cor = Color(0xFF64B5F6),
                    modifier = Modifier.weight(1f)
                ) {
                    onAbrirCategoria("Documentos", setOf("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "zip", "7z", "rar"))
                }
            }
        }

        // Armazenamento Interno
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onAbrirArmazenamentoInterno() },
                color = Color(0xFF18181F)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = Color(0xFF4DB6AC),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Armazenamento Interno", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(
                            "${formatarTamanho(usadoBytes)} / ${formatarTamanho(totalBytes)}",
                            color = Color(0xFF9E9EA8),
                            fontSize = 12.sp
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
                }
            }
        }

        // Dispositivo USB / OTG (visível/ativo apenas quando conectado)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = usbConectado) { onAbrirOtg() },
                color = if (usbConectado) Color(0xFF182423) else Color(0xFF141418)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Usb,
                        contentDescription = null,
                        tint = if (usbConectado) Color(0xFF4DB6AC) else Color(0xFF555560),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (usbConectado) nomeDispositivoUsb else "Dispositivo USB (OTG)",
                            color = if (usbConectado) Color.White else Color(0xFF6E6E78),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = if (usbConectado) "Conectado — toque para abrir" else "Indisponível (nenhum pen drive conectado)",
                            color = if (usbConectado) Color(0xFF80CBC4) else Color(0xFF5E5E68),
                            fontSize = 12.sp
                        )
                    }
                    if (usbConectado) {
                        TextButton(onClick = onEjetarOtg) {
                            Icon(Icons.Rounded.Eject, contentDescription = "Ejetar", tint = Color(0xFFFF8A65), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ejetar", color = Color(0xFFFF8A65), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Lixeira Unificada
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onAbrirLixeira() },
                color = Color(0xFF18181F)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = Color(0xFFE57373),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lixeira", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(
                            "Sincronizada com a Galeria e outros apps",
                            color = Color(0xFF9E9EA8),
                            fontSize = 12.sp
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
                }
            }
        }
    }
}

@Composable
fun CardCategoria(
    titulo: String,
    icone: ImageVector,
    cor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        color = Color(0xFF18181F)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icone, contentDescription = null, tint = cor)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(titulo, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        }
    }
}@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TelaExplorador(
    pastaAtual: File,
    tituloPersonalizado: String?,
    extensoesFiltro: Set<String>?,
    mostrarOcultos: Boolean,
    onAlternarOcultos: () -> Unit,
    colunas: Int,
    versaoLista: Int,
    onAlterarColunas: (Int) -> Unit,
    onNavegarPasta: (File) -> Unit,
    onAbrirArquivo: (File, List<File>) -> Unit,
    onVoltar: () -> Unit,
    onListaAlterada: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selecionados by remember { mutableStateOf<Set<String>>(emptySet()) }
    var tickLocal by remember { mutableIntStateOf(0) }

    val itens = remember(pastaAtual, extensoesFiltro, mostrarOcultos, versaoLista, tickLocal) {
        val brutos = if (extensoesFiltro != null) {
            buscarArquivosPorExtensao(pastaAtual, extensoesFiltro, mostrarOcultos)
        } else {
            pastaAtual.listFiles()?.toList().orEmpty()
        }
        brutos
            .filter { mostrarOcultos || !it.name.startsWith(".") }
            .sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Barra Superior
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (selecionados.isNotEmpty()) selecionados = emptySet() else onVoltar()
            }) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
            }

            Text(
                text = if (selecionados.isNotEmpty()) "${selecionados.size} selecionado(s)"
                else tituloPersonalizado ?: pastaAtual.name,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Botão para exibir/ocultar arquivos com ponto na frente (.)
            IconButton(onClick = onAlternarOcultos) {
                Icon(
                    imageVector = if (mostrarOcultos) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = "Arquivos ocultos",
                    tint = if (mostrarOcultos) Color(0xFF4DB6AC) else Color.Gray
                )
            }

            IconButton(onClick = { onAlterarColunas(if (colunas == 1) 3 else 1) }) {
                Icon(
                    imageVector = if (colunas == 1) Icons.Rounded.GridView else Icons.Rounded.ViewList,
                    contentDescription = "Alternar visualização",
                    tint = Color.White
                )
            }
        }

        if (itens.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nenhum item encontrado", color = Color.Gray)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(colunas),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(count = itens.size, key = { itens[it].absolutePath }) { index ->
                    val item = itens[index]
                    val marcado = item.absolutePath in selecionados

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = {
                                    if (selecionados.isNotEmpty()) {
                                        selecionados = if (marcado) selecionados - item.absolutePath else selecionados + item.absolutePath
                                    } else if (item.isDirectory) {
                                        onNavegarPasta(item)
                                    } else {
                                        onAbrirArquivo(item, itens.filter { !it.isDirectory })
                                    }
                                },
                                onLongClick = {
                                    selecionados = if (marcado) selecionados - item.absolutePath else selecionados + item.absolutePath
                                }
                            ),
                        color = if (marcado) Color(0xFF233937) else Color(0xFF18181F)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    item.isDirectory -> Icons.Rounded.Folder
                                    item.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") -> Icons.Rounded.Image
                                    item.extension.lowercase() in setOf("mp4", "mkv", "avi", "mov") -> Icons.Rounded.Movie
                                    else -> Icons.Rounded.InsertDriveFile
                                },
                                contentDescription = null,
                                tint = if (item.isDirectory) Color(0xFFFFCA28) else Color(0xFF4DB6AC),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    color = if (item.name.startsWith(".")) Color(0xFFB0BEC5) else Color.White,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!item.isDirectory) {
                                    Text(
                                        text = formatarTamanho(item.length()),
                                        color = Color(0xFF8E8E98),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Barra inferior ao selecionar itens (Enviar para Lixeira Unificada)
        if (selecionados.isNotEmpty()) {
            Surface(color = Color(0xFF1E1E26), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    TextButton(onClick = {
                        scope.launch {
                            val arquivosParaMover = selecionados.map { File(it) }
                            val movidos = withContext(Dispatchers.IO) {
                                arquivosParaMover.count { moverParaLixeiraUnificada(context, it) }
                            }
                            selecionados = emptySet()
                            tickLocal++
                            onListaAlterada()
                            Toast.makeText(context, "$movidos item(ns) enviado(s) para a Lixeira", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFE57373))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mover para Lixeira", color = Color(0xFFE57373))
                    }
                }
            }
        }
    }
}

@Composable
fun TelaExploradorOtg(
    arvoreUri: Uri,
    mostrarOcultos: Boolean,
    onAlternarOcultos: () -> Unit,
    onTrocarOtg: () -> Unit,
    onEjetarOtg: () -> Unit,
    onVoltar: () -> Unit
) {
    val context = LocalContext.current
    val contentResolver = context.contentResolver

    val raizDocId = remember(arvoreUri) { DocumentsContract.getTreeDocumentId(arvoreUri) }
    var pastaAtualId by remember(arvoreUri) { mutableStateOf(raizDocId) }
    var historicoPastas by remember(arvoreUri) { mutableStateOf(listOf(raizDocId)) }
    var tick by remember { mutableIntStateOf(0) }

    val filhos = remember(arvoreUri, pastaAtualId, mostrarOcultos, tick) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(arvoreUri, pastaAtualId)
        val lista = mutableListOf<ItemOtg>()
        val projecao = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        try {
            contentResolver.query(childrenUri, projecao, null, null, null)?.use { cursor ->
                val idxId = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val idxNome = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val idxMime = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val idxTamanho = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idxId) ?: continue
                    val nome = cursor.getString(idxNome) ?: "Sem nome"
                    if (!mostrarOcultos && nome.startsWith(".")) continue
                    val mime = cursor.getString(idxMime)
                    val tamanho = if (cursor.isNull(idxTamanho)) 0L else cursor.getLong(idxTamanho)
                    val ePasta = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val itemUri = DocumentsContract.buildDocumentUriUsingTree(arvoreUri, docId)
                    lista.add(ItemOtg(itemUri, docId, nome, mime, tamanho, ePasta))
                }
            }
        } catch (_: Exception) { }
        lista.sortedWith(compareBy<ItemOtg> { !it.ePasta }.thenBy { it.nome.lowercase() })
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (historicoPastas.size > 1) {
                    val novo = historicoPastas.dropLast(1)
                    historicoPastas = novo
                    pastaAtualId = novo.last()
                } else {
                    onVoltar()
                }
            }) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
            }

            Text(
                text = "Drive USB (OTG)",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onAlternarOcultos) {
                Icon(
                    imageVector = if (mostrarOcultos) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = "Ocultos",
                    tint = if (mostrarOcultos) Color(0xFF4DB6AC) else Color.Gray
                )
            }

            IconButton(onClick = onTrocarOtg) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Selecionar pasta OTG", tint = Color.White)
            }

            TextButton(onClick = onEjetarOtg) {
                Icon(Icons.Rounded.Eject, contentDescription = "Ejetar", tint = Color(0xFFFF8A65))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ejetar", color = Color(0xFFFF8A65), fontWeight = FontWeight.Bold)
            }
        }

        if (filhos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Pasta vazia no USB", color = Color.Gray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(count = filhos.size, key = { filhos[it].documentId }) { index ->
                    val item = filhos[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF18181F))
                            .clickable {
                                if (item.ePasta) {
                                    historicoPastas = historicoPastas + item.documentId
                                    pastaAtualId = item.documentId
                                } else {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(item.uri, item.mimeType ?: "*/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Abrir do USB"))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "Não foi possível abrir ${item.nome}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.ePasta) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                            contentDescription = null,
                            tint = if (item.ePasta) Color(0xFFFFCA28) else Color(0xFF4DB6AC),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.nome, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!item.ePasta) {
                                Text(formatarTamanho(item.tamanho), color = Color(0xFF9E9EA8), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaVisualizadorImagem(
    arquivoInicial: File,
    listaImagens: List<File>,
    onEditarNaGaleria: (File) -> Unit,
    onVoltar: () -> Unit
) {
    val context = LocalContext.current
    var arquivoAtual by remember { mutableStateOf(arquivoInicial) }
    var mostrarDetalhes by remember { mutableStateOf(false) }
    var detalhes by remember { mutableStateOf<DetalhesImagem?>(null) }

    // Campos de edição de metadados
    var editandoCampo by remember { mutableStateOf<String?>(null) }
    var valorEdicao by remember { mutableStateOf("") }

    // Zoom de pinça na imagem
    var escala by remember { mutableFloatStateOf(1f) }
    var deslocamento by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(arquivoAtual, mostrarDetalhes) {
        if (mostrarDetalhes) {
            detalhes = withContext(Dispatchers.IO) { lerDetalhesImagem(context, arquivoAtual) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(arquivoAtual) {
                detectVerticalDragGestures { _, dragAmount ->
                    // Arrastar para cima abre os detalhes EXIF da imagem
                    if (dragAmount < -28f) {
                        mostrarDetalhes = true
                    }
                }
            }
    ) {
        AsyncImage(
            model = arquivoAtual,
            contentDescription = arquivoAtual.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        escala = (escala * zoom).coerceIn(1f, 5f)
                        deslocamento = if (escala > 1f) deslocamento + pan else Offset.Zero
                    }
                }
                .graphicsLayer(
                    scaleX = escala,
                    scaleY = escala,
                    translationX = deslocamento.x,
                    translationY = deslocamento.y
                )
        )

        // Barra superior com botão único de Editar na Galeria
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoltar) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
            }
            Text(
                text = arquivoAtual.name,
                color = Color.White,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { mostrarDetalhes = true }) {
                Icon(Icons.Rounded.Info, contentDescription = "Detalhes", tint = Color.White)
            }
            Button(
                onClick = { onEditarNaGaleria(arquivoAtual) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DB6AC))
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Editar", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        // Dica visual discreta no rodapé para arrastar para cima
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable { mostrarDetalhes = true }
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Arraste para cima para ver e editar detalhes", color = Color.White, fontSize = 12.sp)
        }

        // Painel de Detalhes EXIF + Edição de Informações
        if (mostrarDetalhes) {
            ModalBottomSheet(
                onDismissRequest = { mostrarDetalhes = false },
                containerColor = Color(0xFF1A1A22)
            ) {
                val info = detalhes
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Detalhes da Imagem", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

                    if (info != null) {
                        LinhaDetalheEditavel(
                            rotulo = "Nome",
                            valor = info.nome,
                            onEditar = {
                                editandoCampo = "nome"
                                valorEdicao = arquivoAtual.nameWithoutExtension
                            }
                        )
                        LinhaDetalheEditavel(
                            rotulo = "Data e Horário",
                            valor = info.dataHora,
                            onEditar = {
                                editandoCampo = "data"
                                valorEdicao = info.dataHora
                            }
                        )
                        LinhaDetalheEditavel(
                            rotulo = "Localização",
                            valor = info.localizacao,
                            onEditar = {
                                editandoCampo = "local"
                                valorEdicao = if (info.latitude != null && info.longitude != null) "${info.latitude}, ${info.longitude}" else ""
                            }
                        )
                        LinhaDetalheEditavel(
                            rotulo = "Câmera / Dispositivo",
                            valor = info.camera,
                            onEditar = {
                                editandoCampo = "camera"
                                valorEdicao = info.camera
                            }
                        )
                        Text("Resolução: ${info.resolucao}  •  Tamanho: ${info.tamanho}", color = Color(0xFF9E9EA8), fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        // Diálogo de edição de metadados da imagem
        if (editandoCampo != null) {
            AlertDialog(
                onDismissRequest = { editandoCampo = null },
                title = {
                    Text(
                        when (editandoCampo) {
                            "nome" -> "Editar nome da imagem"
                            "data" -> "Editar data e horário (yyyy:MM:dd HH:mm:ss)"
                            "local" -> "Editar coordenadas (latitude, longitude)"
                            else -> "Editar modelo da câmera"
                        }
                    )
                },
                text = {
                    OutlinedTextField(
                        value = valorEdicao,
                        onValueChange = { valorEdicao = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val campo = editandoCampo
                        val novoValor = valorEdicao.trim()
                        editandoCampo = null
                        if (campo != null && novoValor.isNotEmpty()) {
                            arquivoAtual = salvarEdicaoDetalheImagem(context, arquivoAtual, campo, novoValor)
                            detalhes = lerDetalhesImagem(context, arquivoAtual)
                        }
                    }) {
                        Text("Salvar", color = Color(0xFF4DB6AC))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editandoCampo = null }) {
                        Text("Cancelar")
                    }
                }
            )
        }
    }
}

@Composable
fun LinhaDetalheEditavel(rotulo: String, valor: String, onEditar: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(rotulo, color = Color(0xFF8E8E98), fontSize = 12.sp)
            Text(valor, color = Color.White, fontSize = 14.sp)
        }
        IconButton(onClick = onEditar) {
            Icon(Icons.Rounded.Edit, contentDescription = "Editar $rotulo", tint = Color(0xFF4DB6AC), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun TelaPlayerVideoComPinca(
    arquivo: File,
    onEditarNaGaleria: (File) -> Unit,
    onVoltar: () -> Unit
) {
    var escala by remember { mutableFloatStateOf(1f) }
    var deslocamento by remember { mutableStateOf(Offset.Zero) }
    var tocando by remember { mutableStateOf(true) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                // Gesto de pinça para dar zoom (1x até 4x) e voltar ao normal
                detectTransformGestures { _, pan, zoom, _ ->
                    val novaEscala = (escala * zoom).coerceIn(1f, 4f)
                    escala = novaEscala
                    deslocamento = if (novaEscala > 1.02f) {
                        deslocamento + pan
                    } else {
                        escala = 1f
                        Offset.Zero
                    }
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(Uri.fromFile(arquivo))
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        start()
                    }
                    videoViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.Center)
                .graphicsLayer(
                    scaleX = escala,
                    scaleY = escala,
                    translationX = deslocamento.x,
                    translationY = deslocamento.y
                )
        )

        // Barra Superior com botão Editar (abre direto no editor da Galeria)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoltar) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
            }
            Text(
                text = arquivo.name,
                color = Color.White,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (escala > 1.02f) {
                TextButton(onClick = {
                    escala = 1f
                    deslocamento = Offset.Zero
                }) {
                    Text("${String.format(Locale.US, "%.1fx", escala)} (Reset)", color = Color(0xFF4DB6AC))
                }
            }
            Button(
                onClick = {
                    videoViewRef?.pause()
                    tocando = false
                    onEditarNaGaleria(arquivo)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4DB6AC))
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Editar", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }

        // Controles simples de Play/Pause no rodapé
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(20.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                val vv = videoViewRef ?: return@IconButton
                if (vv.isPlaying) {
                    vv.pause()
                    tocando = false
                } else {
                    vv.start()
                    tocando = true
                }
            }) {
                Icon(
                    imageVector = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
fun TelaLixeiraUnificada(onVoltar: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var itensLixeira by remember { mutableStateOf<List<ItemLixeiraUnificada>>(emptyList()) }
    var pendenteConfirmacaoSistema by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val restaurarSistemaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Restaurado na Galeria e em todos os apps!", Toast.LENGTH_SHORT).show()
            tick++
        }
    }

    LaunchedEffect(tick) {
        itensLixeira = withContext(Dispatchers.IO) {
            carregarItensLixeiraUnificada(context)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onVoltar) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Voltar", tint = Color.White)
            }
            Text(
                text = "Lixeira (${itensLixeira.size})",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { tick++ }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar", tint = Color.White)
            }
        }

        if (itensLixeira.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("A Lixeira está vazia", color = Color.Gray)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(count = itensLixeira.size, key = { itensLixeira[it].id }) { index ->
                    val item = itensLixeira[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF18181F))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.eDoSistema) Icons.Rounded.PhotoLibrary else Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color(0xFFE57373),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.nome, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${formatarTamanho(item.tamanho)} • ${if (item.eDoSistema) "Apagado em outro app" else "Lixeira local"}",
                                color = Color(0xFF9E9EA8),
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = {
                            if (item.mediaStoreUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                try {
                                    val pi = MediaStore.createTrashRequest(context.contentResolver, listOf(item.mediaStoreUri), false)
                                    restaurarSistemaLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                                } catch (_: Exception) {
                                    restaurarItemLocal(context, item.arquivoLocal)
                                    tick++
                                }
                            } else {
                                restaurarItemLocal(context, item.arquivoLocal)
                                Toast.makeText(context, "Restaurado: ${item.nome}", Toast.LENGTH_SHORT).show()
                                tick++
                            }
                        }) {
                            Icon(Icons.Rounded.Restore, contentDescription = "Restaurar", tint = Color(0xFF81C784))
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// FUNÇÕES AUXILIARES (OTG, LIXEIRA UNIFICADA, GALERIA E EXIF)
// ============================================================================

fun verificarUsbConectado(context: Context): Boolean {
    val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    val temUsbHardware = usbManager?.deviceList?.isNotEmpty() == true
    val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
    val temVolumeRemovivel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        storageManager?.storageVolumes?.any { it.isRemovable && it.state == Environment.MEDIA_MOUNTED } == true
    } else false
    return temUsbHardware || temVolumeRemovivel
}

fun obterNomeDispositivoUsb(context: Context): String {
    val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        val vol = storageManager?.storageVolumes?.firstOrNull { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
        if (vol != null) return vol.getDescription(context)
    }
    val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    val dev = usbManager?.deviceList?.values?.firstOrNull()
    return dev?.productName ?: "Drive USB (OTG)"
}

fun salvarUriOtg(context: Context, uri: Uri?) {
    context.getSharedPreferences("prefs_arquivos", Context.MODE_PRIVATE)
        .edit()
        .putString("otg_uri", uri?.toString())
        .apply()
}

fun carregarUriOtgSalva(context: Context): Uri? {
    val str = context.getSharedPreferences("prefs_arquivos", Context.MODE_PRIVATE)
        .getString("otg_uri", null) ?: return null
    return Uri.parse(str)
}

fun abrirEditorDaGaleria(context: Context, arquivo: File, mimeType: String) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo)
        val editIntent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(editIntent, "Editar na Galeria"))
    } catch (_: Exception) {
        Toast.makeText(context, "Nenhum editor da Galeria encontrado para este arquivo.", Toast.LENGTH_SHORT).show()
    }
}

fun abrirArquivoExterno(context: Context, arquivo: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Abrir arquivo"))
    } catch (_: Exception) {
        Toast.makeText(context, "Não foi possível abrir ${arquivo.name}", Toast.LENGTH_SHORT).show()
    }
}

fun buscarArquivosPorExtensao(raiz: File, extensoes: Set<String>, incluirOcultos: Boolean): List<File> {
    val resultado = mutableListOf<File>()
    fun varrer(dir: File) {
        val filhos = dir.listFiles() ?: return
        for (f in filhos) {
            if (!incluirOcultos && f.name.startsWith(".")) continue
            if (f.isDirectory) {
                if (f.name != "Android") varrer(f)
            } else if (f.extension.lowercase() in extensoes) {
                resultado.add(f)
            }
        }
    }
    varrer(raiz)
    return resultado
}

fun pastaLixeiraLocal(context: Context): File {
    val dir = File(Environment.getExternalStorageDirectory(), ".Trash")
    if (!dir.exists()) dir.mkdirs()
    return dir
}

fun moverParaLixeiraUnificada(context: Context, arquivo: File): Boolean {
    if (!arquivo.exists()) return false
    // Tenta mover para a lixeira do MediaStore (Android 11+) para refletir na Galeria e outros apps
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val uri = obterMediaStoreUriPorCaminho(context, arquivo.absolutePath)
        if (uri != null) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_TRASHED, 1)
                }
                if (context.contentResolver.update(uri, values, null, null) > 0) return true
            } catch (_: Exception) { }
        }
    }
    // Fallback para a pasta .Trash compartilhada no armazenamento
    val destino = File(pastaLixeiraLocal(context), "${System.currentTimeMillis()}__${arquivo.name}")
    File(destino.absolutePath + ".orig").writeText(arquivo.absolutePath)
    return arquivo.renameTo(destino)
}

fun carregarItensLixeiraUnificada(context: Context): List<ItemLixeiraUnificada> {
    val lista = mutableListOf<ItemLixeiraUnificada>()

    // 1. Itens apagados na Galeria e outros apps via MediaStore (IS_TRASHED = 1)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val colecoes = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        )
        val bundle = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
        }
        for (colecao in colecoes) {
            try {
                context.contentResolver.query(
                    colecao,
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DATE_MODIFIED
                    ),
                    bundle,
                    null
                )?.use { cursor ->
                    val idxId = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val idxNome = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val idxTam = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                    val idxData = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idxId)
                        val uri = ContentUris.withAppendedId(colecao, id)
                        lista.add(
                            ItemLixeiraUnificada(
                                id = "ms_$id",
                                nome = cursor.getString(idxNome) ?: "Arquivo",
                                tamanho = cursor.getLong(idxTam),
                                dataExclusao = cursor.getLong(idxData) * 1000L,
                                mediaStoreUri = uri,
                                eDoSistema = true
                            )
                        )
                    }
                }
            } catch (_: Exception) { }
        }
    }

    // 2. Itens da pasta .Trash / .$Trash$ no armazenamento
    val pastasTrash = listOf(
        File(Environment.getExternalStorageDirectory(), ".Trash"),
        File(Environment.getExternalStorageDirectory(), ".${'$'}Trash${'$'}")
    )
    for (dir in pastasTrash) {
        dir.listFiles()?.filter { !it.name.endsWith(".orig") }?.forEach { f ->
            val nomeLimpo = f.name.substringAfter("__", f.name)
            lista.add(
                ItemLixeiraUnificada(
                    id = f.absolutePath,
                    nome = nomeLimpo,
                    tamanho = f.length(),
                    dataExclusao = f.lastModified(),
                    arquivoLocal = f,
                    eDoSistema = false
                )
            )
        }
    }

    return lista.sortedByDescending { it.dataExclusao }
}

fun restaurarItemLocal(context: Context, arquivoLixeira: File?) {
    if (arquivoLixeira == null || !arquivoLixeira.exists()) return
    val metaOrig = File(arquivoLixeira.absolutePath + ".orig")
    val destino = if (metaOrig.exists()) {
        File(metaOrig.readText().trim()).also { metaOrig.delete() }
    } else {
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), arquivoLixeira.name.substringAfter("__", arquivoLixeira.name))
    }
    destino.parentFile?.mkdirs()
    if (arquivoLixeira.renameTo(destino)) {
        // Notifica o MediaScanner para reaparecer na Galeria e em todos os apps imediatamente
        android.media.MediaScannerConnection.scanFile(context, arrayOf(destino.absolutePath), null, null)
    }
}

fun obterMediaStoreUriPorCaminho(context: Context, caminho: String): Uri? {
    val colecoes = listOf(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    )
    for (colecao in colecoes) {
        context.contentResolver.query(
            colecao,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DATA} = ?",
            arrayOf(caminho),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return ContentUris.withAppendedId(colecao, id)
            }
        }
    }
    return null
}

fun lerDetalhesImagem(context: Context, arquivo: File): DetalhesImagem {
    var dataHora = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(arquivo.lastModified()))
    var resolucao = "Desconhecida"
    var camera = "Não informada"
    var localizacao = "Sem dados de localização"
    var lat: Double? = null
    var lon: Double? = null

    try {
        val exif = ExifInterface(arquivo.absolutePath)
        exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { dataHora = it }
        val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
        val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
        if (w > 0 && h > 0) resolucao = "${w} x ${h}"
        val marca = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty()
        val modelo = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty()
        if (marca.isNotBlank() || modelo.isNotBlank()) camera = "$marca $modelo".trim()

        val latLong = FloatArray(2)
        if (exif.getLatLong(latLong)) {
            lat = latLong[0].toDouble()
            lon = latLong[1].toDouble()
            localizacao = try {
                @Suppress("DEPRECATION")
                val enderecos = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
                enderecos?.firstOrNull()?.getAddressLine(0) ?: String.format(Locale.US, "%.5f, %.5f", lat, lon)
            } catch (_: Exception) {
                String.format(Locale.US, "%.5f, %.5f", lat, lon)
            }
        }
    } catch (_: Exception) { }

    return DetalhesImagem(
        nome = arquivo.name,
        caminho = arquivo.absolutePath,
        tamanho = formatarTamanho(arquivo.length()),
        dataHora = dataHora,
        resolucao = resolucao,
        camera = camera,
        localizacao = localizacao,
        latitude = lat,
        longitude = lon
    )
}

fun salvarEdicaoDetalheImagem(context: Context, arquivo: File, campo: String, novoValor: String): File {
    var arquivoFinal = arquivo
    try {
        if (campo == "nome") {
            val destino = File(arquivo.parentFile, "$novoValor.${arquivo.extension}")
            if (arquivo.renameTo(destino)) {
                arquivoFinal = destino
                android.media.MediaScannerConnection.scanFile(context, arrayOf(arquivo.absolutePath, destino.absolutePath), null, null)
            }
        } else {
            val exif = ExifInterface(arquivo.absolutePath)
            when (campo) {
                "data" -> exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, novoValor)
                "camera" -> exif.setAttribute(ExifInterface.TAG_MODEL, novoValor)
                "local" -> {
                    val partes = novoValor.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                    if (partes.size == 2) {
                        exif.setLatLong(partes[0], partes[1])
                    }
                }
            }
            exif.saveAttributes()
            android.media.MediaScannerConnection.scanFile(context, arrayOf(arquivo.absolutePath), null, null)
        }
        Toast.makeText(context, "Informação atualizada!", Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(context, "Não foi possível salvar alteração.", Toast.LENGTH_SHORT).show()
    }
    return arquivoFinal
}

fun formatarTamanho(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.getDefault(), "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.getDefault(), "%.2f GB", gb)
}
