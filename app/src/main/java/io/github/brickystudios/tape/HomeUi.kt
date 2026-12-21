package io.github.brickystudios.tape

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Home's blocks in their default order; [label] and [note] name and describe one on "Customize home", [byDefault] says if it starts on. */
enum class Block(val label: Int, val note: Int, val byDefault: Boolean = true) {
    PORTFOLIO(R.string.block_portfolio, R.string.block_portfolio_note),
    STOCKS(R.string.block_stocks, R.string.block_stocks_note),
    MARKETS(R.string.block_markets, R.string.block_markets_note),
    IMPORTANT(R.string.block_important, R.string.block_important_note),
    HOT(R.string.block_hot, R.string.block_hot_note),
    DATES(R.string.block_dates, R.string.block_dates_note),
    MOOD(R.string.block_mood, R.string.block_mood_note, byDefault = false),
    VOICES(R.string.block_voices, R.string.block_voices_note, byDefault = false);

    companion object {
        val DEFAULT = entries.map { it to it.byDefault }

        /**
         * [Store.blocks] as stored, "PORTFOLIO,-MOOD,STOCKS" ("-" is off), back to the list. Names this version does not know drop out,
         * blocks the stored list lacks (new in an update, or nothing stored yet) join at the end with their default.
         */
        fun read(stored: String?): List<Pair<Block, Boolean>> {
            val known = stored.orEmpty().split(',').mapNotNull { s -> entries.firstOrNull { it.name == s.removePrefix("-") }?.let { it to !s.startsWith("-") } }
                .distinctBy { it.first }
            return known + entries.filter { b -> known.none { it.first == b } }.map { it to it.byDefault }
        }

        /** [block] one place up ([by] -1) or down (+1); at the top or bottom the list stays as it is. */
        fun move(blocks: List<Pair<Block, Boolean>>, block: Block, by: Int): List<Pair<Block, Boolean>> {
            val i = blocks.indexOfFirst { it.first == block }
            if (i < 0 || i + by !in blocks.indices) return blocks
            return blocks.toMutableList().also { java.util.Collections.swap(it, i, i + by) }
        }
    }
}

/**
 * "Customize home", a deeper page like a stock's: one 56 dp row per block with a switch and up/down buttons, "Reset" at the end
 * while anything differs from the default. Every change is saved in [Store.blocks] at once; Home reads it when it shows again.
 */
@Composable
fun CustomizeHome(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var blocks by remember { mutableStateOf(store.blocks) }
    fun save(v: List<Pair<Block, Boolean>>) { blocks = v; store.blocks = v }
    val still = reducedMotion()
    val title = stringResource(R.string.customize_home)

    Glassed(Modifier.fillMaxSize(), chrome = {
        Row(Modifier.padding(start = 12.dp, top = 8.dp).glass().padding(end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Text1) }
            Text(title, fontSize = 16.sp, color = Text1)
        }
    }) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(top = 48.dp, bottom = 32.dp)) {
            item { Title(title, stringResource(R.string.customize_home_note), clock = false) }
            itemsIndexed(blocks, key = { _, it -> it.first.name }) { i, (b, on) ->
                // the row slides to its new place, so you see where it went
                Column(if (still) Modifier else Modifier.animateItem()) {
                    BlockRow(b, on, i > 0, i < blocks.lastIndex, onSwitch = { v -> save(blocks.map { if (it.first == b) b to v else it }) }) { by -> save(Block.move(blocks, b, by)) }
                }
            }
            if (blocks != Block.DEFAULT) item {
                Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { save(Block.DEFAULT) }.padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.home_reset), fontSize = 16.sp, color = Text1)
                    Text(stringResource(R.string.home_reset_note), style = MetaStyle)
                }
                HorizontalDivider(color = Hairline)
            }
        }
    }
}

/** Name and what it shows, its switch (the whole left part toggles, read as one switch), then up and down, each 48 dp. */
@Composable
private fun BlockRow(b: Block, on: Boolean, canUp: Boolean, canDown: Boolean, onSwitch: (Boolean) -> Unit, onMove: (Int) -> Unit) {
    val name = stringResource(b.label)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).toggleable(on, role = Role.Switch, onValueChange = onSwitch).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 16.sp, color = Text1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(b.note), style = MetaStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = on, onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = Amber, checkedThumbColor = Ink, uncheckedTrackColor = Raised, uncheckedThumbColor = Text3, uncheckedBorderColor = Hairline),
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = { onMove(-1) }, enabled = canUp) {
            Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.block_up, name), tint = if (canUp) Text1 else Hairline)
        }
        IconButton(onClick = { onMove(1) }, enabled = canDown) {
            Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.block_down, name), tint = if (canDown) Text1 else Hairline)
        }
    }
    HorizontalDivider(color = Hairline)
}
