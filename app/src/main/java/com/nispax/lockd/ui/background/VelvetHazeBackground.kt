package com.nispax.lockd.ui.background

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.max

/**
 * Native Android rendering of Lockd's Velvet Haze background.
 * API 33+ uses AGSL RuntimeShader; older devices use a static Compose gradient fallback.
 * The original WebGL/React source remains separate and unmodified.
 */
@Composable
fun VelvetHazeBackground(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        VelvetHazeAgsl(modifier)
    } else {
        VelvetHazeFallback(modifier)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun VelvetHazeAgsl(modifier: Modifier) {
    val shader = remember {
        runCatching {
            RuntimeShader(VELVET_HAZE_AGSL).apply {
                setColorUniform("uInkColor", android.graphics.Color.parseColor("#111112"))
                setColorUniform("uShadowColor", android.graphics.Color.parseColor("#060506"))
                setColorUniform("uEmberColor", android.graphics.Color.parseColor("#86705f"))
                setColorUniform("uVioletColor", android.graphics.Color.parseColor("#9a4fb0"))
                setColorUniform("uLavenderColor", android.graphics.Color.parseColor("#b6acd6"))
                setColorUniform("uSilverColor", android.graphics.Color.parseColor("#d2d1d6"))
            }
        }.getOrNull()
    }
    if (shader == null) {
        VelvetHazeFallback(modifier)
        return
    }

    val paint = remember(shader) { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader } }
    val density = LocalDensity.current.density
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isStarted = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> isStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var timeSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(shader, isStarted) {
        if (!isStarted) return@LaunchedEffect
        val startedAt = withFrameNanos { it }
        var lastUpdated = startedAt
        while (true) {
            val frameTime = withFrameNanos { it }
            // Cap at 24 fps rather than relying on display refresh rate; this also
            // keeps 90/120 Hz devices from doing unnecessary shader work.
            if (frameTime - lastUpdated >= 41_666_667L) {
                timeSeconds = (frameTime - startedAt) / 1_000_000_000f
                lastUpdated = frameTime
            }
        }
    }

    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uDpr", density)
        shader.setFloatUniform("uTime", timeSeconds)
        shader.setFloatUniform("uFrame", kotlin.math.floor(timeSeconds * 24f))
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
    }
}

@Composable
private fun VelvetHazeFallback(modifier: Modifier) {
    Canvas(modifier = modifier) {
        drawRect(Color(0xFF08090B))
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF96949E).copy(alpha = 0.34f), Color.Transparent),
                center = Offset(size.width * 0.30f, size.height * 0.16f),
                radius = max(size.width, size.height) * 0.82f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF9A4FB0).copy(alpha = 0.24f), Color.Transparent),
                center = Offset(size.width * 0.83f, size.height * 0.08f),
                radius = max(size.width, size.height) * 0.52f
            )
        )
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.58f to Color(0xFF08090B).copy(alpha = 0.42f),
                1f to Color(0xFF060506)
            )
        )
    }
}

private const val VELVET_HAZE_AGSL = """
uniform float2 uResolution;
uniform float uDpr;
uniform float uTime;
uniform float uFrame;
layout(color) uniform float4 uInkColor;
layout(color) uniform float4 uShadowColor;
layout(color) uniform float4 uEmberColor;
layout(color) uniform float4 uVioletColor;
layout(color) uniform float4 uLavenderColor;
layout(color) uniform float4 uSilverColor;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise2d(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + float2(1.0, 0.0));
    float c = hash12(i + float2(0.0, 1.0));
    float d = hash12(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float value = 0.0;
    float amplitude = 0.5;
    for (int i = 0; i < 4; i++) {
        value += amplitude * noise2d(p);
        p = float2(0.8 * p.x - 0.6 * p.y, 0.6 * p.x + 0.8 * p.y) * 2.03 + 11.7;
        amplitude *= 0.5;
    }
    return value;
}

float lobe(float2 q, float2 center, float2 spread) {
    float2 d = (q - center) / spread;
    return exp(-dot(d, d));
}

half4 main(float2 canvasCoord) {
    float2 resolution = max(uResolution, float2(1.0));
    float2 cssResolution = resolution / max(uDpr, 1.0);
    float aspect = resolution.x / resolution.y;
    float2 aspectScale = float2(aspect, 1.0);
    float t = uTime;

    // The WebGL source flips bottom-left UVs into top-left screen coordinates.
    // Canvas coordinates are already top-left, so this is the equivalent UV.
    float2 px = canvasCoord / max(uDpr, 1.0);
    float2 weave = (float2(hash12(float2(uFrame, 3.1)), hash12(float2(7.7, uFrame))) - 0.5)
        * 0.6 / cssResolution;
    float2 uv = canvasCoord / resolution + weave;
    float2 q = uv;

    float ts = t * 0.06;
    float2 warp = float2(
        fbm(q * 1.4 + float2(0.0, ts)),
        fbm(q * 1.4 + float2(5.2, 1.3 - ts * 0.8))
    ) - 0.5;
    q += warp * 0.20;
    float sway = sin(q.x * 3.3 + t * 0.21) * 0.025
        + sin(q.x * 7.1 - t * 0.13) * 0.01;

    float fold = 0.5;
    float softness = 1.0;
    float edge = fold - 0.05
        + 0.2 * smoothstep(0.02, 0.5, q.x)
        - 0.1 * smoothstep(0.45, 1.0, q.x) + sway;
    float soft = mix(0.03, 0.12, smoothstep(0.0, 0.8, q.x)) * softness + 0.004;
    float folded = 1.0 - smoothstep(edge - soft, edge + soft, q.y);

    float exposure = 1.0;
    float haze = lobe(q, float2(0.34, 0.2), float2(0.75, 0.52));
    float underLight = lobe(q, float2(0.44, 0.56), float2(0.24, 0.1)) * 0.34;
    float silver = (min(haze * 1.18, 1.0) * folded + underLight) * exposure;
    float violet = lobe(q, float2(0.7, 0.0), float2(0.27, 0.24));
    float lavender = lobe(q, float2(0.5, 0.02), float2(0.3, 0.24));
    float ember = lobe(q, float2(0.66, 0.28), float2(0.18, 0.09)) * 0.7;

    float3 col = uInkColor.rgb;
    float3 lightColor = mix(uSilverColor.rgb, uLavenderColor.rgb, lavender * 0.8);
    col = mix(col, lightColor, clamp(silver, 0.0, 1.0));
    col = mix(col, uVioletColor.rgb, clamp(violet, 0.0, 1.0) * 0.72);
    col = mix(col, uEmberColor.rgb, clamp(ember, 0.0, 1.0) * 0.75);

    float2 shadowNormal = float2(0.874, 0.486);
    float shadowDistance = dot(q - float2(0.6, 0.37), shadowNormal) + sway * 0.8;
    float shadowMass = smoothstep(-0.14, 0.26, shadowDistance);
    float shade = clamp(shadowMass, 0.0, 1.0);
    col = mix(col, uShadowColor.rgb, shade * 0.97);
    col += uSilverColor.rgb * lobe(q, float2(0.67, 0.53), float2(0.13, 0.05)) * 0.14;
    col = mix(col, uInkColor.rgb, smoothstep(0.62, 0.92, uv.y) * 0.8);

    float2 vignettePoint = (uv - float2(0.36, 0.3)) * float2(1.0, 1.1);
    col = mix(col, uInkColor.rgb * 0.85, 0.5 * smoothstep(0.45, 1.1, length(vignettePoint)));

    float2 grainPoint = floor(px / max(1.0, 1.0));
    float grainA = hash12(grainPoint + uFrame * float2(17.13, 31.71)) - 0.5;
    float grainB = hash12(floor(grainPoint * 0.5) + uFrame * float2(5.3, 9.7)) - 0.5;
    float luminance = dot(col, float3(0.299, 0.587, 0.114));
    col += (grainA * 0.8 + grainB * 0.35) * 0.085 * (0.55 + 0.9 * sqrt(max(luminance, 0.0)));

    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
