package com.lollipop.auditory.recommend

import com.lollipop.auditory.data.AudioInfo
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min
import kotlin.random.Random

enum class DiscoveryPool {
    FAMILIAR,
    ADJACENT,
    EXPLORATION,
}

enum class DiscoveryReason {
    FAVORITE_ARTIST,
    FAVORITE_GENRE,
    ADJACENT,
    REDISCOVER,
    RECENT_ADDED,
    EXPLORATION,
    CO_OCCURRENCE,
}

data class DiscoveryHistory(
    val trackId: String,
    val playedAt: Long,
)

data class DiscoveryCounter(
    val trackId: String,
    val playCount: Int,
    val lastPlayedAt: Long,
)

data class DiscoveryInputs(
    val songs: List<AudioInfo>,
    val favoriteTrackIds: Set<String>,
    val counters: List<DiscoveryCounter>,
    val history: List<DiscoveryHistory>,
    val playlistTrackIds: List<List<String>>,
    val localDate: String,
    val snapshotVersion: Long,
    val nowMillis: Long,
)

data class DiscoveryItem(
    val song: AudioInfo,
    val trackId: String,
    val pool: DiscoveryPool,
    val reason: DiscoveryReason,
    val score: Double,
)

data class DiscoveryConfig(
    val targetSize: Int = 12,
    val minLibrarySize: Int = 8,
    val familiarQuota: Int = 6,
    val adjacentQuota: Int = 4,
    val explorationQuota: Int = 2,
    val maxPerArtist: Int = 2,
    val maxPerAlbum: Int = 1,
    val maxGenreShare: Double = 1.0 / 3.0,
    val mmrPenalty: Double = 0.35,
)

/**
 * 今日发现纯逻辑算法：内容特征、隐式行为、歌单/历史共现与探索候选池结合，
 * 使用日期与曲库版本作为确定性种子，并进行 MMR 多样性与上限约束。
 */
object DailyDiscoveryEngine {

    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val RECENT_ADDED_MS = 14L * DAY_MS
    private const val ADJACENT_DAYS = 60L

    private data class ScoredCandidate(
        val song: AudioInfo,
        val trackId: String,
        val content: Double,
        val favorite: Boolean,
        val playNorm: Double,
        val cooccurrence: Double,
        val recentAdded: Boolean,
        val daysSincePlayed: Long?,
        val familiarity: Double,
        val adjacent: Double,
        val exploration: Double,
        val artistScore: Double,
        val genreScore: Double,
    ) {
        val primaryScore: Double get() = maxOf(familiarity, adjacent, exploration)
    }

    fun recommend(
        inputs: DiscoveryInputs,
        config: DiscoveryConfig = DiscoveryConfig(),
    ): List<DiscoveryItem> {
        val songs = inputs.songs
        if (songs.size < config.minLibrarySize) return emptyList()
        val songById = songs.associateBy { trackIdOf(it) }
        val countersByTrack = inputs.counters.associateBy { it.trackId }
        val maxPlayCount = maxOf(1, inputs.counters.maxOfOrNull { it.playCount } ?: 1)
        val lastPlayedByTrack = mutableMapOf<String, Long>()
        inputs.history.forEach { record ->
            val old = lastPlayedByTrack[record.trackId] ?: 0L
            if (record.playedAt > old) lastPlayedByTrack[record.trackId] = record.playedAt
        }
        inputs.counters.forEach { counter ->
            val old = lastPlayedByTrack[counter.trackId] ?: 0L
            if (counter.lastPlayedAt > old) lastPlayedByTrack[counter.trackId] = counter.lastPlayedAt
        }

        val favoriteIds = inputs.favoriteTrackIds
        val seedIds = buildSet {
            addAll(favoriteIds)
            inputs.counters.sortedByDescending { it.playCount }.take(20).forEach { add(it.trackId) }
        }
        val cooccurrenceCounts = mutableMapOf<String, Int>()
        inputs.playlistTrackIds.forEach { playlist ->
            val presentSeed = playlist.count { it in seedIds }
            if (presentSeed <= 0) return@forEach
            playlist.forEach { id ->
                if (id in songById && id !in seedIds) {
                    cooccurrenceCounts[id] = (cooccurrenceCounts[id] ?: 0) + presentSeed
                }
            }
        }
        val orderedHistory = inputs.history.sortedBy { it.playedAt }
        for (i in 1 until orderedHistory.size) {
            val previous = orderedHistory[i - 1].trackId
            val current = orderedHistory[i].trackId
            if (previous == current) continue
            if (previous in seedIds && current !in seedIds && current in songById) {
                cooccurrenceCounts[current] = (cooccurrenceCounts[current] ?: 0) + 1
            }
            if (current in seedIds && previous !in seedIds && previous in songById) {
                cooccurrenceCounts[previous] = (cooccurrenceCounts[previous] ?: 0) + 1
            }
        }
        val maxCooccurrence = maxOf(1, cooccurrenceCounts.values.maxOrNull() ?: 1)

        val artistWeights = mutableMapOf<String, Double>()
        val genreWeights = mutableMapOf<String, Double>()
        val formatWeights = mutableMapOf<String, Double>()
        var weightedYearSum = 0.0
        var weightedYearWeight = 0.0
        var weightedDurationSum = 0.0
        var weightedDurationWeight = 0.0
        var totalProfileWeight = 0.0

        songs.forEach { song ->
            val trackId = trackIdOf(song)
            val playCount = countersByTrack[trackId]?.playCount ?: 0
            val daysSince = lastPlayedByTrack[trackId]?.let { ((inputs.nowMillis - it) / DAY_MS).coerceAtLeast(0) }
            var weight = 0.0
            if (trackId in favoriteIds) weight += 3.0
            weight += ln(1.0 + playCount) * 0.7
            if (daysSince != null && daysSince <= 30) weight += 0.5
            if (weight <= 0.0) return@forEach
            totalProfileWeight += weight
            val artistKey = artistKeyOf(song)
            if (artistKey.isNotBlank()) artistWeights[artistKey] = (artistWeights[artistKey] ?: 0.0) + weight
            val tokens = genreTokens(song.genre)
            if (tokens.isNotEmpty()) {
                val share = weight / tokens.size
                tokens.forEach { token -> genreWeights[token] = (genreWeights[token] ?: 0.0) + share }
            }
            val formatKey = formatKeyOf(song)
            if (formatKey.isNotBlank()) formatWeights[formatKey] = (formatWeights[formatKey] ?: 0.0) + weight
            if (song.year > 0) {
                weightedYearSum += song.year * weight
                weightedYearWeight += weight
            }
            if (song.duration > 0) {
                weightedDurationSum += song.duration * weight
                weightedDurationWeight += weight
            }
        }
        val maxArtistWeight = maxOf(1e-9, artistWeights.values.maxOrNull() ?: 0.0)
        val maxGenreWeight = maxOf(1e-9, genreWeights.values.maxOrNull() ?: 0.0)
        val maxFormatWeight = maxOf(1e-9, formatWeights.values.maxOrNull() ?: 0.0)
        val profileYear = if (weightedYearWeight > 0) weightedYearSum / weightedYearWeight else 0.0
        val profileDuration = if (weightedDurationWeight > 0) weightedDurationSum / weightedDurationWeight else 0.0

        val scored = songs.map { song ->
            val trackId = trackIdOf(song)
            val tokens = genreTokens(song.genre)
            val artistScore = ((artistWeights[artistKeyOf(song)] ?: 0.0) / maxArtistWeight).coerceIn(0.0, 1.0)
            val genreScore = if (tokens.isEmpty()) 0.0 else {
                (tokens.map { (genreWeights[it] ?: 0.0) / maxGenreWeight }.sum() / tokens.size).coerceIn(0.0, 1.0)
            }
            val yearScore = if (song.year > 0 && profileYear > 0.0) {
                (1.0 - min(abs(song.year - profileYear), 20.0) / 20.0).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            val durationScore = if (song.duration > 0 && profileDuration > 0.0) {
                (1.0 - min(abs(song.duration - profileDuration), 180_000.0) / 180_000.0).coerceIn(0.0, 1.0)
            } else {
                0.0
            }
            val formatScore = ((formatWeights[formatKeyOf(song)] ?: 0.0) / maxFormatWeight).coerceIn(0.0, 1.0)
            val content = 0.35 * artistScore + 0.35 * genreScore + 0.15 * yearScore +
                0.10 * durationScore + 0.05 * formatScore
            val favorite = trackId in favoriteIds
            val playCount = countersByTrack[trackId]?.playCount ?: 0
            val playNorm = (ln(1.0 + playCount) / ln(1.0 + maxPlayCount)).coerceIn(0.0, 1.0)
            val cooccurrence = ((cooccurrenceCounts[trackId] ?: 0).toDouble() / maxCooccurrence).coerceIn(0.0, 1.0)
            val recentAdded = song.dateAdded > 0L && inputs.nowMillis - song.dateAdded <= RECENT_ADDED_MS
            val daysSincePlayed = lastPlayedByTrack[trackId]?.let {
                ((inputs.nowMillis - it) / DAY_MS).coerceAtLeast(0)
            }
            val familiarity = 0.45 * content + 0.25 * (if (favorite) 1.0 else 0.0) +
                0.20 * playNorm + 0.10 * cooccurrence
            val adjacent = 0.65 * content + 0.20 * (if (recentAdded) 1.0 else 0.0) + 0.15 * cooccurrence
            val longUnplayed = when {
                daysSincePlayed == null -> 1.0
                daysSincePlayed >= ADJACENT_DAYS -> 1.0
                daysSincePlayed >= 14 -> 0.4
                else -> 0.0
            }
            val exploration = 0.35 * (1.0 - playNorm) + 0.25 * longUnplayed +
                0.20 * (if (recentAdded) 1.0 else 0.0) + 0.20 * (1.0 - content)
            ScoredCandidate(
                song = song,
                trackId = trackId,
                content = content,
                favorite = favorite,
                playNorm = playNorm,
                cooccurrence = cooccurrence,
                recentAdded = recentAdded,
                daysSincePlayed = daysSincePlayed,
                familiarity = familiarity,
                adjacent = adjacent,
                exploration = exploration,
                artistScore = artistScore,
                genreScore = genreScore,
            )
        }

        val familiarIds = mutableSetOf<String>()
        val familiarPool = scored.filter { c ->
            val isFamiliar = c.favorite || c.artistScore >= 0.5 || c.genreScore >= 0.5 || c.playNorm >= 0.5 ||
                c.cooccurrence >= 0.5
            if (isFamiliar) familiarIds.add(c.trackId)
            isFamiliar
        }.sortedWith(compareByDescending<ScoredCandidate> { it.familiarity }.thenBy { it.song.id })
        val adjacentPool = scored.filter { c ->
            c.trackId !in familiarIds && (c.content >= 0.15 || c.cooccurrence > 0.0 || c.recentAdded)
        }.sortedWith(compareByDescending<ScoredCandidate> { it.adjacent }.thenBy { it.song.id })
        val adjacentIds = adjacentPool.mapTo(mutableSetOf()) { it.trackId }
        val explorationPool = scored.filter { it.trackId !in familiarIds && it.trackId !in adjacentIds }
            .sortedWith(compareByDescending<ScoredCandidate> { it.exploration }.thenBy { it.song.id })

        val target = min(config.targetSize, songs.size)
        val maxGenreCapacity = maxOf(1, (target.toDouble() * config.maxGenreShare).toInt())
        val rng = Random((inputs.localDate + "|" + inputs.snapshotVersion).hashCode())
        val selected = mutableListOf<ScoredCandidate>()
        val selectedIds = mutableSetOf<String>()
        val artistCounts = mutableMapOf<String, Int>()
        val albumCounts = mutableMapOf<Long, Int>()
        val genreCounts = mutableMapOf<String, Int>()

        fun canAdd(candidate: ScoredCandidate): Boolean {
            if (candidate.trackId in selectedIds) return false
            val artistKey = artistKeyOf(candidate.song)
            if (artistKey.isNotBlank() && (artistCounts[artistKey] ?: 0) >= config.maxPerArtist) return false
            val albumId = candidate.song.albumId
            if (albumId != 0L && (albumCounts[albumId] ?: 0) >= config.maxPerAlbum) return false
            val tokens = genreTokens(candidate.song.genre)
            if (tokens.any { (genreCounts[it] ?: 0) >= maxGenreCapacity }) return false
            return true
        }

        fun add(candidate: ScoredCandidate) {
            selected.add(candidate)
            selectedIds.add(candidate.trackId)
            val artistKey = artistKeyOf(candidate.song)
            if (artistKey.isNotBlank()) artistCounts[artistKey] = (artistCounts[artistKey] ?: 0) + 1
            if (candidate.song.albumId != 0L) {
                albumCounts[candidate.song.albumId] = (albumCounts[candidate.song.albumId] ?: 0) + 1
            }
            genreTokens(candidate.song.genre).forEach { token ->
                genreCounts[token] = (genreCounts[token] ?: 0) + 1
            }
        }

        fun diversityAdjusted(candidate: ScoredCandidate, base: Double): Double {
            val maxSimilarity = selected.maxOfOrNull { chosen -> similarity(candidate.song, chosen.song) } ?: 0.0
            return base * (1.0 - config.mmrPenalty * maxSimilarity)
        }

        fun pickFromPool(pool: List<ScoredCandidate>, count: Int, scoreOf: (ScoredCandidate) -> Double) {
            repeat(count) {
                if (selected.size >= target) return@repeat
                val eligible = pool.filter { canAdd(it) }
                if (eligible.isEmpty()) return@repeat
                val weighted = eligible.map { candidate ->
                    candidate to (diversityAdjusted(candidate, scoreOf(candidate)) + 0.001).coerceAtLeast(0.001)
                }
                val total = weighted.sumOf { it.second }
                var roll = rng.nextDouble() * total
                var chosen = weighted.last().first
                for ((candidate, weight) in weighted) {
                    roll -= weight
                    if (roll <= 0.0) {
                        chosen = candidate
                        break
                    }
                }
                add(chosen)
            }
        }

        pickFromPool(familiarPool, config.familiarQuota) { it.familiarity }
        pickFromPool(adjacentPool, config.adjacentQuota) { it.adjacent }
        pickFromPool(explorationPool, config.explorationQuota) { it.exploration }

        if (selected.size < target) {
            val remaining = scored
                .filter { it.trackId !in selectedIds }
                .sortedWith(compareByDescending<ScoredCandidate> { it.primaryScore }.thenBy { it.song.id })
            for (candidate in remaining) {
                if (selected.size >= target) break
                if (canAdd(candidate)) add(candidate)
            }
        }

        val familiarSet = familiarPool.mapTo(hashSetOf()) { it.trackId }
        val adjacentSet = adjacentPool.mapTo(hashSetOf()) { it.trackId }
        return selected.map { candidate ->
            val pool = when (candidate.trackId) {
                in familiarSet -> DiscoveryPool.FAMILIAR
                in adjacentSet -> DiscoveryPool.ADJACENT
                else -> DiscoveryPool.EXPLORATION
            }
            DiscoveryItem(
                song = candidate.song,
                trackId = candidate.trackId,
                pool = pool,
                reason = reasonFor(candidate, pool),
                score = candidate.primaryScore,
            )
        }
    }

    private fun reasonFor(candidate: ScoredCandidate, pool: DiscoveryPool): DiscoveryReason {
        return when (pool) {
            DiscoveryPool.FAMILIAR -> when {
                candidate.artistScore >= 0.5 -> DiscoveryReason.FAVORITE_ARTIST
                candidate.cooccurrence >= 0.25 -> DiscoveryReason.CO_OCCURRENCE
                candidate.genreScore >= 0.5 -> DiscoveryReason.FAVORITE_GENRE
                candidate.recentAdded -> DiscoveryReason.RECENT_ADDED
                else -> DiscoveryReason.FAVORITE_GENRE
            }
            DiscoveryPool.ADJACENT -> when {
                candidate.cooccurrence >= 0.3 -> DiscoveryReason.CO_OCCURRENCE
                candidate.recentAdded -> DiscoveryReason.RECENT_ADDED
                else -> DiscoveryReason.ADJACENT
            }
            DiscoveryPool.EXPLORATION -> when {
                candidate.recentAdded && candidate.playNorm == 0.0 -> DiscoveryReason.RECENT_ADDED
                candidate.daysSincePlayed == null || candidate.daysSincePlayed >= ADJACENT_DAYS ->
                    DiscoveryReason.REDISCOVER
                else -> DiscoveryReason.EXPLORATION
            }
        }
    }

    private fun similarity(a: AudioInfo, b: AudioInfo): Double {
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

}
