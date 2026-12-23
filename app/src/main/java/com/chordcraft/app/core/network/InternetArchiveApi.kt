package com.chordcraft.app.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class ArchiveSearchResponse(
    val response: ArchiveSearchBody? = null
)

@Serializable
data class ArchiveSearchBody(
    val numFound: Int = 0,
    val docs: List<ArchiveDoc> = emptyList()
)

@Serializable
data class ArchiveDoc(
    val identifier: String,
    val title: String? = null,
    val creator: JsonElement? = null,
    val description: JsonElement? = null,
    @SerialName("licenseurl") val licenseUrl: String? = null
)

@Serializable
data class ArchiveMetadataResponse(
    val files: List<ArchiveFileEntry> = emptyList()
)

@Serializable
data class ArchiveFileEntry(
    val name: String,
    val format: String? = null,
    val size: String? = null,
    val length: String? = null,
    val source: String? = null
)

interface InternetArchiveApi {
    @GET("advancedsearch.php")
    suspend fun searchAudio(
        @Query("q") query: String,
        @Query("fl[]") fields: List<String> = listOf("identifier", "title", "creator", "description", "licenseurl"),
        @Query("rows") rows: Int = 20,
        @Query("page") page: Int = 1,
        @Query("output") output: String = "json"
    ): ArchiveSearchResponse

    @GET("metadata/{identifier}")
    suspend fun getItemMetadata(
        @Path("identifier") identifier: String
    ): ArchiveMetadataResponse
}
