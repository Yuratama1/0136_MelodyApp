package com.example.melody.data.remote.catalog

import com.example.melody.data.remote.catalog.dto.AlbumDto
import com.example.melody.data.remote.catalog.dto.ArtistDto
import com.example.melody.data.remote.catalog.dto.FavoriteDto
import com.example.melody.data.remote.catalog.dto.GenreDto
import com.example.melody.data.remote.catalog.dto.PlaylistDto
import com.example.melody.data.remote.catalog.dto.PlaylistSongDto
import com.example.melody.data.remote.catalog.dto.PlayHistoryDto
import com.example.melody.data.remote.catalog.dto.ProfileDto
import com.example.melody.data.remote.catalog.dto.SongDto
import com.example.melody.data.remote.catalog.dto.UpsertFavoriteDto
import com.example.melody.data.remote.catalog.dto.UpsertPlaylistDto
import com.example.melody.data.remote.catalog.dto.UpsertPlaylistSongDto
import com.example.melody.data.remote.catalog.dto.UpdatePlaylistCoverDto
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Query

/** Supabase PostgREST surface. Row ownership and role checks are enforced by server RLS. */
interface SupabaseCatalogApi {
    @GET("rest/v1/songs")
    suspend fun songs(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = SONG_COLUMNS,
        @Query("order") order: String = "title.asc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
        @Query("title") titleFilter: String? = null,
        @Query("id") idFilter: String? = null,
    ): List<SongDto>

    @GET("rest/v1/artists")
    suspend fun artists(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = ARTIST_COLUMNS,
        @Query("order") order: String = "name.asc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
        @Query("name") nameFilter: String? = null,
    ): List<ArtistDto>

    @GET("rest/v1/albums")
    suspend fun albums(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = ALBUM_COLUMNS,
        @Query("order") order: String = "title.asc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
        @Query("title") titleFilter: String? = null,
    ): List<AlbumDto>

    @GET("rest/v1/genres")
    suspend fun genres(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = GENRE_COLUMNS,
        @Query("order") order: String = "name.asc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
    ): List<GenreDto>

    @GET("rest/v1/users")
    suspend fun profile(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = "id,display_name,avatar,role,created_at",
        @Query("id") idFilter: String,
        @Query("limit") limit: Int = 1,
    ): List<ProfileDto>

    @PATCH("rest/v1/users")
    suspend fun updateProfile(
        @Header("Authorization") authorization: String,
        @Header("Prefer") prefer: String = "return=representation",
        @Query("id") idFilter: String,
        @Body body: Map<String, String?>,
    ): List<ProfileDto>

    @GET("rest/v1/playlists")
    suspend fun playlists(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = "id,user_id,name,description,cover_path",
        @Query("order") order: String = "name.asc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
    ): List<PlaylistDto>

    @POST("rest/v1/playlists")
    suspend fun createPlaylist(
        @Header("Authorization") authorization: String,
        @Header("Prefer") prefer: String = "return=representation",
        @Body body: UpsertPlaylistDto,
    ): List<PlaylistDto>

    @PATCH("rest/v1/playlists")
    suspend fun updatePlaylistCover(
        @Header("Authorization") authorization: String,
        @Header("Prefer") prefer: String = "return=representation",
        @Query("id") idFilter: String,
        @Body body: UpdatePlaylistCoverDto,
    ): List<PlaylistDto>

    @DELETE("rest/v1/playlists")
    suspend fun deletePlaylist(
        @Header("Authorization") authorization: String,
        @Query("id") idFilter: String,
    )

    @GET("rest/v1/favorites")
    suspend fun favorites(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = "user_id,song_id",
        @Query("order") order: String = "song_id.asc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
    ): List<FavoriteDto>

    @GET("rest/v1/play_history")
    suspend fun playHistory(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = "id,user_id,song_id,played_at",
        @Query("order") order: String = "played_at.desc",
        @Query("limit") limit: Int = DEFAULT_PAGE_SIZE,
    ): List<PlayHistoryDto>

    @POST("rest/v1/favorites")
    suspend fun addFavorite(
        @Header("Authorization") authorization: String,
        @Header("Prefer") prefer: String = "resolution=ignore-duplicates,return=minimal",
        @Body body: UpsertFavoriteDto,
    )

    @DELETE("rest/v1/favorites")
    suspend fun removeFavorite(
        @Header("Authorization") authorization: String,
        @Query("song_id") songIdFilter: String,
    )

    @GET("rest/v1/playlist_songs")
    suspend fun playlistSongs(
        @Header("Authorization") authorization: String,
        @Query("select") select: String = "playlist_id,song_id,added_at,position",
        @Query("playlist_id") playlistIdFilter: String,
        @Query("order") order: String = "position.asc",
    ): List<PlaylistSongDto>

    @POST("rest/v1/playlist_songs")
    suspend fun addPlaylistSong(
        @Header("Authorization") authorization: String,
        @Header("Prefer") prefer: String = "resolution=ignore-duplicates,return=minimal",
        @Body body: UpsertPlaylistSongDto,
    )

    @DELETE("rest/v1/playlist_songs")
    suspend fun removePlaylistSong(
        @Header("Authorization") authorization: String,
        @Query("playlist_id") playlistIdFilter: String,
        @Query("song_id") songIdFilter: String,
    )

    companion object {
        const val DEFAULT_PAGE_SIZE = 50
        const val SONG_COLUMNS = "id,title,artist_id,album_id,genre_id,duration,audio_path,external_id,created_at"
        const val ARTIST_COLUMNS = "id,name,bio,image_path"
        const val ALBUM_COLUMNS = "id,title,artist_id,release_year,cover_path"
        const val GENRE_COLUMNS = "id,name,description"
    }
}
