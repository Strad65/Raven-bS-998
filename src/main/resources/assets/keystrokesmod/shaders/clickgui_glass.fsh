#version 120

uniform sampler2D backdrop;
uniform vec2 screenSize;
uniform float unit, blurOffset;
uniform vec4 bounds; // left, top, width, height in scaled GUI coordinates
uniform vec4 shape;  // radius, inner stroke opacity, glass, hover
uniform vec4 fill;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
const float SATURATION = 1.12;
const float SHADOW_OFFSET = 2.0;
const float SHADOW_OPACITY = 0.16;
const float STROKE = 0.56;
const float NOISE = 0.008;

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 d = abs(p) - halfSize + radius;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - radius;
}

float coverage(float d) {
    // One physical pixel of anti-aliasing, independently of the blur radius.
    return 1.0 - smoothstep(-0.5, 0.5, d * unit);
}

vec3 frostedScene(vec2 uv) {
    vec2 s = vec2(blurOffset) / screenSize;
    vec3 rgb = texture2D(backdrop, uv + s).rgb + texture2D(backdrop, uv - s).rgb;
    rgb += texture2D(backdrop, uv + vec2(s.x, -s.y)).rgb;
    rgb += texture2D(backdrop, uv + vec2(-s.x, s.y)).rgb;
    rgb *= 0.25;
    float luma = dot(rgb, LUMA);
    rgb = mix(vec3(luma), rgb, SATURATION);
    // Protect text on snow and sky, keeping hue in the midtones.
    float tint = fill.a + 0.14 * smoothstep(0.51, 0.92, luma);
    // A small toe keeps the material legible in deep shade.
    rgb += (1.0 - smoothstep(0.0, 0.34, luma)) * 0.082;
    return mix(rgb, fill.rgb, tint);
}

void main() {
    vec2 pixel = gl_FragCoord.xy;
    vec2 local = vec2(pixel.x, screenSize.y - pixel.y) / unit - bounds.xy;
    vec2 halfSize = bounds.zw * 0.5;
    vec2 p = local - halfSize;
    float dist = roundedBox(p, halfSize, shape.x);
    float mask = coverage(dist);
    bool glass = shape.z > 0.5;
    float shadow = 0.0;
    if (glass && mask < 1.0) {
        float d = roundedBox(p - vec2(0.0, SHADOW_OFFSET), halfSize, shape.x);
        shadow = SHADOW_OPACITY * (1.0 - smoothstep(-3.2, 7.5, d));
    }
    if (mask <= 0.0) {
        gl_FragColor = vec4(0.0, 0.0, 0.0, shadow);
        return;
    }

    vec3 color = fill.rgb;
    float opacity = fill.a;
    float edge = shape.y;
    if (glass) {
        float t = clamp(local.y / bounds.w, 0.0, 1.0);
        if (blurOffset > 0.0) {
            color = frostedScene(pixel / screenSize);
            opacity = 1.0;
        } else {
            opacity = 0.81;
        }
        color = mix(color, vec3(1.0), mix(0.045, 0.005, t));
        float grain = fract(52.9829189 * fract(dot(floor(pixel), vec2(0.06711056, 0.00583715)))) - 0.5;
        color += grain * NOISE;
        edge = mix(0.20, 0.07, t) + 0.03 * shape.w;
    }

    // Keep the hairline entirely inside the silhouette. RGB is premultiplied.
    float stroke = edge * max(0.0, mask - coverage(dist + max(STROKE, 0.9 / unit)));
    vec4 body = vec4(color * opacity, opacity) * (mask - stroke) + vec4(stroke);
    gl_FragColor = body + vec4(0.0, 0.0, 0.0, shadow * (1.0 - mask));
}
