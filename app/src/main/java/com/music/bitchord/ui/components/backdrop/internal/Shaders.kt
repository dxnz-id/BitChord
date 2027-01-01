/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
/*
   Copyright 2025 Kyant

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
 */

package com.music.bitchord.ui.components.backdrop.internal

import org.intellij.lang.annotations.Language

@Language("AGSL")
private const val RoundedRectSDF = """
float2 nrm(float2 v) {
    float l = length(v);
    if (l > 0.00001) {
        return v / l;
    }
    return float2(0.0);
}

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float r) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(r));
    float outside = length(max(cornerCoord, 0.0)) - r;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float r) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(r));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * nrm(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}"""

@Language("AGSL")
private const val MergedRectSDF = """
float4 mergedField(float s1, float2 c1, float2 hs1, float r1, float gr1, float2 c2, float2 hs2, float r2, float mk) {
    float s2 = sdRoundedRect(c2, hs2, r2);
    float gh = clamp(0.5 + 0.5 * (s2 - s1) / mk, 0.0, 1.0);
    float mn = min(s1, s2);
    if (mn >= mk) {
        return float4(mn, 0.0, 0.0, gh);
    }
    float2 ga = gradSdRoundedRect(c1, hs1, r1);
    float2 gb = gradSdRoundedRect(c2, hs2, r2);
    float2 gaN = gradSdRoundedRect(c1, hs1, gr1);
    float u1 = max(mk - s1, 0.0);
    float u2 = max(mk - s2, 0.0);
    float ul = max(length(float2(u1, u2)), 0.0001);
    float rounded = mk - ul;
    float t = smoothstep(0.4, 0.8335, 1.0 - dot(ga, gb));
    float2 gmin = mix(gb, gaN, smoothstep(-6.0, 6.0, s2 - s1));
    float2 grnd = (u1 * gaN + u2 * gb) / ul;
    float sd = mix(mn, rounded, t);
    float2 g = mix(gmin, grnd, t);
    return float4(sd, g.x, g.y, gh);
}"""

@Language("AGSL")
internal const val RoundedRectRefractionShaderString = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float pillDepth;
uniform float zoom;
uniform float explicitRect;
uniform float4 rect;
uniform float radius;
uniform float4 m2;
uniform float m2r;
uniform float mk;

$RoundedRectSDF

$MergedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

float2 zoomedCoord(float2 p, float2 center, float amount) {
    return center + (p - center) / max(amount, 0.0001);
}

float2 refractionRadial(float2 centeredCoord, float2 halfSize, float r, float pillAware) {
    if (pillAware > 0.5) {
        float rr = min(r, min(halfSize.x, halfSize.y));
        float2 v = centeredCoord - clamp(centeredCoord, -(halfSize - rr), halfSize - rr);
        if (length(v) > 0.0001) {
            return normalize(v);
        }
        return float2(0.0);
    }
    return nrm(centeredCoord);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 zoomCenter = halfSize - offset;
    float2 p = coord + offset;
    float2 centeredCoord = p - halfSize;

    float2 primaryCoord = centeredCoord;
    float2 primaryHalf = halfSize;
    float primaryRadius = 0.0;
    float2 grad1 = float2(0.0);
    if (explicitRect > 0.5) {
        float2 hs = 0.5 * rect.zw;
        primaryCoord = p - rect.xy - hs;
        primaryHalf = hs;
        primaryRadius = min(radius, min(hs.x, hs.y));
        grad1 = gradSdRoundedRect(primaryCoord, primaryHalf, min(primaryRadius * 1.5, min(primaryHalf.x, primaryHalf.y)));
    } else {
        primaryRadius = radiusAt(coord, cornerRadii);
        grad1 = gradSdRoundedRect(centeredCoord, halfSize, min(primaryRadius * 1.5, min(halfSize.x, halfSize.y)));
    }

    float sd = sdRoundedRect(primaryCoord, primaryHalf, primaryRadius);
    float2 secondaryCoord = float2(0.0);
    float unionBlend = 1.0;
    float2 gradBase = grad1;
    float gradFactor = 1.0;
    if (explicitRect > 0.5 && mk > 0.0) {
        float2 hs2 = 0.5 * m2.zw;
        secondaryCoord = p - m2.xy - hs2;
        float r2 = min(m2r, min(hs2.x, hs2.y));
        float gr1 = min(primaryRadius * 1.5, min(primaryHalf.x, primaryHalf.y));
        float4 merged = mergedField(sd, primaryCoord, primaryHalf, primaryRadius, gr1, secondaryCoord, hs2, r2, mk);
        sd = merged.x;
        unionBlend = merged.w;
        gradBase = merged.yz;
        gradFactor = smoothstep(0.0, 0.7, length(gradBase));
        gradBase = nrm(gradBase);
    }
    if (-sd >= refractionHeight) {
        return content.eval(zoomedCoord(coord, zoomCenter, zoom));
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float2 radial = refractionRadial(primaryCoord, primaryHalf, primaryRadius, pillDepth);
    if (explicitRect > 0.5 && mk > 0.0) {
        radial = mix(nrm(secondaryCoord), radial, unionBlend);
    }
    float2 grad = nrm(gradBase + depthEffect * radial) * gradFactor;

    float2 refractedCoord = coord + d * grad;
    return content.eval(zoomedCoord(refractedCoord, zoomCenter, zoom));
}"""

@Language("AGSL")
internal val RoundedRectRefractionWithDispersionShaderString = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;
uniform float pillDepth;
uniform float zoom;
uniform float explicitRect;
uniform float4 rect;
uniform float radius;
uniform float4 m2;
uniform float m2r;
uniform float mk;

$RoundedRectSDF

$MergedRectSDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

float2 zoomedCoord(float2 p, float2 center, float amount) {
    return center + (p - center) / max(amount, 0.0001);
}

float2 refractionRadial(float2 centeredCoord, float2 halfSize, float r, float pillAware) {
    if (pillAware > 0.5) {
        float rr = min(r, min(halfSize.x, halfSize.y));
        float2 v = centeredCoord - clamp(centeredCoord, -(halfSize - rr), halfSize - rr);
        if (length(v) > 0.0001) {
            return normalize(v);
        }
        return float2(0.0);
    }
    return nrm(centeredCoord);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 zoomCenter = halfSize - offset;
    float2 p = coord + offset;
    float2 centeredCoord = p - halfSize;

    float2 primaryCoord = centeredCoord;
    float2 primaryHalf = halfSize;
    float primaryRadius = 0.0;
    float2 grad1 = float2(0.0);
    if (explicitRect > 0.5) {
        float2 hs = 0.5 * rect.zw;
        primaryCoord = p - rect.xy - hs;
        primaryHalf = hs;
        primaryRadius = min(radius, min(hs.x, hs.y));
        grad1 = gradSdRoundedRect(primaryCoord, primaryHalf, min(primaryRadius * 1.5, min(primaryHalf.x, primaryHalf.y)));
    } else {
        primaryRadius = radiusAt(coord, cornerRadii);
        grad1 = gradSdRoundedRect(centeredCoord, halfSize, min(primaryRadius * 1.5, min(halfSize.x, halfSize.y)));
    }

    float sd = sdRoundedRect(primaryCoord, primaryHalf, primaryRadius);
    float2 secondaryCoord = float2(0.0);
    float unionBlend = 1.0;
    float2 gradBase = grad1;
    float gradFactor = 1.0;
    if (explicitRect > 0.5 && mk > 0.0) {
        float2 hs2 = 0.5 * m2.zw;
        secondaryCoord = p - m2.xy - hs2;
        float r2 = min(m2r, min(hs2.x, hs2.y));
        float gr1 = min(primaryRadius * 1.5, min(primaryHalf.x, primaryHalf.y));
        float4 merged = mergedField(sd, primaryCoord, primaryHalf, primaryRadius, gr1, secondaryCoord, hs2, r2, mk);
        sd = merged.x;
        unionBlend = merged.w;
        gradBase = merged.yz;
        gradFactor = smoothstep(0.0, 0.7, length(gradBase));
        gradBase = nrm(gradBase);
    }
    if (-sd >= refractionHeight) {
        return content.eval(zoomedCoord(coord, zoomCenter, zoom));
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float2 radial = refractionRadial(primaryCoord, primaryHalf, primaryRadius, pillDepth);
    if (explicitRect > 0.5 && mk > 0.0) {
        radial = mix(nrm(secondaryCoord), radial, unionBlend);
    }
    float2 grad = nrm(gradBase + depthEffect * radial) * gradFactor;

    float2 refractedCoord = coord + d * grad;
    float dispersionIntensity = chromaticAberration *
        ((primaryCoord.x * primaryCoord.y) / (primaryHalf.x * primaryHalf.y));
    if (pillDepth > 0.5) {
        dispersionIntensity = chromaticAberration * 0.5;
    }
    float2 dispersedCoord = d * grad * dispersionIntensity;
    
    half4 color = half4(0.0);
    
    half4 red = content.eval(zoomedCoord(refractedCoord + dispersedCoord, zoomCenter, zoom));
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;
    
    half4 orange = content.eval(zoomedCoord(refractedCoord + dispersedCoord * (2.0 / 3.0), zoomCenter, zoom));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;
    
    half4 yellow = content.eval(zoomedCoord(refractedCoord + dispersedCoord * (1.0 / 3.0), zoomCenter, zoom));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;
    
    half4 green = content.eval(zoomedCoord(refractedCoord, zoomCenter, zoom));
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;
    
    half4 cyan = content.eval(zoomedCoord(refractedCoord - dispersedCoord * (1.0 / 3.0), zoomCenter, zoom));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;
    
    half4 blue = content.eval(zoomedCoord(refractedCoord - dispersedCoord * (2.0 / 3.0), zoomCenter, zoom));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;
    
    half4 purple = content.eval(zoomedCoord(refractedCoord - dispersedCoord, zoomCenter, zoom));
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;
    
    return color;
}"""

@Language("AGSL")
internal const val DefaultHighlightShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;

$RoundedRectSDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return color * intensity;
}"""

@Language("AGSL")
internal const val RimBandHighlightShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float amount;
uniform float hlInner;
uniform float soft;
uniform float angle;
uniform float falloff;
uniform float4 primaryRect;
uniform float primaryRadius;
uniform float4 secondaryRect;
uniform float secondaryRadius;
uniform float lobeBlend;

$RoundedRectSDF

$MergedRectSDF

half4 main(float2 coord) {
    float sd;
    float2 grad;
    if (lobeBlend > 0.0) {
        float2 hs1 = primaryRect.zw * 0.5;
        float2 c1 = coord - primaryRect.xy - hs1;
        float r1 = min(primaryRadius, min(hs1.x, hs1.y));
        float sd1 = sdRoundedRect(c1, hs1, r1);
        float gr1 = min(r1 * 1.5, min(hs1.x, hs1.y));

        float2 hs2 = secondaryRect.zw * 0.5;
        float2 c2 = coord - secondaryRect.xy - hs2;
        float r2 = min(secondaryRadius, min(hs2.x, hs2.y));

        float4 merged = mergedField(sd1, c1, hs1, r1, gr1, c2, hs2, r2, lobeBlend);
        sd = merged.x;
        float2 gm = merged.yz;
        grad = nrm(gm) * smoothstep(0.0, 0.7, length(gm));
    } else {
        float2 halfSize = size * 0.5;
        float2 centeredCoord = coord - halfSize;
        float radius = radiusAt(centeredCoord, cornerRadii);
        sd = sdRoundedRect(centeredCoord, halfSize, radius);
        float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
        grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    }

    float inner = -sd;
    float band = 1.0 - smoothstep(hlInner - soft, hlInner + soft, inner);

    float2 normal = float2(cos(angle), sin(angle));
    float intensity = pow(abs(dot(grad, normal)), falloff);

    float v = 0.5 * amount * intensity * band;
    return half4(v, v, v, v);
}"""

@Language("AGSL")
internal const val AmbientHighlightShaderString = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float angle;
uniform float falloff;

$RoundedRectSDF

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(coord, cornerRadii);
    
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    float t = step(0.0, d);
    return half4(t, t, t, 1.0) * intensity;
}"""
