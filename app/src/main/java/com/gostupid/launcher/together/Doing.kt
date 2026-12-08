package com.gostupid.launcher.together

import android.content.Context
import com.gostupid.launcher.clock.Alarm
import com.gostupid.launcher.clock.AlarmStore
import com.gostupid.launcher.clock.TimerState
import com.gostupid.launcher.maps.MapsLaunch
import com.gostupid.launcher.system.Airplane
import com.gostupid.launcher.system.Bluetooth
import com.gostupid.launcher.system.Brightness
import com.gostupid.launcher.system.MobileData
import com.gostupid.launcher.system.Sound
import com.gostupid.launcher.system.SoundMode
import com.gostupid.launcher.system.Torch
import com.gostupid.launcher.system.Wifi
import com.gostupid.launcher.ui.Route
import com.gostupid.launcher.ui.Router

/** What doing an [Act] led to: a few words to confirm it, and a tool to open if it has somewhere to show. */
data class Done(val notice: String?, val open: Word? = null)

private const val QUICK = "Quick notes"

/** Adds a line to a note. A list keeps its kind: a new line on a to-do list is a to-do. */
fun addLine(notes: List<Note>, text: String, into: String?, now: Long): Note {
    val line = text.replaceFirstChar { it.uppercase() }
    val target = notes.firstOrNull { it.name.equals(into ?: QUICK, ignoreCase = true) }
        ?: return Note(now, into ?: QUICK, listOf(Block(now + 1, BlockType.Text, line)), now)
    val kind = target.blocks.lastOrNull { it.text.isNotBlank() }?.type?.takeIf { it == BlockType.Todo || it == BlockType.Bullet } ?: BlockType.Text
    return target.copy(blocks = target.blocks.filterNot { it.text.isBlank() && it == target.blocks.last() } + Block(now + 1, kind, line), updated = now)
}

/** Does it. Nothing here sends anything to anyone: a text is opened with its words written, for you to send. */
fun perform(context: Context, act: Act, now: Long = System.currentTimeMillis()): Done = when (act) {
    is Act.Alarm -> {
        val store = AlarmStore(context)
        store.save(Alarm(store.newId(), act.hour, act.minute))
        Done("Alarm set for ${sayTime(act.hour, act.minute)}")
    }
    is Act.Timer -> {
        TimerState.start(context, act.seconds * 1000)
        Done("Timer started: ${sayDuration(act.seconds)}")
    }
    is Act.Note -> {
        val store = NotesStore(context)
        val note = addLine(store.all(), act.text, act.into, now)
        store.save(note)
        Done("Added to ${note.name}")
    }
    is Act.Directions -> { MapsLaunch.ask(act.to, route = !act.nearby); Done(null, Word.Maps) }
    is Act.Call -> { com.gostupid.launcher.phone.placeCall(context, act.person.number); Done(null, if (com.gostupid.launcher.Product.WHOLE_PHONE) Word.Phone else null) }
    is Act.Text -> if (com.gostupid.launcher.Product.WHOLE_PHONE) { Router.go(Route.Conversation(act.person.number, act.body)); Done(null, Word.Messages) }
        // On the launcher the phone's messaging app opens with the words written. Either way, you press send.
        else { com.gostupid.launcher.system.Handoff.open(context, com.gostupid.launcher.system.Handoff.text(act.person.number, act.body)); Done(null) }
    is Act.Switch -> {
        val ok = when (act.what) {
            Control.Wifi -> Wifi(context).setEnabled(act.on)
            Control.Bluetooth -> Bluetooth(context).let { b -> b.setEnabled(act.on).also { b.close() } }
            Control.Torch -> { if (Torch.isOn != act.on) Torch.toggle(context); Torch.isOn == act.on }
            Control.Airplane -> Airplane.set(context, act.on)
            Control.Data -> MobileData.set(context, act.on)
        }
        when {
            ok -> Done("${act.what.label.replaceFirstChar { it.uppercase() }} ${if (act.on) "on" else "off"}")
            // An ordinary install can't flip this itself: Android's own switch opens instead.
            act.what != Control.Torch && com.gostupid.launcher.system.Privilege.open(context, com.gostupid.launcher.system.Privilege.switchFor(act.what.name.lowercase())) -> Done(null)
            else -> Done("Couldn't switch ${act.what.label} from here")
        }
    }
    is Act.Ringer -> {
        val got = Sound.set(context, when (act.mode) { "silent" -> SoundMode.Silent; "vibrate" -> SoundMode.Vibrate; else -> SoundMode.Ring })
        Done("Ringer: ${got.label.lowercase()}")
    }
    is Act.Brightness -> {
        if (Brightness.canWrite(context)) { Brightness.setAuto(context, false); Brightness.setPercent(context, act.percent); Done("Brightness ${act.percent}%") }
        else Done("Brightness needs its one-time permission (see Display)")
    }
    is Act.Answer -> Done(null)
}
