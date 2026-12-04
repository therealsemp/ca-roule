package app.caroule.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.caroule.R
import app.caroule.contact.model.Contact
import app.caroule.ui.theme.brand

/** Size of a contact's face: big enough to be tapped with gloves on, small enough for "+" and 4 faces on a phone. */
private val FACE_SIZE = 58.dp
private val FACE_GAP = 10.dp

/** Width of the faded edge that shows the faces go on beyond it. */
private val FADE_WIDTH = 32.dp

/**
 * The contacts to notify by SMS at start (US20): one face per contact, a tap selects or unselects it, a long press
 * offers to remove it; "+" adds one from the address book. Nobody is selected by default. Without any contact,
 * a text next to "+" explains what the row is for.
 */
@Composable
fun ContactsRow(
    contacts: List<Contact>,
    selected: Set<String>,
    onToggle: (Contact) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Contact) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    var removing by remember { mutableStateOf<Contact?>(null) }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.tracking_contacts_title), color = brand.muted, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        if (contacts.isEmpty()) {
            NoContactYet(enabled, onAdd)
        } else {
            // "+" stays in place, first as in the empty row; only the faces scroll.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FACE_GAP, Alignment.CenterHorizontally)) {
                AddFace(enabled, onAdd)
                val scroll = rememberScrollState()
                Row(
                    Modifier
                        .weight(1f, fill = false)
                        .fadedEdges(start = scroll.canScrollBackward, end = scroll.canScrollForward)
                        .horizontalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(FACE_GAP),
                ) {
                    contacts.forEach { contact ->
                        Face(contact, contact.id in selected, enabled, onClick = { onToggle(contact) }, onLongClick = { removing = contact })
                    }
                }
            }
        }
    }

    removing?.let { contact ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.tracking_contact_remove_title, contact.name)) },
            text = { Text(stringResource(R.string.tracking_contact_remove_text)) },
            confirmButton = {
                TextButton(onClick = { onRemove(contact); removing = null }) {
                    Text(stringResource(R.string.tracking_contact_remove_confirm), color = brand.red)
                }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text(stringResource(R.string.tracking_contact_remove_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Face(contact: Contact, selected: Boolean, enabled: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val state = stringResource(if (selected) R.string.tracking_contact_selected else R.string.tracking_contact_not_selected)
    Column(
        Modifier
            .width(FACE_SIZE + 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) {
                contentDescription = contact.name
                stateDescription = state
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(FACE_SIZE)) {
            val photo = remember(contact.photoPath) { contact.photoPath?.let { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
            Box(Modifier.size(FACE_SIZE).clip(CircleShape).background(brand.violetSoft), contentAlignment = Alignment.Center) {
                if (photo != null) {
                    Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(FACE_SIZE))
                } else {
                    Text(contact.firstName.take(1).uppercase(), color = brand.violetText, style = MaterialTheme.typography.headlineSmall)
                }
            }
            // The ring is drawn over the photo: thick and violet when selected.
            Box(
                Modifier.size(FACE_SIZE).border(if (selected) 3.dp else 1.dp, if (selected) brand.violet else brand.border, CircleShape),
            )
            if (selected) {
                Box(
                    Modifier.size(24.dp).align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp)
                        .clip(CircleShape).background(brand.violet).border(2.dp, brand.background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            contact.firstName,
            color = if (selected) brand.text else brand.muted,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AddFace(enabled: Boolean, onAdd: () -> Unit) {
    val description = stringResource(R.string.tracking_contacts_add)
    Column(
        Modifier
            .width(FACE_SIZE + 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onAdd)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlusCircle()
        // Same height as a face's name, so that "+" lines up with the faces.
        Spacer(Modifier.height(6.dp))
        Text(" ", style = MaterialTheme.typography.bodyMedium)
    }
}

/** No contact yet: "+" and, next to it, what the contacts are for. The whole line opens the picker. */
@Composable
private fun NoContactYet(enabled: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onAdd)
            .semantics(mergeDescendants = true) {}
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PlusCircle()
        Text(stringResource(R.string.tracking_contacts_explanation), color = brand.muted, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Fades the content out on the sides where it goes on, so that a cut face reads as "there is more". */
private fun Modifier.fadedEdges(start: Boolean, end: Boolean) = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = FADE_WIDTH.toPx()
        if (start) drawRect(Brush.horizontalGradient(0f to Color.Black, fade / size.width to Color.Transparent), blendMode = BlendMode.DstOut)
        if (end) drawRect(Brush.horizontalGradient(1f - fade / size.width to Color.Transparent, 1f to Color.Black), blendMode = BlendMode.DstOut)
    }

@Composable
private fun PlusCircle() {
    Box(
        Modifier.size(FACE_SIZE).clip(CircleShape).border(1.dp, brand.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text("+", color = brand.violetText, style = MaterialTheme.typography.headlineMedium)
    }
}
