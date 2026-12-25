package com.padnotes.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.padnotes.app.R
import com.padnotes.app.data.Thumbnails
import com.padnotes.app.editor.Area

/** Places to mark on the picture of a page that is [pageWidth] wide. */
class Marks(val pageWidth: Float, val areas: List<Area>)

class MenuItem(val label: String, val onClick: () -> Unit)

/** A picture of a page with a title below. A long press opens the same menu as the button. */
@Composable
fun PageCard(
    pageId: String?,
    updatedAt: Long,
    thumbnails: Thumbnails,
    title: String,
    subtitle: String?,
    menu: List<MenuItem>,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    favorite: Boolean = false,
    marks: Marks? = null,
    onClick: (() -> Unit)?,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onLongClick = if (menu.isEmpty()) null else ({ menuOpen = true }), onClick = onClick ?: { menuOpen = true })
            .padding(8.dp),
    ) {
        Surface(
            Modifier.fillMaxWidth().aspectRatio(PICTURE_SHAPE),
            shape = RoundedCornerShape(6.dp),
            color = Color.White, // Paper is white in the dark theme too.
            border = BorderStroke(if (selected) 2.dp else 1.dp, outline),
        ) {
            if (pageId != null) PagePicture(pageId, updatedAt, thumbnails, marks)
        }
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (favorite) {
                Icon(
                    painterResource(R.drawable.ic_star),
                    stringResource(R.string.favorite),
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (menu.isNotEmpty()) Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.options_for, title))
                }
                Menu(menuOpen, menu) { menuOpen = false }
            }
        }
    }
}

@Composable
fun Menu(open: Boolean, items: List<MenuItem>, onDismiss: () -> Unit) = DropdownMenu(open, onDismiss) {
    items.forEach {
        DropdownMenuItem(text = { Text(it.label) }, onClick = {
            onDismiss()
            it.onClick()
        })
    }
}

/** While a changed page is drawn anew, the previous picture stays. */
@Composable
private fun PagePicture(pageId: String, updatedAt: Long, thumbnails: Thumbnails, marks: Marks?) {
    var picture by remember(pageId) { mutableStateOf(thumbnails.inMemory(pageId, updatedAt)) }
    LaunchedEffect(pageId, updatedAt) { thumbnails.load(pageId, updatedAt)?.let { picture = it } }
    picture?.let {
        val image = remember(it) { it.asImageBitmap() }
        Image(image, null, Modifier.fillMaxSize().drawWithContent {
            drawContent()
            if (marks != null) drawMarks(marks)
        }, Alignment.TopCenter, ContentScale.FillWidth)
    }
}

private fun DrawScope.drawMarks(marks: Marks) {
    val scale = size.width / marks.pageWidth
    val margin = 2.dp.toPx()
    for (area in marks.areas) {
        drawRoundRect(
            MARK,
            Offset(area.left * scale - margin, area.top * scale - margin),
            Size(area.width * scale + 2 * margin, area.height * scale + 2 * margin),
            CornerRadius(margin),
            blendMode = BlendMode.Multiply,
        )
    }
}

private val MARK = Color(0xFFFFE082)
private const val PICTURE_SHAPE = 0.8f
