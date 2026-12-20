#version 120

uniform sampler2D silhouette, backdrop;
uniform vec2 maskOrigin, maskSize, maskExtent;
uniform vec2 blurOrigin, blurSize;
uniform vec4 lightBounds;
uniform float unit, opacity, materialOpacity, tint;
uniform int outlineMode, alignRight, useBlur;

const vec3 SMOKE = vec3(41.0, 44.0, 49.0) / 255.0;
const vec3 REFLECTION = vec3(0.90, 0.93, 0.96);
const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
const float SHADOW_ALPHA = 0.16;
const float SHADOW_OFFSET = 0.75;
const float SHADOW_SPACING = 0.86;
const float EDGE_WIDTH = 0.40;
const float RAIL_WIDTH = 0.75;
const float RAIL_REFLECTION = 0.29;

float coverage(vec2 localPixel) {
    vec2 samplePixel = clamp(localPixel, vec2(0.5), maskExtent - 0.5);
    return texture2D(silhouette, samplePixel / maskSize).r;
}

float shadow(vec2 localPixel) {
    vec2 center = localPixel + vec2(0.0, SHADOW_OFFSET * unit);
    float sum = 0.0;
    for (int y = 0; y < 4; ++y) {
        for (int x = 0; x < 4; ++x) {
            vec2 offset = vec2(x, y) - 1.5;
            vec2 weight = 4.0 - 2.0 * abs(offset);
            sum += weight.x * weight.y * coverage(center + offset * (SHADOW_SPACING * unit));
        }
    }
    return sum / 64.0;
}

vec3 smokeColor(vec3 color) {
    float luma = dot(color, LUMA);
    vec3 chroma = color - luma;
    float saturation = max(max(color.r, color.g), color.b) - min(min(color.r, color.g), color.b);
    float chromaWeight = 0.97 / (1.0 + 1.35 * saturation * saturation);
    float compressedLuma = 0.122 + 0.250 * luma / (0.48 + 0.52 * luma);
    return mix(vec3(compressedLuma) + chroma * chromaWeight, SMOKE, tint);
}

void main() {
    vec2 pixel = gl_FragCoord.xy;
    vec2 localPixel = pixel - maskOrigin;
    if (coverage(localPixel) < 0.5) {
        if (materialOpacity <= 0.0) {
            discard;
        }
        gl_FragColor = vec4(0.0, 0.0, 0.0, opacity * materialOpacity * SHADOW_ALPHA * shadow(localPixel));
        return;
    }

    vec2 position = clamp((pixel - lightBounds.xy) / lightBounds.zw, 0.0, 1.0);
    float light = mix(-0.03, 0.04, position.y) + (0.5 - position.x) * 0.014;
    vec3 scene = useBlur == 1 ? texture2D(backdrop, (pixel - blurOrigin) / blurSize).rgb : SMOKE;
    vec3 color = useBlur == 1 ? smokeColor(scene) : SMOKE;
    color = light > 0.0 ? mix(color, vec3(1.0), light) : color * (1.0 + light);
    float grain = fract(52.9829189 * fract(dot(floor(pixel), vec2(0.06711056, 0.00583715)))) - 0.5;
    color += grain * (2.0 / 255.0);

    // Probe the union mask. Taking the strongest reflection keeps corners from accumulating light.
    float reach = EDGE_WIDTH * unit + 0.5;
    float top = (1.0 - coverage(localPixel + vec2(0.0, reach))) * 0.12;
    float bottom = (1.0 - coverage(localPixel - vec2(0.0, reach))) * 0.055;
    float left = (1.0 - coverage(localPixel - vec2(reach, 0.0))) * 0.085;
    float right = (1.0 - coverage(localPixel + vec2(reach, 0.0))) * 0.055;
    float reflection = max(max(top, bottom), max(left, right));
    if (outlineMode == 1) {
        reflection *= 1.17;
    }
    if (outlineMode != 0) {
        float direction = alignRight == 1 ? 1.0 : -1.0;
        float rail = 1.0 - coverage(localPixel + vec2(direction * (RAIL_WIDTH * unit + 0.5), 0.0));
        reflection = max(reflection, rail * RAIL_REFLECTION);
    }
    color = mix(color, REFLECTION, reflection);
    if (useBlur == 1) {
        gl_FragColor = vec4(mix(scene, color, materialOpacity), opacity);
    } else {
        gl_FragColor = vec4(color, opacity * materialOpacity);
    }
}
