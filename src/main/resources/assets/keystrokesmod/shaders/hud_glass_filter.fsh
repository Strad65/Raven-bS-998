#version 120

uniform sampler2D source;
uniform vec2 sourceSize;
uniform vec2 sourceOrigin, sourceExtent;
uniform vec2 sampleStep;
uniform int pass;

void main() {
    if (pass == 0) {
        // One exact 4x4 box per texel, on a grid fixed to the framebuffer origin.
        vec2 center = sourceOrigin + 4.0 * gl_FragCoord.xy;
        vec3 sum = vec3(0.0);
        for (int y = 0; y < 4; ++y) {
            for (int x = 0; x < 4; ++x) {
                vec2 samplePixel = clamp(center + vec2(x, y) - 1.5, vec2(0.5), sourceExtent - 0.5);
                sum += texture2D(source, samplePixel / sourceSize).rgb;
            }
        }
        gl_FragColor = vec4(sum / 16.0, 1.0);
    } else if (pass == 1) {
        // 12 taps on each side reaching three standard deviations.
        vec3 sum = vec3(0.0);
        float weightSum = 0.0;
        for (int tap = -12; tap <= 12; ++tap) {
            float offset = float(tap);
            float weight = exp(-0.03125 * offset * offset);
            vec2 samplePixel = gl_FragCoord.xy + offset * sampleStep;
            vec2 uv = clamp(samplePixel, vec2(0.5), sourceExtent - 0.5) / sourceSize;
            sum += weight * texture2D(source, uv).rgb;
            weightSum += weight;
        }
        gl_FragColor = vec4(sum / weightSum, 1.0);
    } else {
        gl_FragColor = vec4(1.0);
    }
}
