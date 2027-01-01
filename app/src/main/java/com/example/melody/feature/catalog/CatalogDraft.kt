package com.example.melody.feature.catalog

import kotlinx.serialization.json.*
import com.example.melody.data.repository.storage.CatalogFileKind

data class CatalogDraft(
    val kind:String, val id:String?=null, val label:String="", val notes:String="",
    val artist:String?=null, val album:String?=null, val genre:String?=null,
    val year:String="", val duration:String="", val mbid:String="", val path:String?=null,
    val credit:String=""
) : java.io.Serializable {
    val media get() = when(kind) {
        "song" -> CatalogFileKind.AUDIO
        "artist" -> CatalogFileKind.ARTIST_IMAGE
        "album" -> CatalogFileKind.ALBUM_ARTWORK
        else -> null
    }

    fun metadata(hasFile:Boolean, confirmed:Boolean):JsonObject = buildJsonObject {
        require(confirmed) { "Konfirmasi diperlukan." }
        require(label.isNotBlank()) { "Isi nama atau judul." }
        put("kind",kind)
        put("label",label.trim())
        if(kind=="genre" || kind=="artist") {
            if(notes.isNotBlank()) put("notes",notes.trim())
        } else {
            put("artist",requireNotNull(artist) { "Pilih artis utama." })
        }
        if(kind=="album" && year.isNotBlank()) {
            require(year.toIntOrNull() in 1900..2100) { "Tahun rilis harus 1900–2100." }
            put("year",year.toInt())
        }
        if(kind=="song") {
            require(hasFile || (id!=null && !path.isNullOrBlank())) { "Pilih audio lagu." }
            require((duration.toIntOrNull() ?: 0)>0) { "Durasi harus positif dalam milidetik." }
            put("duration",duration.toInt())
            album?.let { put("album",it) }
            genre?.let { put("genre",it) }
            if(mbid.isNotBlank()) {
                require(isMbid(mbid.trim())) { "MBID rekaman tidak valid." }
                put("mbid",mbid.trim().lowercase())
            }
        }
    }
}

fun isMbid(value:String) = Regex("(?i)[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}").matches(value)

private fun JsonObject.field(key:String) = (get(key) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
private fun JsonObject.credit() = (get("artist-credit") as? JsonArray)?.mapNotNull {
    (it as? JsonObject)?.field("name")
}?.joinToString().orEmpty()

fun candidateDraft(entity:String, row:JsonObject):CatalogDraft? {
    val id=row.field("id")?.takeIf(::isMbid) ?: return null
    return when(entity) {
        "artist" -> CatalogDraft("artist",label=row.field("name") ?: return null)
        "release" -> CatalogDraft("album",label=row.field("title") ?: return null,credit=row.credit(),
            year=row.field("date")?.take(4)?.takeIf { it.toIntOrNull() in 1900..2100 }.orEmpty())
        "recording" -> CatalogDraft("song",label=row.field("title") ?: return null,credit=row.credit(),
            mbid=id.lowercase(),duration=row.field("length")?.takeIf { (it.toIntOrNull() ?: 0)>0 }.orEmpty())
        else -> null
    }
}
