#version 330
#extension GL_ARB_separate_shader_objects : require

// Adapted from Odin (https://github.com/odtheking/Odin), BSD 3-Clause License.

#include <minecraft:dynamictransforms.glsl>
#include <birdaddon:round_rect.glsl>

layout(location = 0) out vec4 fragColor;

void main() {
    float coverage = shadowCoverage();
    if (coverage <= 0.0) discard;

    vec4 color = vertexColor * ColorModulator;

    fragColor = vec4(color.rgb, color.a * coverage);
}