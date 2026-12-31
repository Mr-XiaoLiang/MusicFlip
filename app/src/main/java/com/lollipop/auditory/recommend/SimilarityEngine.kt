package com.lollipop.auditory.recommend

import com.lollipop.auditory.data.AudioInfo
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

enum class SimilaritySeedType(val routeValue: String) {
    TRACK("track"),
    ARTIST("artist"),
    ALBUM("album");

    companion object {
        fun fromRouteValue(value: String): SimilaritySeedType? =
            entries.firstOrNull { it.routeValue == value }
    }
}

enum class SimilarityReason {
    SAME_ARTIST,
    SAME_ALBUM,
    SAME_GENRE,
    CO_OCCURRENCE,
    SIMILAR_YEAR,
    SIMILAR_FORMAT,
    SAME_ARTIST_OTHER_ALBUM,
}

data class SimilarityContext(
    val songs: List<AudioInfo>,
    val favoriteTrackIds: Set<String> = emptySet(),
    val historyTrackIds: List<String> = emptyList(),
    val playlistTrackIds: List<List<String>> = emptyList(),
    val playCounts: Map<String, Int> = emptyMap(),
)

data class SimilarTrackResult(
    val song: AudioInfo,
    val reason: SimilarityReason,
    val score: Double,
)

data class SimilarArtistResult(
    val artistId: Long,
    val name: String,
    val songs: List<AudioInfo>,
    val reason: SimilarityReason,
    val score: Double,
)

data class SimilarAlbumResult(
    val albumId: Long,
    val title: String,
    val artist: String,
    val songs: List<AudioInfo>,
    val reason: SimilarityReason,
    val score: Double,
)

/**
 * 找相似纯逻辑引擎：以本地元数据特征、歌单/历史共现与播放行为为依据，
 * 对歌曲、歌手、专辑三类种子分别给出可解释的相似结果，不依赖网络与音频分析。
 */
object SimilarityEngine {

    private const val MAX_SIMILAR_TRACKS = 30
    private const val MAX_SIMILAR_ARTISTS = 12
    private const val MAX_SIMILAR_ALBUMS = 12

    fun similarTracks(
        seed: AudioInfo,
        context: SimilarityContext,
        limit: Int = MAX_SIMILAR_TRACKS,
    ): List<SimilarTrackResult> {
        val seedId = trackIdOf(seed)
        val cooccurrence = cooccurrenceMap(context)
        val maxCooccur = maxOf(1, cooccurrence.values.maxOrNull() ?: 1)
        val seedTokens = genreTokens(seed.genre)

        val scored = context.songs
            .filter { it.id != seed.id }
            .mapNotNull { candidate ->
                val sameArtist = artistKeyOf(seed).isNotBlank() && artistKeyOf(seed) == artistKeyOf(candidate)
                val sameAlbum = seed.albumId != 0L && seed.albumId == candidate.albumId
                val tokens = genreTokens(candidate.genre)
                val genreOverlap = if (seedTokens.isEmpty() || tokens.isEmpty()) {
                    0.0
                } else {
                    tokens.count { it in seedTokens }.toDouble() / seedTokens.union(tokens).size
                }
                val yearProximity = if (seed.year > 0 && candidate.year > 0) {
                    (1.0 - min(abs(seed.year - candidate.year), 20) / 20.0).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                val durationProximity = if (seed.duration > 0 && candidate.duration > 0) {
                    (1.0 - min(abs(seed.duration - candidate.duration), 180_000L) / 180_000.0)
                        .coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                val sameFormat = formatKeyOf(seed).isNotBlank() && formatKeyOf(seed) == formatKeyOf(candidate)
                val cooccurrenceScore = ((cooccurrence[trackIdOf(candidate)] ?: 0).toDouble() / maxCooccur)
                    .coerceIn(0.0, 1.0)
                val playBonus = context.playCounts[trackIdOf(candidate)] ?: 0

                val sameArtistScore = if (sameArtist) 4.0 else 0.0
                val sameAlbumScore = if (sameAlbum) 2.5 else 0.0
                val genreScore = 2.0 * genreOverlap
                val cooccurScore = 1.5 * cooccurrenceScore
                val yearScore = 1.0 * yearProximity
                val durationScore = 0.5 * durationProximity
                val formatScore = if (sameFormat) 0.5 else 0.0
                val popularityScore = if (playBonus > 0) 0.2 * (1.0 - 1.0 / (1.0 + playBonus)) else 0.0
                val total = sameArtistScore + sameAlbumScore + genreScore + cooccurScore +
                    yearScore + durationScore + formatScore + popularityScore
                if (total < 0.4) return@mapNotNull null
                val reason = listOf(
                    SimilarityReason.SAME_ARTIST to sameArtistScore,
                    SimilarityReason.SAME_ALBUM to sameAlbumScore,
                    SimilarityReason.SAME_GENRE to genreScore,
                    SimilarityReason.CO_OCCURRENCE to cooccurScore,
                    SimilarityReason.SIMILAR_YEAR to yearScore,
                    SimilarityReason.SIMILAR_FORMAT to formatScore + durationScore,
                ).maxByOrNull { it.second }?.first ?: SimilarityReason.SAME_GENRE
                SimilarTrackResult(candidate, reason, total)
            }
            .sortedWith(compareByDescending<SimilarTrackResult> { it.score }.thenBy { it.song.id })

        val selected = mutableListOf<SimilarTrackResult>()
        val remaining = scored.toMutableList()
        val artistCounts = mutableMapOf<String, Int>()
        val albumCounts = mutableMapOf<Long, Int>()
        while (selected.size < limit && remaining.isNotEmpty()) {
            var bestIndex = -1
            var bestAdjusted = Double.NEGATIVE_INFINITY
            remaining.forEachIndexed { index, item ->
                val artistKey = artistKeyOf(item.song)
                if (artistKey.isNotBlank() && (artistCounts[artistKey] ?: 0) >= MAX_TRACKS_PER_ARTIST) return@forEachIndexed
                if (item.song.albumId != 0L && (albumCounts[item.song.albumId] ?: 0) >= 1) return@forEachIndexed
                val maxSimilarity = selected.maxOfOrNull { chosen -> trackSimilarity(item.song, chosen.song) } ?: 0.0
                val adjusted = item.score * (1.0 - 0.35 * maxSimilarity)
                if (adjusted > bestAdjusted) {
                    bestAdjusted = adjusted
                    bestIndex = index
                }
            }
            if (bestIndex < 0) break
            val chosen = remaining.removeAt(bestIndex)
            selected.add(chosen)
            val artistKey = artistKeyOf(chosen.song)
            if (artistKey.isNotBlank()) artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
            if (chosen.song.albumId != 0L) {
                albumCounts[chosen.song.albumId] = (albumCounts[chosen.song.albumId] ?: 0) + 1
            }
        }
        return selected
    }

    fun similarArtists(
        seedArtistId: Long,
        context: SimilarityContext,
        limit: Int = MAX_SIMILAR_ARTISTS,
    ): List<SimilarArtistResult> {
        if (seedArtistId <= 0L) return emptyList()
        val groups = context.songs
            .filter { it.artistId > 0L }
            .groupBy { it.artistId }
        val seedSongs = groups[seedArtistId] ?: return emptyList()
        val seedName = seedSongs.first().artist.ifBlank { "Artist $seedArtistId" }
        val trackToArtist = groups.flatMap { (artistId, songs) ->
            songs.map { trackIdOf(it) to artistId }
        }.toMap()
        val artistCooccurrence = pairCooccurrence(context, trackToArtist)
        val maxArtistCooccur = maxOf(1, artistCooccurrence.values.maxOrNull() ?: 1)
        val seedGenres = genreDistribution(seedSongs)
        val seedYear = averageYear(seedSongs)
        val seedPlays = playCountOf(seedSongs, context).coerceAtLeast(0)

        val results = groups.entries
            .filter { it.key != seedArtistId && it.key > 0L }
            .mapNotNull { (artistId, songs) ->
                val genres = genreDistribution(songs)
                val genreSimilarity = cosine(seedGenres, genres)
                val year = averageYear(songs)
                val yearScore = if (seedYear > 0 && year > 0) {
                    (1.0 - min(abs(seedYear - year), 20.0) / 20.0).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                val cooccurrenceScore = (
                    ((artistCooccurrence[seedArtistId to artistId] ?: 0).toDouble()) / maxArtistCooccur
                    ).coerceIn(0.0, 1.0)
                val playScore = ((context.playCounts.values.sumOf { it } + 1).toDouble())
                    .let { total ->
                        val own = playCountOf(songs, context).toDouble()
                        if (total > 0) (own / total).coerceIn(0.0, 1.0) else 0.0
                    }
                val total = 3.0 * genreSimilarity + 1.5 * yearScore + 1.0 * cooccurrenceScore + 0.5 * playScore
                if (total <= 0.05) return@mapNotNull null
                val reason = when {
                    genreSimilarity > 0.05 -> SimilarityReason.SAME_GENRE
                    cooccurrenceScore > 0.0 -> SimilarityReason.CO_OCCURRENCE
                    else -> SimilarityReason.SIMILAR_YEAR
                }
                SimilarArtistResult(
                    artistId = artistId,
                    name = songs.first().artist.ifBlank { "Artist $artistId" },
                    songs = songs,
                    reason = reason,
                    score = total,
                )
            }
            .sortedWith(compareByDescending<SimilarArtistResult> { it.score }.thenBy { it.artistId })

        val selected = mutableListOf<SimilarArtistResult>()
        val primaryGenreCounts = mutableMapOf<String, Int>()
        for (candidate in results) {
            if (selected.size >= limit) break
            val primaryGenre = genreTokens(candidate.songs.first().genre).firstOrNull().orEmpty()
            if (primaryGenre.isNotBlank() && (primaryGenreCounts[primaryGenre] ?: 0) >= MAX_ARTISTS_PER_GENRE) continue
            selected.add(candidate)
            if (primaryGenre.isNotBlank()) {
                primaryGenreCounts[primaryGenre] = (primaryGenreCounts[primaryGenre] ?: 0) + 1
            }
        }
        return selected
    }

    fun similarAlbums(
        seedAlbumId: Long,
        context: SimilarityContext,
        limit: Int = MAX_SIMILAR_ALBUMS,
    ): List<SimilarAlbumResult> {
        if (seedAlbumId <= 0L) return emptyList()
        val groups = context.songs
            .filter { it.albumId > 0L }
            .groupBy { it.albumId }
        val seedSongs = groups[seedAlbumId] ?: return emptyList()
        val seedTitle = seedSongs.first().album.ifBlank { "Album $seedAlbumId" }
        val seedArtist = seedSongs.first().albumArtist.ifBlank { seedSongs.first().artist }
        val trackToAlbum = groups.flatMap { (albumId, songs) ->
            songs.map { trackIdOf(it) to albumId }
        }.toMap()
        val albumCooccurrence = pairCooccurrence(context, trackToAlbum)
        val maxAlbumCooccur = maxOf(1, albumCooccurrence.values.maxOrNull() ?: 1)
        val seedGenres = genreDistribution(seedSongs)
        val seedYear = averageYear(seedSongs)
        val seedArtistKey = artistKeyOf(seedSongs.first())

        val results = groups.entries
            .filter { it.key != seedAlbumId && it.key > 0L }
            .mapNotNull { (albumId, songs) ->
                val first = songs.first()
                val sameArtist = seedArtistKey.isNotBlank() && seedArtistKey == artistKeyOf(first)
                val genres = genreDistribution(songs)
                val genreSimilarity = cosine(seedGenres, genres)
                val year = averageYear(songs)
                val yearScore = if (seedYear > 0 && year > 0) {
                    (1.0 - min(abs(seedYear - year), 20.0) / 20.0).coerceIn(0.0, 1.0)
                } else {
                    0.0
                }
                val cooccurrenceScore = (
                    ((albumCooccurrence[seedAlbumId to albumId] ?: 0).toDouble()) / maxAlbumCooccur
                    ).coerceIn(0.0, 1.0)
                val sameArtistScore = if (sameArtist) 2.5 else 0.0
                val genreScore = 3.0 * genreSimilarity
                val total = sameArtistScore + genreScore + 1.5 * yearScore + 1.0 * cooccurrenceScore
                if (total <= 0.05) return@mapNotNull null
                val reason = when {
                    sameArtist && genreScore < 0.5 -> SimilarityReason.SAME_ARTIST_OTHER_ALBUM
                    genreSimilarity > 0.05 -> SimilarityReason.SAME_GENRE
                    cooccurrenceScore > 0.0 -> SimilarityReason.CO_OCCURRENCE
                    else -> SimilarityReason.SIMILAR_YEAR
                }
                SimilarAlbumResult(
                    albumId = albumId,
                    title = first.album.ifBlank { "Album $albumId" },
                    artist = first.albumArtist.ifBlank { first.artist },
                    songs = songs,
                    reason = reason,
                    score = total,
                )
            }
            .sortedWith(compareByDescending<SimilarAlbumResult> { it.score }.thenBy { it.albumId })

        val selected = mutableListOf<SimilarAlbumResult>()
        val artistCounts = mutableMapOf<String, Int>()
        for (candidate in results) {
            if (selected.size >= limit) break
            val artistKey = artistKeyOf(candidate.songs.first())
            if (artistKey.isNotBlank() && (artistCounts[artistKey] ?: 0) >= MAX_ALBUMS_PER_ARTIST) continue
            selected.add(candidate)
            if (artistKey.isNotBlank()) artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
        }
        return selected
    }

    private fun cooccurrenceMap(context: SimilarityContext): Map<String, Int> {
        val songIds = context.songs.mapTo(hashSetOf()) { trackIdOf(it) }
        val seedIds = buildSet {
            addAll(context.favoriteTrackIds)
            context.playCounts.entries.sortedByDescending { it.value }.take(20).forEach { add(it.key) }
        }
        val counts = mutableMapOf<String, Int>()
        context.playlistTrackIds.forEach { playlist ->
            val presentSeed = playlist.count { it in seedIds }
            if (presentSeed <= 0) return@forEach
            playlist.distinct().forEach { id ->
                if (id in songIds && id !in seedIds) counts[id] = (counts[id] ?: 0) + presentSeed
            }
        }
        val history = context.historyTrackIds
        for (i in 1 until history.size) {
            val previous = history[i - 1]
            val current = history[i]
            if (previous == current) continue
            if (previous in seedIds && current !in seedIds && current in songIds) {
                counts[current] = (counts[current] ?: 0) + 1
            }
            if (current in seedIds && previous !in seedIds && previous in songIds) {
                counts[previous] = (counts[previous] ?: 0) + 1
            }
        }
        return counts
    }

    private fun pairCooccurrence(
        context: SimilarityContext,
        trackToItem: Map<String, Long>,
    ): Map<Pair<Long, Long>, Int> {
        val counts = mutableMapOf<Pair<Long, Long>, Int>()
        fun addSequence(ids: List<String>) {
            val items = ids.mapNotNull { trackToItem[it] }.distinct()
            if (items.size < 2) return
            for (i in 0 until items.size - 1) {
                val a = items[i]
                val b = items[i + 1]
                if (a != b && a > 0L && b > 0L) {
                    val key = if (a < b) a to b else b to a
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }
        }
        // 歌单按相邻曲目共现，历史轨迹按连续播放相邻共现，均限制单条序列的重复对计数上限
        context.playlistTrackIds.forEach { addSequence(it) }
        addSequence(context.historyTrackIds)
        return counts
    }

    private fun trackSimilarity(a: AudioInfo, b: AudioInfo): Double {
        var score = 0.0
        if (artistKeyOf(a).isNotBlank() && artistKeyOf(a) == artistKeyOf(b)) score += 0.5
        if (a.albumId != 0L && a.albumId == b.albumId) score += 0.3
        val tokensA = genreTokens(a.genre)
        val tokensB = genreTokens(b.genre)
        if (tokensA.isNotEmpty() && tokensB.isNotEmpty()) {
            val overlap = tokensA.count { it in tokensB }.toDouble() / tokensA.union(tokensB).size
            score += 0.2 * overlap
        }
        return score.coerceIn(0.0, 1.0)
    }

    private fun genreDistribution(songs: List<AudioInfo>): Map<String, Double> {
        val counts = mutableMapOf<String, Double>()
        songs.forEach { song ->
            val tokens = genreTokens(song.genre)
            if (tokens.isNotEmpty()) {
                val share = 1.0 / tokens.size
                tokens.forEach { token -> counts[token] = (counts[token] ?: 0.0) + share }
            }
        }
        return counts
    }

    private fun cosine(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        a.forEach { (key, value) ->
            normA += value * value
            dot += value * (b[key] ?: 0.0)
        }
        b.values.forEach { value -> normB += value * value }
        if (normA <= 0.0 || normB <= 0.0) return 0.0
        return (dot / (sqrt(normA) * sqrt(normB))).coerceIn(0.0, 1.0)
    }

    private fun averageYear(songs: List<AudioInfo>): Double {
        val years = songs.map { it.year }.filter { it > 0 }
        if (years.isEmpty()) return 0.0
        return years.average()
    }

    private fun playCountOf(songs: List<AudioInfo>, context: SimilarityContext): Int {
        return songs.sumOf { context.playCounts[trackIdOf(it)] ?: 0 }
    }

    private fun trackIdOf(song: AudioInfo): String = "local://${song.id}"

    private fun artistKeyOf(song: AudioInfo): String {
        if (song.artistId != 0L) return "id:${song.artistId}"
        return song.artist.trim().lowercase()
    }

    private fun formatKeyOf(song: AudioInfo): String {
        if (song.mimeType.isBlank() && song.bitrate <= 0) return ""
        val bitrateBucket = if (song.bitrate > 0) song.bitrate / 64_000 else 0
        return "${song.mimeType.lowercase()}|$bitrateBucket"
    }

    private fun genreTokens(genre: String): List<String> {
        if (genre.isBlank()) return emptyList()
        return genre.split('/', ',', ';', '、', '|')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private const val MAX_TRACKS_PER_ARTIST = 3
    private const val MAX_ARTISTS_PER_GENRE = 4
    private const val MAX_ALBUMS_PER_ARTIST = 3
}
