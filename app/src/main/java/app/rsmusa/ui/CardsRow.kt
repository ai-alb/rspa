package app.rsmusa.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import app.rsmusa.data.listedAlbumArtist
import app.rsmusa.data.Art
import app.rsmusa.data.NameOrder
import app.rsmusa.data.Song
import app.rsmusa.data.SortTag
import app.rsmusa.data.TagRules
import app.rsmusa.data.albumKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the songs of an opened page can be split by. [noun] goes into the count under the cards. */
enum class CardKind(val label: String, val noun: String) {
    ALBUMS("Albums", "albums"),
    ARTISTS("Artists", "artists"),
    ALBUM_ARTISTS("Album-Artists", "album-artists"),
    COMPOSERS("Composers", "composers"),
    ;

    /** The card a song belongs to. */
    fun keyOf(song: Song): String = when (this) {
        ALBUMS -> albumKey(song)
        ARTISTS -> song.artist.ifEmpty { "<unknown>" }
        ALBUM_ARTISTS -> song.listedAlbumArtist.ifEmpty { "<unknown>" }
        COMPOSERS -> song.composer.ifEmpty { "<unknown>" }
    }
}

/** One card: the songs of one album or one name. */
class Card(val key: String, val name: String, val songs: List<Song>)

/** The pick that lets no song through. No card has this key. */
private const val NO_CARD = "\u0000"

/**
 * The cards of [songs] by [kind]. [sort] is 0 or 1 for name order up or down, 2 or 3 for the
 * year of the newest song up or down.
 */
fun cardsOf(songs: List<Song>, kind: CardKind, sort: Int = 0): List<Card> {
    val order = NameOrder(
        when (kind) {
            CardKind.ALBUMS -> SortTag.ALBUM
            CardKind.ARTISTS -> SortTag.ARTIST
            CardKind.ALBUM_ARTISTS -> SortTag.ALBUM_ARTIST
            CardKind.COMPOSERS -> SortTag.COMPOSER
        },
    )
    return songs.groupBy { kind.keyOf(it) }
        .map { (key, own) ->
            Card(key, if (kind == CardKind.ALBUMS) key.substringAfter('\n') else key, own)
        }
        .sortedWith { a, b -> order.compare(a.name, b.name) }
        .let { named ->
            when (sort) {
                1 -> named.asReversed()
                2 -> named.sortedBy { card -> card.songs.maxOf { it.year } }
                3 -> named.sortedByDescending { card -> card.songs.maxOf { it.year } }
                else -> named
            }
        }
}

/** The cards of [songs], made off the main thread. Empty while there is nothing to split. */
@Composable
fun rememberCards(songs: List<Song>?, kind: CardKind?, sort: Int = 0): List<Card> {
    val cards by produceState(emptyList<Card>(), songs, kind, sort, TagRules.albumMerge) {
        value = if (songs == null || kind == null) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) { cardsOf(songs, kind, sort) }
        }
    }
    return cards
}

/**
 * The label, the row of cards and how many of them are in. [picked] is the key of the only card
 * whose songs are listed, null when all are. A press on a card picks it alone; the first card
 * picks all, or none when all are in already. [onKinds] is given where the label can be changed.
 */
@Composable
fun CardsHead(
    kind: CardKind,
    cards: List<Card>,
    picked: String?,
    onPick: (String?) -> Unit,
    onKinds: (() -> Unit)?,
) {
    Row(
        Modifier
            .height(shot(103f))
            .then(if (onKinds == null) Modifier else Modifier.clickable(onClick = onKinds))
            .padding(horizontal = shot(39f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(kind.label, size = shotText(36f), bold = true)
        if (onKinds != null) {
            Image(
                Icons.ExpandLess,
                "Change",
                Modifier.padding(start = shot(24f)).size(shot(40f)).graphicsLayer { rotationZ = 180f },
            )
        }
    }
    val row = rememberLazyListState()
    // A row that scrolls must not turn into a page swipe at its ends.
    val scrolls = rememberScrolls(row)
    LazyRow(
        (if (scrolls) Modifier.noSwipe() else Modifier).fillMaxWidth().height(shot(228f)),
        state = row,
        contentPadding = PaddingValues(horizontal = shot(39f)),
        horizontalArrangement = Arrangement.spacedBy(shot(23f)),
    ) {
        if (cards.isNotEmpty()) {
            item(key = NO_CARD) {
                CardView("All ${kind.noun}", null, picked == null) { onPick(if (picked == null) NO_CARD else null) }
            }
        }
        items(cards, key = { it.key }) { card ->
            CardView(card.name, card.takeIf { kind == CardKind.ALBUMS }, picked == null || picked == card.key) {
                onPick(card.key)
            }
        }
    }
    val inside = if (picked == null) cards.size else cards.count { it.key == picked }
    Box(Modifier.height(shot(75f)).padding(start = shot(39f)), contentAlignment = Alignment.CenterStart) {
        Label("$inside/${cards.size} ${kind.noun}", size = shotText(37f), color = Grey)
    }
}

@Composable
private fun CardView(name: String, cover: Card?, on: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(shot(22f))
    Box(
        Modifier
            .width(shot(208f))
            .height(shot(228f))
            .clip(shape)
            .clickable(onClick = onClick)
            .border(shot(3f), Color(0xFF333333), shape),
    ) {
        if (cover != null) {
            val px = 256
            val art by produceState<Bitmap?>(null, cover.key) {
                // The same mark the Albums tab makes, so that both use one saved picture.
                val stamp = cover.songs.fold(0L) { sum, song -> (sum * 31 + song.id) * 31 + song.modified }
                value = Art.albumCover(context, cover.songs, stamp, px)
            }
            art?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .offset(y = shot(if (cover != null) 125f else 45f))
                .height(shot(85f))
                .background(if (cover != null) Color(0xAA000000) else Color.Transparent)
                .padding(horizontal = shot(8f)),
            contentAlignment = Alignment.Center,
        ) {
            Label(
                name,
                size = shotText(30f),
                color = if (on) Color.White else Grey,
                bold = on,
                lines = 2,
                align = TextAlign.Center,
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = shot(8f))
                .width(shot(134f))
                .height(shot(5f))
                .background(if (on) Green else Color(0xFF222222)),
        )
    }
}

/** The choice of what the cards show, open under the label. */
@Composable
fun CardKinds(kinds: List<CardKind>, onPick: (CardKind) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().noSwipe().pointerInput(Unit) { detectTapGestures { onClose() } }) {
        Column(
            Modifier
                .safeDrawingPadding()
                .offset(x = shot(19f), y = shot(235f))
                .width(shot(510f))
                .background(Sheet, RoundedCornerShape(shot(8f)))
                .padding(vertical = shot(13f)),
        ) {
            for (kind in kinds) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(shot(130f))
                        .clickable { onPick(kind) }
                        .padding(start = shot(42f)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Label(kind.label, size = shotText(42f))
                }
            }
        }
    }
}
