package com.sanket.tools.nexpad.ui.components.controller.sticks

import com.sanket.tools.nexpad.ui.theme.NeonPalette
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanket.tools.nexpad.storage.NexpadPreferences
import com.sanket.tools.nexpad.ui.components.controller.special.VelocityRingBuffer
import com.sanket.tools.nexpad.ui.components.controller.special.calculateGamingStickMagnitude
import com.sanket.tools.nexpad.viewmodel.GamepadViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/**
 * Console-grade Gyro analog joystick natively translated from optical reference:
 * - 150dp socket housing with #030304 -> #0a0b0c -> #1a1c1e gradient
 * - Dual 3D Gimbal Rings:
 *   - Outer 120dp ring (.gim.o): tilts rotateX(-dyn * 38°), rotateY(dxn * 38°)
 *   - Inner 92dp ring (.gim.i): counter-tilts in opposite direction rotateX(dyn * 56°), rotateY(-dxn * 56°)
 * - Compact 56dp center puck (.cap-puck .cap-gyro) with opposite-casting 3D drop shadow
 * - Puck neon containment ring (.puck-ring) with glow bloom
 * - Central luminous core dot (.puck-dot): 9dp circle with radial bloom
 * - Dynamic specular lens reflection (.puck-lens) shifting with travel
 * - Zero-latency pointer tracking with damped spring return kinematics (.3, 1.6, .5, 1)
 */
@Composable
fun GyroJoystick(
    isLeft: Boolean,
    isConnected: Boolean = true,
    viewModel: GamepadViewModel? = null,
    isRgbEnabled: Boolean = true,
    isLocked: Boolean = true,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val currentViewModel by rememberUpdatedState(viewModel)

    // Travel bounds matching reference: MAX = 24px in a 150px housing with 56px puck
    val maxTravelPx = with(LocalDensity.current) { 24.dp.toPx() }
    val tapThresholdPx = with(LocalDensity.current) { 4.dp.toPx() }

    // Instant finger tracking during drag + damped spring return
    val animOffsetX = remember { Animatable(0f) }
    val animOffsetY = remember { Animatable(0f) }

    var isDragging by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    var decayJob by remember { mutableStateOf<Job?>(null) }
    var coastJob by remember { mutableStateOf<Job?>(null) }

    val context = LocalContext.current
    val (isCameraMode, cameraSensitivity) = remember(context, isLeft) {
        if (isLeft) {
            Pair(false, 1.0f)
        } else {
            val prefs = NexpadPreferences.getInstance(context)
            Pair(
                prefs.isRightStickCameraMode,
                prefs.cameraSensitivity
            )
        }
    }

    // Default Gyro glow: Electric Cyan #3FD2FF (Left) or Hot Pink #FF3F85 (Right)
    val glowColor = remember(isRgbEnabled, isLeft) {
        if (isRgbEnabled) {
            if (isLeft) NeonPalette.SkyBlue else NeonPalette.DeepMagenta
        } else {
            if (isLeft) NeonPalette.SkyBlue else NeonPalette.DeepMagenta
        }
    }

    // Micro-compression: scale down to 0.97 on press (--cs: 0.97)
    val capScaleAnim = animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 440f),
        label = "gyro_cap_scale"
    )

    // Dynamic gimbal opacity: 0.55 idle, 1.00 when dragging
    val gimbalAlpha = animateFloatAsState(
        targetValue = if (isDragging || isPressed) 1.0f else 0.55f,
        animationSpec = tween(durationMillis = 150),
        label = "gyro_gimbal_alpha"
    )

    // Ambient glow bloom behind housing
    val ambientBloomAlpha = animateFloatAsState(
        targetValue = if (isDragging || isPressed) 0.55f else 0.28f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 800f),
        label = "gyro_ambient_bloom"
    )

    // Socket base radial gradient: #030304 -> #0a0b0c -> #1a1c1e
    val socketGradient = remember {
        Brush.radialGradient(
            colors = listOf(
                NeonPalette.MetalDarkest,
                NeonPalette.MetalCharcoal,
                NeonPalette.MetalMid
            ),
            center = Offset(0.5f, 0.5f),
            radius = 280f
        )
    }

    // Puck radial gradient: circle at 50% 38%, #34373b 0%, #17181b 55%, #050506 100%
    val puckDomeGradient = remember {
        Brush.radialGradient(
            colors = listOf(
                NeonPalette.MetalHighlight,
                NeonPalette.MetalMid,
                NeonPalette.MetalDeep
            ),
            center = Offset(0.50f, 0.38f),
            radius = 120f
        )
    }

    val stickKey = remember(isLeft) { if (isLeft) "LSB" else "RSB" }

    val strokeOuterGimbal = remember(density) { Stroke(width = 2.0f * density) }
    val strokeInnerGimbal = remember(density) { Stroke(width = 1.6f * density) }
    val stroke4dp = remember(density) { Stroke(width = 4f * density) }
    val stroke6dp = remember(density) { Stroke(width = 6f * density) }
    val stroke3dp = remember(density) { Stroke(width = 3f * density) }
    val stroke1_2dp = remember(density) { Stroke(width = 1.2f * density) }
    val stroke1dp = remember(density) { Stroke(width = 1f * density) }
    val stroke3_5dp = remember(density) { Stroke(width = 3.5f * density) }
    val coreBloomColors = remember(glowColor) {
        arrayListOf(Color.Transparent, Color.Transparent, Color.Transparent)
    }

    Box(
        modifier = modifier
            .size(150.dp)
            .graphicsLayer { /* Root RenderNode isolation */ }
            .drawBehind {
                if (isRgbEnabled) {
                    val stickX = if (isLeft) viewModel?.leftStickX ?: 0f else viewModel?.rightStickX ?: 0f
                    val stickY = if (isLeft) viewModel?.leftStickY ?: 0f else viewModel?.rightStickY ?: 0f
                    val curX = if (isLocked) animOffsetX.value else stickX * maxTravelPx
                    val curY = if (isLocked) animOffsetY.value else -stickY * maxTravelPx
                    val curDist = hypot(curX, curY)
                    val defFraction = (curDist / maxTravelPx).coerceIn(0f, 1f)
                    val dynRgbBloomAlpha = 0.40f + 0.55f * defFraction
                    val stickAngleDeg = Math.toDegrees(atan2(curY.toDouble(), curX.toDouble())).toFloat()

                    // 1. Ambient gyroscope core bloom
                    coreBloomColors[0] = glowColor.copy(alpha = dynRgbBloomAlpha * 0.40f)
                    coreBloomColors[1] = glowColor.copy(alpha = dynRgbBloomAlpha * 0.15f)
                    coreBloomColors[2] = Color.Transparent
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = coreBloomColors,
                            center = center,
                            radius = size.minDimension * 0.55f
                        ),
                        radius = size.minDimension * 0.55f,
                        center = center
                    )

                    // 2. Dual 3D Elliptical Gimbal Rings (tilt and precess with deflection)
                    val outerGimbalR = size.minDimension * 0.52f
                    // Outer Gimbal Ring (tilts along deflection vector)
                    rotate(degrees = stickAngleDeg, pivot = center) {
                        val squashedH = outerGimbalR * (1.0f - 0.45f * defFraction)
                        drawOval(
                            color = glowColor.copy(alpha = if (defFraction > 0.3f) 0.75f else 0.40f),
                            topLeft = Offset(center.x - outerGimbalR, center.y - squashedH),
                            size = Size(outerGimbalR * 2f, squashedH * 2f),
                            style = strokeOuterGimbal
                        )
                    }

                    // Inner Counter-Gimbal Ring (orthogonal tilt)
                    val innerGimbalR = size.minDimension * 0.44f
                    rotate(degrees = stickAngleDeg + 90f, pivot = center) {
                        val squashedW = innerGimbalR * (1.0f - 0.35f * defFraction)
                        drawOval(
                            color = (if (defFraction > 0.5f) Color.White else glowColor).copy(alpha = if (defFraction > 0.3f) 0.85f else 0.30f),
                            topLeft = Offset(center.x - squashedW, center.y - innerGimbalR),
                            size = Size(squashedW * 2f, innerGimbalR * 2f),
                            style = strokeInnerGimbal
                        )
                    }
                }
            }
            .shadow(
                elevation = 12.dp,
                shape = CircleShape,
                ambientColor = if (isRgbEnabled) glowColor.copy(alpha = 0.5f) else Color.Black,
                spotColor = if (isRgbEnabled) glowColor else Color.Black
            )
            .background(socketGradient, shape = CircleShape)
            .border(
                width = 1.dp,
                color = Color.Black.copy(alpha = 0.60f),
                shape = CircleShape
            )
            .then(
                if (isInteractive && isLocked) {
                    Modifier.pointerInput(isConnected, isLocked, isLeft, isCameraMode, cameraSensitivity, density, maxTravelPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            decayJob?.cancel()
                            coastJob?.cancel()
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val deadzoneRadiusPx = 6.dp.toPx()

                            val startTime = System.currentTimeMillis()
                            var maxDragDistance = 0f
                            var previousTouchX = down.position.x
                            var previousTouchY = down.position.y
                            var previousTimeMs = startTime
                            var currentStickX = 0f
                            var currentStickY = 0f
                            val velocityBuffer = VelocityRingBuffer(8)

                            isDragging = true
                            isPressed = true

                            val initialDownVecX = down.position.x - centerX
                            val initialDownVecY = down.position.y - centerY
                            val initialDist = hypot(initialDownVecX, initialDownVecY)
                            maxDragDistance = initialDist

                            if (isCameraMode) {
                                currentViewModel?.updateRightStick(0f, 0f)
                            } else {
                                val (clampedX, clampedY) = if (initialDist > maxTravelPx) {
                                    val angle = atan2(initialDownVecY, initialDownVecX)
                                    Pair(cos(angle) * maxTravelPx, sin(angle) * maxTravelPx)
                                } else {
                                    Pair(initialDownVecX, initialDownVecY)
                                }

                                coroutineScope.launch {
                                    animOffsetX.snapTo(clampedX)
                                    animOffsetY.snapTo(clampedY)
                                }

                                val normX = if (initialDist < deadzoneRadiusPx) 0f else (clampedX / maxTravelPx).coerceIn(-1f, 1f)
                                val normY = if (initialDist < deadzoneRadiusPx) 0f else (-clampedY / maxTravelPx).coerceIn(-1f, 1f)

                                if (isLeft) {
                                    currentViewModel?.updateLeftStick(normX, normY)
                                } else {
                                    currentViewModel?.updateRightStick(normX, normY)
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break

                                val currentTouchX = change.position.x
                                val currentTouchY = change.position.y
                                val deltaX = currentTouchX - previousTouchX
                                val deltaY = currentTouchY - previousTouchY

                                previousTouchX = currentTouchX
                                previousTouchY = currentTouchY
                                change.consume()

                                if (isCameraMode) {
                                    var finalDeltaX = deltaX
                                    var finalDeltaY = deltaY
                                    val absX = abs(deltaX)
                                    val absY = abs(deltaY)
                                    if (absX > 3.0f * absY) {
                                        finalDeltaY *= 0.5f
                                    } else if (absY > 3.0f * absX) {
                                        finalDeltaX *= 0.5f
                                    }

                                    val distPx = hypot(finalDeltaX, finalDeltaY)
                                    val distDp = distPx / density

                                    if (distDp > 0.15f) {
                                        val currentTimeMs = System.currentTimeMillis()
                                        val dtSec = ((currentTimeMs - previousTimeMs).coerceAtLeast(1L)) / 1000f
                                        previousTimeMs = currentTimeMs

                                        velocityBuffer.push(distDp, dtSec)
                                        val smoothedSpeed = velocityBuffer.averageSpeed()

                                        val stickMagnitude = calculateGamingStickMagnitude(
                                            smoothedSpeed,
                                            cameraSensitivity
                                        )

                                        if (stickMagnitude > 0f) {
                                            val dirX = finalDeltaX / distPx
                                            val dirY = finalDeltaY / distPx

                                            val targetStickX = (dirX * stickMagnitude).coerceIn(-1f, 1f)
                                            val targetStickY = (-dirY * stickMagnitude).coerceIn(-1f, 1f)

                                            currentStickX = 0.55f * targetStickX + 0.45f * currentStickX
                                            currentStickY = 0.55f * targetStickY + 0.45f * currentStickY

                                            currentViewModel?.updateRightStick(currentStickX, currentStickY)

                                            val stickDist = hypot(currentStickX, currentStickY)
                                            val scale = if (stickDist > 1f) 1f / stickDist else 1f
                                            val targetOffsetX = currentStickX * scale * maxTravelPx
                                            val targetOffsetY = -currentStickY * scale * maxTravelPx
                                            coroutineScope.launch {
                                                animOffsetX.snapTo(targetOffsetX)
                                                animOffsetY.snapTo(targetOffsetY)
                                            }

                                            val decayTimeoutMs = (120L - (smoothedSpeed / 20f).toLong()).coerceIn(50L, 120L)
                                            decayJob?.cancel()
                                            decayJob = coroutineScope.launch {
                                                delay(decayTimeoutMs.milliseconds)
                                                currentStickX *= 0.5f
                                                currentStickY *= 0.5f
                                                currentViewModel?.updateRightStick(currentStickX, currentStickY)
                                                animOffsetX.snapTo(currentStickX * maxTravelPx)
                                                animOffsetY.snapTo(-currentStickY * maxTravelPx)
                                                delay(30.milliseconds)
                                                currentStickX *= 0.2f
                                                currentStickY *= 0.2f
                                                currentViewModel?.updateRightStick(currentStickX, currentStickY)
                                                animOffsetX.snapTo(currentStickX * maxTravelPx)
                                                animOffsetY.snapTo(-currentStickY * maxTravelPx)
                                                delay(25.milliseconds)
                                                currentStickX = 0f
                                                currentStickY = 0f
                                                currentViewModel?.updateRightStick(0f, 0f)
                                                animOffsetX.snapTo(0f)
                                                animOffsetY.snapTo(0f)
                                            }
                                        }
                                    }
                                } else {
                                    val vecX = change.position.x - centerX
                                    val vecY = change.position.y - centerY
                                    val dist = hypot(vecX, vecY)
                                    if (dist > maxDragDistance) maxDragDistance = dist

                                    val (clampedX, clampedY) = if (dist > maxTravelPx) {
                                        val angle = atan2(vecY, vecX)
                                        Pair(cos(angle) * maxTravelPx, sin(angle) * maxTravelPx)
                                    } else {
                                        Pair(vecX, vecY)
                                    }

                                    coroutineScope.launch {
                                        animOffsetX.snapTo(clampedX)
                                        animOffsetY.snapTo(clampedY)
                                    }

                                    val normX = if (dist < deadzoneRadiusPx) 0f else (clampedX / maxTravelPx).coerceIn(-1f, 1f)
                                    val normY = if (dist < deadzoneRadiusPx) 0f else (-clampedY / maxTravelPx).coerceIn(-1f, 1f)

                                    if (isLeft) {
                                        currentViewModel?.updateLeftStick(normX, normY)
                                    } else {
                                        currentViewModel?.updateRightStick(normX, normY)
                                    }
                                }
                            }

                            // Release handling: check stationary tap (L3/R3 click) vs drag release
                            val touchDuration = System.currentTimeMillis() - startTime
                            if (maxDragDistance <= tapThresholdPx && touchDuration < 300L) {
                                currentViewModel?.updateButton(stickKey, true)
                                coroutineScope.launch {
                                    delay(60.milliseconds)
                                    currentViewModel?.updateButton(stickKey, false)
                                }
                            }

                            isDragging = false
                            isPressed = false
                            decayJob?.cancel()
                            coastJob?.cancel()

                            if (isLeft) {
                                currentViewModel?.updateLeftStick(0f, 0f)
                                coroutineScope.launch {
                                    launch { animOffsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
                                    launch { animOffsetY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
                                }
                            } else {
                                val releaseSpeed = velocityBuffer.peakSpeed()
                                if (isCameraMode && releaseSpeed > 400f) {
                                    val coastSteps = ((releaseSpeed / 200f).toInt()).coerceIn(3, 7)
                                    coastJob = coroutineScope.launch {
                                        var coastX = currentStickX
                                        var coastY = currentStickY
                                        repeat(coastSteps) {
                                            coastX *= 0.68f
                                             coastY *= 0.68f
                                            currentViewModel?.updateRightStick(coastX, coastY)
                                            animOffsetX.snapTo(coastX * maxTravelPx)
                                            animOffsetY.snapTo(-coastY * maxTravelPx)
                                            delay(16.milliseconds)
                                        }
                                        currentViewModel?.updateRightStick(0f, 0f)
                                        animOffsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f))
                                        animOffsetY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f))
                                    }
                                } else {
                                    currentViewModel?.updateRightStick(0f, 0f)
                                    coroutineScope.launch {
                                        launch { animOffsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
                                        launch { animOffsetY.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
                                    }
                                }
                            }
                        }
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        // Stationary Socket Background Canvas: Inset Depth and Directional Gate Arc
        Canvas(modifier = Modifier.fillMaxSize().clip(CircleShape)) {
            val stickX = if (isLeft) viewModel?.leftStickX ?: 0f else viewModel?.rightStickX ?: 0f
            val stickY = if (isLeft) viewModel?.leftStickY ?: 0f else viewModel?.rightStickY ?: 0f
            val curOffsetX = if (isLocked) animOffsetX.value else stickX * maxTravelPx
            val curOffsetY = if (isLocked) animOffsetY.value else -stickY * maxTravelPx
            val curDist = hypot(curOffsetX, curOffsetY)
            val curMagnitude = min(1f, curDist / maxTravelPx)
            val curAngleDeg = (atan2(curOffsetX, -curOffsetY) * 180f / Math.PI.toFloat() + 360f) % 360f

            val w = size.width
            val h = size.height
            val r = size.minDimension / 2f
            val center = Offset(w / 2f, h / 2f)

            // Deep top inset shadow: inset 0 7px 14px rgba(0,0,0,0.95)
            val topShadowH = h * 0.38f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.95f), Color.Transparent),
                    startY = 0f,
                    endY = topShadowH
                ),
                topLeft = Offset.Zero,
                size = Size(w, topShadowH)
            )

            // Bottom subtle reflection: inset 0 -3px 5px rgba(255,255,255,0.025)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.025f)),
                    startY = h - 6.dp.toPx(),
                    endY = h
                ),
                topLeft = Offset(0f, h - 6.dp.toPx()),
                size = Size(w, 6.dp.toPx())
            )

            // Directional Gate Arc (.lx-gate)
            if (curMagnitude > 0.05f) {
                val gateSweep = 84f
                val gateStart = (curAngleDeg - 90f - gateSweep / 2f)
                val gateRadius = r - 5.dp.toPx()

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            glowColor.copy(alpha = curMagnitude * 0.70f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = gateStart,
                    sweepAngle = gateSweep,
                    useCenter = false,
                    topLeft = Offset(center.x - gateRadius, center.y - gateRadius),
                    size = Size(gateRadius * 2f, gateRadius * 2f),
                    style = stroke4dp
                )
            }

            // Dynamic Opposite-Casting Drop Shadow behind Center Puck:
            // calc(dx * -0.3) calc(8px + dy * -0.3) 12px rgba(0,0,0,0.8)
            val shadowOffsetX = curOffsetX * -0.30f
            val shadowOffsetY = 8.dp.toPx() + curOffsetY * -0.30f
            val puckR = 28.dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.80f), Color.Transparent),
                    center = Offset(center.x + shadowOffsetX, center.y + shadowOffsetY),
                    radius = puckR + 12.dp.toPx()
                ),
                center = Offset(center.x + shadowOffsetX, center.y + shadowOffsetY),
                radius = puckR + 12.dp.toPx()
            )
        }

        // OUTER 3D GIMBAL RING (.gim.o): 120dp diameter
        Box(
            modifier = Modifier
                .size(120.dp)
                .graphicsLayer {
                    val stickX = if (isLeft) viewModel?.leftStickX ?: 0f else viewModel?.rightStickX ?: 0f
                    val stickY = if (isLeft) viewModel?.leftStickY ?: 0f else viewModel?.rightStickY ?: 0f
                    val curOffsetX = if (isLocked) animOffsetX.value else stickX * maxTravelPx
                    val curOffsetY = if (isLocked) animOffsetY.value else -stickY * maxTravelPx
                    val curNormX = (curOffsetX / maxTravelPx).coerceIn(-1f, 1f)
                    val curNormY = (curOffsetY / maxTravelPx).coerceIn(-1f, 1f)
                    rotationX = curNormY * -38f
                    rotationY = curNormX * 38f
                    cameraDistance = 8f * density
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val ringRadius = r - 2.dp.toPx()

                // Soft atmospheric haze (zero hard edges)
                drawCircle(
                    color = glowColor.copy(alpha = gimbalAlpha.value * 0.06f),
                    radius = ringRadius,
                    style = stroke6dp
                )
                // Diffuse glow halo
                drawCircle(
                    color = glowColor.copy(alpha = gimbalAlpha.value * 0.20f),
                    radius = ringRadius,
                    style = stroke3dp
                )
                // Crisp core laser filament
                drawCircle(
                    color = glowColor.copy(alpha = gimbalAlpha.value * 0.90f),
                    radius = ringRadius,
                    style = stroke1_2dp
                )
            }
        }

        // INNER 3D GIMBAL RING (.gim.i): 92dp diameter (Counter-tilts opposite)
        Box(
            modifier = Modifier
                .size(92.dp)
                .graphicsLayer {
                    val stickX = if (isLeft) viewModel?.leftStickX ?: 0f else viewModel?.rightStickX ?: 0f
                    val stickY = if (isLeft) viewModel?.leftStickY ?: 0f else viewModel?.rightStickY ?: 0f
                    val curOffsetX = if (isLocked) animOffsetX.value else stickX * maxTravelPx
                    val curOffsetY = if (isLocked) animOffsetY.value else -stickY * maxTravelPx
                    val curNormX = (curOffsetX / maxTravelPx).coerceIn(-1f, 1f)
                    val curNormY = (curOffsetY / maxTravelPx).coerceIn(-1f, 1f)
                    rotationX = curNormY * 56f
                    rotationY = curNormX * -56f
                    cameraDistance = 8f * density
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val ringRadius = r - 2.dp.toPx()

                // Soft atmospheric haze
                drawCircle(
                    color = glowColor.copy(alpha = gimbalAlpha.value * 0.06f),
                    radius = ringRadius,
                    style = stroke6dp
                )
                // Diffuse glow halo
                drawCircle(
                    color = glowColor.copy(alpha = gimbalAlpha.value * 0.20f),
                    radius = ringRadius,
                    style = stroke3dp
                )
                // Crisp core laser filament
                drawCircle(
                    color = glowColor.copy(alpha = gimbalAlpha.value * 0.90f),
                    radius = ringRadius,
                    style = stroke1_2dp
                )
            }
        }

        // COMPACT CENTER PUCK CAP (.cap-puck .cap-gyro): 56dp diameter
        Box(
            modifier = Modifier
                .offset {
                    val stickX = if (isLeft) viewModel?.leftStickX ?: 0f else viewModel?.rightStickX ?: 0f
                    val stickY = if (isLeft) viewModel?.leftStickY ?: 0f else viewModel?.rightStickY ?: 0f
                    val curOffsetX = if (isLocked) animOffsetX.value else stickX * maxTravelPx
                    val curOffsetY = if (isLocked) animOffsetY.value else -stickY * maxTravelPx
                    IntOffset(curOffsetX.roundToInt(), curOffsetY.roundToInt())
                }
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = if (isRgbEnabled) glowColor.copy(alpha = 0.5f) else Color.Black,
                    spotColor = if (isRgbEnabled) glowColor else Color.Black
                )
                .graphicsLayer {
                    scaleX = capScaleAnim.value
                    scaleY = capScaleAnim.value
                }
                .size(56.dp)
                .clip(CircleShape)
                .background(puckDomeGradient)
                .border(1.dp, Color.Black.copy(alpha = 0.60f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stickX = if (isLeft) viewModel?.leftStickX ?: 0f else viewModel?.rightStickX ?: 0f
                val stickY = if (isLeft) viewModel?.leftStickY ?: 0f else viewModel?.rightStickY ?: 0f
                val curOffsetX = if (isLocked) animOffsetX.value else stickX * maxTravelPx
                val curOffsetY = if (isLocked) animOffsetY.value else -stickY * maxTravelPx
                val curNormX = (curOffsetX / maxTravelPx).coerceIn(-1f, 1f)
                val curNormY = (curOffsetY / maxTravelPx).coerceIn(-1f, 1f)
                val puckW = size.width
                val puckH = size.height
                val puckR = size.minDimension / 2f
                val puckCenter = Offset(puckW / 2f, puckH / 2f)

                // Top specular rim: inset 0 2px 2px rgba(255,255,255,0.10)
                drawArc(
                    color = Color.White.copy(alpha = 0.12f),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size(puckW - 2.dp.toPx(), puckH - 2.dp.toPx()),
                    style = stroke1dp
                )

                // Inset bottom shadow: inset 0 -6px 9px rgba(0,0,0,0.80)
                val botShadowH = puckH * 0.35f
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                        startY = puckH - botShadowH,
                        endY = puckH
                    ),
                    topLeft = Offset(0f, puckH - botShadowH),
                    size = Size(puckW, botShadowH)
                )

                // Puck Neon Ring (.puck-ring): inset 4px
                val puckRingRadius = puckR - 4.dp.toPx()
                // Soft glow halo
                drawCircle(
                    color = glowColor.copy(alpha = if (isDragging) 0.25f else 0.14f),
                    radius = puckRingRadius,
                    style = stroke3dp
                )
                // Crisp core filament
                drawCircle(
                    color = glowColor.copy(alpha = if (isDragging) 0.95f else 0.65f),
                    radius = puckRingRadius,
                    style = stroke1_2dp
                )

                // Central Luminous Core Dot (.puck-dot): 9dp diameter with smooth radial bloom
                val dotRadius = 4.5.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.85f),
                            glowColor.copy(alpha = 0.35f),
                            Color.Transparent
                        ),
                        center = puckCenter,
                        radius = dotRadius + 6.dp.toPx()
                    ),
                    center = puckCenter,
                    radius = dotRadius + 6.dp.toPx()
                )
                drawCircle(
                    color = glowColor,
                    center = puckCenter,
                    radius = dotRadius
                )

                // Dynamic Cap Specular Lens (.puck-lens): ellipse 42% 24% at calc(50% - dxn * 16%) calc(20% - dyn * 16%)
                val specCenterX = puckW * (0.50f - curNormX * 0.16f)
                val specCenterY = puckH * (0.20f - curNormY * 0.16f)
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(specCenterX, specCenterY),
                        radius = puckW * 0.30f
                    ),
                    topLeft = Offset(specCenterX - puckW * 0.21f, specCenterY - puckH * 0.12f),
                    size = Size(puckW * 0.42f, puckH * 0.24f)
                )
            }
        }

        // Top Glass Lens Overlay (.lx-lens & delicate .lx-ring)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = size.minDimension / 2f

            // Outer Neon Rim (.lx-ring): single delicate glowing rim at inset 3px (opacity 0.45)
            val outerRingRadius = r - 3.dp.toPx()
            // Soft halo
            drawCircle(
                color = glowColor.copy(alpha = 0.10f),
                radius = outerRingRadius,
                style = stroke3_5dp
            )
            // Core line
            drawCircle(
                color = glowColor.copy(alpha = 0.38f),
                radius = outerRingRadius,
                style = stroke1_2dp
            )

            // Outer Glass Lens (.lx-lens): Top chamfer, left reflection, bottom shadow
            drawArc(
                color = Color.White.copy(alpha = 0.12f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                style = stroke1dp
            )
            drawArc(
                color = Color.White.copy(alpha = 0.06f),
                startAngle = 90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                style = stroke1dp
            )
            drawArc(
                color = Color.Black.copy(alpha = 0.30f),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                style = stroke1dp
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.06f), Color.Transparent),
                    center = Offset(w * 0.70f, h * 0.78f),
                    radius = w * 0.20f
                ),
                center = Offset(w * 0.70f, h * 0.78f),
                radius = w * 0.20f
            )
        }
    }
}

/**
 * Dedicated standalone Gyro Thumbstick Click Button (LSB / RSB or L3 / R3).
 * Features concentric gimbal suspension rings around a central tactile puck:
 * - Dual concentric gimbal rings
 * - Central luminous core dot with neon ring
 * - Damped spring depression on tap (scales to 0.90, offsets 2.5dp, triggers haptics and game input)
 */
@Composable
fun GyroStickButton(
    isLeft: Boolean = true,
    key: String = if (isLeft) "LSB" else "RSB",
    isConnected: Boolean = true,
    onVibrate: () -> Unit = {},
    viewModel: GamepadViewModel? = null,
    isRgbEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    displayLabel: String? = null,
    isInteractive: Boolean = true
) {
    var isPressedLocally by remember { mutableStateOf(false) }
    val isPressedExternally = com.sanket.tools.nexpad.ui.components.controller.isControlPressed(key)
    val isPressed = isPressedLocally || isPressedExternally
    val density = LocalDensity.current.density

    val scaleAnim = animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1.0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 440f),
        label = "gyro_btn_scale"
    )

    val pressOffsetY = animateFloatAsState(
        targetValue = if (isPressed) 2.5f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 440f),
        label = "gyro_btn_offset"
    )

    val ringBloomAlpha = animateFloatAsState(
        targetValue = if (isPressed) 1.0f else 0.70f,
        animationSpec = tween(durationMillis = 120),
        label = "gyro_btn_ring_bloom"
    )

    val currentOnVibrate by rememberUpdatedState(onVibrate)
    val currentViewModel by rememberUpdatedState(viewModel)

    val glowColor = remember(isRgbEnabled, isLeft) {
        if (isRgbEnabled) {
            if (isLeft) NeonPalette.SkyBlue else NeonPalette.DeepMagenta
        } else {
            if (isLeft) NeonPalette.SkyBlue else NeonPalette.DeepMagenta
        }
    }

    val puckDomeGradient = remember {
        Brush.radialGradient(
            colors = listOf(
                NeonPalette.MetalHighlight,
                NeonPalette.MetalMid,
                NeonPalette.MetalDeep
            ),
            center = Offset(0.50f, 0.38f),
            radius = 140f
        )
    }

    val rgbBloomAlpha = animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 0.45f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 440f),
        label = "gyro_stick_btn_bloom"
    )

    val strokeGimbal1 = remember(density) { Stroke(width = 1.8f * density) }
    val strokeGimbal2 = remember(density) {
        Stroke(
            width = 1.2f * density,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * density, 6f * density), 0f)
        )
    }
    val stroke1_5dp = remember(density) { Stroke(width = 1.5f * density) }
    val stroke4dp = remember(density) { Stroke(width = 4f * density) }
    val stroke1_8dp = remember(density) { Stroke(width = 1.8f * density) }
    val stroke3dp = remember(density) { Stroke(width = 3f * density) }
    val centerPuckGradient = remember {
        Brush.radialGradient(
            colors = listOf(NeonPalette.MetalDarkest, NeonPalette.MetalDark),
            center = Offset(0.50f, 0.60f),
            radius = 60f
        )
    }
    val btnCoreBloomStops = remember(glowColor) {
        arrayOf(
            0.00f to Color.Transparent,
            0.35f to Color.Transparent,
            0.75f to Color.Transparent,
            1.00f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .size(70.dp)
            .graphicsLayer { /* Root RenderNode isolation */ }
            .offset { IntOffset(0, (pressOffsetY.value * density).roundToInt()) }
            .drawBehind {
                if (isRgbEnabled) {
                    val coreR = size.minDimension * (if (isPressed) 1.05f else 0.85f)
                    // 1. Gyro gimbal core beacon
                    btnCoreBloomStops[0] = 0.00f to (if (isPressed) Color.White else glowColor).copy(alpha = rgbBloomAlpha.value * 0.65f)
                    btnCoreBloomStops[1] = 0.35f to glowColor.copy(alpha = rgbBloomAlpha.value * 0.30f)
                    btnCoreBloomStops[2] = 0.75f to glowColor.copy(alpha = rgbBloomAlpha.value * 0.10f)
                    btnCoreBloomStops[3] = 1.00f to Color.Transparent
                    drawCircle(
                        brush = Brush.radialGradient(
                            colorStops = btnCoreBloomStops,
                            center = center,
                            radius = coreR
                        ),
                        radius = coreR,
                        center = center
                    )

                    // 2. Precession gimbal suspension rings
                    val gimbalR1 = size.minDimension * 0.52f
                    val gimbalR2 = size.minDimension * 0.45f
                    drawCircle(
                        color = glowColor.copy(alpha = if (isPressed) 0.70f else 0.30f),
                        radius = gimbalR1,
                        center = center,
                        style = strokeGimbal1
                    )
                    drawCircle(
                        color = (if (isPressed) Color.White else glowColor).copy(alpha = if (isPressed) 0.85f else 0.25f),
                        radius = gimbalR2,
                        center = center,
                        style = strokeGimbal2
                    )
                }
            }
            .shadow(
                elevation = if (isPressed) 2.dp else 8.dp,
                shape = CircleShape,
                ambientColor = if (isRgbEnabled) glowColor else Color.Black,
                spotColor = if (isRgbEnabled) glowColor else Color.Black
            )
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
            .clip(CircleShape)
            .background(puckDomeGradient)
            .border(1.dp, Color.Black.copy(alpha = 0.60f), CircleShape)
            .then(
                if (isInteractive) {
                    Modifier.pointerInput(key) {
                        detectTapGestures(
                            onPress = {
                                currentOnVibrate()
                                isPressedLocally = true
                                currentViewModel?.updateButton(key, true)
                                tryAwaitRelease()
                                isPressedLocally = false
                                currentViewModel?.updateButton(key, false)
                            }
                        )
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        // Concentric Gimbal Rings & Specular Sheen
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = size.minDimension / 2f
            val center = Offset(w / 2f, h / 2f)

            // Top specular arc
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
                style = stroke1_5dp
            )

            // Bottom inset shadow
            val botShadowH = h * 0.38f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)),
                    startY = h - botShadowH,
                    endY = h
                ),
                topLeft = Offset(0f, h - botShadowH),
                size = Size(w, botShadowH)
            )

            // Outer Concentric Gimbal Ring
            val outerGimbalR = r - 5.dp.toPx()
            drawCircle(
                color = glowColor.copy(alpha = ringBloomAlpha.value * 0.25f),
                radius = outerGimbalR,
                style = stroke4dp
            )
            drawCircle(
                color = glowColor.copy(alpha = ringBloomAlpha.value * 0.70f),
                radius = outerGimbalR,
                style = stroke1_8dp
            )

            // Inner Concentric Gimbal Ring
            val innerGimbalR = r - 13.dp.toPx()
            drawCircle(
                color = glowColor.copy(alpha = ringBloomAlpha.value * 0.20f),
                radius = innerGimbalR,
                style = stroke3dp
            )
            drawCircle(
                color = glowColor.copy(alpha = ringBloomAlpha.value * 0.55f),
                radius = innerGimbalR,
                style = stroke1_5dp
            )

            // Specular lens highlight
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.25f), Color.Transparent),
                    center = Offset(w * 0.36f, h * 0.24f),
                    radius = w * 0.28f
                ),
                topLeft = Offset(w * 0.16f, h * 0.10f),
                size = Size(w * 0.40f, h * 0.28f)
            )
        }

        // Center Puck with Label
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(centerPuckGradient)
                .border(1.dp, glowColor.copy(alpha = 0.60f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displayLabel ?: key,
                color = glowColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StaticGyroJoystick(
    isLeft: Boolean = true,
    modifier: Modifier = Modifier,
    isRgbEnabled: Boolean = true
) {
    GyroJoystick(
        isLeft = isLeft,
        isConnected = false,
        viewModel = null,
        isRgbEnabled = isRgbEnabled,
        modifier = modifier,
        isInteractive = false
    )
}

@Composable
fun StaticGyroStickButton(
    isLeft: Boolean = true,
    modifier: Modifier = Modifier,
    label: String? = null,
    isRgbEnabled: Boolean = true,
    displayLabel: String? = label
) {
    val effectiveLabel = displayLabel ?: label
    GyroStickButton(
        isLeft = isLeft,
        key = effectiveLabel ?: (if (isLeft) "LSB" else "RSB"),
        isConnected = false,
        onVibrate = {},
        viewModel = null,
        isRgbEnabled = isRgbEnabled,
        modifier = modifier,
        displayLabel = effectiveLabel,
        isInteractive = false
    )
}

