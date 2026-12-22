#version 120

uniform sampler2D source;
uniform vec2 pixelToUv;
uniform vec2 sampleStep;
uniform float opacity;

vec3 samplePair(vec2 uv, float distanceFromCenter) {
    vec2 offset = sampleStep * distanceFromCenter;
    return texture2D(source, uv - offset).rgb + texture2D(source, uv + offset).rgb;
}

void main() {
    vec2 uv = gl_FragCoord.xy * pixelToUv;
    // Normalized Gaussian weights for sigma 2, truncated to four samples on each side.
    vec3 color = texture2D(source, uv).rgb * 0.20416369;
    color += samplePair(uv, 1.0) * 0.18017382;
    color += samplePair(uv, 2.0) * 0.12383154;
    color += samplePair(uv, 3.0) * 0.06628225;
    color += samplePair(uv, 4.0) * 0.02763055;
    gl_FragColor = vec4(color, opacity);
}
