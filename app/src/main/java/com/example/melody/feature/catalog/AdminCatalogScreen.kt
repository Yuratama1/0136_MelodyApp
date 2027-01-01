package com.example.melody.feature.catalog

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.melody.core.common.UiState
import com.example.melody.data.remote.catalog.dto.*
import com.example.melody.data.repository.storage.CatalogFileKind
import com.example.melody.data.repository.storage.CatalogFileUploadRepository
import com.example.melody.data.repository.storage.PickedCatalogFile
import kotlinx.coroutines.launch

import android.net.Uri
import androidx.activity.compose.BackHandler
import com.example.melody.data.repository.catalog.CatalogSnapshot
import kotlinx.coroutines.*
import retrofit2.HttpException

@Composable
fun AdminCatalogScreen(vm: CatalogViewModel, uploader: CatalogFileUploadRepository, profile:()->Unit,
                       search:()->Unit, candidate:CatalogDraft?, consumed:()->Unit) {
    val data by vm.home.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf("song") }
    var query by rememberSaveable(kind) { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf<CatalogDraft?>(null) }
    var message by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(candidate) {
        candidate?.let { kind=it.kind; editing=it; consumed() }
    }
    val catalog = when(val state=data) {
        UiState.Loading -> { CircularProgressIndicator(); return }
        is UiState.Error -> {
            Column { Text(state.message); Button(onClick=vm::refreshHome) { Text("Muat ulang") }; TextButton(onClick=profile){ Text("Profil") } }
            return
        }
        UiState.Empty -> CatalogSnapshot(emptyList(),emptyList(),emptyList(),emptyList())
        is UiState.Success -> state.data
    }
    val draft=editing
    if (draft!=null) {
        key(draft.kind,draft.id) {
            Editor(draft,catalog,vm,uploader) { result ->
                editing=null
                message=result.orEmpty()
                if(result!=null) vm.refreshHome()
            }
        }
        return
    }
    val rows=when(kind) {
        "artist" -> catalog.artists.map { CatalogDraft(kind,it.id,it.name,it.bio.orEmpty(),path=it.imagePath) }
        "genre" -> catalog.genres.map { CatalogDraft(kind,it.id,it.name,it.description.orEmpty()) }
        "album" -> catalog.albums.map { CatalogDraft(kind,it.id,it.title,artist=it.artistId,year=it.releaseYear?.toString().orEmpty(),path=it.coverPath) }
        else -> catalog.songs.map { CatalogDraft(kind,it.id,it.title,artist=it.artistId,album=it.albumId,genre=it.genreId,
            duration=it.duration.toString(),mbid=it.externalId.orEmpty(),path=it.audioPath) }
    }.filter { it.label.contains(query.trim(),true) || it.mbid.contains(query.trim(),true) }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal=16.dp),contentPadding=PaddingValues(top=20.dp,bottom=28.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            Card(
                shape=RoundedCornerShape(22.dp),
                colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Text("Dashboard Admin",style=MaterialTheme.typography.headlineSmall)
                    Text("Kelola katalog Melody",color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        AdminCountCard("Lagu",catalog.songs.size,Modifier.weight(1f))
                        AdminCountCard("Artis",catalog.artists.size,Modifier.weight(1f))
                        AdminCountCard("Album",catalog.albums.size,Modifier.weight(1f))
                        AdminCountCard("Genre",catalog.genres.size,Modifier.weight(1f))
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick=profile){ Text("Profil") }
                        OutlinedButton(onClick=search){ Text("Cari metadata") }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                mapOf("song" to "Lagu","artist" to "Artis","album" to "Album","genre" to "Genre").forEach { (k,label) ->
                    FilterChip(selected=k==kind,onClick={ kind=k; message="" },label={ Text(label) })
                }
            }
            OutlinedTextField(
                value=query,
                onValueChange={query=it},
                modifier=Modifier.fillMaxWidth(),
                label={Text("Cari nama, judul, atau MBID")},
                singleLine=true,
                shape=RoundedCornerShape(16.dp),
            )
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Button(onClick={editing=CatalogDraft(kind)},modifier=Modifier.weight(1f)) { Text("Tambah ${kindLabel(kind)}") }
                OutlinedButton(onClick=vm::refreshHome,modifier=Modifier.weight(1f)){ Text("Muat ulang") }
            }
            if(message.isNotEmpty()) {
                Surface(color=MaterialTheme.colorScheme.secondaryContainer,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                    Text(message,Modifier.padding(14.dp),color=MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            if(rows.isEmpty()) EmptyMessage("Belum ada ${kindLabel(kind).lowercase()}","Tambahkan data atau muat ulang katalog.")
        }
        items(rows,key={it.id!!}) { row ->
            Card(
                onClick={editing=row},
                modifier=Modifier.fillMaxWidth(),
                shape=RoundedCornerShape(18.dp),
                colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(row.label,style=MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(kindLabel(row.kind),catalog.artists.find { it.id==row.artist }?.name).joinToString(" · "),
                        style=MaterialTheme.typography.bodySmall,
                        color=MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminCountCard(label:String,count:Int,modifier:Modifier=Modifier) {
    Surface(modifier=modifier,shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(horizontal=10.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Text(count.toString(),style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
            Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun kindLabel(kind:String) = when(kind) {
    "song" -> "Lagu"
    "artist" -> "Artis"
    "album" -> "Album"
    "genre" -> "Genre"
    else -> "Katalog"
}

@Composable
private fun Relation(label:String,id:String?,options:List<Pair<String,String>>,choose:(String?)->Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton(onClick={show=true},modifier=Modifier.fillMaxWidth()) { Text(label+" · "+(options.find { it.first==id }?.second ?: "Pilih")) }
    if(show) AlertDialog(onDismissRequest={show=false},title={Text(label)},text={
        LazyColumn {
            item { TextButton(onClick={choose(null); show=false}){ Text("Kosongkan") } }
            items(options) { (key,name) -> TextButton(onClick={choose(key); show=false}){Text(name)} }
        }
    },confirmButton={TextButton(onClick={show=false}){Text("Tutup")}})
}

@Composable
private fun Editor(initial:CatalogDraft,c:CatalogSnapshot,vm:CatalogViewModel,uploader:CatalogFileUploadRepository,close:(String?)->Unit) {
    var d by rememberSaveable { mutableStateOf(initial) }
    var uri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    var action by remember { mutableStateOf<String?>(null) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){ if(it!=null) uri=it }
    BackHandler { if(!busy) close(null) }
    LazyColumn(Modifier.fillMaxSize().imePadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {
            Text((if(d.id==null) "Tambah " else "Edit ")+d.kind,style=MaterialTheme.typography.headlineMedium)
            OutlinedTextField(d.label,{d=d.copy(label=it)},modifier=Modifier.fillMaxWidth(),label={Text(if(d.kind in listOf("artist","genre")) "Nama" else "Judul")},singleLine=true,shape=RoundedCornerShape(16.dp))
            if(d.kind in listOf("genre","artist")) {
                OutlinedTextField(d.notes,{d=d.copy(notes=it)},modifier=Modifier.fillMaxWidth(),label={Text(if(d.kind=="artist") "Bio" else "Deskripsi")},shape=RoundedCornerShape(16.dp))
            } else {
                if(d.credit.isNotBlank()) Text("Kredit MusicBrainz: "+d.credit)
                Relation("Artis utama",d.artist,c.artists.map { it.id to it.name }) {
                    d=d.copy(artist=it,album=if(it==d.artist) d.album else null)
                }
            }
            if(d.kind=="album") OutlinedTextField(d.year,{d=d.copy(year=it)},modifier=Modifier.fillMaxWidth(),label={Text("Tahun rilis")},singleLine=true,shape=RoundedCornerShape(16.dp))
            if(d.kind=="song") {
                Relation("Album opsional",d.album,c.albums.filter { it.artistId==d.artist }.map { it.id to it.title }) { d=d.copy(album=it) }
                Relation("Genre opsional",d.genre,c.genres.map { it.id to it.name }) { d=d.copy(genre=it) }
                OutlinedTextField(d.duration,{d=d.copy(duration=it)},modifier=Modifier.fillMaxWidth(),label={Text("Durasi (ms)")},singleLine=true,shape=RoundedCornerShape(16.dp))
                OutlinedTextField(d.mbid,{d=d.copy(mbid=it)},modifier=Modifier.fillMaxWidth(),label={Text("MBID rekaman opsional")},singleLine=true,shape=RoundedCornerShape(16.dp))
            }
            if(d.media!=null) {
                d.path?.let { Text("File saat ini: $it") }
                OutlinedButton(onClick={picker.launch(if(d.kind=="song") "audio/*" else "image/*")},modifier=Modifier.fillMaxWidth()) {
                    Text(if(d.kind=="song") "Pilih audio MP3/WAV" else "Pilih gambar")
                }
                uri?.let { Text("Dipilih: "+it.lastPathSegment); TextButton(onClick={uri=null}){Text("Batalkan pilihan")} }
            }
            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
            Button(onClick={action="Simpan"},modifier=Modifier.fillMaxWidth()) { Text("Simpan") }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if(d.id!=null) TextButton(onClick={action="Hapus"},modifier=Modifier.weight(1f)) { Text("Hapus") }
                TextButton(onClick={close(null)},modifier=Modifier.weight(1f)) { Text("Batal") }
            }
        }
    }
    if(busy) AlertDialog(onDismissRequest={},title={Text("Memproses katalog…")},confirmButton={CircularProgressIndicator()})
    action?.let { verb ->
        AlertDialog(onDismissRequest={action=null},title={Text("$verb data?")},text={Text("$verb ${d.label} beserta perubahan yang ditinjau?")},
            dismissButton={TextButton(onClick={action=null}){Text("Batal")}},
            confirmButton={Button(onClick={
                action=null
                busy=true
                scope.launch {
                    var edited=false
                    try {
                        if(verb=="Hapus") vm.adminWrite(d,true)
                        else {
                            val body=d.metadata(uri!=null,true)
                            require(d.mbid.isBlank() || c.songs.none { it.id!=d.id && it.externalId.equals(d.mbid.trim(),true) }) { "MBID sudah digunakan." }
                            val selected=uri
                            withContext(Dispatchers.IO) {
                                var picked:PickedCatalogFile?=null
                                try {
                                    if(selected!=null) {
                                        picked=PickedCatalogFile.fromUri(context.contentResolver,selected,d.media!!,context.cacheDir)
                                    }
                                    val id=d.id
                                    if (id == null && picked != null) {
                                        uploader.create(body, d.media, picked.file, picked.mimeType)
                                    } else {
                                        vm.adminWrite(d)
                                        edited = id != null
                                        if (id != null && picked != null) {
                                            uploader.upload(d.media!!, id, picked.file, picked.mimeType, d.path)
                                        }
                                    }
                                } finally { picked?.close() }
                            }
                        }
                        close("Berhasil: $verb ${d.label}")
                    } catch(e:CancellationException) { throw e }
                    catch(e:Exception) {
                        if (com.example.melody.BuildConfig.DEBUG) android.util.Log.i("MelodyUpload",
                            "stage=admin_save exception=${e.javaClass.simpleName} status=${(e as? HttpException)?.code() ?: 0}")
                        val detail=when(e) {
                            is java.net.ConnectException -> if (uri != null) {
                                "Ktor tidak terjangkau. Periksa server dan koneksi USB sebelum mencoba lagi."
                            } else "Server katalog tidak terjangkau. Periksa koneksi."
                            is IllegalArgumentException -> e.message
                            is HttpException -> {
                                val code=e.response()?.errorBody()?.string().orEmpty()
                                if (com.example.melody.BuildConfig.DEBUG) {
                                    val safeCode=runCatching {
                                        val json=kotlinx.serialization.json.Json.parseToJsonElement(code) as kotlinx.serialization.json.JsonObject
                                        (json["error"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                                            ?.takeIf { it.matches(Regex("[a-z_]{1,80}")) }
                                    }.getOrNull() ?: "unavailable"
                                    android.util.Log.i("MelodyUpload","stage=admin_response status=${e.code()} code=$safeCode")
                                }
                                when {
                                    "orphan" in code -> "Data gagal disimpan. File tersisa di Storage, hubungi pengelola."
                                    "mbid" in code -> "MBID sudah digunakan."
                                    e.code()==409 -> "Data duplikat atau relasi berubah. Muat ulang katalog."
                                    e.code()==403 -> "Akses Admin diperlukan."
                                    e.code() in 400..499 -> "Periksa data, jenis dan ukuran file."
                                    else -> "Status belum pasti. Muat ulang katalog sebelum mencoba lagi."
                                }
                            }
                            else -> "Periksa koneksi dan muat ulang katalog sebelum mencoba lagi."
                        }
                        error=(if(edited) "Metadata tersimpan, penggantian file belum terkonfirmasi. " else "")+detail
                    } finally { busy=false }
                }
            }){Text("Konfirmasi $verb")}})
    }
}
