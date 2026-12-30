#version 120

uniform sampler2D backdrop;
uniform vec2 screenSize;
uniform vec4 bounds;
uniform float unit, blurOffset;
uniform vec2 effects; // hover, bloom

const vec3 SKY = vec3(0.86, 0.96, 1.0);
const vec3 MINT = vec3(0.68, 0.90, 0.84);

// Compress highlights in the scene without losing the hue of the underlying terrain.
vec3 smokeColor(vec3 scene) {
    float luma = dot(scene, vec3(0.2126, 0.7152, 0.0722));
    float saturation = max(max(scene.r, scene.g), scene.b) - min(min(scene.r, scene.g), scene.b);
    float chroma = 0.82 / (1.0 + 1.35 * saturation * saturation);
    float light = 0.16 + 0.285 * luma / (0.48 + 0.52 * luma);
    return mix(vec3(light) + (scene - luma) * chroma, vec3(41.0, 45.0, 51.0) / 255.0, 0.39);
}

float roundedBox(vec2 p, vec2 halfSize) {
    vec2 q = abs(p) - halfSize + 8.0;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 8.0;
}

// Fade glass and bloom across the same signed distance. The bloom continues
// beyond the glass, but vanishes before the edge of the padded draw quad.
vec4 exterior(vec2 p, vec2 halfSize, float dist, float light) {
    float d = max(dist, 0.0);
    float falloff = exp2(-0.045 * d * d) * (1.0 - smoothstep(7.0, 10.0, d));
    float intensity = effects.y * (0.052 + 0.023 * light + 0.012 * effects.x);
    vec3 glow = mix(MINT, SKY, light) * (falloff * intensity);
    float shade = roundedBox(p - vec2(0.0, 1.4), halfSize);
    float shadow = 0.16 * (1.0 - smoothstep(-1.5, mix(4.5, 8.5, effects.y), shade));
    return vec4(glow, shadow);
}

void main() {
    vec2 pixel = gl_FragCoord.xy;
    vec2 local = vec2(pixel.x, screenSize.y - pixel.y) / unit - bounds.xy;
    vec2 halfSize = bounds.zw * 0.5;
    float dist = roundedBox(local - halfSize, halfSize);
    // Feather panels in GUI units, independent of physical pixel density.
    // Keep the smaller search bar crisp.
    float feather = mix(0.60 / unit, 3.25, effects.y);
    float coverage = 1.0 - smoothstep(-feather, feather, dist);
    vec2 position = clamp(local / bounds.zw, 0.0, 1.0);
    float light = 1.0 - dot(position, vec2(0.32, 0.68));
    vec4 outside = vec4(0.0);
    if (coverage < 1.0) {
        outside = exterior(local - halfSize, halfSize, dist, light);
        if (coverage <= 0.0) {
            gl_FragColor = outside;
            return;
        }
    }

    vec3 color = vec3(0.20, 0.225, 0.25);
    float opacity = 0.84;
    if (blurOffset > 0.0) {
        vec2 uv = pixel / screenSize;
        vec2 stepUV = vec2(blurOffset) / screenSize;
        vec3 scene = texture2D(backdrop, uv + stepUV).rgb + texture2D(backdrop, uv - stepUV).rgb;
        scene += texture2D(backdrop, uv + vec2(stepUV.x, -stepUV.y)).rgb;
        scene += texture2D(backdrop, uv + vec2(-stepUV.x, stepUV.y)).rgb;
        color = smokeColor(scene * 0.25);
        opacity = 1.0;
    }

    // A broad reflection follows the contour instead of a one-pixel outline.
    float reflection = 1.0 - smoothstep(0.0, 5.0, abs(dist + 0.85));
    float sheen = 0.066 * light * light + reflection * (0.022 + 0.042 * light + 0.014 * effects.x);
    color = mix(color * (0.965 + 0.035 * light), SKY, sheen);
    float grain = fract(52.9829189 * fract(dot(floor(pixel), vec2(0.06711056, 0.00583715)))) - 0.5;
    color += grain * (2.5 / 255.0);
    gl_FragColor = mix(outside, vec4(color * opacity, opacity), coverage);
}
