package space.thefive.hr.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import space.thefive.hr.R
import space.thefive.hr.ui.components.*
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrTheme

/** Dina, the HR assistant, as a plain conversation: ask, watch the answer arrive, stop it,
 * or start again. A change Dina proposes still needs the web to confirm it, and the answer
 * says so rather than pretending it was saved. */
@Composable
internal fun MobileDina(session: MobileSession, workplace: String, userId: String, arabic: Boolean,
    onBack: () -> Unit, onSessionRejected: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val events = remember(workplace, userId) { Channel<DinaEvent>(Channel.UNLIMITED) }
    var chatId by remember(workplace, userId) { mutableStateOf<String?>(null) }
    var turns by remember(workplace, userId) { mutableStateOf<List<DinaTurn>>(emptyList()) }
    var input by remember(workplace, userId) { mutableStateOf("") }
    var streaming by remember(workplace, userId) { mutableStateOf(false) }
    var error by remember(workplace, userId) { mutableIntStateOf(0) }
    var job by remember(workplace, userId) { mutableStateOf<Job?>(null) }

    LaunchedEffect(workplace, userId) {
        for (event in events) {
            if(event is DinaEvent.Chat) chatId = event.chatId
            if(event is DinaEvent.Finished && event.chatId != null) chatId = event.chatId
            if(event is DinaEvent.Failed && event.code != "cancelled") error = R.string.mobile_dina_failed
            turns = applyDinaEvent(turns, event)
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        streaming = false
        turns = turns.mapIndexed { index, turn ->
            if(index == turns.lastIndex && !turn.user) turn.copy(streaming = false) else turn
        }
    }

    fun send() {
        val text = input.trim()
        if(text.isEmpty() || streaming) return
        input = ""
        error = 0
        turns = turns + DinaTurn(true, text)
        streaming = true
        val key = UUID.randomUUID().toString()
        job = scope.launch {
            try {
                val status = session.dinaStream(text, chatId, key, if(arabic) "ar" else "en") { event ->
                    events.trySend(event)
                }
                when(status) {
                    401 -> onSessionRejected()
                    403 -> error = R.string.mobile_access_denied
                    429 -> error = R.string.mobile_rate_limited
                    200 -> Unit
                    else -> error = R.string.mobile_dina_failed
                }
            } catch(e: CancellationException) {
                throw e
            } catch(_: Exception) { error = R.string.mobile_dina_failed }
            finally {
                streaming = false
                job = null
            }
        }
    }

    BackHandler { onBack() }
    // The newest turn stays in view: on open, after a send, and while the answer streams in.
    LaunchedEffect(turns.size, turns.lastOrNull()?.text) {
        repeat(2) { withFrameNanos { } }
        scroll.animateScrollTo(scroll.maxValue)
    }
    val toast = remember { SnackbarHostState() }
    FiveHrScreenScaffold(
        topBar = { FiveHrTopBar(stringResource(R.string.mobile_dina_title), onBack = onBack) {
            if(turns.isNotEmpty()) {
                FiveHrTopBarAction(stringResource(R.string.mobile_dina_new), {
                    stop()
                    turns = emptyList()
                    chatId = null
                    error = 0
                })
            }
        } },
        bottomBar = {},
        toastHostState = toast,
    ) { insets ->
        // The conversation scrolls; the composer sits under it, riding the keyboard. In the
        // scaffold's bottom slot it was dropped the moment the keyboard opened.
        Column(Modifier.fillMaxSize().padding(insets)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if(turns.isEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(48.dp).background(FiveHrTheme.colors.brandTint, androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text("D", style = FiveHrTheme.textStyles.itemTitle, color = FiveHrTheme.colors.brand)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.mobile_dina_hello), style = FiveHrTheme.textStyles.sectionTitle,
                            color = FiveHrTheme.colors.ink)
                        Text(stringResource(R.string.mobile_dina_empty), style = FiveHrTheme.textStyles.small,
                            color = FiveHrTheme.colors.textQuiet)
                    }
                }
                FiveHrGroupedList(stringResource(R.string.mobile_dina_try)) {
                    val suggestions = listOf(R.string.mobile_dina_ask_leave, R.string.mobile_dina_ask_attendance,
                        R.string.mobile_dina_ask_payroll).map { stringResource(it) }
                    suggestions.forEach { suggestion ->
                        FiveHrGroupRow(suggestion, onClick = { input = suggestion })
                    }
                }
            }
            turns.forEach { turn ->
                if(turn.user) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(Modifier.fillMaxWidth(0.8f).background(FiveHrTheme.colors.brandTint,
                            FiveHrTheme.shapes.card).padding(12.dp)) {
                            Text(turn.text, style = FiveHrTheme.textStyles.body)
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FiveHrDinaRowPortrait()
                        Column(Modifier.weight(1f)) {
                            if(turn.text.isBlank() && turn.streaming) {
                                Text(stringResource(R.string.mobile_dina_thinking),
                                    style = FiveHrTheme.textStyles.small, color = FiveHrTheme.colors.textQuiet)
                            } else {
                                Text(turn.text, style = FiveHrTheme.textStyles.body)
                            }
                        }
                    }
                }
            }
            }
                Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).background(FiveHrTheme.colors.surface)
                    .imePadding().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if(error != 0) Text(stringResource(error), color = FiveHrTheme.colors.failed,
                        style = FiveHrTheme.textStyles.small)
                    FiveField(stringResource(R.string.mobile_dina_hint), input, { entered ->
                        input = entered.take(DINA_MESSAGE_MAX)
                    }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send))
                    // The button takes the full width under the field, so its own line saying why it is
                    // disabled has room to wrap inside the screen instead of running off the edge.
                    if(streaming) {
                        FiveSecondaryButton(stringResource(R.string.mobile_dina_stop), onClick = { stop() })
                    } else {
                        FivePrimaryButton(stringResource(R.string.mobile_dina_send), { send() },
                            enabled = input.isNotBlank(),
                            disabledReason = if(input.isBlank()) stringResource(R.string.mobile_dina_type_first) else null)
                    }
                }
        }
    }
}
