package dev.sweetlogostudio.app.ui.editor

/**
 * AGSL: sharpen, dial grade, filter look, vignette. Runs in source-pixel coordinates.
 * `grade()` and the vignette mirror ColorMath.kt line by line.
 */
internal const val EDIT_SHADER = """
uniform shader image;
uniform float sharpness;
uniform float4 adjA;
uniform float4 adjB;
uniform float4 adjC;
uniform float4 adjM;
uniform float4 lookA;
uniform float4 lookB;
uniform float4 lookC;
uniform float4 lookM;
uniform float lookAmount;
uniform float vignette;
uniform float3 vignetteU;
uniform float3 vignetteV;

const float3 LUMA = float3(0.2126, 0.7152, 0.0722);

float3 unit3(float3 c) {
    return clamp(c, 0.0, 1.0);
}

float3 grade(float3 c, float4 a, float4 b, float4 d, float4 m) {
    float exposure = a.x;
    float brilliance = a.y;
    float highlights = a.z;
    float shadows = a.w;
    float contrast = b.x;
    float brightness = b.y;
    float blackPoint = b.z;
    float saturation = b.w;
    float vibrance = d.x;
    float warmth = d.y;
    float tintAmount = d.z;

    if (exposure != 0.0) {
        float gain = pow(2.0, exposure * 1.5);
        c = pow(unit3(pow(max(c, float3(0.000001)), float3(2.2)) * gain), float3(1.0 / 2.2));
    }

    c.r = c.r * (1.0 + 0.18 * warmth) * (1.0 + 0.05 * tintAmount);
    c.g = c.g * (1.0 - 0.14 * tintAmount);
    c.b = c.b * (1.0 - 0.18 * warmth) * (1.0 + 0.05 * tintAmount);
    c = unit3(c);

    float bp = blackPoint * 0.2;
    c = unit3((c - bp) / (1.0 - bp));

    if (brightness != 0.0) {
        c = pow(max(c, float3(0.000001)), float3(pow(2.0, -brightness * 0.7)));
    }

    float l = dot(c, LUMA);
    float inv = 1.0 - l;
    float lowBump = 9.481481 * l * inv * inv * inv;
    float highBump = 9.481481 * l * l * l * inv;
    float delta = (shadows * 0.1 + brilliance * 0.08) * lowBump + (highlights * 0.1 - brilliance * 0.05) * highBump;
    c = unit3(c + delta);

    c = unit3((c - 0.5) * (1.0 + 0.5 * contrast) + 0.5);

    l = dot(c, LUMA);
    float s = (1.0 + saturation) * (1.0 + 0.08 * brilliance);
    c = unit3(float3(l) + (c - l) * s);

    l = dot(c, LUMA);
    float chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    float v = 1.0 + vibrance * (1.0 - chroma) * 0.9;
    c = unit3(float3(l) + (c - l) * v);

    if (m.w > 0.5) {
        c = unit3(float3(dot(c, m.rgb)));
    }
    return c;
}

half4 main(float2 coord) {
    float3 c = float3(image.eval(coord).rgb);
    if (sharpness > 0.0) {
        // Unsharp mask against the four neighbours.
        float3 around = float3(image.eval(coord + float2(1.5, 0.0)).rgb)
            + float3(image.eval(coord - float2(1.5, 0.0)).rgb)
            + float3(image.eval(coord + float2(0.0, 1.5)).rgb)
            + float3(image.eval(coord - float2(0.0, 1.5)).rgb);
        c = unit3(c + (c * 4.0 - around) * (sharpness * 0.45));
    }
    c = grade(c, adjA, adjB, adjC, adjM);
    if (lookAmount > 0.0) {
        c = mix(c, grade(c, lookA, lookB, lookC, lookM), lookAmount);
    }
    if (vignette > 0.0) {
        float3 p = float3(coord, 1.0);
        float u = dot(vignetteU, p);
        float w = dot(vignetteV, p);
        float dist = sqrt((u * u + w * w) / 2.0);
        c = c * (1.0 - vignette * 0.8 * smoothstep(0.3, 1.0, dist));
    }
    return half4(half3(c), 1.0);
}
"""
