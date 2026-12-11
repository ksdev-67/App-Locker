package ks.dev.applocker.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val Bg = Color(0xFF060919)
val Panel = Color(0x1FFFFFFF)      // glass fill
val PanelHi = Color(0x33FFFFFF)
val DialogBg = Color(0xFF151A36)
val Accent = Color(0xFF7C8BFF)
val Violet = Color(0xFFA070FF)
val Cyan = Color(0xFF4FD1FF)
val Pink = Color(0xFFFF6FD8)
val Good = Color(0xFF3DDC97)
val Warn = Color(0xFFFFB020)
val Bad = Color(0xFFFF5470)
val TextHi = Color(0xFFF5F7FF)
val TextLo = Color(0xFFB4BCDF)
val Idle = Color(0x4DFFFFFF)
val Hairline = Color(0x2EFFFFFF)

@Composable
fun AppLockerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, secondary = Violet, background = Bg, surface = DialogBg,
            onPrimary = Color.White, onBackground = TextHi, onSurface = TextHi, error = Bad
        ),
        content = content
    )
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextHi, unfocusedTextColor = TextHi, errorTextColor = TextHi,
    focusedContainerColor = Panel, unfocusedContainerColor = Panel, errorContainerColor = Panel,
    focusedBorderColor = Accent, unfocusedBorderColor = Hairline, errorBorderColor = Bad,
    focusedLabelColor = Accent, unfocusedLabelColor = TextLo, cursorColor = Accent,
    focusedPlaceholderColor = TextLo, unfocusedPlaceholderColor = TextLo
)

/** Liquid glass: translucent fill, bright rim light and a soft top highlight. */
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color.White,
    strength: Float = 1f
): Modifier = this
    .clip(shape)
    .background(
        Brush.linearGradient(
            listOf(
                tint.copy(alpha = (0.20f * strength).coerceAtMost(0.6f)),
                tint.copy(alpha = (0.07f * strength).coerceAtMost(0.4f))
            )
        )
    )
    .border(
        1.dp,
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.60f),
                Color.White.copy(alpha = 0.07f),
                Color.White.copy(alpha = 0.28f)
            )
        ),
        shape
    )
    .drawBehind {
        val h = size.height * 0.5f
        drawRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.13f), Color.Transparent),
                startY = 0f,
                endY = h
            ),
            size = Size(size.width, h)
        )
    }

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = Color.White,
    strength: Float = 1f,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.glass(shape, tint, strength), content = content)
}

/** Dark base with three slowly drifting colour orbs; the glass panels sit on top. */
@Composable
fun Backdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "backdrop")
    val a by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
        label = "a"
    )
    val b by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(19000, easing = LinearEasing), RepeatMode.Reverse),
        label = "b"
    )
    val c by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(23000, easing = LinearEasing), RepeatMode.Reverse),
        label = "c"
    )
    Box(modifier.fillMaxSize().background(Bg)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun orb(color: Color, cx: Float, cy: Float, r: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0f)),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )
            }
            orb(Violet, w * (0.15f + 0.5f * a), h * (0.12f + 0.15f * b), w * 0.75f)
            orb(Cyan, w * (0.95f - 0.5f * b), h * (0.45f + 0.15f * c), w * 0.7f)
            orb(Pink, w * (0.2f + 0.4f * c), h * (0.92f - 0.2f * a), w * 0.8f)
        }
        content()
    }
}

/** Pulsing glass lock badge. */
@Composable
fun LockBadge(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
    }
) {
    val t = rememberInfiniteTransition(label = "badge")
    val pulse by t.animateFloat(
        initialValue = 1f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "pulse"
    )
    val ring by t.animateFloat(
        initialValue = 0.15f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "ring"
    )
    Box(modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(104.dp).scale(pulse)
                .background(Brush.radialGradient(listOf(Accent.copy(alpha = ring + 0.1f), Color.Transparent)), CircleShape)
        )
        Box(
            Modifier.size(84.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.9f), Violet.copy(alpha = 0.9f))))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.8f), Color.White.copy(alpha = 0.1f))),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) { content() }
    }
}

suspend fun Animatable<Float, AnimationVector1D>.shakeIt() {
    repeat(3) {
        animateTo(18f, tween(45))
        animateTo(-18f, tween(45))
    }
    animateTo(0f, tween(45))
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.97f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "btn"
    )
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.fillMaxWidth().height(54.dp).scale(scale).clip(shape)
            .background(
                if (enabled) Brush.linearGradient(listOf(Accent, Violet))
                else Brush.linearGradient(listOf(Idle, Idle))
            )
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.1f))),
                shape
            )
            .drawBehind {
                val h = size.height * 0.5f
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.18f), Color.Transparent), startY = 0f, endY = h
                    ),
                    size = Size(size.width, h)
                )
            }
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) Color.White else TextLo,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
    }
}

@Composable
fun PinDots(count: Int, filled: Int, error: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) { i ->
            val on = i < filled
            val scale by animateFloatAsState(
                if (on) 1.3f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "dot"
            )
            val color by animateColorAsState(
                if (error) Bad else if (on) Accent else Idle, label = "dotColor"
            )
            Box(Modifier.size(14.dp).scale(scale).background(color, CircleShape))
        }
    }
}

@Composable
fun PadKey(enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.84f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "key"
    )
    Box(
        Modifier.size(70.dp).scale(scale)
            .glass(CircleShape, tint = if (pressed) Accent else Color.White, strength = if (pressed) 1.8f else 1f)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun DigitKey(label: String, onClick: () -> Unit) {
    PadKey(onClick = onClick) {
        Text(label, color = TextHi, fontSize = 26.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun PinPad(value: String, maxLen: Int, onChange: (String) -> Unit, onSubmit: (() -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                row.forEach { ch ->
                    DigitKey(ch.toString()) { if (value.length < maxLen) onChange(value + ch) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            DigitKey("←") { if (value.isNotEmpty()) onChange(value.dropLast(1)) }
            DigitKey("0") { if (value.length < maxLen) onChange(value + "0") }
            if (onSubmit != null) {
                PadKey(enabled = value.length >= 4, onClick = onSubmit) {
                    Text("OK", color = Good, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Spacer(Modifier.size(70.dp))
            }
        }
    }
}

@Composable
fun PatternPad(modifier: Modifier = Modifier, error: Boolean, onComplete: (List<Int>) -> Unit) {
    var nodes by remember { mutableStateOf(listOf<Int>()) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var frozen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onComplete)
    val tone = if (frozen && error) Bad else Accent

    fun centre(i: Int): Offset {
        val cell = boxSize.width / 3f
        return Offset(cell * (i % 3) + cell / 2f, cell * (i / 3) + cell / 2f)
    }

    fun hit(p: Offset): Int? {
        val r = boxSize.width / 3f * 0.34f
        for (i in 0..8) {
            if ((centre(i) - p).getDistance() < r) return i
        }
        return null
    }

    fun finish() {
        val result = nodes
        pointer = null
        if (result.isEmpty() || frozen) return
        frozen = true
        done(result)
        scope.launch {
            delay(650)
            nodes = emptyList()
            frozen = false
        }
    }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { o ->
                        if (!frozen) {
                            nodes = emptyList()
                            pointer = o
                            val h = hit(o)
                            if (h != null) nodes = listOf(h)
                        }
                    },
                    onDragEnd = { finish() },
                    onDragCancel = { finish() },
                    onDrag = { change, _ ->
                        if (!frozen) {
                            pointer = change.position
                            val h = hit(change.position)
                            if (h != null && h !in nodes) nodes = nodes + h
                        }
                    }
                )
            }
    ) {
        val cell = size.width / 3f
        fun c(i: Int) = Offset(cell * (i % 3) + cell / 2f, cell * (i / 3) + cell / 2f)
        val stroke = 7.dp.toPx()
        for (k in 0 until nodes.size - 1) {
            drawLine(tone, c(nodes[k]), c(nodes[k + 1]), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        val p = pointer
        if (p != null && nodes.isNotEmpty()) {
            drawLine(tone.copy(alpha = 0.55f), c(nodes.last()), p, strokeWidth = stroke, cap = StrokeCap.Round)
        }
        for (i in 0..8) {
            val sel = i in nodes
            if (sel) drawCircle(tone.copy(alpha = 0.22f), radius = 30.dp.toPx(), center = c(i))
            drawCircle(
                if (sel) tone else Idle,
                radius = if (sel) 13.dp.toPx() else 8.dp.toPx(),
                center = c(i)
            )
        }
    }
}

/** Used on lock screens: verifies a PIN / password / pattern. */
@Composable
fun CredentialEntry(kind: Kind, pinLen: Int, verify: (String) -> Boolean, onSuccess: () -> Unit) {
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }

    fun fail() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            err = true
            shake.shakeIt()
            delay(120)
            err = false
            pin = ""
            pass = ""
        }
    }

    LaunchedEffect(pin) {
        if (kind == Kind.PIN && pinLen > 0 && pin.length == pinLen) {
            if (verify(pin)) onSuccess() else fail()
        }
    }

    Column(
        Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (kind) {
            Kind.PIN -> {
                PinDots(count = pinLen, filled = pin.length, error = err)
                Spacer(Modifier.height(26.dp))
                PinPad(value = pin, maxLen = pinLen, onChange = { if (!err) pin = it })
            }
            Kind.PATTERN -> {
                PatternPad(Modifier.fillMaxWidth(0.78f), error = err) { nodes ->
                    if (nodes.size >= 4 && verify(nodes.joinToString(""))) onSuccess() else fail()
                }
            }
            Kind.PASSWORD -> {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    singleLine = true,
                    isError = err,
                    shape = RoundedCornerShape(18.dp),
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (verify(pass)) onSuccess() else fail() }),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton("Unlock") { if (verify(pass)) onSuccess() else fail() }
            }
        }
    }
}

/** Create + confirm a PIN / password / pattern. */
@Composable
fun CredentialSetup(kind: Kind, onDone: (String) -> Unit) {
    var first by remember(kind) { mutableStateOf<String?>(null) }
    var pin by remember(kind) { mutableStateOf("") }
    var pass by remember(kind) { mutableStateOf("") }
    var msg by remember(kind) { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun accept(v: String) {
        val f = first
        if (f == null) {
            first = v
            msg = ""
            pin = ""
            pass = ""
        } else if (f == v) {
            onDone(v)
        } else {
            msg = "Those did not match. Try again."
            first = null
            pin = ""
            pass = ""
            scope.launch { shake.shakeIt() }
        }
    }

    val confirming = first != null
    val title = when (kind) {
        Kind.PIN -> if (confirming) "Confirm your PIN" else "Create a PIN (4 to 8 digits)"
        Kind.PASSWORD -> if (confirming) "Repeat your password" else "Create a password (4+ characters)"
        Kind.PATTERN -> if (confirming) "Draw it again to confirm" else "Draw an unlock pattern (4+ dots)"
    }

    Column(
        Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = TextHi, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        AnimatedVisibility(visible = msg.isNotEmpty()) {
            Text(msg, color = Bad, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(22.dp))
        when (kind) {
            Kind.PIN -> {
                PinDots(count = maxOf(4, pin.length), filled = pin.length, error = false)
                Spacer(Modifier.height(24.dp))
                PinPad(value = pin, maxLen = 8, onChange = { pin = it }, onSubmit = { if (pin.length >= 4) accept(pin) })
            }
            Kind.PATTERN -> {
                PatternPad(Modifier.fillMaxWidth(0.8f), error = msg.isNotEmpty()) { nodes ->
                    if (nodes.size < 4) {
                        msg = "Connect at least 4 dots"
                        scope.launch { shake.shakeIt() }
                    } else {
                        accept(nodes.joinToString(""))
                    }
                }
            }
            Kind.PASSWORD -> {
                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    label = { Text(if (confirming) "Repeat password" else "New password") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (pass.length >= 4) accept(pass) }),
                    colors = fieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                PrimaryButton(if (confirming) "Confirm" else "Continue", enabled = pass.length >= 4) { accept(pass) }
            }
        }
    }
}

@Composable
fun KindChips(selected: Kind, onSelect: (Kind) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Kind.PIN to "PIN", Kind.PASSWORD to "Password", Kind.PATTERN to "Pattern").forEach { (k, label) ->
            val sel = k == selected
            val bg by animateColorAsState(if (sel) Accent.copy(alpha = 0.85f) else Color.Transparent, label = "chip")
            Box(
                Modifier.weight(1f).height(44.dp)
                    .glass(RoundedCornerShape(14.dp), strength = 0.8f)
                    .background(bg)
                    .clickable { onSelect(k) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (sel) Color.White else TextLo, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

val QUESTIONS = listOf(
    "What was your first pet's name?",
    "What is your mother's maiden name?",
    "In which city were you born?",
    "What was the name of your first school?",
    "Who was your favourite teacher?",
    "Write my own question..."
)

@Composable
fun QuestionSetup(buttonText: String, onSave: (String, String) -> Unit) {
    var idx by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    val isCustom = idx == QUESTIONS.lastIndex
    val question = if (isCustom) custom.trim() else QUESTIONS[idx]

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QUESTIONS.forEachIndexed { i, q ->
            val sel = i == idx
            val tint by animateColorAsState(if (sel) Accent else Color.White, label = "q")
            Row(
                Modifier.fillMaxWidth()
                    .glass(RoundedCornerShape(16.dp), tint = tint, strength = if (sel) 1.3f else 0.8f)
                    .clickable { idx = i }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = sel, onClick = { idx = i },
                    colors = RadioButtonDefaults.colors(selectedColor = Accent, unselectedColor = TextLo)
                )
                Text(q, color = TextHi, modifier = Modifier.padding(start = 4.dp))
            }
        }
        AnimatedVisibility(visible = isCustom) {
            OutlinedTextField(
                value = custom, onValueChange = { custom = it }, singleLine = true,
                shape = RoundedCornerShape(18.dp),
                label = { Text("Your question") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth()
            )
        }
        OutlinedTextField(
            value = answer, onValueChange = { answer = it }, singleLine = true,
            shape = RoundedCornerShape(18.dp),
            label = { Text("Your answer") }, colors = fieldColors(), modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton(buttonText, enabled = question.length >= 4 && answer.trim().length >= 2) {
            onSave(question, answer)
        }
    }
}
